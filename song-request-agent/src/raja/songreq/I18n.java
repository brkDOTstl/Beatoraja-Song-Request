package raja.songreq;

import java.util.Locale;

/**
 * Multilingual localization helper supporting Japanese (ja), English (en), and Simplified Chinese (zh),
 * with automatic OS locale detection ("auto") and HTTP Accept-Language parsing.
 */
public final class I18n {
    public static final String AUTO = "auto";
    public static final String JA = "ja";
    public static final String EN = "en";
    public static final String ZH = "zh";

    private I18n() {}

    /**
     * Normalizes persisted config language to one of: "auto", "ja", "en", "zh".
     */
    public static String normalizeConfigLang(String raw) {
        if (raw == null) return AUTO;
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty() || AUTO.equals(s)) return AUTO;
        if (s.equals("ja") || s.equals("jp") || s.startsWith("ja-") || s.startsWith("ja_")) return JA;
        if (s.equals("zh") || s.startsWith("zh-") || s.startsWith("zh_")) return ZH;
        if (s.equals("en") || s.startsWith("en-") || s.startsWith("en_")) return EN;
        return AUTO;
    }

    /**
     * Normalizes an explicit viewer/request language tag to "ja", "en", or "zh",
     * returning null if unset, "auto", or unrecognized.
     */
    public static String normalizeExplicitLang(String raw) {
        if (raw == null) return null;
        String s = raw.trim().toLowerCase(Locale.ROOT);
        if (s.isEmpty() || AUTO.equals(s)) return null;
        if (s.equals("ja") || s.equals("jp") || s.startsWith("ja-") || s.startsWith("ja_")) return JA;
        if (s.equals("zh") || s.startsWith("zh-") || s.startsWith("zh_")) return ZH;
        if (s.equals("en") || s.startsWith("en-") || s.startsWith("en_")) return EN;
        return null;
    }

    /**
     * Parses an HTTP Accept-Language header and returns the highest-priority supported language
     * ("ja", "en", or "zh"), or null if none matches.
     */
    public static String parseAcceptLanguage(String header) {
        if (header == null || header.trim().isEmpty()) return null;
        String bestLang = null;
        double bestQ = -1.0;
        for (String part : header.split(",")) {
            String trimmed = part.trim();
            if (trimmed.isEmpty()) continue;
            String[] segs = trimmed.split(";");
            String lang = normalizeExplicitLang(segs[0]);
            if (lang == null) continue;
            double q = 1.0;
            for (int i = 1; i < segs.length; i++) {
                String p = segs[i].trim().toLowerCase(Locale.ROOT);
                if (p.startsWith("q=")) {
                    try {
                        q = Double.parseDouble(p.substring(2).trim());
                    } catch (NumberFormatException ignored) {
                        q = 0.0;
                    }
                }
            }
            if (q > bestQ) {
                bestQ = q;
                bestLang = lang;
            }
        }
        return bestLang;
    }

    public static String detectSystemLanguage() {
        try {
            String lang = Locale.getDefault().getLanguage();
            if ("ja".equalsIgnoreCase(lang)) return JA;
            if ("zh".equalsIgnoreCase(lang)) return ZH;
        } catch (Throwable ignored) {}
        return EN;
    }

    public static String resolveEffectiveLanguage(String configLang) {
        String explicit = normalizeExplicitLang(configLang);
        return explicit != null ? explicit : detectSystemLanguage();
    }

    public static String resolveOrFallback(String explicitLang, String fallbackLang) {
        String explicit = normalizeExplicitLang(explicitLang);
        if (explicit != null) return explicit;
        String fb = normalizeExplicitLang(fallbackLang);
        return fb != null ? fb : detectSystemLanguage();
    }

    public static String pick(String lang, String ja, String en, String zh) {
        if (JA.equals(lang)) return ja;
        if (ZH.equals(lang)) return zh;
        return en;
    }

    // =========================================================================
    // Core Identity & Status Strings
    // =========================================================================

    public static String defaultRoomName(String lang, String playerName) {
        String p = (playerName != null && !playerName.trim().isEmpty()) ? playerName.trim() : "Player";
        return pick(lang,
            p + "のリクエスト",
            p + "'s Requests",
            p + " 的点歌台"
        );
    }

    public static String defaultRequester(String lang) {
        return pick(lang, "ゲスト", "Guest", "匿名观众");
    }

    public static String hostPick(String lang) {
        return pick(lang, "ホスト選曲", "Host Pick", "主播自选");
    }

    public static String defaultBanReason(String lang) {
        return pick(lang, "迷惑行為・連投", "Spam / rule violation", "违规刷歌");
    }

    public static String manualBanReason(String lang) {
        return pick(lang, "ホストによるブロック", "Blocked by host", "主播手动拉黑");
    }

    public static String manualBanNickname(String lang) {
        return pick(lang, "手動ブロック", "Manual Ban", "手动封禁");
    }

    public static String inGameBanReason(String lang) {
        return pick(lang, "ゲーム内メニューからブロック", "In-Game Ban", "游戏内拉黑");
    }

    public static String pinAuthFailed(String lang) {
        return pick(lang,
            "PIN 認証に失敗したか、未入力です",
            "Invalid or missing admin PIN",
            "PIN 验证失败或未输入"
        );
    }

    public static String workerStatus(String lang, String code, String detail) {
        String c = code != null ? code : "";
        String d = detail != null ? detail.trim() : "";
        switch (c) {
            case "no_url":
                return pick(lang,
                    "公開リレーURL未設定（ローカルOBS・LAN管理のみ利用可）",
                    "Public relay URL not set (local OBS / LAN only)",
                    "未配置公网 Worker 地址（仅本地 OBS / 局域网可用）"
                );
            case "connecting":
                return pick(lang,
                    "公開リレーに接続中...",
                    "Connecting to public relay...",
                    "正在连接公网点歌中转..."
                );
            case "connected":
                return pick(lang,
                    "公開リクエストルームに接続済み",
                    "Connected to public request room",
                    "已连接公网点歌房"
                );
            case "connect_failed": {
                String reason = !d.isEmpty() ? d : pick(lang, "ネットワークエラー", "Network error", "网络错误");
                return pick(lang,
                    "接続失敗・再試行中: " + reason,
                    "Connection failed, retrying: " + reason,
                    "连接失败，重试中: " + reason
                );
            }
            case "invalid_url":
                return pick(lang,
                    "リレーURLが無効です: " + d,
                    "Invalid relay URL: " + d,
                    "中转地址无效: " + d
                );
            case "disconnected":
                return pick(lang,
                    "リレー接続が切断されました（再接続中...）",
                    "Relay disconnected, reconnecting...",
                    "中转连接已断开，重连中..."
                );
            case "error":
                return pick(lang,
                    "リレー通信エラー（再接続中...）",
                    "Relay connection error, reconnecting...",
                    "中转连接异常，重连中..."
                );
            case "stopped":
                return pick(lang,
                    "ゲーム未起動",
                    "Game not running",
                    "游戏未运行"
                );
            default:
                return !d.isEmpty() ? d : pick(lang, "準備中", "Initializing", "初始化中");
        }
    }

    // =========================================================================
    // Viewer Request & Withdraw Errors
    // =========================================================================

    public static String errTimerExpired(String lang) {
        return pick(lang,
            "今回の時間制限リクエスト受付は終了しました",
            "Timed request intake has ended",
            "本轮限时点歌已截止"
        );
    }

    public static String errSessionLimitReached(String lang, int limit) {
        return pick(lang,
            "今回の受付上限（" + limit + " 曲）に達したため自動締切しました",
            "Session request limit (" + limit + " songs) reached; intake closed",
            "本轮点歌数量已达上限（" + limit + " 首），已自动截单"
        );
    }

    public static String errRoomPaused(String lang) {
        return pick(lang,
            "現在リクエスト受付を停止しています",
            "Requests are currently paused by the host",
            "房主当前已暂停接单"
        );
    }

    public static String errDbLoading(String lang) {
        return pick(lang,
            "曲データベースを読み込み中です。少し待ってから再試行してください",
            "Song library is initializing, please try again shortly",
            "曲库正在初始化中，请稍候 1 秒后再试"
        );
    }

    public static String errBanned(String lang) {
        return pick(lang,
            "ホストのブロックリストに登録されているためリクエストできません",
            "You are blocked by the host and cannot submit requests",
            "您已被主播加入点歌黑名单，无法提交请求"
        );
    }

    public static String errCooldown(String lang, long remSec) {
        return pick(lang,
            "クールダウン中です。あと " + remSec + " 秒後に再試行してください",
            "Request cooldown active; please try again in " + remSec + "s",
            "点歌冷却中，请 " + remSec + " 秒后再试"
        );
    }

    public static String errWithdrawNoAuth(String lang) {
        return pick(lang,
            "リクエスト者を確認できません",
            "Unable to verify requester identity",
            "无法校验身份"
        );
    }

    public static String errWithdrawNotFound(String lang) {
        return pick(lang,
            "その曲はすでにキューにありません",
            "That song is no longer in the queue",
            "曲目已不在队列中"
        );
    }

    public static String errWithdrawNotOwner(String lang) {
        return pick(lang,
            "自分がリクエストした曲のみ取り消せます",
            "You can only withdraw your own requests",
            "只能撤回你自己点的歌"
        );
    }

    // =========================================================================
    // Chart & Rule Validation Rejections
    // =========================================================================

    public static String errChartNotFound(String lang) {
        return pick(lang,
            "譜面が見つからないか、ホストの環境に未導入です",
            "Chart not found or not installed on host",
            "未找到本地对应谱面或主播未安装该歌曲"
        );
    }

    public static String errQueueFull(String lang, int maxQueue) {
        return pick(lang,
            "キューが満員です（上限 " + maxQueue + " 曲）",
            "Queue is full (max " + maxQueue + " songs)",
            "队列已满（上限 " + maxQueue + " 首）"
        );
    }

    public static String errAlreadyQueued(String lang) {
        return pick(lang,
            "この譜面はすでにキューに入っています",
            "This chart is already in the queue",
            "该谱面已在点歌队列中"
        );
    }

    public static String errMaxPerUser(String lang, int maxPerUser) {
        return pick(lang,
            "1人あたり同時にキューへ入れられるのは最大 " + maxPerUser + " 曲です",
            "Maximum " + maxPerUser + " queued song(s) per viewer",
            "每人同时最多在队列中保留 " + maxPerUser + " 首"
        );
    }

    public static String errDupCooldown(String lang, int dupMin, long remMin) {
        return pick(lang,
            "この譜面は " + dupMin + " 分以内にプレイ済みです（残り " + remMin + " 分）",
            "Chart was played within the last " + dupMin + " min (" + remMin + " min remaining)",
            "该曲目在 " + dupMin + " 分钟内刚被游玩过（剩余 " + remMin + " 分钟）"
        );
    }

    public static String errTableRange(String lang) {
        return pick(lang,
            "この譜面は現在許可されている難易度表の範囲外です",
            "Chart is outside the allowed difficulty table range",
            "该谱面难度超出主播当前允许的难度表区间"
        );
    }

    public static String errOutsideTablesBlocked(String lang) {
        return pick(lang,
            "現在、難易度表外の譜面リクエストは許可されていません",
            "Charts outside difficulty tables are currently disabled",
            "当前未开放难度表外谱面"
        );
    }

    public static String errLevelRange(String lang, int level, int minLevel, int maxLevel) {
        return pick(lang,
            "レベル Lv." + level + " は許可範囲外です (" + minLevel + "~" + maxLevel + ")",
            "Level Lv." + level + " is outside allowed range (" + minLevel + "~" + maxLevel + ")",
            "星级 Lv." + level + " 超出允许范围 (" + minLevel + "~" + maxLevel + ")"
        );
    }

    public static String errBlacklistKeyword(String lang, String kw) {
        return pick(lang,
            "NGワードに一致しました: " + kw,
            "Matches blocked song keyword: " + kw,
            "命中曲目黑名单关键词：" + kw
        );
    }

    public static String errKeyMode(String lang, String modeLabel) {
        return pick(lang,
            "キーモード (" + modeLabel + ") は許可対象外です",
            "Key mode (" + modeLabel + ") is not allowed",
            "按键模式 (" + modeLabel + ") 不在允许列表中"
        );
    }

    public static String errNotesRange(String lang, int notes, int minNotes, int maxNotes) {
        return pick(lang,
            "ノーツ数 " + notes + " は許可範囲外です (" + minNotes + "~" + maxNotes + ")",
            "Notes count " + notes + " is outside allowed range (" + minNotes + "~" + maxNotes + ")",
            "物量 " + notes + " 超出范围 (" + minNotes + "~" + maxNotes + ")"
        );
    }

    public static String errBpmMax(String lang, int peakBpm, int bpmMax) {
        return pick(lang,
            "BPM (" + peakBpm + ") が上限 " + bpmMax + " を超えています",
            "BPM (" + peakBpm + ") exceeds max limit " + bpmMax,
            "BPM (" + peakBpm + ") 超过上限 " + bpmMax
        );
    }

    public static String errLengthMax(String lang, int lenSec, int maxSec) {
        return pick(lang,
            "曲の長さ (" + lenSec + "秒) が上限 " + maxSec + "秒を超えています",
            "Chart length (" + lenSec + "s) exceeds max limit " + maxSec + "s",
            "曲长 (" + lenSec + "s) 超过上限 " + maxSec + "s"
        );
    }

    public static String errLnBan(String lang) {
        return pick(lang,
            "LN（ロングノート / CN / HCN）譜面は禁止されています",
            "LN (Long Note / CN / HCN) charts are not allowed",
            "当前已禁用长条 (LN/CN/HCN) 谱面"
        );
    }

    public static String errLnOnly(String lang) {
        return pick(lang,
            "現在は LN（ロングノート）譜面のみ受付中です",
            "Only LN (Long Note) charts are currently allowed",
            "当前仅允许长条 (LN) 谱面"
        );
    }

    public static String errMineBan(String lang) {
        return pick(lang,
            "地雷ノート譜面は禁止されています",
            "Mine note charts are not allowed",
            "当前已禁用地雷谱面"
        );
    }

    public static String errSoflanBan(String lang) {
        return pick(lang,
            "ソフラン（BPM変化・停止）譜面は禁止されています",
            "Soflan (BPM change / stop) charts are not allowed",
            "当前已禁用变速/停顿 (Soflan) 谱面"
        );
    }
}
