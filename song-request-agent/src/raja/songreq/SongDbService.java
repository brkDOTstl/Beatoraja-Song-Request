package raja.songreq;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.zip.GZIPInputStream;

import raja.songreq.SongReqModels.ChartEntry;
import raja.songreq.SongReqModels.Config;
import raja.songreq.SongReqModels.QueueItem;
import raja.songreq.SongReqModels.ScoreSummary;
import raja.songreq.SongReqModels.TableFolderInfo;
import raja.songreq.SongReqModels.TableInfo;
import raja.songreq.SongReqModels.TableMembership;
import raja.songreq.SongReqModels.TableRangeConfig;

/**
 * Loads Beatoraja local songdata.db, score.db, config_sys.json, and .bmt difficulty tables
 * (supporting both plain JSON and GZIP-compressed .bmt files) in a non-blocking cache.
 */
public final class SongDbService {
    private final Path gameDir;
    private volatile String playerName = "player1";
    private volatile Path songDbPath;
    private volatile Path scoreDbPath;
    private volatile Path tableDirPath;
    private volatile int lnMode = 0;

    private volatile boolean ready = false;
    private volatile String lastError = "";
    private volatile List<ChartEntry> allCharts = Collections.emptyList();
    private volatile Map<String, ChartEntry> bySha256 = Collections.emptyMap();
    private volatile Map<String, ChartEntry> byMd5 = Collections.emptyMap();
    private volatile List<TableInfo> tables = Collections.emptyList();
    private volatile Map<String, List<ChartEntry>> tableFolderCharts = Collections.emptyMap();
    private volatile Map<String, ScoreSummary> scoresBySha256 = Collections.emptyMap();

    public SongDbService(Path gameDir) {
        this.gameDir = gameDir;
        resolvePathsFromConfig();
    }

    public boolean isReady() {
        return ready;
    }

    public String getLastError() {
        return lastError;
    }

    public int getTotalSongs() {
        return allCharts.size();
    }

    public List<TableInfo> getTables() {
        return tables;
    }

    public String getPlayerName() {
        return playerName != null && !playerName.isEmpty() ? playerName : "Player";
    }

    public void reloadAllAsync() {
        reloadAllAsync(null);
    }

    public void reloadAllAsync(Runnable onReady) {
        Thread t = new Thread(() -> {
            try {
                reloadAllBlocking();
                if (onReady != null) onReady.run();
            } catch (Throwable err) {
                lastError = err.getClass().getSimpleName() + ": " + err.getMessage();
            }
        }, "RajaSongReq-DbLoader");
        t.setDaemon(true);
        t.start();
    }

    public synchronized void reloadAllBlocking() {
        resolvePathsFromConfig();
        List<String> tableUrlOrder = readTableUrlOrder();

        Map<String, ChartEntry> shaMap = new HashMap<>(65536);
        Map<String, ChartEntry> md5Map = new HashMap<>(65536);
        List<ChartEntry> charts = loadSongDatabase(shaMap, md5Map);

        List<TableInfo> loadedTables = new ArrayList<>();
        Map<String, List<ChartEntry>> folderCharts = new LinkedHashMap<>();
        loadTables(tableUrlOrder, shaMap, md5Map, loadedTables, folderCharts);

        buildSearchKeys(charts);
        Map<String, ScoreSummary> scoreMap = loadScoreDatabase();

        this.allCharts = Collections.unmodifiableList(charts);
        this.bySha256 = Collections.unmodifiableMap(shaMap);
        this.byMd5 = Collections.unmodifiableMap(md5Map);
        this.tables = Collections.unmodifiableList(loadedTables);
        this.tableFolderCharts = Collections.unmodifiableMap(folderCharts);
        this.scoresBySha256 = Collections.unmodifiableMap(scoreMap);
        this.ready = true;
        this.lastError = "";
    }

    public void refreshScoresOnly() {
        try {
            Map<String, ScoreSummary> fresh = loadScoreDatabase();
            if (!fresh.isEmpty() || scoreDbPath == null || Files.exists(scoreDbPath)) {
                this.scoresBySha256 = Collections.unmodifiableMap(fresh);
            }
        } catch (Throwable ignored) {}
    }

    public ChartEntry findChart(String sha256, String md5) {
        if (sha256 != null && !sha256.isEmpty()) {
            ChartEntry c = bySha256.get(sha256.toLowerCase(Locale.ROOT));
            if (c != null) return c;
        }
        if (md5 != null && !md5.isEmpty()) {
            return byMd5.get(md5.toLowerCase(Locale.ROOT));
        }
        return null;
    }

    public ScoreSummary getScore(String sha256) {
        if (sha256 == null) return null;
        return scoresBySha256.get(sha256.toLowerCase(Locale.ROOT));
    }

    public List<TableInfo> getEnabledTables(Config cfg) {
        List<TableInfo> out = new ArrayList<>();
        for (TableInfo t : tables) {
            TableRangeConfig range = cfg.tableRanges.get(t.key);
            if (range == null || range.enabled) {
                out.add(t);
            }
        }
        return out;
    }

    public TableMembership bestVisibleMembership(ChartEntry chart, Config cfg, String preferredTableKey) {
        if (chart == null || chart.tables.isEmpty()) return null;
        if (preferredTableKey != null && !preferredTableKey.isEmpty()) {
            for (TableMembership tm : chart.tables) {
                if (preferredTableKey.equals(tm.tableKey)) {
                    TableRangeConfig r = cfg.tableRanges.get(tm.tableKey);
                    if (r == null || (r.enabled && tm.folderOrder >= r.minOrder && tm.folderOrder <= r.maxOrder)) {
                        return tm;
                    }
                }
            }
        }
        for (TableMembership tm : chart.tables) {
            TableRangeConfig r = cfg.tableRanges.get(tm.tableKey);
            if (r == null || (r.enabled && tm.folderOrder >= r.minOrder && tm.folderOrder <= r.maxOrder)) {
                return tm;
            }
        }
        return chart.tables.get(0);
    }

    public Map<String, Object> browseTable(
        Config cfg,
        String tableKey,
        int folderOrder,
        int offset,
        int limit
    ) {
        List<Object> rows = new ArrayList<>();
        int safeOffset = Math.max(0, offset);
        int pageSize = Math.max(1, Math.min(limit, 120));
        int pageEnd = safeOffset + pageSize;

        if ("__all__".equals(tableKey) || tableKey == null || tableKey.isEmpty()) {
            Set<String> seenSha = new java.util.HashSet<>(512);
            int total = 0;
            int maxScan = Math.max(600, pageEnd + 120);
            for (TableInfo t : tables) {
                TableRangeConfig range = cfg.tableRanges.get(t.key);
                if (range != null && !range.enabled) continue;
                int minO = range != null ? range.minOrder : 0;
                int maxO = range != null ? range.maxOrder : 9999;
                for (TableFolderInfo f : t.folders) {
                    if (f.order < minO || f.order > maxO) continue;
                    List<ChartEntry> list = tableFolderCharts.get(t.key + "#" + f.order);
                    if (list == null) continue;
                    for (ChartEntry c : list) {
                        if (!matchesChartStaticRules(c, cfg)) continue;
                        if (!seenSha.add(c.sha256)) continue;
                        if (total >= safeOffset && total < pageEnd) {
                            TableMembership tm = new TableMembership(t.key, t.tag, t.name, f.name, f.order);
                            rows.add(c.toCompactRow(getScore(c.sha256), tm));
                        }
                        total++;
                        if (total >= maxScan) break;
                    }
                    if (total >= maxScan) break;
                }
                if (total >= maxScan) break;
            }
            return MiniJson.obj("r", rows, "t", total, "o", safeOffset);
        }

        if ("__extra__".equals(tableKey)) {
            if (!cfg.allowOutsideTables) {
                return MiniJson.obj("r", rows, "t", 0, "o", 0, "disabled", true);
            }
            int total = 0;
            int maxScan = Math.max(600, pageEnd + 120);
            for (ChartEntry c : allCharts) {
                if (!c.tables.isEmpty()) continue;
                if (c.level < cfg.minLevel || c.level > cfg.maxLevel) continue;
                if (!matchesChartStaticRules(c, cfg)) continue;
                if (total >= safeOffset && total < pageEnd) {
                    rows.add(c.toCompactRow(getScore(c.sha256), null));
                }
                total++;
                if (total >= maxScan) break;
            }
            return MiniJson.obj("r", rows, "t", total, "o", safeOffset);
        }

        TableInfo matchedTable = null;
        for (TableInfo t : tables) {
            if (t.key.equals(tableKey)) {
                matchedTable = t;
                break;
            }
        }
        if (matchedTable == null) {
            return MiniJson.obj("r", rows, "t", 0, "o", 0);
        }

        TableRangeConfig range = cfg.tableRanges.get(tableKey);
        if (range != null && !range.enabled) {
            return MiniJson.obj("r", rows, "t", 0, "o", 0, "disabled", true);
        }

        int minO = range != null ? range.minOrder : 0;
        int maxO = range != null ? range.maxOrder : 9999;

        Set<String> seenSha = new java.util.HashSet<>(256);
        int total = 0;
        for (TableFolderInfo f : matchedTable.folders) {
            if (f.order < minO || f.order > maxO) continue;
            if (folderOrder >= 0 && f.order != folderOrder) continue;
            List<ChartEntry> list = tableFolderCharts.get(tableKey + "#" + f.order);
            if (list == null) continue;
            for (ChartEntry c : list) {
                if (!matchesChartStaticRules(c, cfg)) continue;
                if (folderOrder < 0 && !seenSha.add(c.sha256)) continue;
                if (total >= safeOffset && total < pageEnd) {
                    TableMembership tm = new TableMembership(
                        matchedTable.key, matchedTable.tag, matchedTable.name, f.name, f.order
                    );
                    rows.add(c.toCompactRow(getScore(c.sha256), tm));
                }
                total++;
            }
        }

        return MiniJson.obj(
            "r", rows,
            "t", total,
            "o", safeOffset
        );
    }

    public Map<String, Object> searchCharts(Config cfg, String query, String tableKey, int limit) {
        String q = normalizeSearchText(query != null ? query.trim() : "");
        List<Object> rows = new ArrayList<>();
        if (q.isEmpty()) {
            return MiniJson.obj("r", rows, "t", 0);
        }
        String[] tokens = splitTokens(q);
        if (tokens.length == 0) {
            return MiniJson.obj("r", rows, "t", 0);
        }
        int cap = Math.max(1, Math.min(limit, 80));
        int matches = 0;

        if ("__extra__".equals(tableKey)) {
            if (!cfg.allowOutsideTables) {
                return MiniJson.obj("r", rows, "t", 0);
            }
            for (ChartEntry c : allCharts) {
                if (!c.tables.isEmpty()) continue;
                if (!matchesTokens(c.searchKey, tokens)) continue;
                if (c.level < cfg.minLevel || c.level > cfg.maxLevel) continue;
                if (!matchesChartStaticRules(c, cfg)) continue;
                matches++;
                if (rows.size() < cap) {
                    rows.add(c.toCompactRow(getScore(c.sha256), null));
                } else if (matches >= 200) {
                    break;
                }
            }
            return MiniJson.obj("r", rows, "t", matches);
        }

        if (tableKey != null && !tableKey.isEmpty() && !"__all__".equals(tableKey)) {
            TableInfo target = null;
            for (TableInfo t : tables) {
                if (t.key.equals(tableKey)) {
                    target = t;
                    break;
                }
            }
            if (target == null) {
                return MiniJson.obj("r", rows, "t", 0);
            }
            TableRangeConfig range = cfg.tableRanges.get(tableKey);
            if (range != null && !range.enabled) {
                return MiniJson.obj("r", rows, "t", 0);
            }
            int minO = range != null ? range.minOrder : 0;
            int maxO = range != null ? range.maxOrder : 9999;
            Set<String> seen = new java.util.HashSet<>(256);
            for (TableFolderInfo f : target.folders) {
                if (f.order < minO || f.order > maxO) continue;
                List<ChartEntry> fl = tableFolderCharts.get(tableKey + "#" + f.order);
                if (fl == null) continue;
                for (ChartEntry c : fl) {
                    if (!seen.add(c.sha256)) continue;
                    if (!matchesTokens(c.searchKey, tokens)) continue;
                    if (!matchesChartStaticRules(c, cfg)) continue;
                    matches++;
                    if (rows.size() < cap) {
                        TableMembership tm = new TableMembership(target.key, target.tag, target.name, f.name, f.order);
                        rows.add(c.toCompactRow(getScore(c.sha256), tm));
                    } else if (matches >= 200) {
                        return MiniJson.obj("r", rows, "t", matches);
                    }
                }
            }
            return MiniJson.obj("r", rows, "t", matches);
        }

        for (ChartEntry c : allCharts) {
            if (!matchesTokens(c.searchKey, tokens)) continue;
            if (!matchesChartAndTableRules(c, cfg)) continue;
            matches++;
            if (rows.size() < cap) {
                rows.add(c.toCompactRow(getScore(c.sha256), bestVisibleMembership(c, cfg, tableKey)));
            } else if (matches >= 200) {
                break;
            }
        }
        return MiniJson.obj("r", rows, "t", matches);
    }

    private static String normalizeSearchText(String raw) {
        if (raw == null || raw.isEmpty()) return "";
        String norm = Normalizer.isNormalized(raw, Normalizer.Form.NFKC)
            ? raw
            : Normalizer.normalize(raw, Normalizer.Form.NFKC);
        return norm.toLowerCase(Locale.ROOT);
    }

    private static String[] splitTokens(String normalizedQuery) {
        String[] parts = normalizedQuery.split("\\s+");
        List<String> out = new ArrayList<>(parts.length);
        for (String p : parts) {
            if (!p.isEmpty()) out.add(p);
        }
        return out.toArray(new String[0]);
    }

    private static boolean matchesTokens(String searchKey, String[] tokens) {
        if (tokens.length == 1) {
            return searchKey.indexOf(tokens[0]) >= 0;
        }
        for (String tok : tokens) {
            if (searchKey.indexOf(tok) < 0) return false;
        }
        return true;
    }

    private static void buildSearchKeys(List<ChartEntry> charts) {
        StringBuilder sb = new StringBuilder(256);
        for (ChartEntry c : charts) {
            sb.setLength(0);
            sb.append(c.title);
            if (!c.subtitle.isEmpty()) sb.append(' ').append(c.subtitle);
            if (!c.artist.isEmpty()) sb.append(' ').append(c.artist);
            if (!c.subartist.isEmpty()) sb.append(' ').append(c.subartist);
            if (!c.md5.isEmpty()) sb.append(' ').append(c.md5);
            if (!c.sha256.isEmpty()) sb.append(' ').append(c.sha256);
            for (TableMembership tm : c.tables) {
                sb.append(' ').append(ChartEntry.formatLevelBadge(tm.tableTag, tm.folderName));
                if (!tm.folderName.isEmpty()) sb.append(' ').append(tm.folderName);
                if (!tm.tableTag.isEmpty()) sb.append(' ').append(tm.tableTag);
                if (!tm.tableName.isEmpty()) sb.append(' ').append(tm.tableName);
            }
            c.searchKey = normalizeSearchText(sb.toString());
        }
    }

    public String checkChartAllowed(
        ChartEntry chart,
        Config cfg,
        List<QueueItem> currentQueue,
        Map<String, Long> recentFinishBySha,
        String requesterFingerprint,
        String preferredTableKey
    ) {
        String lang = I18n.resolveEffectiveLanguage(cfg != null ? cfg.language : I18n.AUTO);
        return checkChartAllowed(chart, cfg, currentQueue, recentFinishBySha, requesterFingerprint, preferredTableKey, lang);
    }

    public String checkChartAllowed(
        ChartEntry chart,
        Config cfg,
        List<QueueItem> currentQueue,
        Map<String, Long> recentFinishBySha,
        String requesterFingerprint,
        String preferredTableKey,
        String lang
    ) {
        String resolvedLang = I18n.resolveOrFallback(lang, I18n.resolveEffectiveLanguage(cfg != null ? cfg.language : I18n.AUTO));
        if (chart == null) return I18n.errChartNotFound(resolvedLang);
        if (currentQueue.size() >= cfg.maxQueueSize) {
            return I18n.errQueueFull(resolvedLang, cfg.maxQueueSize);
        }

        int userCount = 0;
        for (QueueItem q : currentQueue) {
            if (q.sha256.equalsIgnoreCase(chart.sha256)) {
                return I18n.errAlreadyQueued(resolvedLang);
            }
            if (requesterFingerprint != null && !requesterFingerprint.isEmpty()
                && requesterFingerprint.equals(q.fingerprintHash)) {
                userCount++;
            }
        }
        if (userCount >= cfg.maxPerUser) {
            return I18n.errMaxPerUser(resolvedLang, cfg.maxPerUser);
        }
        if (!cfg.allowDuplicates && cfg.duplicateCooldownMin > 0) {
            Long lastDone = recentFinishBySha.get(chart.sha256.toLowerCase(Locale.ROOT));
            if (lastDone != null) {
                long elapsedMin = (System.currentTimeMillis() - lastDone) / 60000L;
                if (elapsedMin < cfg.duplicateCooldownMin) {
                    long rem = cfg.duplicateCooldownMin - elapsedMin;
                    return I18n.errDupCooldown(resolvedLang, cfg.duplicateCooldownMin, rem);
                }
            }
        }

        String staticReason = explainChartStaticViolation(chart, cfg, resolvedLang);
        if (staticReason != null) return staticReason;

        if (!chart.tables.isEmpty()) {
            boolean anyAllowed = false;
            if (preferredTableKey != null && !preferredTableKey.isEmpty()) {
                for (TableMembership tm : chart.tables) {
                    if (preferredTableKey.equals(tm.tableKey)) {
                        TableRangeConfig r = cfg.tableRanges.get(tm.tableKey);
                        if (r == null || (r.enabled && tm.folderOrder >= r.minOrder && tm.folderOrder <= r.maxOrder)) {
                            anyAllowed = true;
                            break;
                        }
                    }
                }
            }
            if (!anyAllowed) {
                for (TableMembership tm : chart.tables) {
                    TableRangeConfig r = cfg.tableRanges.get(tm.tableKey);
                    if (r == null || (r.enabled && tm.folderOrder >= r.minOrder && tm.folderOrder <= r.maxOrder)) {
                        anyAllowed = true;
                        break;
                    }
                }
            }
            if (!anyAllowed) {
                return I18n.errTableRange(resolvedLang);
            }
        } else {
            if (!cfg.allowOutsideTables) {
                return I18n.errOutsideTablesBlocked(resolvedLang);
            }
            if (chart.level < cfg.minLevel || chart.level > cfg.maxLevel) {
                return I18n.errLevelRange(resolvedLang, chart.level, cfg.minLevel, cfg.maxLevel);
            }
        }
        return null;
    }

    public Map<String, Object> evaluateChartsForAdmin(
        Config cfg,
        List<QueueItem> currentQueue,
        Map<String, Long> recentFinishBySha,
        String query,
        int limit
    ) {
        String lang = I18n.resolveEffectiveLanguage(cfg != null ? cfg.language : I18n.AUTO);
        return evaluateChartsForAdmin(cfg, currentQueue, recentFinishBySha, query, limit, lang);
    }

    public Map<String, Object> evaluateChartsForAdmin(
        Config cfg,
        List<QueueItem> currentQueue,
        Map<String, Long> recentFinishBySha,
        String query,
        int limit,
        String lang
    ) {
        String q = normalizeSearchText(query != null ? query.trim() : "");
        String[] tokens = q.isEmpty() ? new String[0] : splitTokens(q);
        String resolvedLang = I18n.resolveOrFallback(lang, I18n.resolveEffectiveLanguage(cfg != null ? cfg.language : I18n.AUTO));
        int cap = Math.max(1, Math.min(limit, 60));
        List<Object> items = new ArrayList<>();
        int allowed = 0;
        int blocked = 0;
        for (ChartEntry c : allCharts) {
            if (tokens.length > 0 && !matchesTokens(c.searchKey, tokens)) continue;
            if (tokens.length == 0 && c.tables.isEmpty() && items.size() >= 10) continue;
            String reason = checkChartAllowed(c, cfg, currentQueue, recentFinishBySha, "", null, resolvedLang);
            boolean ok = reason == null;
            if (ok) allowed++; else blocked++;
            if (items.size() < cap) {
                TableMembership tm = bestVisibleMembership(c, cfg, null);
                String badge = tm != null ? ChartEntry.formatLevelBadge(tm.tableTag, tm.folderName) : SongReqModels.formatKeyMode(c.mode);
                items.add(MiniJson.obj(
                    "title", c.fullTitle(),
                    "artist", c.fullArtist(),
                    "badge", badge,
                    "notes", c.notes,
                    "lengthSec", c.lengthSec,
                    "bpm", Math.max(c.maxBpm, c.minBpm),
                    "mode", c.mode,
                    "ok", ok,
                    "reason", reason != null ? reason : ""
                ));
            } else if (tokens.length > 0 && (allowed + blocked) >= 200) {
                break;
            } else if (tokens.length == 0 && items.size() >= cap) {
                break;
            }
        }
        return MiniJson.obj("ok", true, "items", items, "allowed", allowed, "blocked", blocked);
    }

    private boolean matchesChartAndTableRules(ChartEntry chart, Config cfg) {
        if (!matchesChartStaticRules(chart, cfg)) return false;
        if (chart.tables.isEmpty()) {
            if (!cfg.allowOutsideTables) return false;
            return chart.level >= cfg.minLevel && chart.level <= cfg.maxLevel;
        }
        if (cfg.tableRanges.isEmpty()) return true;
        for (TableMembership tm : chart.tables) {
            TableRangeConfig r = cfg.tableRanges.get(tm.tableKey);
            if (r == null) return true;
            if (r.enabled && tm.folderOrder >= r.minOrder && tm.folderOrder <= r.maxOrder) {
                return true;
            }
        }
        return false;
    }

    private boolean matchesChartStaticRules(ChartEntry chart, Config cfg) {
        return explainChartStaticViolation(chart, cfg, I18n.EN) == null;
    }

    private String explainChartStaticViolation(ChartEntry chart, Config cfg, String lang) {
        if (cfg.songBlacklist != null && !cfg.songBlacklist.isEmpty()) {
            String titleNorm = normalizeSearchText(chart.fullTitle() + " " + chart.fullArtist());
            for (String kw : cfg.songBlacklist) {
                if (kw != null && !kw.isEmpty()) {
                    String kwNorm = normalizeSearchText(kw);
                    if (!kwNorm.isEmpty() && titleNorm.contains(kwNorm)) {
                        return I18n.errBlacklistKeyword(lang, kw);
                    }
                }
            }
        }
        if (cfg.keyModes != null && !cfg.keyModes.isEmpty() && !cfg.keyModes.contains(chart.mode)) {
            return I18n.errKeyMode(lang, SongReqModels.formatKeyMode(chart.mode));
        }
        if (chart.notes < cfg.notesMin || chart.notes > cfg.notesMax) {
            return I18n.errNotesRange(lang, chart.notes, cfg.notesMin, cfg.notesMax);
        }
        int peakBpm = Math.max(chart.maxBpm, chart.minBpm);
        if (cfg.bpmMax > 0 && peakBpm > cfg.bpmMax) {
            return I18n.errBpmMax(lang, peakBpm, cfg.bpmMax);
        }
        if (cfg.lengthMaxSec > 0 && chart.lengthSec > cfg.lengthMaxSec) {
            return I18n.errLengthMax(lang, chart.lengthSec, cfg.lengthMaxSec);
        }
        if ("ban".equals(cfg.lnPolicy) && chart.hasAnyLn()) {
            return I18n.errLnBan(lang);
        }
        if ("only".equals(cfg.lnPolicy) && !chart.hasAnyLn()) {
            return I18n.errLnOnly(lang);
        }
        if ("ban".equals(cfg.minePolicy) && chart.hasMine()) {
            return I18n.errMineBan(lang);
        }
        if ("ban".equals(cfg.soflanPolicy) && chart.hasSoflan()) {
            return I18n.errSoflanBan(lang);
        }
        return null;
    }

    private void resolvePathsFromConfig() {
        String songPathStr = "songdata.db";
        String tablePathStr = "table";
        String playerPathStr = "player";
        String pName = "player1";

        Path sysCfg = gameDir.resolve("config_sys.json");
        if (Files.isRegularFile(sysCfg)) {
            try {
                Map<String, Object> m = MiniJson.parseObject(Files.readString(sysCfg, StandardCharsets.UTF_8));
                songPathStr = MiniJson.str(m, "songpath", songPathStr);
                tablePathStr = MiniJson.str(m, "tablepath", tablePathStr);
                playerPathStr = MiniJson.str(m, "playerpath", playerPathStr);
                pName = MiniJson.str(m, "playername", pName);
            } catch (Throwable ignored) {}
        }

        this.playerName = pName;
        this.songDbPath = resolveRel(songPathStr);
        this.tableDirPath = resolveRel(tablePathStr);
        Path playerDir = resolveRel(playerPathStr).resolve(pName);
        this.scoreDbPath = playerDir.resolve("score.db");

        Path pCfg = playerDir.resolve("config_player.json");
        if (Files.isRegularFile(pCfg)) {
            try {
                Map<String, Object> pm = MiniJson.parseObject(Files.readString(pCfg, StandardCharsets.UTF_8));
                this.lnMode = MiniJson.num(pm, "lnmode", 0);
            } catch (Throwable ignored) {}
        }
    }

    private List<String> readTableUrlOrder() {
        Path sysCfg = gameDir.resolve("config_sys.json");
        List<String> order = new ArrayList<>();
        if (!Files.isRegularFile(sysCfg)) return order;
        try {
            Map<String, Object> m = MiniJson.parseObject(Files.readString(sysCfg, StandardCharsets.UTF_8));
            List<Object> urls = MiniJson.asList(m.get("tableURL"));
            if (urls != null) {
                for (Object u : urls) {
                    if (u != null) order.add(String.valueOf(u).trim());
                }
            }
        } catch (Throwable ignored) {}
        return order;
    }

    private Path resolveRel(String p) {
        Path path = Path.of(p);
        return path.isAbsolute() ? path : gameDir.resolve(path);
    }

    private List<ChartEntry> loadSongDatabase(Map<String, ChartEntry> shaMap, Map<String, ChartEntry> md5Map) {
        List<ChartEntry> list = new ArrayList<>(32768);
        if (songDbPath == null || !Files.isRegularFile(songDbPath)) {
            return list;
        }
        try (Connection conn = openReadOnlySqlite(songDbPath);
             PreparedStatement ps = conn.prepareStatement(
                 "SELECT sha256, md5, title, subtitle, artist, subartist, level, minbpm, maxbpm, length, mode, notes, judge, feature FROM song"
             );
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                String sha = rs.getString(1);
                if (sha == null || sha.isEmpty()) continue;
                String shaKey = sha.toLowerCase(Locale.ROOT);
                if (shaMap.containsKey(shaKey)) continue;

                ChartEntry c = new ChartEntry();
                c.sha256 = sha;
                String md5 = rs.getString(2);
                c.md5 = md5 != null ? md5 : "";
                c.title = safeStr(rs.getString(3));
                c.subtitle = safeStr(rs.getString(4));
                c.artist = safeStr(rs.getString(5));
                c.subartist = safeStr(rs.getString(6));
                c.level = rs.getInt(7);
                c.minBpm = rs.getInt(8);
                c.maxBpm = rs.getInt(9);
                c.lengthSec = normalizeLengthSec(rs.getInt(10));
                c.mode = rs.getInt(11);
                c.notes = rs.getInt(12);
                c.judge = rs.getInt(13);
                c.feature = rs.getInt(14);

                list.add(c);
                shaMap.put(shaKey, c);
                if (!c.md5.isEmpty()) {
                    md5Map.putIfAbsent(c.md5.toLowerCase(Locale.ROOT), c);
                }
            }
        } catch (Throwable e) {
            lastError = "songdata.db: " + e.getMessage();
        }
        return list;
    }

    private static int normalizeLengthSec(int raw) {
        if (raw <= 0) return 0;
        // Beatoraja stores length in milliseconds in songdata.db
        return raw > 3600 ? (raw + 500) / 1000 : raw;
    }

    private Map<String, ScoreSummary> loadScoreDatabase() {
        Map<String, ScoreSummary> map = new HashMap<>(8192);
        if (scoreDbPath == null || !Files.isRegularFile(scoreDbPath)) {
            return map;
        }
        try (Connection conn = openReadOnlySqlite(scoreDbPath);
             PreparedStatement ps = conn.prepareStatement(
                 "SELECT sha256, mode, clear, minbp, (epg*2 + lpg*2 + egr + lgr), combo, notes, playcount FROM score WHERE mode < 10"
             );
             ResultSet rs = ps.executeQuery()) {
            Map<String, Integer> bestModeWeight = new HashMap<>();
            while (rs.next()) {
                String sha = rs.getString(1);
                if (sha == null || sha.isEmpty()) continue;
                String key = sha.toLowerCase(Locale.ROOT);
                int mode = rs.getInt(2);
                int clear = rs.getInt(3);
                int minbp = rs.getInt(4);
                int exscore = rs.getInt(5);
                int combo = rs.getInt(6);
                int notes = rs.getInt(7);
                int playcount = rs.getInt(8);

                int weight = (mode == lnMode ? 1000 : 0) + clear;
                Integer prevW = bestModeWeight.get(key);
                if (prevW == null || weight > prevW) {
                    bestModeWeight.put(key, weight);
                    map.put(key, new ScoreSummary(sha, clear, minbp, exscore, combo, notes, playcount));
                }
            }
        } catch (Throwable e) {
            lastError = "score.db: " + e.getMessage();
        }
        return map;
    }

    private void loadTables(
        List<String> tableUrlOrder,
        Map<String, ChartEntry> shaMap,
        Map<String, ChartEntry> md5Map,
        List<TableInfo> outTables,
        Map<String, List<ChartEntry>> outFolderCharts
    ) {
        if (tableDirPath == null || !Files.isDirectory(tableDirPath)) return;
        File[] files = tableDirPath.toFile().listFiles((dir, name) -> name.toLowerCase(Locale.ROOT).endsWith(".bmt"));
        if (files == null || files.length == 0) return;

        List<ParsedBmt> parsed = new ArrayList<>();
        for (File f : files) {
            try {
                byte[] raw = Files.readAllBytes(f.toPath());
                String jsonStr = decodeBmtBytes(raw);
                Map<String, Object> root = MiniJson.parseObject(jsonStr);
                String name = MiniJson.str(root, "name", f.getName()).trim();
                String tag = MiniJson.str(root, "tag", "").trim();
                String url = MiniJson.str(root, "url", "").trim();
                if (tag.isEmpty()) tag = name;
                String key = f.getName().replaceAll("(?i)\\.bmt$", "");
                List<Object> folders = MiniJson.asList(root.get("folder"));
                if (folders == null || folders.isEmpty()) continue;
                parsed.add(new ParsedBmt(key, tag, name, url, folders));
            } catch (Throwable ignored) {}
        }

        final Map<String, Integer> urlRank = new HashMap<>();
        for (int i = 0; i < tableUrlOrder.size(); i++) {
            urlRank.putIfAbsent(tableUrlOrder.get(i), i);
        }
        parsed.sort(Comparator.comparingInt((ParsedBmt a) -> urlRank.getOrDefault(a.url, Integer.MAX_VALUE))
            .thenComparing(a -> a.name, String.CASE_INSENSITIVE_ORDER));

        for (ParsedBmt bmt : parsed) {
            TableInfo info = new TableInfo(bmt.key, bmt.tag, bmt.name, bmt.url);
            int order = 0;
            for (Object fo : bmt.folders) {
                Map<String, Object> fm = MiniJson.asMap(fo);
                if (fm == null) continue;
                String folderName = MiniJson.str(fm, "name", "");
                List<Object> songList = MiniJson.asList(fm.get("songs"));
                if (songList == null) songList = MiniJson.asList(fm.get("song"));
                if (songList == null || songList.isEmpty()) {
                    order++;
                    continue;
                }
                List<ChartEntry> matchedInFolder = new ArrayList<>();
                Set<String> seenInFolder = new java.util.HashSet<>(Math.max(16, songList.size()));
                for (Object so : songList) {
                    Map<String, Object> sm = MiniJson.asMap(so);
                    if (sm == null) continue;
                    String sSha = MiniJson.str(sm, "sha256", "").toLowerCase(Locale.ROOT);
                    String sMd5 = MiniJson.str(sm, "md5", "").toLowerCase(Locale.ROOT);
                    ChartEntry c = !sSha.isEmpty() ? shaMap.get(sSha) : null;
                    if (c == null && !sMd5.isEmpty()) c = md5Map.get(sMd5);
                    if (c != null && seenInFolder.add(c.sha256)) {
                        matchedInFolder.add(c);
                        c.tables.add(new TableMembership(info.key, info.tag, info.name, folderName, order));
                    }
                }
                if (!matchedInFolder.isEmpty()) {
                    info.folders.add(new TableFolderInfo(folderName, order, matchedInFolder.size()));
                    outFolderCharts.put(info.key + "#" + order, Collections.unmodifiableList(matchedInFolder));
                }
                order++;
            }
            if (!info.folders.isEmpty()) {
                outTables.add(info);
            }
        }
    }

    private static String decodeBmtBytes(byte[] raw) throws IOException {
        if (raw.length >= 2 && (raw[0] & 0xFF) == 0x1F && (raw[1] & 0xFF) == 0x8B) {
            try (GZIPInputStream gz = new GZIPInputStream(new ByteArrayInputStream(raw))) {
                return new String(gz.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
        return new String(raw, StandardCharsets.UTF_8);
    }

    private static Connection openReadOnlySqlite(Path dbPath) throws Exception {
        Class.forName("org.sqlite.JDBC");
        Properties props = new Properties();
        props.setProperty("open_mode", "1"); // SQLITE_OPEN_READONLY
        props.setProperty("busy_timeout", "3000");
        return DriverManager.getConnection("jdbc:sqlite:" + dbPath.toAbsolutePath(), props);
    }

    private static String safeStr(String s) {
        return s != null ? s : "";
    }

    private static final class ParsedBmt {
        final String key;
        final String tag;
        final String name;
        final String url;
        final List<Object> folders;

        ParsedBmt(String key, String tag, String name, String url, List<Object> folders) {
            this.key = key;
            this.tag = tag;
            this.name = name;
            this.url = url;
            this.folders = folders;
        }
    }
}
