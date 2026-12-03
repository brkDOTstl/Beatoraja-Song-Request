package raja.songreq;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Shared domain models mirroring Beatoraja ClearType 0..10 and UI/Worker schemas.
 */
public final class SongReqModels {
    private SongReqModels() {}

    public static final class ClearTypeMeta {
        public final int id;
        public final String key;
        public final String label;
        public final String shortLabel;
        public final String color;

        public ClearTypeMeta(int id, String key, String label, String shortLabel, String color) {
            this.id = id;
            this.key = key;
            this.label = label;
            this.shortLabel = shortLabel;
            this.color = color;
        }
    }

    private static final ClearTypeMeta[] CLEAR_TYPES = {
        new ClearTypeMeta(0,  "no_play",   "NO PLAY",       "NOPLAY",  "#64748b"),
        new ClearTypeMeta(1,  "failed",    "FAILED",        "FAILED",  "#ef4444"),
        new ClearTypeMeta(2,  "assist",    "ASSIST EASY",   "ASSIST",  "#c084fc"),
        new ClearTypeMeta(3,  "l_assist",  "L-ASSIST",      "L-ASST",  "#a855f7"),
        new ClearTypeMeta(4,  "easy",      "EASY CLEAR",    "EASY",    "#22c55e"),
        new ClearTypeMeta(5,  "normal",    "NORMAL CLEAR",  "CLEAR",   "#38bdf8"),
        new ClearTypeMeta(6,  "hard",      "HARD CLEAR",    "HARD",    "#f8fafc"),
        new ClearTypeMeta(7,  "ex_hard",   "EX-HARD",       "EX-HARD", "#facc15"),
        new ClearTypeMeta(8,  "fc",        "FULL COMBO",    "FC",      "#60a5fa"),
        new ClearTypeMeta(9,  "perfect",   "PERFECT",       "PERFECT", "#f472b6"),
        new ClearTypeMeta(10, "max",       "MAX",           "MAX",     "#ffffff")
    };

    public static ClearTypeMeta clearMeta(int id) {
        if (id < 0 || id >= CLEAR_TYPES.length) return CLEAR_TYPES[0];
        return CLEAR_TYPES[id];
    }

    public static String formatKeyMode(int mode) {
        if (mode == 25) return "24K";
        if (mode == 50) return "48K";
        return mode + "K";
    }

    public static final class TableRangeConfig {
        public boolean enabled = true;
        public int minOrder = 0;
        public int maxOrder = 9999;

        public Map<String, Object> toMap() {
            return MiniJson.obj("enabled", enabled, "minOrder", minOrder, "maxOrder", maxOrder);
        }

        public static TableRangeConfig fromMap(Map<String, Object> m) {
            TableRangeConfig c = new TableRangeConfig();
            if (m != null) {
                c.enabled = MiniJson.bool(m, "enabled", true);
                c.minOrder = Math.max(0, MiniJson.num(m, "minOrder", 0));
                c.maxOrder = Math.max(c.minOrder, MiniJson.num(m, "maxOrder", 9999));
            }
            return c;
        }
    }

    public static final class Config {
        public static final String DEFAULT_WORKER_PUBLIC_URL = "https://req.otogame-lab.com";
        public static final String DEFAULT_WORKER_WS_URL = "wss://req.otogame-lab.com";
        public static final String DEFAULT_INGAME_MENU_KEY = "HOME";

        public boolean enabled = true;
        public boolean roomOpen = true;
        public String roomName = "";
        public String folderName = "[REQUEST]";
        public String language = I18n.AUTO;       // auto | ja | en | zh
        public String inGameMenuKey = DEFAULT_INGAME_MENU_KEY;
        public boolean allowOutsideTables = true;
        public int port = 2626;
        public String workerPublicUrl = DEFAULT_WORKER_PUBLIC_URL;
        public String workerWsUrl = DEFAULT_WORKER_WS_URL;
        public String lanPin = "";
        public int maxQueueSize = 20;
        public int maxPerUser = 3;
        public int cooldownSec = 90;
        public boolean allowDuplicates = false;
        public int duplicateCooldownMin = 15;
        public int minLevel = 0;
        public int maxLevel = 99;
        public int notesMin = 0;
        public int notesMax = 99999;
        public int bpmMax = 999;
        public int lengthMaxSec = 600;
        public String lnPolicy = "allow";     // allow | only | ban
        public String minePolicy = "allow";   // allow | ban
        public String soflanPolicy = "allow"; // allow | ban
        public List<Integer> keyModes = new ArrayList<>();
        public String defaultOverlayStyle = "v1"; // v1 | v2 | v3
        public String obsOverlayMode = "all";     // all | queue | qr
        public String obsResolution = "720p";     // compact | 720p | 1080p
        public int obsQrSize = 180;               // 100..320 px
        public int obsScale = 100;                // 75..160 %
        public int obsOpacity = 82;               // 25..100 %
        public int obsMaxQueueItems = 4;          // 1..10
        public boolean obsShowTimer = true;
        public boolean obsShowLastResult = true;
        public int sessionRequestLimit = 0;       // 0 = unlimited; >0 auto-closes after N requests
        public boolean autoRemoveOnFinish = true;
        public boolean removeOnlyOnClear = false;
        public String clearReqText = "EASY";
        public Map<String, TableRangeConfig> tableRanges = new LinkedHashMap<>();
        public List<String> songBlacklist = new ArrayList<>();

        public Config() {
            keyModes.add(7);
        }

        public Map<String, Object> toMap() {
            Map<String, Object> ranges = new LinkedHashMap<>();
            for (Map.Entry<String, TableRangeConfig> e : tableRanges.entrySet()) {
                ranges.put(e.getKey(), e.getValue().toMap());
            }
            return MiniJson.obj(
                "enabled", enabled,
                "roomOpen", roomOpen,
                "roomName", roomName,
                "folderName", folderName,
                "language", language,
                "inGameMenuKey", inGameMenuKey,
                "allowOutsideTables", allowOutsideTables,
                "port", port,
                "workerPublicUrl", workerPublicUrl,
                "workerWsUrl", workerWsUrl,
                "lanPin", lanPin,
                "maxQueueSize", maxQueueSize,
                "maxPerUser", maxPerUser,
                "cooldownSec", cooldownSec,
                "allowDuplicates", allowDuplicates,
                "duplicateCooldownMin", duplicateCooldownMin,
                "minLevel", minLevel,
                "maxLevel", maxLevel,
                "notesMin", notesMin,
                "notesMax", notesMax,
                "bpmMax", bpmMax,
                "lengthMaxSec", lengthMaxSec,
                "lnPolicy", lnPolicy,
                "minePolicy", minePolicy,
                "soflanPolicy", soflanPolicy,
                "keyModes", keyModes,
                "defaultOverlayStyle", defaultOverlayStyle,
                "obsOverlayMode", obsOverlayMode,
                "obsResolution", obsResolution,
                "obsQrSize", obsQrSize,
                "obsScale", obsScale,
                "obsOpacity", obsOpacity,
                "obsMaxQueueItems", obsMaxQueueItems,
                "obsShowTimer", obsShowTimer,
                "obsShowLastResult", obsShowLastResult,
                "sessionRequestLimit", sessionRequestLimit,
                "autoRemoveOnFinish", autoRemoveOnFinish,
                "removeOnlyOnClear", removeOnlyOnClear,
                "clearReqText", clearReqText,
                "tableRanges", ranges,
                "songBlacklist", songBlacklist
            );
        }

        public static Config fromMap(Map<String, Object> m) {
            Config c = new Config();
            if (m == null) return c;
            c.enabled = MiniJson.bool(m, "enabled", true);
            c.roomOpen = MiniJson.bool(m, "roomOpen", true);
            c.roomName = MiniJson.str(m, "roomName", "").trim();
            String rawFolder = MiniJson.str(m, "folderName", "[REQUEST]").trim();
            if (rawFolder.isEmpty() || "[观众点歌]".equals(rawFolder)) {
                rawFolder = "[REQUEST]";
            }
            if (rawFolder.length() > 32) rawFolder = rawFolder.substring(0, 32);
            c.folderName = rawFolder;
            c.language = I18n.normalizeConfigLang(MiniJson.str(m, "language", I18n.AUTO));
            c.inGameMenuKey = normalizeMenuKey(MiniJson.str(m, "inGameMenuKey", DEFAULT_INGAME_MENU_KEY));
            c.allowOutsideTables = MiniJson.bool(m, "allowOutsideTables", true);
            c.port = clamp(MiniJson.num(m, "port", 2626), 1024, 65535);
            String rawPub = trimSlash(MiniJson.str(m, "workerPublicUrl", ""));
            String rawWs = trimSlash(MiniJson.str(m, "workerWsUrl", ""));
            if (isLegacyOrBlankUrl(rawPub)) {
                c.workerPublicUrl = DEFAULT_WORKER_PUBLIC_URL;
                c.workerWsUrl = DEFAULT_WORKER_WS_URL;
            } else {
                c.workerPublicUrl = rawPub;
                c.workerWsUrl = isLegacyOrBlankUrl(rawWs)
                    ? deriveWsUrl(c.workerPublicUrl)
                    : rawWs;
            }
            c.lanPin = MiniJson.str(m, "lanPin", "").trim();
            c.maxQueueSize = clamp(MiniJson.num(m, "maxQueueSize", 20), 1, 200);
            c.maxPerUser = clamp(MiniJson.num(m, "maxPerUser", 3), 1, 50);
            c.cooldownSec = clamp(MiniJson.num(m, "cooldownSec", 90), 0, 3600);
            c.allowDuplicates = MiniJson.bool(m, "allowDuplicates", false);
            c.duplicateCooldownMin = clamp(MiniJson.num(m, "duplicateCooldownMin", 15), 0, 1440);
            c.minLevel = clamp(MiniJson.num(m, "minLevel", 0), 0, 999);
            c.maxLevel = Math.max(c.minLevel, clamp(MiniJson.num(m, "maxLevel", 99), 0, 999));
            c.notesMin = clamp(MiniJson.num(m, "notesMin", 0), 0, 999999);
            c.notesMax = Math.max(c.notesMin, clamp(MiniJson.num(m, "notesMax", 99999), 0, 999999));
            c.bpmMax = clamp(MiniJson.num(m, "bpmMax", 999), 0, 99999);
            c.lengthMaxSec = clamp(MiniJson.num(m, "lengthMaxSec", 600), 0, 7200);
            c.lnPolicy = normalizePolicy(MiniJson.str(m, "lnPolicy", "allow"), true);
            c.minePolicy = normalizePolicy(MiniJson.str(m, "minePolicy", "allow"), false);
            c.soflanPolicy = normalizePolicy(MiniJson.str(m, "soflanPolicy", "allow"), false);
            c.defaultOverlayStyle = MiniJson.str(m, "defaultOverlayStyle", "v1");
            if (!"v1".equals(c.defaultOverlayStyle) && !"v2".equals(c.defaultOverlayStyle) && !"v3".equals(c.defaultOverlayStyle)) {
                c.defaultOverlayStyle = "v1";
            }
            c.obsOverlayMode = MiniJson.str(m, "obsOverlayMode", "all");
            if (!"all".equals(c.obsOverlayMode) && !"queue".equals(c.obsOverlayMode) && !"qr".equals(c.obsOverlayMode)) {
                c.obsOverlayMode = "all";
            }
            c.obsResolution = MiniJson.str(m, "obsResolution", "720p");
            if (!"compact".equals(c.obsResolution) && !"720p".equals(c.obsResolution) && !"1080p".equals(c.obsResolution)) {
                c.obsResolution = "720p";
            }
            c.obsQrSize = clamp(MiniJson.num(m, "obsQrSize", 180), 100, 320);
            c.obsScale = clamp(MiniJson.num(m, "obsScale", 100), 75, 160);
            c.obsOpacity = clamp(MiniJson.num(m, "obsOpacity", 82), 25, 100);
            c.obsMaxQueueItems = clamp(MiniJson.num(m, "obsMaxQueueItems", 4), 1, 10);
            c.obsShowTimer = MiniJson.bool(m, "obsShowTimer", true);
            c.obsShowLastResult = MiniJson.bool(m, "obsShowLastResult", true);
            c.sessionRequestLimit = clamp(MiniJson.num(m, "sessionRequestLimit", 0), 0, 500);
            c.autoRemoveOnFinish = MiniJson.bool(m, "autoRemoveOnFinish", true);
            c.removeOnlyOnClear = MiniJson.bool(m, "removeOnlyOnClear", false);
            c.clearReqText = MiniJson.str(m, "clearReqText", "EASY");

            List<Object> km = MiniJson.asList(m.get("keyModes"));
            if (km != null && !km.isEmpty()) {
                c.keyModes.clear();
                for (Object item : km) {
                    if (item instanceof Number) {
                        int mv = ((Number) item).intValue();
                        if (mv == 24) mv = 25;
                        else if (mv == 48) mv = 50;
                        if (mv > 0 && !c.keyModes.contains(mv)) {
                            c.keyModes.add(mv);
                        }
                    }
                }
                if (c.keyModes.isEmpty()) {
                    c.keyModes.add(7);
                }
            }
            Map<String, Object> tr = MiniJson.asMap(m.get("tableRanges"));
            if (tr != null) {
                for (Map.Entry<String, Object> e : tr.entrySet()) {
                    c.tableRanges.put(e.getKey(), TableRangeConfig.fromMap(MiniJson.asMap(e.getValue())));
                }
            }
            List<Object> sb = MiniJson.asList(m.get("songBlacklist"));
            if (sb != null) {
                for (Object item : sb) {
                    if (item != null) {
                        String kw = String.valueOf(item).trim();
                        if (!kw.isEmpty() && !c.songBlacklist.contains(kw)) {
                            c.songBlacklist.add(kw);
                        }
                    }
                }
            }
            return c;
        }

        public static String deriveWsUrl(String publicUrl) {
            if (publicUrl == null || publicUrl.isEmpty()) return "";
            String s = trimSlash(publicUrl);
            if (s.startsWith("https://")) return "wss://" + s.substring(8);
            if (s.startsWith("http://")) return "ws://" + s.substring(7);
            return s;
        }

        private static boolean isLegacyOrBlankUrl(String u) {
            return u == null || u.isEmpty();
        }

        private static String trimSlash(String s) {
            String t = s == null ? "" : s.trim();
            while (t.endsWith("/")) t = t.substring(0, t.length() - 1);
            return t;
        }

        private static int clamp(int v, int lo, int hi) {
            return Math.max(lo, Math.min(hi, v));
        }

        private static String normalizePolicy(String v, boolean allowOnly) {
            if ("ban".equalsIgnoreCase(v)) return "ban";
            if (allowOnly && "only".equalsIgnoreCase(v)) return "only";
            return "allow";
        }

        public static String normalizeMenuKey(String raw) {
            if (raw == null) return DEFAULT_INGAME_MENU_KEY;
            String trimmed = raw.trim();
            if ("`".equals(trimmed) || "~".equals(trimmed)) return "GRAVE";
            if ("\\".equals(trimmed)) return "BACKSLASH";
            String cleaned = trimmed.toUpperCase(Locale.ROOT)
                .replace('-', '_')
                .replace(' ', '_');
            StringBuilder sb = new StringBuilder(cleaned.length());
            for (int i = 0; i < cleaned.length() && sb.length() < 24; i++) {
                char ch = cleaned.charAt(i);
                if ((ch >= 'A' && ch <= 'Z') || (ch >= '0' && ch <= '9') || ch == '_') {
                    sb.append(ch);
                }
            }
            String token = sb.toString();
            if (token.isEmpty()) return DEFAULT_INGAME_MENU_KEY;
            if ("OFF".equals(token) || "DISABLED".equals(token)) return "NONE";
            return token;
        }
    }

    public static final class TableFolderInfo {
        public final String name;
        public final int order;
        public final int songCount;

        public TableFolderInfo(String name, int order, int songCount) {
            this.name = name;
            this.order = order;
            this.songCount = songCount;
        }

        public Map<String, Object> toMap() {
            return MiniJson.obj("name", name, "order", order, "songCount", songCount);
        }
    }

    public static final class TableInfo {
        public final String key;
        public final String tag;
        public final String name;
        public final String url;
        public final List<TableFolderInfo> folders = new ArrayList<>();

        public TableInfo(String key, String tag, String name, String url) {
            this.key = key;
            this.tag = tag;
            this.name = name;
            this.url = url;
        }

        public Map<String, Object> toMap() {
            List<Object> fs = new ArrayList<>(folders.size());
            for (TableFolderInfo f : folders) fs.add(f.toMap());
            return MiniJson.obj(
                "key", key,
                "tag", tag,
                "name", name,
                "url", url,
                "folders", fs
            );
        }

        public Map<String, Object> toCompactMap() {
            return toCompactMap(null);
        }

        public Map<String, Object> toCompactMap(TableRangeConfig range) {
            List<Object> fs = new ArrayList<>(folders.size());
            int totalSongs = 0;
            for (TableFolderInfo f : folders) {
                fs.add(MiniJson.arr(f.name, f.order));
                totalSongs += f.songCount;
            }
            int en = (range == null || range.enabled) ? 1 : 0;
            int lo = range != null ? range.minOrder : 0;
            int hi = range != null ? range.maxOrder : (folders.isEmpty() ? 0 : folders.get(folders.size() - 1).order);
            return MiniJson.obj("k", key, "g", tag, "n", name, "f", fs, "e", en, "lo", lo, "hi", hi, "c", totalSongs);
        }
    }

    public static final class TableMembership {
        public final String tableKey;
        public final String tableTag;
        public final String tableName;
        public final String folderName;
        public final int folderOrder;

        public TableMembership(String tableKey, String tableTag, String tableName, String folderName, int folderOrder) {
            this.tableKey = tableKey;
            this.tableTag = tableTag;
            this.tableName = tableName;
            this.folderName = folderName;
            this.folderOrder = folderOrder;
        }

        public Map<String, Object> toMap() {
            return MiniJson.obj(
                "tableKey", tableKey,
                "tag", tableTag,
                "name", tableName,
                "level", folderName,
                "order", folderOrder
            );
        }
    }

    public static final class ScoreSummary {
        public final String sha256;
        public final int clear;
        public final int minbp;
        public final int exscore;
        public final int maxcombo;
        public final int notes;
        public final int playcount;

        public ScoreSummary(String sha256, int clear, int minbp, int exscore, int maxcombo, int notes, int playcount) {
            this.sha256 = sha256;
            this.clear = clear;
            this.minbp = minbp;
            this.exscore = exscore;
            this.maxcombo = maxcombo;
            this.notes = notes;
            this.playcount = playcount;
        }
    }

    public static final class ChartEntry {
        public String sha256 = "";
        public String md5 = "";
        public String title = "";
        public String subtitle = "";
        public String artist = "";
        public String subartist = "";
        public int level;
        public int minBpm;
        public int maxBpm;
        public int lengthSec;
        public int mode;
        public int notes;
        public int judge;
        public int feature;
        public String searchKey = "";
        public final List<TableMembership> tables = new ArrayList<>();

        public boolean hasAnyLn() {
            return (feature & (1 | 8 | 16 | 32)) != 0;
        }

        public boolean hasMine() {
            return (feature & 2) != 0;
        }

        public boolean hasSoflan() {
            return (feature & (64 | 128)) != 0 || (minBpm > 0 && maxBpm > minBpm);
        }

        public List<Object> toCompactRow(ScoreSummary score, TableMembership primary) {
            int clear = score != null ? score.clear : 0;
            int minbp = score != null ? score.minbp : -1;
            String hash = (md5 != null && !md5.isEmpty()) ? md5 : sha256;
            String label = primary != null
                ? primary.folderName
                : (tables.isEmpty() ? ("Lv." + level) : tables.get(0).folderName);
            String tag = primary != null
                ? primary.tableTag
                : (tables.isEmpty() ? formatKeyMode(mode) : tables.get(0).tableTag);
            String bpmText;
            if (minBpm > 0 && maxBpm > 0 && minBpm != maxBpm) {
                bpmText = minBpm + "–" + maxBpm;
            } else {
                int b = maxBpm > 0 ? maxBpm : minBpm;
                bpmText = b > 0 ? String.valueOf(b) : "";
            }
            int flags = (hasAnyLn() ? 1 : 0)
                | (hasMine() ? 2 : 0)
                | (hasSoflan() ? 4 : 0)
                | ((judge > 0 && judge < 100) ? 8 : 0)
                | ((mode & 0x3F) << 4);
            return MiniJson.arr(
                hash,
                fullTitle(),
                fullArtist(),
                formatLevelBadge(tag, label),
                clear,
                minbp,
                notes,
                bpmText,
                lengthSec,
                flags
            );
        }

        public static String formatLevelBadge(String tag, String lvl) {
            String t = tag != null ? tag.trim() : "";
            String l = lvl != null ? lvl.trim() : "";
            if (t.isEmpty()) return l;
            if (l.isEmpty()) return t.length() > 5 ? t.substring(0, 4) : t;
            if (l.startsWith(t)) return l;
            // Some .bmt tables put the entire table title inside "symbol" (e.g. "16分乱打難易度表(仮)")
            if (t.length() > 4) return l;
            return t + l;
        }

        public Map<String, Object> toMap(ScoreSummary score, TableMembership primary) {
            return toMap(score, primary, true);
        }

        public Map<String, Object> toLiteMap(ScoreSummary score, TableMembership primary) {
            return toMap(score, primary, false);
        }

        private Map<String, Object> toMap(ScoreSummary score, TableMembership primary, boolean includeTables) {
            int clear = score != null ? score.clear : 0;
            int minbp = score != null ? score.minbp : -1;
            int exscore = score != null ? score.exscore : 0;
            String label = primary != null
                ? primary.folderName
                : (tables.isEmpty() ? ("Lv." + level) : tables.get(0).folderName);
            String tag = primary != null
                ? primary.tableTag
                : (tables.isEmpty() ? formatKeyMode(mode) : tables.get(0).tableTag);
            Map<String, Object> m = MiniJson.obj(
                "sha256", sha256,
                "md5", md5,
                "title", fullTitle(),
                "artist", fullArtist(),
                "tableTag", tag,
                "tableLevel", label,
                "bpm", maxBpm > 0 ? maxBpm : minBpm,
                "notes", notes,
                "lengthSec", lengthSec,
                "mode", mode,
                "hasLn", hasAnyLn(),
                "hasMine", hasMine(),
                "hasSoflan", hasSoflan(),
                "myClear", clear,
                "myBp", minbp,
                "myExscore", exscore
            );
            if (includeTables) {
                List<Object> ts = new ArrayList<>(tables.size());
                for (TableMembership tm : tables) ts.add(tm.toMap());
                m.put("tables", ts);
            }
            return m;
        }

        public String fullTitle() {
            if (subtitle == null || subtitle.isEmpty()) return title;
            return title + " " + subtitle;
        }

        public String fullArtist() {
            if (subartist == null || subartist.isEmpty()) return artist;
            return artist + " / " + subartist;
        }
    }

    public static final class QueueItem {
        public String id;
        public String sha256;
        public String md5;
        public String title;
        public String artist;
        public String tableKey = "";
        public String tableTag;
        public String tableLevel;
        public int bpm;
        public int notes;
        public int lengthSec;
        public String requesterName;
        public String note = "";
        public String fingerprintHash;
        public String ipHash;
        public long createdAt;
        public boolean pinned;
        public int prevClear;
        public int prevBp;

        public Map<String, Object> toPublicMap() {
            return MiniJson.obj(
                "id", id,
                "sha256", sha256,
                "md5", md5,
                "title", title,
                "artist", artist,
                "tableKey", tableKey != null ? tableKey : "",
                "tableTag", tableTag,
                "tableLevel", tableLevel,
                "levelBadge", ChartEntry.formatLevelBadge(tableTag, tableLevel),
                "bpm", bpm,
                "notes", notes,
                "lengthSec", lengthSec,
                "requesterName", requesterName,
                "note", note != null ? note : "",
                "createdAt", createdAt,
                "pinned", pinned,
                "prevClear", prevClear,
                "prevBp", prevBp
            );
        }

        public Map<String, Object> toAdminMap() {
            Map<String, Object> m = toPublicMap();
            m.put("fingerprintHash", fingerprintHash);
            m.put("ipHash", ipHash);
            return m;
        }

        public QueueItem copy() {
            QueueItem c = new QueueItem();
            c.id = id;
            c.sha256 = sha256;
            c.md5 = md5;
            c.title = title;
            c.artist = artist;
            c.tableKey = tableKey;
            c.tableTag = tableTag;
            c.tableLevel = tableLevel;
            c.bpm = bpm;
            c.notes = notes;
            c.lengthSec = lengthSec;
            c.requesterName = requesterName;
            c.note = note;
            c.fingerprintHash = fingerprintHash;
            c.ipHash = ipHash;
            c.createdAt = createdAt;
            c.pinned = pinned;
            c.prevClear = prevClear;
            c.prevBp = prevBp;
            return c;
        }
    }

    public static final class FinishedResult {
        public String id;
        public String sha256;
        public String title;
        public String artist;
        public String tableTag;
        public String tableLevel;
        public String requesterName;
        public int clear;
        public int prevClear;
        public int minbp;
        public int prevBp;
        public int exscore;
        public int notes;
        public long finishedAt;
        public boolean passed;

        public Map<String, Object> toMap() {
            return MiniJson.obj(
                "id", id,
                "sha256", sha256,
                "title", title,
                "artist", artist,
                "tableTag", tableTag,
                "tableLevel", tableLevel,
                "levelBadge", ChartEntry.formatLevelBadge(tableTag, tableLevel),
                "requesterName", requesterName,
                "clear", clear,
                "prevClear", prevClear,
                "minbp", minbp,
                "prevBp", prevBp,
                "exscore", exscore,
                "notes", notes,
                "finishedAt", finishedAt,
                "passed", passed
            );
        }
    }

    public static final class BlacklistEntry {
        public String fingerprintHash;
        public String ipHash;
        public String nickname;
        public String reason;
        public long bannedAt;

        public Map<String, Object> toMap() {
            return MiniJson.obj(
                "fingerprintHash", fingerprintHash,
                "ipHash", ipHash,
                "nickname", nickname,
                "reason", reason,
                "bannedAt", bannedAt
            );
        }

        public static BlacklistEntry fromMap(Map<String, Object> m) {
            BlacklistEntry b = new BlacklistEntry();
            b.fingerprintHash = MiniJson.str(m, "fingerprintHash", "");
            b.ipHash = MiniJson.str(m, "ipHash", "");
            b.nickname = MiniJson.str(m, "nickname", "");
            b.reason = MiniJson.str(m, "reason", "");
            b.bannedAt = MiniJson.numLong(m, "bannedAt", 0L);
            return b;
        }

        public BlacklistEntry copy() {
            BlacklistEntry c = new BlacklistEntry();
            c.fingerprintHash = fingerprintHash;
            c.ipHash = ipHash;
            c.nickname = nickname;
            c.reason = reason;
            c.bannedAt = bannedAt;
            return c;
        }
    }
}
