package raja.songreq;

import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;

import raja.songreq.SongReqModels.BlacklistEntry;
import raja.songreq.SongReqModels.ChartEntry;
import raja.songreq.SongReqModels.Config;
import raja.songreq.SongReqModels.FinishedResult;
import raja.songreq.SongReqModels.QueueItem;
import raja.songreq.SongReqModels.ScoreSummary;
import raja.songreq.SongReqModels.TableInfo;
import raja.songreq.SongReqModels.TableMembership;

/**
 * Central in-process state machine holding per-game-launch ephemeral room tokens,
 * direct request queue, finished clear results, blacklist fingerprints, and config persistence.
 */
public final class AgentRuntime {
    public interface StateListener {
        void onStateChanged(AgentRuntime runtime);
    }

    private static final char[] SLUG_CHARS = "abcdefghijkmnpqrstuvwxyz23456789".toCharArray();
    private static final SecureRandom RNG = new SecureRandom();
    private static volatile AgentRuntime instance;

    private final Path gameDir;
    private final Path stateDir;
    private final Path configFile;
    private final Path blacklistFile;
    private final Path runtimeStatusFile;

    private final SongDbService db;
    private volatile Config config;
    private final List<QueueItem> queue = new ArrayList<>();
    private final List<BlacklistEntry> blacklist = new ArrayList<>();
    private final List<FinishedResult> history = new ArrayList<>();
    private final Map<String, Long> userLastReqAt = new HashMap<>();
    private final Map<String, Long> recentFinishBySha = new HashMap<>();
    private volatile FinishedResult lastResult;

    private volatile String roomSlug;
    private volatile String hostSecret;
    private volatile boolean workerConnected;
    private volatile String workerStatusCode = "no_url";
    private volatile String workerStatusDetail = "";
    private volatile long sessionCreatedAt;
    private volatile String lanIp = "127.0.0.1";
    private volatile long cacheEpoch = 1L;
    private volatile long intakeCloseAtMs = 0L;
    private volatile int sessionRequestCount = 0;

    private final AtomicBoolean queueDirtyForGame = new AtomicBoolean(true);
    private final List<StateListener> listeners = new CopyOnWriteArrayList<>();

    private java.util.concurrent.ScheduledExecutorService intakeWatchdog;
    private RelayClient relayClient;
    private LocalHttpServer httpServer;

    private AgentRuntime(Path gameDir) {
        this.gameDir = gameDir;
        this.stateDir = gameDir.resolve("mod").resolve("songreq");
        this.configFile = stateDir.resolve("songreq-config.json");
        this.blacklistFile = stateDir.resolve("songreq-blacklist.json");
        this.runtimeStatusFile = stateDir.resolve("runtime-state.json");
        migrateLegacyStateIfNeeded();
        this.db = new SongDbService(gameDir);
        this.config = loadConfig();
        ensurePinGenerated();
        loadBlacklist();
        this.lanIp = detectLanIpv4();
        rotateSessionInternal();
    }

    public static synchronized AgentRuntime init(Path gameDir) {
        if (instance == null) {
            instance = new AgentRuntime(gameDir);
        }
        return instance;
    }

    public static AgentRuntime get() {
        return instance;
    }

    public synchronized void startServices() {
        db.reloadAllAsync(() -> {
            cacheEpoch++;
            persistRuntimeStatus(true);
            notifyListeners();
        });
        if (httpServer == null) {
            httpServer = new LocalHttpServer(this);
            httpServer.start();
        }
        if (relayClient == null) {
            relayClient = new RelayClient(this);
            relayClient.start();
        }
        if (intakeWatchdog == null) {
            intakeWatchdog = java.util.concurrent.Executors.newSingleThreadScheduledExecutor(r -> {
                Thread t = new Thread(r, "RajaSongReq-IntakeTimer");
                t.setDaemon(true);
                return t;
            });
            intakeWatchdog.scheduleAtFixedRate(this::checkIntakeExpiration, 1, 1, java.util.concurrent.TimeUnit.SECONDS);
        }
        persistRuntimeStatus(true);
    }

    public synchronized void shutdownServices() {
        if (intakeWatchdog != null) {
            intakeWatchdog.shutdownNow();
            intakeWatchdog = null;
        }
        if (relayClient != null) {
            relayClient.closeAndDestroyRoom();
        }
        if (httpServer != null) {
            httpServer.stop();
        }
        persistRuntimeStatus(false);
    }

    private synchronized void checkIntakeExpiration() {
        long closeAt = intakeCloseAtMs;
        if (closeAt > 0L && System.currentTimeMillis() >= closeAt) {
            intakeCloseAtMs = 0L;
            if (config.roomOpen) {
                config.roomOpen = false;
                saveConfig();
                persistRuntimeStatus(true);
                notifyListeners();
            } else {
                notifyListeners();
            }
        }
    }

    public synchronized void setIntakeTimer(int minutes, int addMinutes, boolean clear) {
        if (clear) {
            intakeCloseAtMs = 0L;
            persistRuntimeStatus(true);
            notifyListeners();
            return;
        }
        long now = System.currentTimeMillis();
        if (addMinutes > 0) {
            long base = Math.max(now, intakeCloseAtMs);
            intakeCloseAtMs = base + addMinutes * 60_000L;
            config.roomOpen = true;
            saveConfig();
            persistRuntimeStatus(true);
            notifyListeners();
            return;
        }
        if (minutes > 0) {
            int clamped = Math.min(minutes, 720);
            intakeCloseAtMs = now + clamped * 60_000L;
            config.roomOpen = true;
            saveConfig();
            persistRuntimeStatus(true);
            notifyListeners();
        }
    }

    public synchronized void setSessionRequestLimit(int limit, boolean resetCount, boolean openRoom) {
        config.sessionRequestLimit = Math.max(0, Math.min(limit, 500));
        if (resetCount) {
            sessionRequestCount = 0;
        }
        if (openRoom) {
            config.roomOpen = true;
        } else if (config.sessionRequestLimit > 0 && sessionRequestCount >= config.sessionRequestLimit) {
            config.roomOpen = false;
        }
        saveConfig();
        persistRuntimeStatus(true);
        notifyListeners();
    }

    public void addListener(StateListener l) {
        listeners.add(l);
    }

    public void removeListener(StateListener l) {
        listeners.remove(l);
    }

    public SongDbService getDb() {
        return db;
    }

    public synchronized Config getConfig() {
        return config;
    }

    public boolean consumeGameQueueDirty() {
        return queueDirtyForGame.getAndSet(false);
    }

    public void markGameQueueDirty() {
        queueDirtyForGame.set(true);
    }

    public synchronized String[] getQueuedSha256Order() {
        String[] hashes = new String[queue.size()];
        for (int i = 0; i < queue.size(); i++) {
            hashes[i] = queue.get(i).sha256;
        }
        return hashes;
    }

    public synchronized String getRoomSlug() {
        return roomSlug;
    }

    public synchronized String getHostSecret() {
        return hostSecret;
    }

    public String getPublicViewerUrl() {
        Config c = getConfig();
        if (c.workerPublicUrl == null || c.workerPublicUrl.isEmpty()) {
            return getLanViewerLocalFallbackUrl();
        }
        return c.workerPublicUrl + "/r/" + roomSlug;
    }

    public String getLanViewerLocalFallbackUrl() {
        return "http://" + lanIp + ":" + config.port + "/overlay";
    }

    public String getLanIp() {
        return lanIp;
    }

    public String getLanAdminUrl() {
        return "http://" + lanIp + ":" + config.port + "/admin";
    }

    public String getObsOverlayUrl() {
        return "http://127.0.0.1:" + config.port + "/overlay";
    }

    public String getObsOverlayUrl(String style, String mode) {
        String base = getObsOverlayUrl();
        boolean hasStyle = style != null && !style.isEmpty();
        boolean hasMode = mode != null && !mode.isEmpty();
        if (!hasStyle && !hasMode) {
            return base;
        }
        StringBuilder sb = new StringBuilder(base).append('?');
        if (hasStyle) {
            sb.append("style=").append(style);
            if (hasMode) sb.append('&');
        }
        if (hasMode) {
            sb.append("mode=").append(mode);
        }
        return sb.toString();
    }

    public Path getStateDir() {
        return stateDir;
    }

    public Path getConfigFile() {
        return configFile;
    }

    public synchronized String getInGameMenuKey() {
        return config.inGameMenuKey;
    }

    public synchronized String setInGameMenuKey(String key) {
        String normalized = Config.normalizeMenuKey(key);
        config.inGameMenuKey = normalized;
        saveConfig();
        persistRuntimeStatus(true);
        notifyListeners();
        return normalized;
    }

    public synchronized String getLanguage() {
        return config.language;
    }

    public synchronized String effectiveLanguage() {
        return I18n.resolveEffectiveLanguage(config.language);
    }

    public synchronized String setLanguage(String lang) {
        String normalized = I18n.normalizeConfigLang(lang);
        if (normalized.equals(config.language)) {
            return normalized;
        }
        config.language = normalized;
        saveConfig();
        persistRuntimeStatus(true);
        notifyListeners();
        return normalized;
    }

    public synchronized void setRoomOpen(boolean open) {
        boolean wasOpen = config.roomOpen;
        config.roomOpen = open;
        if (open && intakeCloseAtMs > 0L && System.currentTimeMillis() >= intakeCloseAtMs) {
            intakeCloseAtMs = 0L;
        }
        if (!wasOpen && open && config.sessionRequestLimit > 0 && sessionRequestCount >= config.sessionRequestLimit) {
            sessionRequestCount = 0;
        }
        saveConfig();
        persistRuntimeStatus(true);
        notifyListeners();
    }

    public synchronized List<QueueItem> getQueueSnapshot() {
        List<QueueItem> snap = new ArrayList<>(queue.size());
        for (QueueItem q : queue) {
            snap.add(q.copy());
        }
        return snap;
    }

    public synchronized List<FinishedResult> getHistorySnapshot() {
        return new ArrayList<>(history);
    }

    public synchronized List<BlacklistEntry> getBlacklistSnapshot() {
        List<BlacklistEntry> snap = new ArrayList<>(blacklist.size());
        for (BlacklistEntry b : blacklist) {
            snap.add(b.copy());
        }
        return snap;
    }

    public FinishedResult getLastResult() {
        return lastResult;
    }

    public long getIntakeCloseAtMs() {
        return intakeCloseAtMs;
    }

    public int getSessionRequestCount() {
        return sessionRequestCount;
    }

    public synchronized int getSessionRequestLimit() {
        return config.sessionRequestLimit;
    }

    public boolean isWorkerConnected() {
        return workerConnected;
    }

    public String getWorkerStatusText() {
        return I18n.workerStatus(effectiveLanguage(), workerStatusCode, workerStatusDetail);
    }

    public synchronized boolean addSongBlacklistKeyword(String keyword) {
        String kw = keyword != null ? keyword.trim() : "";
        if (kw.isEmpty() || config.songBlacklist.contains(kw)) return false;
        config.songBlacklist.add(kw);
        cacheEpoch++;
        saveConfig();
        persistRuntimeStatus(true);
        notifyListeners();
        return true;
    }

    public synchronized boolean removeSongBlacklistKeyword(String keyword) {
        String kw = keyword != null ? keyword.trim() : "";
        if (kw.isEmpty() || !config.songBlacklist.remove(kw)) return false;
        cacheEpoch++;
        saveConfig();
        persistRuntimeStatus(true);
        notifyListeners();
        return true;
    }

    public synchronized void setWorkerConnectionState(boolean connected, String statusText) {
        setWorkerConnectionState(connected, "custom", statusText);
    }

    public synchronized void setWorkerConnectionState(boolean connected, String statusCode, String detail) {
        this.workerConnected = connected;
        this.workerStatusCode = statusCode != null ? statusCode : "custom";
        this.workerStatusDetail = detail != null ? detail : "";
        persistRuntimeStatus(true);
        notifyListeners();
    }

    public synchronized void rotateSession() {
        rotateSessionInternal();
        persistRuntimeStatus(true);
        if (relayClient != null) {
            relayClient.reconnectWithNewRoom();
        }
        notifyListeners();
    }

    public synchronized Map<String, Object> submitViewerRequest(
        String sha256,
        String md5,
        String preferredTableKey,
        String nickname,
        String fingerprintHash,
        String ipHash
    ) {
        return submitViewerRequest(sha256, md5, preferredTableKey, nickname, "", fingerprintHash, ipHash, null);
    }

    public synchronized Map<String, Object> submitViewerRequest(
        String sha256,
        String md5,
        String preferredTableKey,
        String nickname,
        String note,
        String fingerprintHash,
        String ipHash
    ) {
        return submitViewerRequest(sha256, md5, preferredTableKey, nickname, note, fingerprintHash, ipHash, null);
    }

    public synchronized Map<String, Object> submitViewerRequest(
        String sha256,
        String md5,
        String preferredTableKey,
        String nickname,
        String note,
        String fingerprintHash,
        String ipHash,
        String viewerLang
    ) {
        String lang = I18n.resolveOrFallback(viewerLang, effectiveLanguage());
        long nowMs = System.currentTimeMillis();
        if (intakeCloseAtMs > 0L && nowMs >= intakeCloseAtMs) {
            intakeCloseAtMs = 0L;
            config.roomOpen = false;
            saveConfig();
            notifyListeners();
            return MiniJson.obj("ok", false, "error", I18n.errTimerExpired(lang));
        }
        if (config.sessionRequestLimit > 0 && sessionRequestCount >= config.sessionRequestLimit) {
            if (config.roomOpen) {
                config.roomOpen = false;
                saveConfig();
                notifyListeners();
            }
            return MiniJson.obj("ok", false, "error", I18n.errSessionLimitReached(lang, config.sessionRequestLimit));
        }
        if (!config.roomOpen) {
            return MiniJson.obj("ok", false, "error", I18n.errRoomPaused(lang));
        }
        if (!db.isReady()) {
            return MiniJson.obj("ok", false, "error", I18n.errDbLoading(lang));
        }
        String cleanFp = fingerprintHash != null ? fingerprintHash.trim() : "";
        String cleanIp = ipHash != null ? ipHash.trim() : "";
        if (isBanned(cleanFp, cleanIp)) {
            return MiniJson.obj("ok", false, "error", I18n.errBanned(lang));
        }

        String nick = sanitizeNickname(nickname, lang);
        String cleanNote = sanitizeNote(note);
        if (!cleanFp.isEmpty() && config.cooldownSec > 0) {
            Long lastReq = userLastReqAt.get(cleanFp);
            if (lastReq != null) {
                long elapsed = (System.currentTimeMillis() - lastReq) / 1000L;
                if (elapsed < config.cooldownSec) {
                    long rem = config.cooldownSec - elapsed;
                    return MiniJson.obj("ok", false, "error", I18n.errCooldown(lang, rem));
                }
            }
        }

        ChartEntry chart = db.findChart(sha256, md5);
        String rejectReason = db.checkChartAllowed(
            chart, config, queue, recentFinishBySha, cleanFp, preferredTableKey, lang
        );
        if (rejectReason != null) {
            return MiniJson.obj("ok", false, "error", rejectReason);
        }

        ScoreSummary prevScore = db.getScore(chart.sha256);
        TableMembership tm = db.bestVisibleMembership(chart, config, preferredTableKey);

        QueueItem item = new QueueItem();
        item.id = "req_" + randomToken(8);
        item.sha256 = chart.sha256;
        item.md5 = chart.md5;
        item.title = chart.fullTitle();
        item.artist = chart.fullArtist();
        item.tableKey = tm != null ? tm.tableKey : "";
        item.tableTag = tm != null ? tm.tableTag : SongReqModels.formatKeyMode(chart.mode);
        item.tableLevel = tm != null ? tm.folderName : ("Lv." + chart.level);
        item.bpm = Math.max(chart.maxBpm, chart.minBpm);
        item.notes = chart.notes;
        item.lengthSec = chart.lengthSec;
        item.requesterName = nick;
        item.note = cleanNote;
        item.fingerprintHash = cleanFp;
        item.ipHash = cleanIp;
        item.createdAt = System.currentTimeMillis();
        item.pinned = false;
        item.prevClear = prevScore != null ? prevScore.clear : 0;
        item.prevBp = prevScore != null ? prevScore.minbp : -1;

        queue.add(item);
        sessionRequestCount++;
        if (config.sessionRequestLimit > 0 && sessionRequestCount >= config.sessionRequestLimit) {
            config.roomOpen = false;
            saveConfig();
        }
        if (!cleanFp.isEmpty()) {
            userLastReqAt.put(cleanFp, System.currentTimeMillis());
        }
        markGameQueueDirty();
        persistRuntimeStatus(true);
        notifyListeners();
        return MiniJson.obj("ok", true, "item", item.toPublicMap());
    }

    public synchronized Map<String, Object> withdrawViewerRequest(String id, String fingerprintHash) {
        return withdrawViewerRequest(id, fingerprintHash, null);
    }

    public synchronized Map<String, Object> withdrawViewerRequest(String id, String fingerprintHash, String viewerLang) {
        String lang = I18n.resolveOrFallback(viewerLang, effectiveLanguage());
        String cleanFp = fingerprintHash != null ? fingerprintHash.trim() : "";
        if (cleanFp.isEmpty()) {
            return MiniJson.obj("ok", false, "error", I18n.errWithdrawNoAuth(lang));
        }
        int idx = findQueueIndex(id);
        if (idx < 0) {
            return MiniJson.obj("ok", false, "error", I18n.errWithdrawNotFound(lang));
        }
        QueueItem target = queue.get(idx);
        if (!cleanFp.equals(target.fingerprintHash)) {
            return MiniJson.obj("ok", false, "error", I18n.errWithdrawNotOwner(lang));
        }
        queue.remove(idx);
        if (sessionRequestCount > 0) sessionRequestCount--;
        markGameQueueDirty();
        persistRuntimeStatus(true);
        notifyListeners();
        return MiniJson.obj("ok", true);
    }

    public synchronized Map<String, Object> testRulesSearch(String query, int limit) {
        return testRulesSearch(query, limit, effectiveLanguage());
    }

    public synchronized Map<String, Object> testRulesSearch(String query, int limit, String lang) {
        String resolved = I18n.resolveOrFallback(lang, effectiveLanguage());
        return db.evaluateChartsForAdmin(config, queue, recentFinishBySha, query, limit, resolved);
    }

    public synchronized boolean pinQueueItem(String id) {
        int idx = findQueueIndex(id);
        if (idx < 0) return false;
        QueueItem item = queue.remove(idx);
        item.pinned = true;
        queue.add(0, item);
        markGameQueueDirty();
        persistRuntimeStatus(true);
        notifyListeners();
        return true;
    }

    public synchronized boolean removeQueueItem(String id) {
        int idx = findQueueIndex(id);
        if (idx < 0) return false;
        queue.remove(idx);
        markGameQueueDirty();
        persistRuntimeStatus(true);
        notifyListeners();
        return true;
    }

    public synchronized void clearQueue() {
        if (queue.isEmpty()) return;
        queue.clear();
        markGameQueueDirty();
        persistRuntimeStatus(true);
        notifyListeners();
    }

    public synchronized boolean banQueueRequester(String queueId, String reason) {
        int idx = findQueueIndex(queueId);
        if (idx < 0) return false;
        QueueItem target = queue.get(idx);
        addBanEntry(target.fingerprintHash, target.ipHash, target.requesterName, reason);
        // Remove all pending items by that requester fingerprint/ip
        for (int i = queue.size() - 1; i >= 0; i--) {
            QueueItem q = queue.get(i);
            boolean sameFp = !target.fingerprintHash.isEmpty() && target.fingerprintHash.equals(q.fingerprintHash);
            boolean sameIp = !target.ipHash.isEmpty() && target.ipHash.equals(q.ipHash);
            if (sameFp || sameIp || q.id.equals(queueId)) {
                queue.remove(i);
            }
        }
        markGameQueueDirty();
        persistRuntimeStatus(true);
        notifyListeners();
        return true;
    }

    public synchronized void addBanEntry(String fp, String ip, String nickname, String reason) {
        String cleanFp = fp != null ? fp.trim() : "";
        String cleanIp = ip != null ? ip.trim() : "";
        if (cleanFp.isEmpty() && cleanIp.isEmpty()) return;
        String lang = effectiveLanguage();
        String safeReason = (reason != null && !reason.trim().isEmpty()) ? reason.trim() : I18n.defaultBanReason(lang);
        String safeNick = (nickname != null && !nickname.trim().isEmpty()) ? nickname.trim() : I18n.defaultRequester(lang);
        for (BlacklistEntry e : blacklist) {
            if ((!cleanFp.isEmpty() && cleanFp.equals(e.fingerprintHash))
                || (!cleanIp.isEmpty() && cleanIp.equals(e.ipHash))) {
                e.nickname = safeNick;
                e.reason = safeReason;
                saveBlacklist();
                notifyListeners();
                return;
            }
        }
        BlacklistEntry entry = new BlacklistEntry();
        entry.fingerprintHash = cleanFp;
        entry.ipHash = cleanIp;
        entry.nickname = safeNick;
        entry.reason = safeReason;
        entry.bannedAt = System.currentTimeMillis();
        blacklist.add(0, entry);
        saveBlacklist();
        notifyListeners();
    }

    public synchronized boolean unbanEntry(String fingerprintHash, String ipHash) {
        boolean removed = blacklist.removeIf(e ->
            (fingerprintHash != null && !fingerprintHash.isEmpty() && fingerprintHash.equals(e.fingerprintHash))
            || (ipHash != null && !ipHash.isEmpty() && ipHash.equals(e.ipHash))
        );
        if (removed) {
            saveBlacklist();
            notifyListeners();
        }
        return removed;
    }

    public synchronized void recordPlayResult(
        String sha256,
        String md5,
        String title,
        String artist,
        int newClear,
        int prevClear,
        int minbp,
        int prevBp,
        int exscore,
        int notes
    ) {
        if (sha256 == null || sha256.isEmpty()) return;
        QueueItem matchedQueue = null;
        int matchedIdx = -1;
        for (int i = 0; i < queue.size(); i++) {
            QueueItem q = queue.get(i);
            if (sha256.equalsIgnoreCase(q.sha256)
                || (md5 != null && !md5.isEmpty() && md5.equalsIgnoreCase(q.md5))) {
                matchedQueue = q;
                matchedIdx = i;
                break;
            }
        }

        ChartEntry chart = db.findChart(sha256, md5);
        TableMembership tm = chart != null ? db.bestVisibleMembership(chart, config, null) : null;

        FinishedResult res = new FinishedResult();
        res.id = "res_" + randomToken(8);
        res.sha256 = sha256;
        res.title = matchedQueue != null ? matchedQueue.title : (chart != null ? chart.fullTitle() : title);
        res.artist = matchedQueue != null ? matchedQueue.artist : (chart != null ? chart.fullArtist() : artist);
        res.tableTag = matchedQueue != null ? matchedQueue.tableTag : (tm != null ? tm.tableTag : "");
        res.tableLevel = matchedQueue != null ? matchedQueue.tableLevel : (tm != null ? tm.folderName : "");
        res.requesterName = matchedQueue != null ? matchedQueue.requesterName : I18n.hostPick(effectiveLanguage());
        res.clear = newClear;
        res.prevClear = prevClear >= 0 ? prevClear : (matchedQueue != null ? matchedQueue.prevClear : 0);
        res.minbp = minbp;
        res.prevBp = prevBp >= 0 ? prevBp : (matchedQueue != null ? matchedQueue.prevBp : -1);
        res.exscore = exscore;
        res.notes = notes;
        res.finishedAt = System.currentTimeMillis();
        res.passed = newClear >= 4;

        this.lastResult = res;
        this.history.add(0, res);
        if (this.history.size() > 30) {
            this.history.remove(this.history.size() - 1);
        }
        this.recentFinishBySha.put(sha256.toLowerCase(Locale.ROOT), res.finishedAt);

        if (matchedIdx >= 0) {
            boolean shouldRemove = config.autoRemoveOnFinish && (!config.removeOnlyOnClear || newClear >= 4);
            if (shouldRemove) {
                queue.remove(matchedIdx);
                markGameQueueDirty();
            } else {
                matchedQueue.prevClear = Math.max(matchedQueue.prevClear, newClear);
                if (minbp >= 0 && (matchedQueue.prevBp < 0 || minbp < matchedQueue.prevBp)) {
                    matchedQueue.prevBp = minbp;
                }
            }
        }

        cacheEpoch++;
        persistRuntimeStatus(true);
        notifyListeners();
        // Refresh read-only score.db cache slightly after Beatoraja/IR finish score writes
        java.util.concurrent.ScheduledExecutorService wd = intakeWatchdog;
        if (wd != null && !wd.isShutdown()) {
            wd.schedule(() -> {
                try {
                    db.refreshScoresOnly();
                    cacheEpoch++;
                } catch (Throwable ignored) {}
            }, 400, java.util.concurrent.TimeUnit.MILLISECONDS);
        } else {
            db.refreshScoresOnly();
        }
    }

    public synchronized void updateConfig(Map<String, Object> patch) {
        Map<String, Object> merged = config.toMap();
        for (Map.Entry<String, Object> e : patch.entrySet()) {
            merged.put(e.getKey(), e.getValue());
        }
        String oldWs = config.workerWsUrl;
        String oldPub = config.workerPublicUrl;
        String oldFolder = config.folderName;
        boolean wasOpen = config.roomOpen;
        Config next = Config.fromMap(merged);
        if ((next.workerWsUrl == null || next.workerWsUrl.isEmpty()) && !next.workerPublicUrl.isEmpty()) {
            next.workerWsUrl = Config.deriveWsUrl(next.workerPublicUrl);
        }
        // If host manually reopens room after hitting the session cap, start a fresh count automatically.
        if (!wasOpen && next.roomOpen && next.sessionRequestLimit > 0 && sessionRequestCount >= next.sessionRequestLimit) {
            sessionRequestCount = 0;
        }
        this.config = next;
        this.cacheEpoch++;
        if (!safeEq(oldFolder, next.folderName)) {
            markGameQueueDirty();
        }
        ensurePinGenerated();
        saveConfig();
        persistRuntimeStatus(true);
        notifyListeners();

        if (relayClient != null && (!safeEq(oldWs, next.workerWsUrl) || !safeEq(oldPub, next.workerPublicUrl))) {
            relayClient.reconnectWithNewRoom();
        }
    }

    public synchronized String effectiveRoomName() {
        String custom = config.roomName != null ? config.roomName.trim() : "";
        if (!custom.isEmpty()) return custom;
        return I18n.defaultRoomName(effectiveLanguage(), db.getPlayerName());
    }

    public synchronized Map<String, Object> buildPublicStateSnapshot() {
        List<Object> qList = new ArrayList<>(queue.size());
        for (QueueItem q : queue) qList.add(q.toPublicMap());

        List<Object> hList = new ArrayList<>(Math.min(history.size(), 8));
        for (int i = 0; i < Math.min(history.size(), 8); i++) {
            hList.add(history.get(i).toMap());
        }

        List<TableInfo> allTables = db.getTables();
        List<Object> tList = new ArrayList<>(allTables.size());
        for (TableInfo t : allTables) {
            tList.add(t.toCompactMap(config.tableRanges.get(t.key)));
        }

        String initTableKey = "__all__";
        Map<String, Object> initPage = null;
        if (db.isReady()) {
            initPage = db.browseTable(config, initTableKey, -1, 0, 60);
        }

        return MiniJson.obj(
            "roomSlug", roomSlug,
            "roomOpen", config.roomOpen,
            "roomName", effectiveRoomName(),
            "playerName", db.getPlayerName(),
            "folderName", config.folderName,
            "language", config.language,
            "effectiveLanguage", effectiveLanguage(),
            "sessionCreatedAt", sessionCreatedAt,
            "serverNowMs", System.currentTimeMillis(),
            "intakeCloseAtMs", intakeCloseAtMs,
            "sessionRequestLimit", config.sessionRequestLimit,
            "sessionRequestCount", sessionRequestCount,
            "overlay", buildOverlaySettingsMap(),
            "publicViewerUrl", getPublicViewerUrl(),
            "cacheEpoch", cacheEpoch,
            "rules", buildPublicRulesSummary(),
            "queue", qList,
            "history", hList,
            "lastResult", lastResult != null ? lastResult.toMap() : null,
            "tables", tList,
            "initTableKey", initTableKey,
            "initPage", initPage,
            "dbReady", db.isReady(),
            "totalSongs", db.getTotalSongs()
        );
    }

    public synchronized Map<String, Object> buildOverlaySettingsMap() {
        return MiniJson.obj(
            "style", config.defaultOverlayStyle,
            "mode", config.obsOverlayMode,
            "resolution", config.obsResolution,
            "qrSize", config.obsQrSize,
            "scale", config.obsScale,
            "opacity", config.obsOpacity,
            "maxQueueItems", config.obsMaxQueueItems,
            "showTimer", config.obsShowTimer,
            "showLastResult", config.obsShowLastResult,
            "language", config.language,
            "effectiveLanguage", effectiveLanguage()
        );
    }

    public synchronized Map<String, Object> buildAdminStateSnapshot() {
        List<Object> qList = new ArrayList<>(queue.size());
        for (QueueItem q : queue) qList.add(q.toAdminMap());

        List<Object> bList = new ArrayList<>(blacklist.size());
        for (BlacklistEntry b : blacklist) bList.add(b.toMap());

        List<Object> hList = new ArrayList<>(history.size());
        for (FinishedResult h : history) hList.add(h.toMap());

        List<TableInfo> allTables = db.getTables();
        List<Object> tList = new ArrayList<>(allTables.size());
        for (TableInfo t : allTables) tList.add(t.toMap());

        return MiniJson.obj(
            "running", true,
            "port", config.port,
            "lanIp", lanIp,
            "lanAdminUrl", getLanAdminUrl(),
            "obsOverlayUrl", getObsOverlayUrl(),
            "roomSlug", roomSlug,
            "hostSecret", hostSecret,
            "roomName", effectiveRoomName(),
            "playerName", db.getPlayerName(),
            "language", config.language,
            "effectiveLanguage", effectiveLanguage(),
            "serverNowMs", System.currentTimeMillis(),
            "intakeCloseAtMs", intakeCloseAtMs,
            "sessionRequestLimit", config.sessionRequestLimit,
            "sessionRequestCount", sessionRequestCount,
            "overlay", buildOverlaySettingsMap(),
            "publicViewerUrl", getPublicViewerUrl(),
            "workerConnected", workerConnected,
            "workerStatusText", getWorkerStatusText(),
            "sessionCreatedAt", sessionCreatedAt,
            "dbReady", db.isReady(),
            "dbError", db.getLastError(),
            "totalSongs", db.getTotalSongs(),
            "config", config.toMap(),
            "queue", qList,
            "blacklist", bList,
            "history", hList,
            "lastResult", lastResult != null ? lastResult.toMap() : null,
            "tables", tList,
            "qrSvgPublic", safeQrSvg(getPublicViewerUrl()),
            "qrSvgLan", safeQrSvg(getLanAdminUrl())
        );
    }

    public static String safeQrSvg(String url) {
        try {
            return QrSvg.generateSvg(url != null ? url : "", 1, "#000000", "#ffffff");
        } catch (Throwable ignored) {
            return "";
        }
    }

    private Map<String, Object> buildPublicRulesSummary() {
        return MiniJson.obj(
            "maxQueueSize", config.maxQueueSize,
            "maxPerUser", config.maxPerUser,
            "cooldownSec", config.cooldownSec,
            "allowDuplicates", config.allowDuplicates,
            "duplicateCooldownMin", config.duplicateCooldownMin,
            "allowOutsideTables", config.allowOutsideTables,
            "notesMin", config.notesMin,
            "notesMax", config.notesMax,
            "bpmMax", config.bpmMax,
            "lengthMaxSec", config.lengthMaxSec,
            "lnPolicy", config.lnPolicy,
            "minePolicy", config.minePolicy,
            "soflanPolicy", config.soflanPolicy,
            "keyModes", config.keyModes,
            "clearReqText", config.clearReqText
        );
    }

    private boolean isBanned(String fp, String ip) {
        for (BlacklistEntry e : blacklist) {
            if (!fp.isEmpty() && fp.equals(e.fingerprintHash)) return true;
            if (!ip.isEmpty() && ip.equals(e.ipHash)) return true;
        }
        return false;
    }

    private int findQueueIndex(String id) {
        if (id == null) return -1;
        for (int i = 0; i < queue.size(); i++) {
            if (id.equals(queue.get(i).id)) return i;
        }
        return -1;
    }

    private void rotateSessionInternal() {
        this.roomSlug = randomToken(10);
        this.hostSecret = randomToken(24);
        this.sessionCreatedAt = System.currentTimeMillis();
    }

    private void ensurePinGenerated() {
        if (config.lanPin == null || config.lanPin.isEmpty()) {
            int pin = 1000 + RNG.nextInt(9000);
            config.lanPin = String.valueOf(pin);
            saveConfig();
        }
    }

    private void migrateLegacyStateIfNeeded() {
        Path legacyDir = gameDir.resolve("songreq");
        migrateFileIfMissing(legacyDir.resolve("songreq-config.json"), configFile);
        migrateFileIfMissing(legacyDir.resolve("songreq-blacklist.json"), blacklistFile);
    }

    private void migrateFileIfMissing(Path legacySrc, Path targetDst) {
        try {
            if (!Files.exists(targetDst) && Files.isRegularFile(legacySrc)) {
                Files.createDirectories(targetDst.getParent());
                Files.copy(legacySrc, targetDst);
            }
        } catch (Throwable ignored) {}
    }

    private Config loadConfig() {
        try {
            if (Files.isRegularFile(configFile)) {
                Map<String, Object> m = MiniJson.parseObject(Files.readString(configFile, StandardCharsets.UTF_8));
                Config loaded = Config.fromMap(m);
                if ((loaded.workerWsUrl == null || loaded.workerWsUrl.isEmpty()) && !loaded.workerPublicUrl.isEmpty()) {
                    loaded.workerWsUrl = Config.deriveWsUrl(loaded.workerPublicUrl);
                }
                return loaded;
            }
        } catch (Throwable ignored) {}
        return new Config();
    }

    private void saveConfig() {
        atomicWrite(configFile, MiniJson.stringify(config.toMap()));
    }

    private void loadBlacklist() {
        blacklist.clear();
        try {
            if (Files.isRegularFile(blacklistFile)) {
                Object parsed = MiniJson.parse(Files.readString(blacklistFile, StandardCharsets.UTF_8));
                List<Object> arr = MiniJson.asList(parsed);
                if (arr != null) {
                    for (Object o : arr) {
                        Map<String, Object> m = MiniJson.asMap(o);
                        if (m != null) blacklist.add(BlacklistEntry.fromMap(m));
                    }
                }
            }
        } catch (Throwable ignored) {}
    }

    private void saveBlacklist() {
        List<Object> arr = new ArrayList<>(blacklist.size());
        for (BlacklistEntry b : blacklist) arr.add(b.toMap());
        atomicWrite(blacklistFile, MiniJson.stringify(arr));
    }

    private void persistRuntimeStatus(boolean alive) {
        String lang = effectiveLanguage();
        Map<String, Object> m = MiniJson.obj(
            "running", alive,
            "pid", ProcessHandle.current().pid(),
            "port", config.port,
            "lanIp", lanIp,
            "lanAdminUrl", getLanAdminUrl(),
            "roomSlug", alive ? roomSlug : "",
            "publicViewerUrl", alive ? getPublicViewerUrl() : "",
            "workerConnected", alive && workerConnected,
            "workerStatusText", alive ? getWorkerStatusText() : I18n.workerStatus(lang, "stopped", ""),
            "language", config.language,
            "effectiveLanguage", lang,
            "sessionCreatedAt", sessionCreatedAt,
            "queueCount", queue.size(),
            "inGameMenuKey", config.inGameMenuKey,
            "updatedAt", System.currentTimeMillis()
        );
        atomicWrite(runtimeStatusFile, MiniJson.stringify(m));
    }

    private void atomicWrite(Path path, String text) {
        try {
            Files.createDirectories(path.getParent());
            Path tmp = path.resolveSibling(path.getFileName() + ".tmp");
            Files.writeString(tmp, text, StandardCharsets.UTF_8);
            Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (Throwable e) {
            try {
                Files.writeString(path, text, StandardCharsets.UTF_8);
            } catch (Throwable ignored) {}
        }
    }

    private void notifyListeners() {
        for (StateListener l : listeners) {
            try {
                l.onStateChanged(this);
            } catch (Throwable ignored) {}
        }
    }

    private static String sanitizeNickname(String raw, String lang) {
        String s = raw == null ? "" : raw.trim().replaceAll("[\\r\\n\\t]+", " ");
        if (s.length() > 24) s = s.substring(0, 24);
        return s.isEmpty() ? I18n.defaultRequester(lang) : s;
    }

    private static String sanitizeNote(String raw) {
        String s = raw == null ? "" : raw.trim().replaceAll("[\\r\\n\\t]+", " ");
        if (s.length() > 60) s = s.substring(0, 60);
        return s;
    }

    private static String randomToken(int len) {
        char[] buf = new char[len];
        for (int i = 0; i < len; i++) {
            buf[i] = SLUG_CHARS[RNG.nextInt(SLUG_CHARS.length)];
        }
        return new String(buf);
    }

    private static boolean safeEq(String a, String b) {
        return (a == null ? "" : a).equals(b == null ? "" : b);
    }

    private static String detectLanIpv4() {
        try (java.net.DatagramSocket sock = new java.net.DatagramSocket()) {
            sock.connect(InetAddress.getByName("8.8.8.8"), 80);
            InetAddress local = sock.getLocalAddress();
            if (local instanceof Inet4Address && !local.isLoopbackAddress() && !local.isAnyLocalAddress()) {
                return local.getHostAddress();
            }
        } catch (Throwable ignored) {}
        try {
            String fallback = null;
            Enumeration<NetworkInterface> ifaces = NetworkInterface.getNetworkInterfaces();
            while (ifaces.hasMoreElements()) {
                NetworkInterface ni = ifaces.nextElement();
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) continue;
                String display = ni.getDisplayName().toLowerCase(Locale.ROOT);
                boolean virtualAdapter = display.contains("virtual") || display.contains("vmware")
                    || display.contains("vbox") || display.contains("hyper-v")
                    || display.contains("wsl") || display.contains("vethernet")
                    || display.contains("default switch");
                Enumeration<InetAddress> addrs = ni.getInetAddresses();
                while (addrs.hasMoreElements()) {
                    InetAddress addr = addrs.nextElement();
                    if (addr instanceof Inet4Address && addr.isSiteLocalAddress()) {
                        if (!virtualAdapter) return addr.getHostAddress();
                        if (fallback == null) fallback = addr.getHostAddress();
                    }
                }
            }
            if (fallback != null) return fallback;
        } catch (Throwable ignored) {}
        return "127.0.0.1";
    }
}
