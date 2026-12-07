export type Lang = "ja" | "en" | "zh";

export type EdgeErrorCode =
  | "invalid_room"
  | "room_closed"
  | "room_closed_short"
  | "room_closed_game"
  | "host_offline"
  | "host_reconnecting"
  | "host_disconnected"
  | "invalid_payload"
  | "unknown_action"
  | "rate_limited"
  | "host_timeout"
  | "host_send_failed";

const HTML_LANG_MAP: Record<Lang, string> = {
  ja: "ja",
  en: "en",
  zh: "zh-CN",
};

export function normalizeLang(raw: unknown): Lang | null {
  if (typeof raw !== "string") return null;
  const s = raw.trim().toLowerCase();
  if (!s) return null;
  if (s === "ja" || s === "jp" || s.startsWith("ja-") || s.startsWith("ja_")) return "ja";
  if (s === "zh" || s.startsWith("zh-") || s.startsWith("zh_")) return "zh";
  if (s === "en" || s.startsWith("en-") || s.startsWith("en_")) return "en";
  return null;
}

export function parseAcceptLanguage(header: string | null | undefined): Lang | null {
  if (!header) return null;
  const parts = header.split(",");
  const parsed: Array<{ lang: Lang; q: number; idx: number }> = [];
  for (let i = 0; i < parts.length; i++) {
    const seg = parts[i].trim();
    if (!seg) continue;
    const pieces = seg.split(";");
    const tag = pieces[0].trim();
    let q = 1.0;
    for (let j = 1; j < pieces.length; j++) {
      const p = pieces[j].trim().toLowerCase();
      if (p.startsWith("q=")) {
        const val = Number.parseFloat(p.slice(2));
        if (Number.isFinite(val)) {
          q = Math.max(0, Math.min(1, val));
        } else {
          q = 0;
        }
      }
    }
    if (q <= 0) continue;
    const lang = normalizeLang(tag);
    if (lang) parsed.push({ lang, q, idx: i });
  }
  if (!parsed.length) return null;
  parsed.sort((a, b) => (b.q !== a.q ? b.q - a.q : a.idx - b.idx));
  return parsed[0].lang;
}

export function resolveRequestLang(request: Request, explicit?: unknown): Lang {
  const fromExplicit = normalizeLang(explicit);
  if (fromExplicit) return fromExplicit;
  try {
    const qLang = normalizeLang(new URL(request.url).searchParams.get("lang"));
    if (qLang) return qLang;
  } catch {
    // Ignore malformed URL
  }
  const fromHeader = parseAcceptLanguage(request.headers.get("Accept-Language"));
  if (fromHeader) return fromHeader;
  return "en";
}

const EDGE_ERRORS: Record<EdgeErrorCode, Record<Lang, string>> = {
  invalid_room: {
    ja: "無効なルームIDです",
    en: "Invalid room code",
    zh: "无效房间号",
  },
  room_closed: {
    ja: "配信が終了したため、このリクエストリンクは無効になりました",
    en: "Stream ended; this session link is no longer active",
    zh: "主播已下播，本场点歌码已作废",
  },
  room_closed_short: {
    ja: "配信は終了しました",
    en: "Session has ended",
    zh: "主播已下播",
  },
  room_closed_game: {
    ja: "配信者がゲームを終了したため、リクエスト受付を終了しました",
    en: "Streamer closed the game; the request session has ended",
    zh: "主播已关闭游戏，本场点歌已结束",
  },
  host_offline: {
    ja: "配信者側がオフラインです。beatoraja の再接続をお待ちください",
    en: "Streamer is offline — waiting for beatoraja to reconnect",
    zh: "主播端离线，请等待 Beatoraja 重连",
  },
  host_reconnecting: {
    ja: "配信者側と再接続中です。しばらくお待ちください",
    en: "Reconnecting to streamer, please wait",
    zh: "主播端重连中，请稍候",
  },
  host_disconnected: {
    ja: "配信者のゲーム接続が切断されました。再接続をお待ちください",
    en: "Connection to streamer's game dropped; waiting to reconnect",
    zh: "主播游戏连接已断开，请稍候重连",
  },
  invalid_payload: {
    ja: "リクエストの形式が正しくありません",
    en: "Invalid request payload",
    zh: "无效请求体",
  },
  unknown_action: {
    ja: "未対応の操作です",
    en: "Unknown action",
    zh: "未知操作",
  },
  rate_limited: {
    ja: "リクエストが集中しています。少し待ってから再試行してください",
    en: "Too many requests — please wait a moment and try again",
    zh: "请求过于频繁，请稍后再试",
  },
  host_timeout: {
    ja: "配信者側からの応答がタイムアウトしました。再度お試しください",
    en: "Host timed out — please try again",
    zh: "主播本地查询超时，请重试",
  },
  host_send_failed: {
    ja: "配信者側への送信に失敗しました",
    en: "Failed to forward request to streamer",
    zh: "发送至主播端失败",
  },
};

export function edgeError(code: EdgeErrorCode, lang: Lang): string {
  return EDGE_ERRORS[code][lang] ?? EDGE_ERRORS[code].en;
}

const LANDING_COPY: Record<
  Lang,
  {
    title: string;
    heading: string;
    desc: string;
    hint: string;
    specInject: string;
  }
> = {
  ja: {
    title: "Beatoraja リモートリクエスト",
    heading: "Beatoraja リモートリクエスト",
    desc: "配信画面のQRコードをスキャンするか、配信者が共有した専用リンクからリクエスト画面を開いてください。",
    hint: "beatoraja を起動するたびに一時的なリクエストURLが発行され、ゲーム終了時に自動破棄されるため、配信ごとに安全に運用できます。",
    specInject: "[REQUEST] フォルダ即時反映",
  },
  en: {
    title: "Beatoraja Remote Requests",
    heading: "Remote Song Request",
    desc: "Scan the QR code on the livestream overlay, or open the session link shared by the streamer to request charts.",
    hint: "A fresh ephemeral session link is generated each time beatoraja launches and automatically destroyed on exit for clean, isolated streams.",
    specInject: "[REQUEST] Live Folder Sync",
  },
  zh: {
    title: "Raja 远程点歌",
    heading: "Raja 远程点歌",
    desc: "请扫描主播直播间画面中的点歌二维码，或打开主播分享的本场专属链接进入点歌台。",
    hint: "每次启动 Beatoraja 都会生成新的临时点歌码，关闭游戏后自动销毁，确保每场直播独立安全。",
    specInject: "[REQUEST] 实时注入",
  },
};

const CLOSED_COPY: Record<
  Lang,
  {
    title: string;
    heading: string;
    tip: string;
    reasons: Record<string, string>;
  }
> = {
  ja: {
    title: "リクエスト受付終了",
    heading: "このリクエストリンクは無効です",
    tip: "配信者がゲームを再起動した場合は、配信画面の新しいQRコードをスキャンして入り直してください。",
    reasons: {
      invalid_slug: "ルームIDの形式が正しくありません。",
      session_ended:
        "配信者がまだゲームを起動していないか、すでに終了したため、前回のQRコードは自動破棄されました。",
    },
  },
  en: {
    title: "Request Session Ended",
    heading: "This Request Link Has Expired",
    tip: "If the streamer restarts the game, scan the new QR code on stream to join the new session.",
    reasons: {
      invalid_slug: "Invalid room code format.",
      session_ended:
        "The streamer is offline or has closed the game. The previous session QR code has been automatically destroyed.",
    },
  },
  zh: {
    title: "本场点歌已结束",
    heading: "本场点歌链接已失效",
    tip: "如果主播重新启动了游戏，请扫描直播间画面中的新二维码重新进入。",
    reasons: {
      invalid_slug: "房间口令格式无效。",
      session_ended: "主播尚未开播或已关闭游戏，上一场点歌二维码已自动销毁。",
    },
  },
};

const VIEWER_SSR_DEFAULTS: Record<
  Lang,
  {
    title: string;
    roomTitle: string;
    statusOnline: string;
    syncing: string;
    searchDesk: string;
    searchMob: string;
    clear: string;
    rules: string;
    closedHeading: string;
    closedReason: string;
    shelfTitle: string;
    shelfDragHint: string;
    shelfPrevAria: string;
    shelfNextAria: string;
    shelfTrackTitle: string;
    hideUnavailable: string;
    sortDefault: string;
    sortNotes: string;
    sortUnhard: string;
    headingAll: string;
    loadMore: string;
    renameBtn: string;
    guestAvatar: string;
    renamePlaceholder: string;
    saveBtn: string;
    cancelBtn: string;
    queueHeading: string;
    historyHeading: string;
    liveSync: string;
    mobBrowse: string;
    mobQueue: string;
    mobRules: string;
    noteLabel: string;
    notePlaceholder: string;
    submitReq: string;
    rulesHeading: string;
    closeAria: string;
    nickEditTitle: string;
    nickModalHeading: string;
    nickModalDesc: string;
    nickModalLabel: string;
    nickModalPlaceholder: string;
    nickModalSave: string;
    nickModalSkip: string;
    nickModalStorageBadge: string;
    reqNickLabel: string;
    reqNickEdit: string;
  }
> = {
  ja: {
    title: "BMS リモートリクエスト",
    roomTitle: "BMS リモートリクエスト",
    statusOnline: "受付中",
    syncing: "配信者の曲ライブラリを同期中...",
    searchDesk: "曲名・アーティスト・難易度タグで検索 (例: sl8, st2)...",
    searchMob: "曲名・アーティスト・sl8・st2 を検索...",
    clear: "クリア",
    rules: "ルール",
    closedHeading: "リクエスト受付は終了しました",
    closedReason:
      "配信者がゲームを終了したため、このQRコードは無効になりました。次回起動時に配信画面の新しいQRコードをスキャンしてください。",
    shelfTitle: "難易度表・ライブラリ",
    shelfDragHint: "ドラッグ / 横スクロールで切替",
    shelfPrevAria: "左へスクロール",
    shelfNextAria: "右へスクロール",
    shelfTrackTitle: "バーをドラッグまたはクリックして難易度表を切り替え",
    hideUnavailable: "リクエスト不可を隠す",
    sortDefault: "デフォルト順",
    sortNotes: "ノーツ数が多い順",
    sortUnhard: "未HARD優先",
    headingAll: "ライブラリ全体",
    loadMore: "さらに読み込む",
    renameBtn: "名前変更",
    guestAvatar: "客",
    renamePlaceholder: "表示名を入力 (20文字まで)",
    saveBtn: "保存",
    cancelBtn: "キャンセル",
    queueHeading: "リクエストキュー",
    historyHeading: "直前のプレイ結果",
    liveSync: "リアルタイム",
    mobBrowse: "選曲",
    mobQueue: "キュー",
    mobRules: "ルール",
    noteLabel: "配信者への一言コメント（任意・キューに表示されます）",
    notePlaceholder: "例：神曲です！ハード応援してます！",
    submitReq: "リクエストを送信",
    rulesHeading: "ルームのリクエストルール・対象範囲",
    closeAria: "閉じる",
    nickEditTitle: "表示名を変更",
    nickModalHeading: "リクエスト表示名を設定",
    nickModalDesc:
      "このブラウザのローカルストレージと Cookie に保存され、次回も自動で記憶されます。いつでも変更できます。",
    nickModalLabel: "表示名（キュー・配信画面に表示されます）",
    nickModalPlaceholder: "表示名を入力（20文字まで）",
    nickModalSave: "保存する",
    nickModalSkip: "ゲストのまま続ける",
    nickModalStorageBadge: "ローカル保存 · Cookie (1年)",
    reqNickLabel: "リクエスト名:",
    reqNickEdit: "変更",
  },
  en: {
    title: "BMS Song Request",
    roomTitle: "BMS Song Request",
    statusOnline: "Open",
    syncing: "Syncing streamer library...",
    searchDesk: "Search title, artist, or difficulty (e.g. sl8, st2)...",
    searchMob: "Search title, artist, sl8, st2...",
    clear: "Clear",
    rules: "Rules",
    closedHeading: "Request Session Ended",
    closedReason:
      "The streamer closed the game and this QR code has expired. Scan the new QR code when the next session starts.",
    shelfTitle: "Difficulty Tables",
    shelfDragHint: "Drag or scroll to browse",
    shelfPrevAria: "Scroll left",
    shelfNextAria: "Scroll right",
    shelfTrackTitle: "Drag thumb or click track to scroll tables",
    hideUnavailable: "Available only",
    sortDefault: "Default order",
    sortNotes: "Most notes",
    sortUnhard: "Un-HARD first",
    headingAll: "Full Song Library",
    loadMore: "Load more charts",
    renameBtn: "Edit",
    guestAvatar: "G",
    renamePlaceholder: "Enter display name",
    saveBtn: "Save",
    cancelBtn: "Cancel",
    queueHeading: "Play Queue",
    historyHeading: "Recently Played",
    liveSync: "Live",
    mobBrowse: "Browse",
    mobQueue: "Queue",
    mobRules: "Rules",
    noteLabel: "Message to streamer (optional, shown in queue)",
    notePlaceholder: "e.g. Love this track, good luck on HARD!",
    submitReq: "Send Request",
    rulesHeading: "Room Rules & Allowed Tables",
    closeAria: "Close",
    nickEditTitle: "Change display name",
    nickModalHeading: "Set Your Display Name",
    nickModalDesc:
      "Saved locally in your browser & cookie so you won't need to enter it again next time. You can change it anytime.",
    nickModalLabel: "Display name (shown in queue & stream overlay)",
    nickModalPlaceholder: "Enter display name (max 20 chars)",
    nickModalSave: "Save Name",
    nickModalSkip: "Continue as Guest",
    nickModalStorageBadge: "Local Storage · Cookie (1 yr)",
    reqNickLabel: "Requesting as:",
    reqNickEdit: "Edit",
  },
  zh: {
    title: "BMS 远程点歌台",
    roomTitle: "BMS 远程点歌台",
    statusOnline: "在线接单中",
    syncing: "正在同步主播曲库...",
    searchDesk: "搜索曲名、曲师、难度标签 (如 sl8、st2)...",
    searchMob: "搜索曲名、曲师、sl8、st2...",
    clear: "清除",
    rules: "点歌规则",
    closedHeading: "本场点歌已结束",
    closedReason: "主播已关闭游戏，二维码已作废。请等待主播重开游戏后扫描新二维码。",
    shelfTitle: "难度表与曲库",
    shelfDragHint: "拖拽或横滑切换",
    shelfPrevAria: "向左滑动",
    shelfNextAria: "向右滑动",
    shelfTrackTitle: "按住滑块左右拖动或点击轨道切换难度表",
    hideUnavailable: "隐藏不可点",
    sortDefault: "默认排序",
    sortNotes: "物量从高到低",
    sortUnhard: "未 HARD 优先狙击",
    headingAll: "全部曲库总览",
    loadMore: "加载更多谱面",
    renameBtn: "改昵称",
    guestAvatar: "访客",
    renamePlaceholder: "输入显示昵称",
    saveBtn: "确定",
    cancelBtn: "取消",
    queueHeading: "播放队列",
    historyHeading: "房主刚打完",
    liveSync: "实时回传",
    mobBrowse: "选歌",
    mobQueue: "队列",
    mobRules: "规则",
    noteLabel: "给房主带句话（可选，会显示在点歌队列里）",
    notePlaceholder: "例如：这首超好听，求个 Hard！",
    submitReq: "发送到房主游戏",
    rulesHeading: "房间点歌规则与开放范围",
    closeAria: "关闭",
    nickEditTitle: "修改点歌昵称",
    nickModalHeading: "设置你的点歌昵称",
    nickModalDesc: "保存在浏览器本地与 Cookie 中，下次扫码自动记住，随时可修改。",
    nickModalLabel: "点歌昵称（将显示在队列与直播间画面中）",
    nickModalPlaceholder: "输入你的昵称（最多 20 字）",
    nickModalSave: "保存昵称",
    nickModalSkip: "暂用随机访客名",
    nickModalStorageBadge: "本地配置 · Cookie 记住 1 年",
    reqNickLabel: "点歌署名:",
    reqNickEdit: "修改",
  },
};

const FONT_SANS_STACK =
  '"SF Pro Display", "Segoe UI Variable Display", "Segoe UI", "Hiragino Sans", "Hiragino Kaku Gothic ProN", "Yu Gothic UI", "Yu Gothic", "Meiryo", "PingFang SC", "Hiragino Sans GB", "Noto Sans CJK JP", "Noto Sans CJK SC", "Microsoft YaHei UI", "Microsoft YaHei", system-ui, sans-serif';

const FONT_MONO_STACK =
  '"JetBrains Mono", "Cascadia Code", "SF Mono", ui-monospace, SFMono-Regular, Menlo, Monaco, Consolas, monospace';

function renderLangSwitchHtml(active: Lang): string {
  const btns: Array<{ code: Lang; label: string }> = [
    { code: "ja", label: "JA" },
    { code: "en", label: "EN" },
    { code: "zh", label: "中" },
  ];
  return `<div id="lang-switch" class="lang-switch" role="group" aria-label="Language">${btns
    .map(
      (b) =>
        `<button type="button" class="lang-btn${active === b.code ? " active" : ""}" data-lang="${b.code}">${b.label}</button>`,
    )
    .join("")}</div>`;
}

export function renderLandingHtml(lang: Lang = "en", explicitSsr = false): string {
  const copy = LANDING_COPY[lang] ?? LANDING_COPY.en;
  const htmlLang = HTML_LANG_MAP[lang] ?? "en";
  const copyJson = safeJson(LANDING_COPY);
  const ssrLangJson = safeJson(lang);
  return `<!DOCTYPE html>
<html lang="${htmlLang}">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover" />
<meta name="theme-color" content="#080a0f" />
<title>${escapeHtml(copy.title)}</title>
<style>
  :root {
    --bg-canvas: #080a0f;
    --bg-inset: #0b0e14;
    --bg-surface-1: #10141c;
    --bg-surface-2: #161b26;
    --border-subtle: rgba(255, 255, 255, 0.05);
    --border-hairline: rgba(255, 255, 255, 0.085);
    --sheen-top: inset 0 1px 0 rgba(255, 255, 255, 0.06);
    --shadow-card: 0 1px 2px rgba(0, 0, 0, 0.45), 0 24px 60px -16px rgba(0, 0, 0, 0.78);
    --ink-primary: #eef2f8;
    --ink-secondary: #9aa6bc;
    --ink-muted: #66738a;
    --accent: #38bdf8;
    --accent-soft: rgba(56, 189, 248, 0.13);
    --accent-border: rgba(56, 189, 248, 0.34);
    --ok: #34d399;
    --font-sans: ${FONT_SANS_STACK};
    --font-mono: ${FONT_MONO_STACK};
  }
  html[lang="ja"] {
    --font-sans: "SF Pro Display", "Segoe UI Variable Display", "Yu Gothic UI", "Hiragino Kaku Gothic ProN", "Hiragino Sans", "Meiryo", "Noto Sans CJK JP", "Segoe UI", system-ui, sans-serif;
  }
  html[lang="zh-CN"] {
    --font-sans: "SF Pro Display", "Segoe UI Variable Display", "PingFang SC", "Hiragino Sans GB", "Noto Sans CJK SC", "Microsoft YaHei UI", "Microsoft YaHei", "Segoe UI", system-ui, sans-serif;
  }
  *, *::before, *::after { box-sizing: border-box; }
  html, body { margin: 0; padding: 0; min-height: 100%; }
  body {
    font-family: var(--font-sans);
    background-color: var(--bg-canvas);
    background-image:
      radial-gradient(ellipse 75% 420px at 50% -110px, rgba(56, 189, 248, 0.11), transparent 72%),
      radial-gradient(ellipse 42% 280px at 86% -40px, rgba(244, 63, 94, 0.055), transparent 70%);
    background-attachment: fixed;
    color: var(--ink-primary);
    min-height: 100vh;
    display: flex;
    align-items: center;
    justify-content: center;
    padding: 24px;
    -webkit-font-smoothing: antialiased;
    text-rendering: optimizeLegibility;
  }
  .card {
    position: relative;
    max-width: 452px;
    width: 100%;
    background:
      radial-gradient(ellipse 90% 140px at 50% 0%, rgba(56, 189, 248, 0.08), transparent 72%),
      var(--bg-surface-1);
    border: 1px solid var(--border-hairline);
    border-radius: 20px;
    padding: 20px 28px 28px;
    text-align: center;
    box-shadow: var(--sheen-top), var(--shadow-card);
    overflow: hidden;
  }
  .card::before {
    content: "";
    position: absolute;
    left: 24%;
    right: 24%;
    top: 0;
    height: 1px;
    background: linear-gradient(90deg, transparent, rgba(125, 211, 252, 0.45), transparent);
    pointer-events: none;
  }
  .card-top {
    display: flex;
    justify-content: flex-end;
    margin-bottom: 10px;
  }
  .lang-switch {
    display: inline-flex;
    align-items: center;
    gap: 2px;
    padding: 2px;
    height: 30px;
    border-radius: 999px;
    background: var(--bg-inset);
    border: 1px solid var(--border-hairline);
    box-shadow: inset 0 1px 2px rgba(0, 0, 0, 0.4);
  }
  .lang-btn {
    height: 24px;
    min-width: 28px;
    padding: 0 8px;
    border-radius: 999px;
    border: 1px solid transparent;
    background: transparent;
    color: var(--ink-muted);
    font-family: var(--font-mono);
    font-size: 11px;
    font-weight: 650;
    cursor: pointer;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    transition: background-color 120ms, color 120ms, border-color 120ms;
  }
  .lang-btn:hover { color: var(--ink-primary); }
  .lang-btn.active {
    background: var(--accent-soft);
    border-color: var(--accent-border);
    color: #7dd3fc;
    box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.12);
  }
  .emblem {
    width: 58px;
    height: 58px;
    border-radius: 16px;
    background: linear-gradient(145deg, #1b2434 0%, #0d121c 100%);
    border: 1px solid var(--accent-border);
    box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.14), 0 10px 26px -8px rgba(56, 189, 248, 0.4);
    display: inline-flex;
    align-items: center;
    justify-content: center;
    margin-bottom: 18px;
  }
  .eyebrow {
    font-family: var(--font-mono);
    font-size: 10.5px;
    font-weight: 600;
    letter-spacing: 0.12em;
    text-transform: uppercase;
    color: #7dd3fc;
    margin-bottom: 8px;
  }
  h1 {
    margin: 0 0 10px;
    font-size: 21px;
    font-weight: 650;
    letter-spacing: -0.02em;
    color: var(--ink-primary);
  }
  p {
    margin: 0;
    font-size: 13.5px;
    line-height: 1.65;
    color: var(--ink-secondary);
  }
  .hint {
    margin-top: 20px;
    padding: 12px 14px;
    border-radius: 12px;
    background: var(--bg-inset);
    border: 1px solid var(--border-subtle);
    font-size: 12px;
    line-height: 1.55;
    color: var(--ink-secondary);
    display: flex;
    align-items: flex-start;
    gap: 10px;
    text-align: left;
  }
  .hint-dot {
    width: 7px;
    height: 7px;
    border-radius: 999px;
    background: var(--accent);
    box-shadow: 0 0 8px rgba(56, 189, 248, 0.65);
    flex-shrink: 0;
    margin-top: 6px;
  }
  .specs {
    margin-top: 16px;
    padding-top: 14px;
    border-top: 1px solid var(--border-subtle);
    display: flex;
    align-items: center;
    justify-content: center;
    gap: 14px;
    flex-wrap: wrap;
    font-family: var(--font-mono);
    font-size: 11px;
    color: var(--ink-muted);
  }
  .spec-pill {
    display: inline-flex;
    align-items: center;
    gap: 5px;
  }
  .spec-led {
    width: 5px;
    height: 5px;
    border-radius: 999px;
    background: var(--ok);
  }
</style>
</head>
<body>
  <div class="card">
    <div class="card-top">
      ${renderLangSwitchHtml(lang)}
    </div>
    <div class="emblem">
      <svg width="34" height="34" viewBox="0 0 36 36" fill="none" xmlns="http://www.w3.org/2000/svg" aria-hidden="true">
        <circle cx="8.8" cy="16.8" r="5.5" fill="rgba(251,113,133,0.16)" stroke="#fb7185" stroke-width="1.75"/>
        <circle cx="8.8" cy="16.8" r="1.8" fill="#fb7185"/>
        <rect x="18.7" y="8.5" width="3" height="7.5" rx="1.1" fill="#38bdf8"/>
        <rect x="23.3" y="8.5" width="3" height="7.5" rx="1.1" fill="#38bdf8"/>
        <rect x="27.9" y="8.5" width="3" height="7.5" rx="1.1" fill="#38bdf8"/>
        <rect x="16.4" y="17.5" width="3" height="7.5" rx="1.1" fill="#eef2f8"/>
        <rect x="21.0" y="17.5" width="3" height="7.5" rx="1.1" fill="#eef2f8"/>
        <rect x="25.6" y="17.5" width="3" height="7.5" rx="1.1" fill="#eef2f8"/>
        <rect x="30.2" y="17.5" width="3" height="7.5" rx="1.1" fill="#eef2f8"/>
        <rect x="3.5" y="28.5" width="29.5" height="2" rx="1" fill="url(#landingJudge)"/>
        <defs>
          <linearGradient id="landingJudge" x1="3.5" y1="0" x2="33" y2="0" gradientUnits="userSpaceOnUse">
            <stop stop-color="#fb7185"/>
            <stop offset="0.45" stop-color="#38bdf8"/>
            <stop offset="1" stop-color="#7dd3fc" stop-opacity="0.35"/>
          </linearGradient>
        </defs>
      </svg>
    </div>
    <div class="eyebrow">BEATORAJA · REMOTE SONG DECK</div>
    <h1 id="landing-heading">${escapeHtml(copy.heading)}</h1>
    <p id="landing-desc">${escapeHtml(copy.desc)}</p>
    <div class="hint">
      <span class="hint-dot"></span>
      <span id="landing-hint">${escapeHtml(copy.hint)}</span>
    </div>
    <div class="specs">
      <span class="spec-pill"><span class="spec-led"></span><span id="landing-spec-inject">${escapeHtml(copy.specInject)}</span></span>
      <span>7K SP · 14K DP · 9K PMS</span>
    </div>
  </div>
<script>
(function() {
  const COPY = ${copyJson};
  const HTML_LANG = { ja: 'ja', en: 'en', zh: 'zh-CN' };
  const SSR_LANG = ${ssrLangJson};
  const EXPLICIT_SSR = ${explicitSsr ? "true" : "false"};

  function normLang(v) {
    if (typeof v !== 'string') return null;
    const s = v.trim().toLowerCase();
    if (!s) return null;
    if (s === 'ja' || s === 'jp' || s.startsWith('ja-') || s.startsWith('ja_')) return 'ja';
    if (s === 'zh' || s.startsWith('zh-') || s.startsWith('zh_')) return 'zh';
    if (s === 'en' || s.startsWith('en-') || s.startsWith('en_')) return 'en';
    return null;
  }

  function detectLang() {
    try {
      const q = normLang(new URLSearchParams(location.search).get('lang'));
      if (q) return q;
    } catch (_) {}
    try {
      const saved = normLang(localStorage.getItem('raja_viewer_lang'));
      if (saved) return saved;
    } catch (_) {}
    if (EXPLICIT_SSR && COPY[SSR_LANG]) return SSR_LANG;
    const nav = normLang((navigator.languages && navigator.languages[0]) || navigator.language || '');
    return nav || 'en';
  }

  function applyLang(next, persist) {
    const lang = COPY[next] ? next : 'en';
    const c = COPY[lang];
    document.documentElement.lang = HTML_LANG[lang] || 'en';
    document.title = c.title;
    document.getElementById('landing-heading').textContent = c.heading;
    document.getElementById('landing-desc').textContent = c.desc;
    document.getElementById('landing-hint').textContent = c.hint;
    document.getElementById('landing-spec-inject').textContent = c.specInject;
    document.querySelectorAll('#lang-switch [data-lang]').forEach(btn => {
      btn.classList.toggle('active', btn.getAttribute('data-lang') === lang);
    });
    if (persist) {
      try { localStorage.setItem('raja_viewer_lang', lang); } catch (_) {}
      try {
        const u = new URL(location.href);
        if (u.searchParams.has('lang')) {
          u.searchParams.set('lang', lang);
          history.replaceState(null, '', u.toString());
        }
      } catch (_) {}
    }
  }

  document.getElementById('lang-switch').addEventListener('click', e => {
    const btn = e.target.closest('[data-lang]');
    if (!btn) return;
    applyLang(btn.getAttribute('data-lang'), true);
  });

  applyLang(detectLang(), false);
})();
</script>
</body>
</html>`;
}

export function renderClosedHtml(reason: string, lang: Lang = "en", explicitSsr = false): string {
  const copy = CLOSED_COPY[lang] ?? CLOSED_COPY.en;
  const htmlLang = HTML_LANG_MAP[lang] ?? "en";
  const isKnownKey = Object.prototype.hasOwnProperty.call(copy.reasons, reason);
  const initialReason = isKnownKey ? copy.reasons[reason] : reason;
  const safeReason = escapeHtml(initialReason);
  const copyJson = safeJson(CLOSED_COPY);
  const ssrLangJson = safeJson(lang);
  const reasonKeyJson = safeJson(isKnownKey ? reason : "");
  const customReasonJson = safeJson(isKnownKey ? "" : reason);
  return `<!DOCTYPE html>
<html lang="${htmlLang}">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover" />
<meta name="theme-color" content="#080a0f" />
<title>${escapeHtml(copy.title)}</title>
<style>
  :root {
    --bg-canvas: #080a0f;
    --bg-inset: #0b0e14;
    --bg-surface-1: #10141c;
    --border-subtle: rgba(255, 255, 255, 0.05);
    --border-hairline: rgba(255, 255, 255, 0.085);
    --sheen-top: inset 0 1px 0 rgba(255, 255, 255, 0.06);
    --shadow-card: 0 1px 2px rgba(0, 0, 0, 0.45), 0 24px 60px -16px rgba(0, 0, 0, 0.78);
    --ink-primary: #eef2f8;
    --ink-secondary: #9aa6bc;
    --ink-muted: #66738a;
    --accent-soft: rgba(56, 189, 248, 0.13);
    --accent-border: rgba(56, 189, 248, 0.34);
    --danger: #fb7185;
    --danger-soft: rgba(244, 63, 94, 0.13);
    --danger-border: rgba(251, 113, 133, 0.34);
    --font-sans: ${FONT_SANS_STACK};
    --font-mono: ${FONT_MONO_STACK};
  }
  html[lang="ja"] {
    --font-sans: "SF Pro Display", "Segoe UI Variable Display", "Yu Gothic UI", "Hiragino Kaku Gothic ProN", "Hiragino Sans", "Meiryo", "Noto Sans CJK JP", "Segoe UI", system-ui, sans-serif;
  }
  html[lang="zh-CN"] {
    --font-sans: "SF Pro Display", "Segoe UI Variable Display", "PingFang SC", "Hiragino Sans GB", "Noto Sans CJK SC", "Microsoft YaHei UI", "Microsoft YaHei", "Segoe UI", system-ui, sans-serif;
  }
  *, *::before, *::after { box-sizing: border-box; }
  html, body { margin: 0; padding: 0; min-height: 100%; }
  body {
    font-family: var(--font-sans);
    background-color: var(--bg-canvas);
    background-image:
      radial-gradient(ellipse 70% 380px at 50% -110px, rgba(244, 63, 94, 0.095), transparent 72%),
      radial-gradient(ellipse 40% 240px at 18% -40px, rgba(56, 189, 248, 0.045), transparent 70%);
    background-attachment: fixed;
    color: var(--ink-primary);
    min-height: 100vh;
    display: flex;
    align-items: center;
    justify-content: center;
    padding: 24px;
    -webkit-font-smoothing: antialiased;
    text-rendering: optimizeLegibility;
  }
  .card {
    position: relative;
    max-width: 452px;
    width: 100%;
    background:
      radial-gradient(ellipse 85% 130px at 50% 0%, rgba(244, 63, 94, 0.075), transparent 72%),
      var(--bg-surface-1);
    border: 1px solid var(--border-hairline);
    border-radius: 20px;
    padding: 20px 28px 28px;
    text-align: center;
    box-shadow: var(--sheen-top), var(--shadow-card);
    overflow: hidden;
  }
  .card::before {
    content: "";
    position: absolute;
    left: 26%;
    right: 26%;
    top: 0;
    height: 1px;
    background: linear-gradient(90deg, transparent, rgba(251, 113, 133, 0.45), transparent);
    pointer-events: none;
  }
  .card-top {
    display: flex;
    justify-content: flex-end;
    margin-bottom: 10px;
  }
  .lang-switch {
    display: inline-flex;
    align-items: center;
    gap: 2px;
    padding: 2px;
    height: 30px;
    border-radius: 999px;
    background: var(--bg-inset);
    border: 1px solid var(--border-hairline);
    box-shadow: inset 0 1px 2px rgba(0, 0, 0, 0.4);
  }
  .lang-btn {
    height: 24px;
    min-width: 28px;
    padding: 0 8px;
    border-radius: 999px;
    border: 1px solid transparent;
    background: transparent;
    color: var(--ink-muted);
    font-family: var(--font-mono);
    font-size: 11px;
    font-weight: 650;
    cursor: pointer;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    transition: background-color 120ms, color 120ms, border-color 120ms;
  }
  .lang-btn:hover { color: var(--ink-primary); }
  .lang-btn.active {
    background: var(--accent-soft);
    border-color: var(--accent-border);
    color: #7dd3fc;
    box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.12);
  }
  .icon {
    width: 54px;
    height: 54px;
    border-radius: 15px;
    background: var(--danger-soft);
    border: 1px solid var(--danger-border);
    box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.10), 0 10px 24px -8px rgba(244, 63, 94, 0.35);
    color: var(--danger);
    display: inline-flex;
    align-items: center;
    justify-content: center;
    margin-bottom: 16px;
  }
  .eyebrow {
    font-family: var(--font-mono);
    font-size: 10.5px;
    font-weight: 600;
    letter-spacing: 0.12em;
    text-transform: uppercase;
    color: var(--danger);
    margin-bottom: 8px;
  }
  h1 {
    margin: 0 0 12px;
    font-size: 20px;
    font-weight: 650;
    letter-spacing: -0.02em;
  }
  .reason-well {
    margin: 0;
    padding: 12px 14px;
    border-radius: 12px;
    background: var(--bg-inset);
    border: 1px solid rgba(251, 113, 133, 0.18);
    font-size: 13px;
    line-height: 1.65;
    color: var(--ink-secondary);
  }
  .tip {
    margin-top: 16px;
    font-size: 12px;
    line-height: 1.55;
    color: var(--ink-muted);
  }
</style>
</head>
<body>
  <div class="card">
    <div class="card-top">
      ${renderLangSwitchHtml(lang)}
    </div>
    <div class="icon">
      <svg width="24" height="24" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="10"/><path d="m15 9-6 6"/><path d="m9 9 6 6"/></svg>
    </div>
    <div class="eyebrow">SESSION ENDED</div>
    <h1 id="closed-heading">${escapeHtml(copy.heading)}</h1>
    <p id="closed-reason" class="reason-well">${safeReason}</p>
    <div id="closed-tip" class="tip">${escapeHtml(copy.tip)}</div>
  </div>
<script>
(function() {
  const COPY = ${copyJson};
  const HTML_LANG = { ja: 'ja', en: 'en', zh: 'zh-CN' };
  const SSR_LANG = ${ssrLangJson};
  const EXPLICIT_SSR = ${explicitSsr ? "true" : "false"};
  const REASON_KEY = ${reasonKeyJson};
  const CUSTOM_REASON = ${customReasonJson};

  function normLang(v) {
    if (typeof v !== 'string') return null;
    const s = v.trim().toLowerCase();
    if (!s) return null;
    if (s === 'ja' || s === 'jp' || s.startsWith('ja-') || s.startsWith('ja_')) return 'ja';
    if (s === 'zh' || s.startsWith('zh-') || s.startsWith('zh_')) return 'zh';
    if (s === 'en' || s.startsWith('en-') || s.startsWith('en_')) return 'en';
    return null;
  }

  function detectLang() {
    try {
      const q = normLang(new URLSearchParams(location.search).get('lang'));
      if (q) return q;
    } catch (_) {}
    try {
      const saved = normLang(localStorage.getItem('raja_viewer_lang'));
      if (saved) return saved;
    } catch (_) {}
    if (EXPLICIT_SSR && COPY[SSR_LANG]) return SSR_LANG;
    const nav = normLang((navigator.languages && navigator.languages[0]) || navigator.language || '');
    return nav || 'en';
  }

  function applyLang(next, persist) {
    const lang = COPY[next] ? next : 'en';
    const c = COPY[lang];
    document.documentElement.lang = HTML_LANG[lang] || 'en';
    document.title = c.title;
    document.getElementById('closed-heading').textContent = c.heading;
    document.getElementById('closed-reason').textContent =
      (REASON_KEY && c.reasons[REASON_KEY]) ? c.reasons[REASON_KEY] : (CUSTOM_REASON || c.reasons.session_ended);
    document.getElementById('closed-tip').textContent = c.tip;
    document.querySelectorAll('#lang-switch [data-lang]').forEach(btn => {
      btn.classList.toggle('active', btn.getAttribute('data-lang') === lang);
    });
    if (persist) {
      try { localStorage.setItem('raja_viewer_lang', lang); } catch (_) {}
      try {
        const u = new URL(location.href);
        if (u.searchParams.has('lang')) {
          u.searchParams.set('lang', lang);
          history.replaceState(null, '', u.toString());
        }
      } catch (_) {}
    }
  }

  document.getElementById('lang-switch').addEventListener('click', e => {
    const btn = e.target.closest('[data-lang]');
    if (!btn) return;
    applyLang(btn.getAttribute('data-lang'), true);
  });

  applyLang(detectLang(), false);
})();
</script>
</body>
</html>`;
}

export function renderViewerHtml(slug: string, initialState: unknown = null, lang: Lang = "en"): string {
  const safeSlugJson = safeJson(slug);
  const safeInitJson = initialState ? safeJson(initialState) : "null";
  const d = VIEWER_SSR_DEFAULTS[lang] ?? VIEWER_SSR_DEFAULTS.en;
  const htmlLang = HTML_LANG_MAP[lang] ?? "en";
  return `<!DOCTYPE html>
<html lang="${htmlLang}">
<head>
<meta charset="utf-8" />
<meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,viewport-fit=cover" />
<meta name="theme-color" content="#080a0f" />
<title>${escapeHtml(d.title)}</title>
<style>
  :root {
    /* Surface Elevation Ladder (Obsidian Graphite) */
    --bg-canvas: #080a0f;
    --bg-inset: #0b0e14;
    --bg-surface-1: #10141c;
    --bg-surface-2: #161b26;
    --bg-surface-3: #1e2533;
    --bg-glass: rgba(11, 14, 20, 0.84);

    /* Hairlines, Specular Rim Light & Depth */
    --border-subtle: rgba(255, 255, 255, 0.055);
    --border-hairline: rgba(255, 255, 255, 0.088);
    --border-strong: rgba(255, 255, 255, 0.16);
    --sheen-top: inset 0 1px 0 rgba(255, 255, 255, 0.06);
    --sheen-btn: inset 0 1px 0 rgba(255, 255, 255, 0.24);
    --shadow-card: 0 1px 2px rgba(0, 0, 0, 0.42), 0 14px 32px -16px rgba(0, 0, 0, 0.65);
    --shadow-sheet: 0 28px 70px -12px rgba(0, 0, 0, 0.85), 0 0 0 1px rgba(255, 255, 255, 0.09);

    /* Ink Hierarchy */
    --ink-primary: #eef2f8;
    --ink-secondary: #9aa6bc;
    --ink-muted: #66738a;
    --ink-faint: #465166;

    /* Signature Studio Accent (IIDX Scratch Ice-Cyan / Precision Azure) */
    --accent: #38bdf8;
    --accent-soft: rgba(56, 189, 248, 0.13);
    --accent-border: rgba(56, 189, 248, 0.36);
    --accent-ring: 0 0 0 3px rgba(56, 189, 248, 0.16);
    --accent-btn-bg: linear-gradient(180deg, #1b8ae8 0%, #0d69bd 100%);
    --accent-btn-hover: linear-gradient(180deg, #2798f6 0%, #1376d0 100%);
    --accent-btn-border: rgba(125, 211, 252, 0.40);

    /* Disciplined Semantic Signals */
    --ok: #34d399;
    --ok-soft: rgba(52, 211, 153, 0.12);
    --ok-border: rgba(52, 211, 153, 0.30);

    --warn: #fbbf24;
    --warn-soft: rgba(251, 191, 36, 0.13);
    --warn-border: rgba(251, 191, 36, 0.32);

    --danger: #fb7185;
    --danger-solid: #e11d48;
    --danger-soft: rgba(244, 63, 94, 0.13);
    --danger-border: rgba(251, 113, 133, 0.34);

    /* Typography */
    --font-sans: ${FONT_SANS_STACK};
    --font-mono: ${FONT_MONO_STACK};

    /* Radius & Motion Physics */
    --r-xs: 6px;
    --r-sm: 9px;
    --r-md: 12px;
    --r-lg: 16px;
    --r-xl: 20px;
    --ease-out: cubic-bezier(0.22, 1, 0.36, 1);
    --dur-fast: 120ms;
    --dur-med: 180ms;
  }
  html[lang="ja"] {
    --font-sans: "SF Pro Display", "Segoe UI Variable Display", "Yu Gothic UI", "Hiragino Kaku Gothic ProN", "Hiragino Sans", "Meiryo", "Noto Sans CJK JP", "Segoe UI", system-ui, sans-serif;
  }
  html[lang="zh-CN"] {
    --font-sans: "SF Pro Display", "Segoe UI Variable Display", "PingFang SC", "Hiragino Sans GB", "Noto Sans CJK SC", "Microsoft YaHei UI", "Microsoft YaHei", "Segoe UI", system-ui, sans-serif;
  }

  *, *::before, *::after { box-sizing: border-box; }
  html, body { margin: 0; padding: 0; max-width: 100%; overflow-x: clip; }
  body {
    font-family: var(--font-sans);
    background-color: var(--bg-canvas);
    background-image:
      radial-gradient(ellipse 75% 420px at 50% -110px, rgba(56, 189, 248, 0.09), transparent 72%),
      radial-gradient(ellipse 40% 260px at 88% -40px, rgba(244, 63, 94, 0.045), transparent 70%);
    background-attachment: fixed;
    color: var(--ink-primary);
    min-height: 100vh;
    -webkit-font-smoothing: antialiased;
    text-rendering: optimizeLegibility;
    font-size: 14px;
    line-height: 1.45;
  }
  button, input, select { font-family: inherit; color: inherit; }
  button { cursor: pointer; -webkit-tap-highlight-color: transparent; }
  .hidden { display: none !important; }
  .tabular-nums { font-variant-numeric: tabular-nums; }
  .truncate { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .mono { font-family: var(--font-mono); }
  .eyebrow {
    font-family: var(--font-mono);
    font-size: 10px;
    font-weight: 600;
    letter-spacing: 0.09em;
    text-transform: uppercase;
    color: var(--ink-muted);
    line-height: 1.2;
  }
  .no-scrollbar { -ms-overflow-style: none; scrollbar-width: none; }
  .no-scrollbar::-webkit-scrollbar { display: none; }
  .custom-scroll::-webkit-scrollbar { width: 5px; height: 5px; }
  .custom-scroll::-webkit-scrollbar-track { background: transparent; }
  .custom-scroll::-webkit-scrollbar-thumb { background: rgba(154, 166, 188, 0.22); border-radius: 999px; }
  .custom-scroll::-webkit-scrollbar-thumb:hover { background: rgba(154, 166, 188, 0.38); }

  /* Sticky frosted studio topbar */
  .topbar {
    position: sticky; top: 0; z-index: 30;
    background: var(--bg-glass);
    backdrop-filter: blur(18px) saturate(145%);
    -webkit-backdrop-filter: blur(18px) saturate(145%);
    border-bottom: 1px solid var(--border-hairline);
  }
  .topbar-inner {
    max-width: 1180px; margin: 0 auto; padding: 0 24px; height: 62px;
    display: flex; align-items: center; justify-content: space-between; gap: 14px;
  }
  .brand { display: flex; align-items: center; gap: 12px; min-width: 0; }
  .brand-avatar {
    position: relative; width: 38px; height: 38px; border-radius: 11px; flex-shrink: 0;
    background: linear-gradient(145deg, #1b8ae8 0%, #0b4f8c 100%);
    border: 1px solid rgba(125, 211, 252, 0.36);
    box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.26), 0 6px 16px -6px rgba(14, 165, 233, 0.55);
    color: #fff; font-family: var(--font-mono); font-weight: 700; font-size: 13px;
    display: flex; align-items: center; justify-content: center; letter-spacing: 0.03em;
  }
  .live-dot {
    position: absolute; right: -3px; bottom: -3px; width: 11px; height: 11px;
    border-radius: 999px; border: 2px solid var(--bg-surface-1); background: var(--ok);
    box-shadow: 0 0 8px rgba(52, 211, 153, 0.65);
  }
  .live-dot.closed {
    background: var(--danger);
    box-shadow: 0 0 8px rgba(251, 113, 133, 0.55);
  }
  .brand-text { min-width: 0; }
  .brand-title-row { display: flex; align-items: center; gap: 7px; min-width: 0; }
  .brand-title { margin: 0; font-size: 15.5px; font-weight: 650; letter-spacing: -0.015em; color: var(--ink-primary); }
  .status-chip {
    display: inline-flex; align-items: center; gap: 5px; height: 22px; padding: 0 9px;
    border-radius: 999px; font-size: 11px; font-weight: 600; flex-shrink: 0;
    background: var(--ok-soft); border: 1px solid var(--ok-border); color: var(--ok);
    white-space: nowrap;
  }
  .status-chip.closed {
    background: var(--danger-soft); border-color: var(--danger-border); color: var(--danger);
  }
  .status-chip.intake {
    font-family: var(--font-mono);
    background: var(--accent-soft); border-color: var(--accent-border); color: #7dd3fc;
  }
  .status-chip.warn {
    font-family: var(--font-mono);
    background: var(--warn-soft); border-color: var(--warn-border); color: var(--warn);
  }
  .brand-sub { margin: 2px 0 0; font-size: 12px; color: var(--ink-secondary); }

  /* Mobile Live Room Ribbon (always visible on phones <= 767px) */
  .mob-status-ribbon {
    display: none;
    align-items: center;
    justify-content: space-between;
    gap: 8px;
    padding: 0 14px;
    height: 32px;
    border-top: 1px solid var(--border-subtle);
    background: rgba(8, 10, 15, 0.72);
    font-size: 11.5px;
  }
  .mob-ribbon-left {
    display: inline-flex; align-items: center; gap: 6px; min-width: 0; font-weight: 600;
  }
  .mob-ribbon-dot {
    width: 7px; height: 7px; border-radius: 999px; flex-shrink: 0;
    background: var(--ok); box-shadow: 0 0 8px rgba(52, 211, 153, 0.7);
  }
  .mob-ribbon-dot.closed {
    background: var(--danger); box-shadow: 0 0 8px rgba(251, 113, 133, 0.6);
  }
  .mob-ribbon-right {
    display: inline-flex; align-items: center; gap: 6px; flex-shrink: 0; min-width: 0;
  }
  .mob-ribbon-pill {
    display: inline-flex; align-items: center; height: 20px; padding: 0 8px; border-radius: 999px;
    font-family: var(--font-mono); font-size: 11px; font-weight: 600;
    background: var(--accent-soft); border: 1px solid var(--accent-border); color: #7dd3fc;
    white-space: nowrap;
  }
  .mob-ribbon-pill.warn {
    background: var(--warn-soft); border-color: var(--warn-border); color: var(--warn);
  }
  .mob-ribbon-mode {
    font-family: var(--font-mono); font-size: 11px; color: var(--ink-muted); white-space: nowrap;
  }

  /* Recessed pill search */
  .desk-search { flex: 1; max-width: 400px; margin: 0 6px; }
  .search-wrap { position: relative; width: 100%; }
  .search-icon {
    position: absolute; left: 13px; top: 50%; transform: translateY(-50%);
    color: var(--ink-muted); pointer-events: none; display: inline-flex;
  }
  .search-input {
    width: 100%; height: 36px; padding: 0 64px 0 36px; border-radius: 999px;
    border: 1px solid var(--border-hairline); background: var(--bg-inset); color: var(--ink-primary);
    font-size: 12.5px; outline: none;
    transition: border-color var(--dur-fast) var(--ease-out), box-shadow var(--dur-fast) var(--ease-out), background-color var(--dur-fast) var(--ease-out);
  }
  .search-input:focus { border-color: var(--accent-border); box-shadow: var(--accent-ring); background: #0d1119; }
  .search-input::placeholder { color: var(--ink-muted); }
  .search-clear {
    position: absolute; right: 7px; top: 50%; transform: translateY(-50%);
    font-size: 11px; font-weight: 600; color: var(--ink-secondary);
    background: var(--bg-surface-2); border: 1px solid var(--border-hairline);
    border-radius: 999px; padding: 2px 9px;
    transition: color var(--dur-fast), background-color var(--dur-fast), border-color var(--dur-fast);
  }
  .search-clear:hover { color: var(--ink-primary); background: var(--bg-surface-3); border-color: var(--border-strong); }

  .top-actions { display: flex; align-items: center; gap: 8px; flex-shrink: 0; }
  .lang-switch {
    display: inline-flex; align-items: center; gap: 2px;
    padding: 2px; height: 36px; border-radius: 999px;
    background: var(--bg-inset); border: 1px solid var(--border-hairline);
    box-shadow: inset 0 1px 2px rgba(0, 0, 0, 0.42);
    flex-shrink: 0;
  }
  .lang-btn {
    height: 30px; min-width: 30px; padding: 0 8px; border-radius: 999px;
    border: 1px solid transparent; background: transparent; color: var(--ink-muted);
    font-family: var(--font-mono); font-size: 11px; font-weight: 650; letter-spacing: 0.02em;
    display: inline-flex; align-items: center; justify-content: center;
    transition: background-color var(--dur-fast), color var(--dur-fast), border-color var(--dur-fast);
  }
  .lang-btn:hover { color: var(--ink-primary); }
  .lang-btn.active {
    background: var(--accent-soft); border-color: var(--accent-border); color: #7dd3fc;
    box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.12);
  }
  .btn-outline-pill {
    height: 36px; padding: 0 13px; border-radius: 999px;
    border: 1px solid var(--border-hairline); background: var(--bg-surface-1);
    box-shadow: var(--sheen-top);
    color: var(--ink-primary); font-size: 12.5px; font-weight: 550;
    display: inline-flex; align-items: center; gap: 6px; white-space: nowrap;
    transition: background-color var(--dur-fast), border-color var(--dur-fast), color var(--dur-fast);
  }
  .btn-outline-pill:hover { background: var(--bg-surface-2); border-color: var(--border-strong); }
  .nick-pill {
    max-width: 176px;
    padding: 0 11px 0 10px;
    gap: 6px;
  }
  .nick-pill-icon { display: inline-flex; color: #7dd3fc; flex-shrink: 0; }
  .nick-pill-name { max-width: 112px; }
  .nick-pill-edit { display: inline-flex; color: var(--ink-muted); flex-shrink: 0; transition: color var(--dur-fast); }
  .nick-pill:hover .nick-pill-edit { color: #7dd3fc; }
  .nick-pill.unconfirmed {
    border-color: var(--accent-border);
    background: var(--accent-soft);
  }
  .mob-nick-btn {
    display: inline-flex; align-items: center; gap: 4px;
    height: 22px; max-width: 136px; padding: 0 7px; border-radius: 999px;
    border: 1px solid var(--border-hairline); background: var(--bg-surface-1);
    color: var(--ink-primary); font-size: 11px; font-weight: 550;
    flex-shrink: 1; min-width: 0;
    transition: background-color var(--dur-fast), border-color var(--dur-fast), color var(--dur-fast);
  }
  .mob-nick-btn:hover, .mob-nick-btn:active {
    background: var(--accent-soft); border-color: var(--accent-border); color: #7dd3fc;
  }
  .mob-nick-btn.unconfirmed {
    border-color: var(--accent-border); background: var(--accent-soft); color: #7dd3fc;
  }
  .mob-nick-icon { display: inline-flex; color: #7dd3fc; flex-shrink: 0; }
  .mob-nick-name { max-width: 84px; }
  .mob-nick-edit { display: inline-flex; color: #7dd3fc; opacity: 0.85; flex-shrink: 0; }
  .mob-nick-btn svg { width: 11px; height: 11px; }

  /* Main layout */
  .page { max-width: 1180px; margin: 0 auto; padding: 20px 24px 48px; }
  .workspace {
    display: grid;
    grid-template-columns: minmax(0, 1fr) 342px;
    gap: 22px;
    align-items: start;
  }
  .col-browse { min-width: 0; display: flex; flex-direction: column; gap: 16px; }
  .col-queue { min-width: 0; display: flex; flex-direction: column; gap: 16px; position: sticky; top: 80px; }

  .mob-search { display: none; }

  /* Machined Obsidian Cards */
  .card {
    background: var(--bg-surface-1);
    border: 1px solid var(--border-hairline);
    border-radius: var(--r-lg);
    overflow: hidden;
    box-shadow: var(--sheen-top), var(--shadow-card);
  }
  .card-pad { padding: 15px 16px; }
  .card-head {
    padding: 12px 16px; border-bottom: 1px solid var(--border-subtle);
    display: flex; align-items: center; justify-content: space-between; gap: 10px;
  }
  .card-head-stack { display: flex; flex-direction: column; gap: 2px; min-width: 0; }
  .card-head-title { display: flex; align-items: center; gap: 8px; font-size: 13.5px; font-weight: 600; letter-spacing: -0.01em; }
  .card-head-sub {
    display: inline-flex; align-items: center; gap: 5px;
    font-size: 11.5px; color: var(--ink-muted); flex-shrink: 0;
  }
  .live-mini-dot {
    width: 6px; height: 6px; border-radius: 999px; background: var(--ok);
    box-shadow: 0 0 6px rgba(52, 211, 153, 0.7);
  }

  /* Tactile Table Deck horizontal carousel */
  .shelf-section { display: flex; flex-direction: column; gap: 9px; min-width: 0; transition: opacity var(--dur-med) var(--ease-out); }
  .shelf-header { display: flex; align-items: flex-end; justify-content: space-between; gap: 10px; }
  .shelf-header-left { display: flex; flex-direction: column; gap: 3px; min-width: 0; }
  .shelf-title-line { display: flex; align-items: baseline; gap: 9px; min-width: 0; }
  .shelf-title { margin: 0; font-size: 15.5px; font-weight: 650; letter-spacing: -0.015em; flex-shrink: 0; }
  .shelf-hint { font-size: 12px; color: var(--ink-muted); }
  .shelf-nav { display: flex; align-items: center; gap: 6px; flex-shrink: 0; }
  .shelf-nav-label { font-size: 11.5px; color: var(--ink-muted); margin-right: 4px; }
  .circle-btn {
    width: 28px; height: 28px; border-radius: 999px;
    border: 1px solid var(--border-hairline); background: var(--bg-surface-1); color: var(--ink-primary);
    box-shadow: var(--sheen-top);
    display: inline-flex; align-items: center; justify-content: center;
    transition: background-color var(--dur-fast), border-color var(--dur-fast), opacity var(--dur-fast);
  }
  .circle-btn:hover:not(:disabled) { background: var(--bg-surface-2); border-color: var(--border-strong); }
  .circle-btn:disabled { opacity: 0.30; cursor: default; }

  .shelf-viewport { position: relative; min-width: 0; }
  .edge-fade-l, .edge-fade-r {
    pointer-events: none; position: absolute; top: 0; bottom: 0; z-index: 10;
    transition: opacity var(--dur-med) var(--ease-out); opacity: 0;
  }
  .edge-fade-l { left: 0; width: 34px; background: linear-gradient(to right, var(--bg-canvas), transparent); }
  .edge-fade-r { right: 0; width: 44px; background: linear-gradient(to left, var(--bg-canvas), transparent); }

  .table-shelf {
    display: flex; flex-wrap: nowrap; gap: 10px; overflow-x: auto; padding: 3px 1px 5px;
    user-select: none; cursor: grab; -webkit-overflow-scrolling: touch;
  }
  .table-shelf:active { cursor: grabbing; }
  .table-tile {
    position: relative; overflow: hidden;
    flex-shrink: 0; width: 156px; text-align: left;
    border-radius: 14px; border: 1px solid var(--border-hairline);
    background: radial-gradient(circle at 14% 0%, var(--tile-glow, rgba(56, 189, 248, 0.16)), transparent 68%), var(--bg-surface-1);
    box-shadow: var(--sheen-top), 0 6px 18px -12px rgba(0, 0, 0, 0.7);
    padding: 12px 13px 13px;
    transition: background-color var(--dur-fast) var(--ease-out), border-color var(--dur-fast) var(--ease-out), box-shadow var(--dur-fast) var(--ease-out), opacity var(--dur-fast);
  }
  .table-tile:hover {
    background: radial-gradient(circle at 14% 0%, var(--tile-glow, rgba(56, 189, 248, 0.20)), transparent 68%), var(--bg-surface-2);
    border-color: var(--border-strong);
  }
  .table-tile.active {
    background: radial-gradient(circle at 14% 0%, var(--tile-glow, rgba(56, 189, 248, 0.22)), transparent 72%), var(--bg-surface-2);
    border-color: var(--accent-border);
    box-shadow: inset 0 1px 0 rgba(125, 211, 252, 0.22), 0 10px 26px -12px rgba(56, 189, 248, 0.42);
  }
  .table-tile.active::after {
    content: "";
    position: absolute;
    left: 14px; right: 14px; bottom: 0; height: 2.5px;
    border-radius: 999px 999px 0 0;
    background: var(--accent);
    box-shadow: 0 0 12px rgba(56, 189, 248, 0.85);
  }
  .table-tile.disabled { opacity: 0.54; }
  .table-tile.disabled:hover { opacity: 0.72; }
  .tile-top { display: flex; align-items: center; justify-content: space-between; gap: 8px; margin-bottom: 10px; }
  .tile-emblem {
    width: 34px; height: 34px; border-radius: 9px;
    border: 1px solid transparent;
    box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.08);
    display: inline-flex; align-items: center; justify-content: center;
    font-family: var(--font-mono);
    font-size: 11px; font-weight: 700; flex-shrink: 0; overflow: hidden; padding: 0 3px;
    letter-spacing: -0.02em;
  }
  .tile-dot {
    width: 7px; height: 7px; border-radius: 999px;
    background: var(--accent); box-shadow: 0 0 9px rgba(56, 189, 248, 0.85);
    flex-shrink: 0;
  }
  .tile-lock {
    display: inline-flex; align-items: center; justify-content: center;
    width: 20px; height: 20px; border-radius: 6px;
    background: rgba(8, 10, 15, 0.55); border: 1px solid var(--border-subtle);
    color: var(--ink-muted); flex-shrink: 0;
  }
  .tile-name { font-size: 12.5px; font-weight: 600; color: var(--ink-primary); letter-spacing: -0.01em; }
  .tile-sub { font-family: var(--font-mono); font-size: 11px; color: var(--ink-secondary); margin-top: 3px; }
  .tile-sub.locked { font-family: var(--font-sans); color: var(--danger); }

  /* Machined Pointer-Draggable Scrubber */
  .shelf-track {
    height: 20px; width: 100%; display: flex; align-items: center;
    cursor: pointer; position: relative; touch-action: none; user-select: none;
  }
  .shelf-track-rail {
    height: 8px; width: 100%; border-radius: 999px;
    background: var(--bg-inset);
    border: 1px solid var(--border-subtle);
    box-shadow: inset 0 1px 2px rgba(0, 0, 0, 0.55);
    overflow: hidden; position: relative;
  }
  .shelf-thumb {
    height: 100%; border-radius: 999px;
    background: rgba(154, 166, 188, 0.38);
    box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.16);
    transition: background-color var(--dur-fast) var(--ease-out), box-shadow var(--dur-fast) var(--ease-out);
    cursor: grab;
  }
  .shelf-track:hover .shelf-thumb { background: rgba(186, 198, 218, 0.62); }
  .shelf-track.dragging .shelf-thumb {
    background: var(--accent);
    box-shadow: 0 0 12px rgba(56, 189, 248, 0.58);
    cursor: grabbing;
  }

  /* Level pills & controls */
  .controls-group { display: flex; flex-direction: column; gap: 10px; min-width: 0; }
  .level-pills-wrap { position: relative; min-width: 0; }
  .level-pills {
    display: flex; flex-wrap: nowrap; align-items: center; gap: 6px;
    overflow-x: auto; padding: 2px 0; user-select: none; cursor: grab; -webkit-overflow-scrolling: touch;
  }
  .level-pills:active { cursor: grabbing; }
  .lvl-pill {
    height: 32px; padding: 0 13px; border-radius: 999px;
    font-family: var(--font-mono); font-size: 12px; font-weight: 600;
    white-space: nowrap; flex-shrink: 0; display: inline-flex; align-items: center; gap: 5px;
    border: 1px solid var(--border-hairline); background: var(--bg-surface-1); color: var(--ink-secondary);
    transition: background-color var(--dur-fast), border-color var(--dur-fast), color var(--dur-fast);
  }
  .lvl-pill:hover { background: var(--bg-surface-2); border-color: var(--border-strong); color: var(--ink-primary); }
  .lvl-pill.active {
    background: #eef2f8; color: #080a0f; border-color: #eef2f8; font-weight: 700;
    box-shadow: 0 4px 14px rgba(238, 242, 248, 0.18);
  }
  .lvl-pill.locked { opacity: 0.46; background: var(--bg-inset); color: var(--ink-muted); }

  .filter-bar { display: flex; align-items: center; justify-content: space-between; gap: 12px; }
  .toggle-label {
    display: inline-flex; align-items: center; gap: 8px; font-size: 12.5px; color: var(--ink-secondary);
    cursor: pointer; user-select: none;
  }
  .pill-switch {
    position: relative; display: inline-flex; align-items: center; width: 38px; height: 21px;
    border-radius: 999px; border: 1px solid var(--border-hairline); background: var(--bg-inset); padding: 0;
    transition: background-color 160ms var(--ease-out), border-color 160ms var(--ease-out); flex-shrink: 0;
  }
  .pill-switch[data-on="true"] {
    background: var(--accent-btn-bg); border-color: var(--accent-btn-border);
    box-shadow: 0 0 12px -2px rgba(56, 189, 248, 0.55);
  }
  .pill-switch .knob {
    display: inline-block; width: 15px; height: 15px; border-radius: 999px;
    background: var(--ink-muted); transform: translateX(2px);
    transition: transform 160ms var(--ease-out), background-color 160ms;
  }
  .pill-switch[data-on="true"] .knob { transform: translateX(19px); background: #ffffff; }

  .sort-select {
    height: 32px; padding: 0 30px 0 12px; border-radius: 999px;
    border: 1px solid var(--border-hairline); background-color: var(--bg-surface-1); color: var(--ink-primary);
    background-image: url("data:image/svg+xml,%3Csvg xmlns='http://www.w3.org/2000/svg' width='12' height='12' viewBox='0 0 24 24' fill='none' stroke='%239aa6bc' stroke-width='2.2' stroke-linecap='round' stroke-linejoin='round'%3E%3Cpath d='m6 9 6 6 6-6'/%3E%3C/svg%3E");
    background-repeat: no-repeat; background-position: right 11px center;
    -webkit-appearance: none; appearance: none;
    font-size: 12px; font-weight: 500; outline: none; cursor: pointer;
    transition: border-color var(--dur-fast), background-color var(--dur-fast);
  }
  .sort-select:hover { border-color: var(--border-strong); background-color: var(--bg-surface-2); }
  .sort-select:focus { border-color: var(--accent-border); box-shadow: var(--accent-ring); }
  .sort-select option { background: #10141c; color: #eef2f8; }

  .notice-banner {
    border-radius: var(--r-md); border: 1px solid var(--danger-border);
    background: var(--danger-soft); color: #fecdd3;
    padding: 10px 14px; font-size: 12.5px; display: flex; align-items: center; gap: 9px;
  }
  .notice-banner.warn {
    border-color: var(--warn-border); background: var(--warn-soft); color: #fde68a;
  }

  /* Editorial tracklist with 3px Clear Lamp scanlines */
  .tracklist-head {
    padding: 11px 16px; border-bottom: 1px solid var(--border-subtle);
    display: flex; align-items: center; justify-content: space-between; gap: 10px;
    background: rgba(255, 255, 255, 0.015);
  }
  .tracklist-heading { font-size: 13px; font-weight: 600; color: var(--ink-primary); letter-spacing: -0.01em; }
  .tracklist-count {
    font-family: var(--font-mono); font-size: 11.5px; font-weight: 600;
    color: var(--ink-muted); padding: 2px 8px; border-radius: 999px;
    background: var(--bg-inset); border: 1px solid var(--border-subtle); flex-shrink: 0;
  }
  .track-row {
    position: relative;
    padding: 12px 16px 12px 18px; display: flex; align-items: center; gap: 13px;
    border-top: 1px solid var(--border-subtle);
    transition: background-color var(--dur-fast) var(--ease-out);
  }
  .track-row:first-child { border-top: none; }
  .track-row.ok:hover { background: rgba(255, 255, 255, 0.026); }
  .track-row.dim { opacity: 0.60; }
  .row-lamp {
    position: absolute; left: 0; top: 8px; bottom: 8px; width: 3px;
    border-radius: 0 3px 3px 0; pointer-events: none;
  }
  .track-swatch {
    width: 42px; height: 42px; border-radius: 10px; flex-shrink: 0;
    border: 1px solid transparent;
    box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.08);
    display: flex; align-items: center; justify-content: center;
    font-family: var(--font-mono); font-variant-numeric: tabular-nums;
    font-size: 11.5px; font-weight: 700; text-align: center; padding: 0 3px;
    overflow: hidden; white-space: nowrap; text-overflow: ellipsis;
  }
  .track-main { flex: 1; min-width: 0; }
  .track-title-row { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; min-width: 0; }
  .track-title { font-size: 14px; font-weight: 550; color: var(--ink-primary); letter-spacing: -0.005em; max-width: 100%; }
  .feat-tag {
    padding: 1px 6px; border-radius: 5px;
    font-family: var(--font-mono); font-size: 10.5px; font-weight: 600;
    border: 1px solid var(--border-hairline); background: var(--bg-surface-2); color: var(--ink-secondary);
    flex-shrink: 0; line-height: 1.45;
  }
  .feat-tag.feat-ln { background: rgba(45, 212, 191, 0.13); border-color: rgba(45, 212, 191, 0.34); color: #5eead4; }
  .feat-tag.feat-mine { background: rgba(251, 113, 133, 0.13); border-color: rgba(251, 113, 133, 0.34); color: #fda4af; }
  .feat-tag.feat-soflan { background: rgba(251, 191, 36, 0.13); border-color: rgba(251, 191, 36, 0.32); color: #fcd34d; }
  .feat-tag.feat-judge { background: rgba(167, 139, 250, 0.13); border-color: rgba(167, 139, 250, 0.34); color: #c4b5fd; }
  .feat-tag.feat-mode { background: rgba(56, 189, 248, 0.13); border-color: rgba(56, 189, 248, 0.34); color: #7dd3fc; }

  .track-meta {
    margin-top: 3px; font-size: 12px; color: var(--ink-secondary);
    display: flex; flex-wrap: wrap; align-items: center; gap: 3px 7px;
  }
  .track-meta .meta-sep { color: var(--ink-faint); }
  .track-meta .meta-stat { font-family: var(--font-mono); font-size: 11.5px; color: var(--ink-secondary); }
  .track-artist { max-width: 195px; color: var(--ink-secondary); }
  .clear-inline {
    display: inline-flex; align-items: center; gap: 5px;
    font-family: var(--font-mono); font-size: 11.5px; font-weight: 600;
  }
  .clear-dot { width: 6px; height: 6px; border-radius: 999px; flex-shrink: 0; }
  .track-reason { margin-top: 4px; font-size: 11.5px; color: var(--danger); }

  .btn-req {
    height: 34px; padding: 0 15px; border-radius: 999px;
    border: 1px solid var(--accent-btn-border);
    background: var(--accent-btn-bg);
    box-shadow: var(--sheen-btn), 0 4px 14px -4px rgba(14, 165, 233, 0.48);
    color: #ffffff; font-size: 12.5px; font-weight: 600;
    display: inline-flex; align-items: center; gap: 4px; flex-shrink: 0; white-space: nowrap;
    transition: filter var(--dur-fast) var(--ease-out), transform 100ms var(--ease-out), background var(--dur-fast);
  }
  .btn-req:hover { background: var(--accent-btn-hover); }
  .btn-req:active { transform: translateY(0.5px) scale(0.985); }
  .chip-queued {
    height: 30px; padding: 0 12px; border-radius: 999px;
    background: var(--accent-soft); border: 1px solid var(--accent-border);
    color: #7dd3fc; font-size: 11.5px; font-weight: 600;
    display: inline-flex; align-items: center; gap: 4px; flex-shrink: 0; white-space: nowrap;
  }
  .chip-locked {
    height: 30px; padding: 0 11px; border-radius: 999px;
    background: var(--bg-inset); border: 1px solid var(--border-subtle);
    color: var(--ink-muted); font-size: 11.5px; font-weight: 500;
    display: inline-flex; align-items: center; gap: 4px; flex-shrink: 0; white-space: nowrap;
  }
  .more-wrap { padding: 13px 16px; border-top: 1px solid var(--border-subtle); text-align: center; }
  .btn-more {
    height: 36px; padding: 0 22px; border-radius: 999px;
    border: 1px solid var(--border-hairline); background: var(--bg-surface-2);
    box-shadow: var(--sheen-top);
    color: var(--ink-primary); font-size: 12.5px; font-weight: 550;
    transition: border-color var(--dur-fast), background-color var(--dur-fast);
  }
  .btn-more:hover { border-color: var(--accent-border); background: var(--bg-surface-3); }
  .empty-state { padding: 44px 20px; text-align: center; }
  .empty-state-title { font-size: 14px; font-weight: 600; color: var(--ink-primary); }
  .empty-state-sub { margin-top: 6px; font-size: 12.5px; color: var(--ink-muted); }

  /* Right rail: Guest Pass, Play Queue, Recent Played */
  .guest-head {
    display: flex; align-items: center; justify-content: space-between; margin-bottom: 10px;
  }
  .guest-row { display: flex; align-items: center; justify-content: space-between; gap: 10px; }
  .guest-left { display: flex; align-items: center; gap: 11px; min-width: 0; }
  .guest-avatar {
    width: 38px; height: 38px; border-radius: 11px;
    background: linear-gradient(145deg, #1b2231 0%, #111620 100%);
    border: 1px solid var(--border-strong);
    box-shadow: var(--sheen-top);
    color: #7dd3fc; font-size: 12.5px; font-weight: 700;
    display: flex; align-items: center; justify-content: center; flex-shrink: 0;
  }
  .guest-name { font-size: 13.5px; font-weight: 600; color: var(--ink-primary); }
  .guest-quota-line {
    display: flex; align-items: center; gap: 8px; flex-wrap: wrap; margin-top: 3px;
  }
  .guest-quota { font-family: var(--font-mono); font-size: 11.5px; color: var(--ink-secondary); }
  .quota-dots { display: inline-flex; align-items: center; gap: 4px; }
  .q-dot {
    width: 7px; height: 7px; border-radius: 999px;
    background: var(--bg-inset); border: 1px solid var(--border-strong);
  }
  .q-dot.used {
    background: var(--accent); border-color: var(--accent);
    box-shadow: 0 0 8px rgba(56, 189, 248, 0.65);
  }
  .q-dot.full {
    background: var(--warn); border-color: var(--warn);
    box-shadow: 0 0 8px rgba(251, 191, 36, 0.55);
  }
  .link-btn {
    height: 26px; padding: 0 10px; border-radius: 999px;
    background: var(--bg-surface-2); border: 1px solid var(--border-hairline);
    color: #7dd3fc; font-size: 11.5px; font-weight: 600; flex-shrink: 0;
    transition: background-color var(--dur-fast), border-color var(--dur-fast);
  }
  .link-btn:hover { background: var(--accent-soft); border-color: var(--accent-border); }
  .rename-row { display: flex; align-items: center; gap: 6px; }
  .text-input {
    flex: 1; min-width: 0; height: 36px; padding: 0 11px; border-radius: var(--r-sm);
    border: 1px solid var(--border-hairline); background: var(--bg-inset); color: var(--ink-primary);
    font-size: 12.5px; outline: none;
    transition: border-color var(--dur-fast), box-shadow var(--dur-fast), background-color var(--dur-fast);
  }
  .text-input:focus { border-color: var(--accent-border); box-shadow: var(--accent-ring); background: #0d1119; }
  .text-input::placeholder { color: var(--ink-muted); }
  .btn-sm-primary {
    height: 36px; padding: 0 13px; border-radius: var(--r-sm);
    border: 1px solid var(--accent-btn-border); background: var(--accent-btn-bg);
    box-shadow: var(--sheen-btn);
    color: #fff; font-size: 12px; font-weight: 600; flex-shrink: 0;
  }
  .btn-sm-primary:hover { background: var(--accent-btn-hover); }
  .btn-sm-sec {
    height: 36px; padding: 0 11px; border-radius: var(--r-sm);
    border: 1px solid var(--border-hairline); background: var(--bg-surface-2);
    color: var(--ink-secondary); font-size: 12px; font-weight: 500; flex-shrink: 0;
  }
  .btn-sm-sec:hover { color: var(--ink-primary); border-color: var(--border-strong); }
  .cooldown-bar {
    margin-top: 11px; border-radius: var(--r-sm);
    background: var(--warn-soft); border: 1px solid var(--warn-border);
    padding: 7px 11px; font-family: var(--font-mono); font-size: 11.5px; color: var(--warn); font-weight: 600;
  }

  .count-pill {
    padding: 2px 9px; border-radius: 999px;
    font-family: var(--font-mono); font-size: 11.5px; font-weight: 700;
    background: var(--bg-inset); border: 1px solid var(--border-hairline); color: var(--ink-primary);
  }
  .queue-scroll { max-height: 360px; overflow-y: auto; }
  .history-scroll { max-height: 248px; overflow-y: auto; }
  .queue-item {
    position: relative;
    padding: 12px 15px 12px 16px; display: flex; align-items: flex-start; gap: 11px;
    border-top: 1px solid var(--border-subtle);
  }
  .queue-item:first-child { border-top: none; }
  .queue-item.is-first {
    background: linear-gradient(90deg, rgba(56, 189, 248, 0.085) 0%, transparent 65%);
  }
  .queue-item.is-first::before {
    content: "";
    position: absolute; left: 0; top: 8px; bottom: 8px; width: 3px;
    border-radius: 0 3px 3px 0; background: var(--accent);
    box-shadow: 0 0 10px rgba(56, 189, 248, 0.7);
  }
  .queue-num {
    width: 30px; height: 30px; border-radius: 8px; flex-shrink: 0; margin-top: 1px;
    border: 1px solid transparent; box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.08);
    display: flex; align-items: center; justify-content: center;
    font-family: var(--font-mono); font-variant-numeric: tabular-nums;
    font-size: 11.5px; font-weight: 700;
  }
  .queue-body { flex: 1; min-width: 0; }
  .queue-top { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
  .queue-title { font-size: 13px; font-weight: 600; color: var(--ink-primary); }
  .queue-lvl {
    font-family: var(--font-mono); font-size: 11px; font-weight: 600;
    color: var(--ink-secondary); flex-shrink: 0;
  }
  .queue-sub {
    margin-top: 4px; font-size: 11.5px; color: var(--ink-secondary);
    display: flex; align-items: center; justify-content: space-between; gap: 8px;
  }
  .queue-meta-left { display: inline-flex; align-items: center; gap: 5px; min-width: 0; }
  .next-badge {
    padding: 0 5px; height: 17px; border-radius: 4px;
    font-family: var(--font-mono); font-size: 9.5px; font-weight: 700; letter-spacing: 0.06em;
    background: var(--accent-soft); border: 1px solid var(--accent-border); color: #7dd3fc;
    display: inline-flex; align-items: center; flex-shrink: 0;
  }
  .me-badge {
    padding: 0 6px; height: 18px; border-radius: 5px;
    font-size: 11px; font-weight: 700;
    background: var(--accent-soft); border: 1px solid var(--accent-border); color: #7dd3fc;
    display: inline-flex; align-items: center; flex-shrink: 0;
  }
  .queue-note {
    margin-top: 7px; padding: 6px 10px; border-radius: 8px;
    background: var(--bg-inset);
    border: 1px solid var(--border-subtle);
    border-left: 2px solid var(--accent-border);
    font-size: 12px; color: var(--ink-primary); word-break: break-word;
  }
  .withdraw-btn {
    height: 24px; padding: 0 9px; border-radius: 999px;
    background: var(--danger-soft); border: 1px solid var(--danger-border);
    font-size: 11px; font-weight: 600; color: var(--danger); flex-shrink: 0;
    transition: background-color var(--dur-fast), border-color var(--dur-fast);
  }
  .withdraw-btn:hover { background: rgba(244, 63, 94, 0.24); border-color: rgba(251, 113, 133, 0.55); }

  .history-item {
    position: relative;
    padding: 10px 15px 10px 18px; display: flex; align-items: center; justify-content: space-between; gap: 10px;
    border-top: 1px solid var(--border-subtle); font-size: 12px;
  }
  .history-item:first-child { border-top: none; }
  .history-title { font-weight: 550; color: var(--ink-primary); }
  .history-sub { color: var(--ink-muted); margin-top: 2px; font-size: 11.5px; }
  .history-res { font-family: var(--font-mono); font-size: 11.5px; font-weight: 700; flex-shrink: 0; text-align: right; }

  /* Modals & Mobile Bottom Sheets */
  .modal-backdrop {
    position: fixed; inset: 0; z-index: 50;
    background: rgba(4, 6, 10, 0.70);
    backdrop-filter: blur(8px); -webkit-backdrop-filter: blur(8px);
    display: flex; align-items: center; justify-content: center; padding: 16px;
  }
  @keyframes sheetIn {
    from { opacity: 0; transform: translateY(8px) scale(0.97); }
    to { opacity: 1; transform: translateY(0) scale(1); }
  }
  @keyframes sheetUp {
    from { opacity: 0; transform: translateY(18px); }
    to { opacity: 1; transform: translateY(0); }
  }
  .modal-sheet {
    width: 100%; max-width: 444px;
    background: var(--bg-surface-1);
    border: 1px solid var(--border-hairline);
    border-radius: var(--r-xl);
    padding: 20px;
    box-shadow: var(--sheen-top), var(--shadow-sheet);
    display: flex; flex-direction: column; gap: 16px;
    animation: sheetIn var(--dur-med) var(--ease-out);
  }
  .modal-sheet.wide { max-width: 552px; padding: 0; gap: 0; overflow: hidden; }
  .sheet-handle {
    display: none;
    width: 38px; height: 4px; border-radius: 999px;
    background: rgba(255, 255, 255, 0.18);
    margin: -4px auto 4px;
  }
  .modal-sheet.wide .sheet-handle { margin: 10px auto 0; }
  .modal-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 12px; }
  .modal-head-bar {
    padding: 15px 20px; border-bottom: 1px solid var(--border-subtle);
    display: flex; align-items: center; justify-content: space-between; gap: 12px;
  }
  .modal-close {
    width: 30px; height: 30px; border-radius: 999px;
    border: 1px solid var(--border-hairline); background: var(--bg-surface-2);
    color: var(--ink-secondary); font-size: 12px;
    display: inline-flex; align-items: center; justify-content: center; flex-shrink: 0;
    transition: color var(--dur-fast), background-color var(--dur-fast), border-color var(--dur-fast);
  }
  .modal-close:hover { color: var(--ink-primary); background: var(--bg-surface-3); border-color: var(--border-strong); }
  .modal-stats {
    display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; text-align: center;
  }
  .stat-cell {
    background: var(--bg-inset); border: 1px solid var(--border-subtle);
    border-radius: 11px; padding: 9px 8px;
  }
  .stat-label { font-family: var(--font-mono); font-size: 10px; font-weight: 600; letter-spacing: 0.06em; color: var(--ink-muted); }
  .stat-val { font-family: var(--font-mono); font-size: 13px; font-weight: 700; color: var(--ink-primary); margin-top: 3px; }
  .preset-chips { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 9px; }
  .preset-chip {
    padding: 5px 11px; border-radius: 999px;
    border: 1px solid var(--border-hairline); background: var(--bg-surface-2);
    color: var(--ink-secondary); font-size: 12px; font-weight: 500;
    transition: border-color var(--dur-fast), color var(--dur-fast), background-color var(--dur-fast);
  }
  .preset-chip:hover { color: #7dd3fc; border-color: var(--accent-border); background: var(--accent-soft); }
  .modal-actions { display: flex; gap: 10px; padding-top: 2px; }
  .btn-cancel-pill {
    flex: 1; height: 42px; border-radius: 999px;
    border: 1px solid var(--border-hairline); background: var(--bg-surface-2);
    color: var(--ink-primary); font-size: 13px; font-weight: 550;
    transition: background-color var(--dur-fast), border-color var(--dur-fast);
  }
  .btn-cancel-pill:hover { background: var(--bg-surface-3); border-color: var(--border-strong); }
  .btn-submit-pill {
    flex: 2; height: 42px; border-radius: 999px;
    border: 1px solid var(--accent-btn-border); background: var(--accent-btn-bg);
    box-shadow: var(--sheen-btn), 0 6px 18px -4px rgba(14, 165, 233, 0.5);
    color: #fff; font-size: 13px; font-weight: 650;
    transition: filter var(--dur-fast), transform 100ms var(--ease-out);
  }
  .btn-submit-pill:hover { background: var(--accent-btn-hover); }
  .btn-submit-pill:active { transform: translateY(0.5px) scale(0.99); }
  .btn-submit-pill:disabled { opacity: 0.55; cursor: not-allowed; }
  .modal-backdrop.modal-top { z-index: 55; }
  .req-nick-row {
    display: flex; align-items: center; justify-content: space-between; gap: 10px;
    padding: 8px 10px 8px 12px; border-radius: 11px;
    background: var(--bg-inset); border: 1px solid var(--border-subtle);
  }
  .req-nick-left {
    display: flex; align-items: center; gap: 7px; min-width: 0; font-size: 12.5px;
  }
  .req-nick-label { color: var(--ink-muted); flex-shrink: 0; }
  .req-nick-val { color: var(--ink-primary); font-weight: 600; }
  .nick-modal-emblem {
    width: 42px; height: 42px; border-radius: 12px; flex-shrink: 0;
    background: var(--accent-soft); border: 1px solid var(--accent-border);
    box-shadow: inset 0 1px 0 rgba(255, 255, 255, 0.14);
    color: #7dd3fc; display: inline-flex; align-items: center; justify-content: center;
  }
  .nick-modal-desc {
    margin: 0; font-size: 12px; line-height: 1.55; color: var(--ink-secondary);
    padding: 10px 12px; border-radius: 11px;
    background: var(--bg-inset); border: 1px solid var(--border-subtle);
  }
  .nick-field-head {
    display: flex; align-items: center; justify-content: space-between; gap: 8px; margin-bottom: 7px;
  }
  .nick-field-label { font-size: 12px; color: var(--ink-secondary); }
  .nick-field-count { font-size: 11px; color: var(--ink-muted); flex-shrink: 0; }
  .nick-storage-meta {
    display: inline-flex; align-items: center; gap: 6px; margin-top: 8px;
    font-family: var(--font-mono); font-size: 11px; color: var(--ink-muted);
  }
  .nick-storage-dot {
    width: 6px; height: 6px; border-radius: 999px; background: var(--ok);
    box-shadow: 0 0 6px rgba(52, 211, 153, 0.65); flex-shrink: 0;
  }
  .nick-modal-actions .btn-cancel-pill {
    flex: 1.15; padding: 0 14px; white-space: nowrap;
  }
  .nick-modal-actions .btn-submit-pill {
    flex: 1.35; padding: 0 16px; white-space: nowrap;
  }

  .rules-body { padding: 18px 20px; max-height: 74vh; overflow-y: auto; display: flex; flex-direction: column; gap: 14px; font-size: 12.5px; }
  .rules-group {
    border-radius: var(--r-md); border: 1px solid var(--border-subtle);
    background: var(--bg-inset); padding: 0 14px;
  }
  .rules-row { display: flex; align-items: center; justify-content: space-between; gap: 12px; padding: 10px 0; border-top: 1px solid var(--border-subtle); }
  .rules-row:first-child { border-top: none; }
  .rules-tables-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 8px; }
  .rules-table-pill {
    display: flex; align-items: center; justify-content: space-between; gap: 8px;
    padding: 8px 10px; border-radius: 10px;
    border: 1px solid var(--border-subtle); background: var(--bg-inset);
  }
  .rules-table-left { display: flex; align-items: center; gap: 8px; min-width: 0; }
  .rules-mini-badge {
    min-width: 24px; height: 22px; padding: 0 5px; border-radius: 6px;
    border: 1px solid transparent; font-family: var(--font-mono); font-size: 10px; font-weight: 700;
    display: inline-flex; align-items: center; justify-content: center; flex-shrink: 0;
  }

  /* Mobile sticky 3-tab bottom nav */
  .mob-nav {
    display: none; position: fixed; left: 0; right: 0; bottom: 0; z-index: 30;
    background: rgba(11, 14, 20, 0.92);
    backdrop-filter: blur(20px) saturate(150%);
    -webkit-backdrop-filter: blur(20px) saturate(150%);
    border-top: 1px solid var(--border-hairline);
    padding-bottom: env(safe-area-inset-bottom);
  }
  .mob-nav-inner { max-width: 480px; margin: 0 auto; display: grid; grid-template-columns: repeat(3, 1fr); height: 58px; }
  .mob-tab {
    position: relative;
    background: none; border: none; color: var(--ink-muted); font-size: 11px; font-weight: 600;
    display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 3px;
    transition: color var(--dur-fast);
  }
  .mob-tab.active { color: var(--accent); }
  .mob-tab.active::before {
    content: "";
    position: absolute; top: 0; left: 50%; transform: translateX(-50%);
    width: 28px; height: 2.5px; border-radius: 0 0 999px 999px;
    background: var(--accent); box-shadow: 0 0 10px rgba(56, 189, 248, 0.85);
  }

  /* Toast */
  .toast {
    position: fixed; left: 50%; bottom: 24px; transform: translateX(-50%); z-index: 60;
    padding: 10px 18px; border-radius: 999px;
    border: 1px solid var(--accent-border);
    background: rgba(16, 20, 28, 0.96);
    backdrop-filter: blur(12px);
    color: var(--ink-primary); font-size: 12.5px; font-weight: 600;
    white-space: nowrap; max-width: calc(100vw - 32px); overflow: hidden; text-overflow: ellipsis;
    box-shadow: var(--sheen-top), 0 16px 38px rgba(0, 0, 0, 0.65);
  }
  .toast.err { border-color: var(--danger-border); color: var(--danger); }

  /* Inline Closed Banner */
  .closed-banner {
    max-width: 460px; margin: 44px auto; text-align: center; padding: 30px 24px;
    background:
      radial-gradient(ellipse 85% 120px at 50% 0%, rgba(244, 63, 94, 0.08), transparent 72%),
      var(--bg-surface-1);
  }
  .closed-icon {
    width: 48px; height: 48px; border-radius: 14px; margin: 0 auto 14px;
    background: var(--danger-soft); border: 1px solid var(--danger-border); color: var(--danger);
    display: flex; align-items: center; justify-content: center;
  }

  @media (max-width: 1023px) {
    .page { padding: 16px 16px calc(86px + env(safe-area-inset-bottom)); }
    .topbar-inner { padding: 0 16px; }
    .workspace { grid-template-columns: minmax(0, 1fr); }
    .col-queue { position: static; }
    .col-queue.mob-hide, .col-browse.mob-hide { display: none; }
    .mob-nav { display: block; }
    .toast { bottom: calc(74px + env(safe-area-inset-bottom)); }
  }
  @media (max-width: 767px) {
    .topbar-inner { height: 56px; padding: 0 12px; gap: 8px; }
    .brand { gap: 9px; }
    .brand-avatar { width: 34px; height: 34px; border-radius: 10px; font-size: 12px; }
    .brand-title { font-size: 14px; }
    .brand-sub { font-size: 11px; }
    .top-actions { gap: 6px; }
    .lang-switch { height: 30px; }
    .lang-btn { height: 24px; min-width: 26px; padding: 0 6px; font-size: 10.5px; }
    .btn-outline-pill { height: 30px; width: 30px; padding: 0; justify-content: center; }
    #btn-nick-topbar { display: none; }
    #btn-rules-label { display: none; }
    .desk-search { display: none; }
    .mob-search { display: block; }
    .topbar-inner .status-chip { display: none; }
    .mob-status-ribbon { display: flex; }
    .page { padding: 12px 12px calc(86px + env(safe-area-inset-bottom)); }
    .col-browse { gap: 12px; }
    .shelf-section { gap: 7px; }
    .table-tile { width: 136px; padding: 9px 10px 10px; }
    .tile-top { margin-bottom: 6px; }
    .tile-emblem { width: 28px; height: 28px; }
    .shelf-nav-label { display: none; }
    .track-row { padding: 10px 10px 10px 13px; gap: 9px; }
    .track-swatch { width: 40px; height: 40px; }
    .btn-req { height: 38px; padding: 0 12px; font-size: 12px; }
    .rules-tables-grid { grid-template-columns: minmax(0, 1fr); }
    .modal-backdrop { align-items: flex-end; padding: 0; }
    .modal-sheet {
      border-radius: 20px 20px 0 0; max-width: 100%; border-bottom: none;
      padding: 18px 18px calc(20px + env(safe-area-inset-bottom));
      animation: sheetUp var(--dur-med) var(--ease-out);
    }
    .modal-sheet.wide { padding: 0; }
    .modal-sheet.wide .rules-body { padding-bottom: calc(20px + env(safe-area-inset-bottom)); }
    .sheet-handle { display: block; }
  }
  @media (prefers-reduced-motion: reduce) {
    *, *::before, *::after {
      animation-duration: 0.01ms !important;
      animation-iteration-count: 1 !important;
      transition-duration: 0.01ms !important;
      scroll-behavior: auto !important;
    }
  }
</style>
</head>
<body>
  <header class="topbar">
    <div class="topbar-inner">
      <div class="brand">
        <div class="brand-avatar">
          <span id="room-avatar-text">BM</span>
          <span id="live-dot" class="live-dot"></span>
        </div>
        <div class="brand-text">
          <div class="brand-title-row">
            <h1 id="room-title" class="brand-title truncate">${escapeHtml(d.roomTitle)}</h1>
            <span id="room-status-chip" class="status-chip">${escapeHtml(d.statusOnline)}</span>
            <span id="room-intake-chip" class="status-chip intake tabular-nums hidden"></span>
          </div>
          <p id="room-subtitle" class="brand-sub truncate tabular-nums">${escapeHtml(d.syncing)}</p>
        </div>
      </div>

      <div class="desk-search">
        <div class="search-wrap">
          <span class="search-icon" id="icon-search-desk"></span>
          <input id="search-input-desk" class="search-input" type="text" placeholder="${escapeHtml(d.searchDesk)}" />
          <button id="clear-search-desk" type="button" class="search-clear hidden">${escapeHtml(d.clear)}</button>
        </div>
      </div>

      <div class="top-actions">
        ${renderLangSwitchHtml(lang)}
        <button id="btn-nick-topbar" type="button" class="btn-outline-pill nick-pill" aria-label="${escapeHtml(d.nickEditTitle)}" title="${escapeHtml(d.nickEditTitle)}">
          <span id="icon-user-desk" class="nick-pill-icon"></span>
          <span id="nick-topbar-label" class="truncate nick-pill-name"></span>
          <span id="icon-edit-desk" class="nick-pill-edit"></span>
        </button>
        <button id="btn-rules" type="button" class="btn-outline-pill" aria-label="${escapeHtml(d.rules)}" title="${escapeHtml(d.rules)}">
          <span id="icon-shield" style="display:inline-flex"></span>
          <span id="btn-rules-label">${escapeHtml(d.rules)}</span>
        </button>
      </div>
    </div>

    <!-- Mobile Live Room Ribbon (always visible on <= 767px) -->
    <div class="mob-status-ribbon">
      <div class="mob-ribbon-left truncate">
        <span id="mob-status-dot" class="mob-ribbon-dot"></span>
        <span id="mob-status-text" style="color:var(--ok)">${escapeHtml(d.statusOnline)}</span>
      </div>
      <div class="mob-ribbon-right">
        <span id="mob-intake-chip" class="mob-ribbon-pill tabular-nums hidden"></span>
        <span id="mob-mode-chip" class="mob-ribbon-mode tabular-nums">7K SP</span>
        <button type="button" id="btn-nick-mob" class="mob-nick-btn" aria-label="${escapeHtml(d.nickEditTitle)}" title="${escapeHtml(d.nickEditTitle)}">
          <span id="icon-user-mob" class="mob-nick-icon"></span>
          <span id="nick-mob-label" class="truncate mob-nick-name"></span>
          <span id="icon-edit-mob" class="mob-nick-edit"></span>
        </button>
      </div>
    </div>
  </header>

  <main class="page">
    <div id="closed-banner" class="card closed-banner hidden">
      <div class="closed-icon">
        <svg width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><circle cx="12" cy="12" r="10"/><path d="m15 9-6 6"/><path d="m9 9 6 6"/></svg>
      </div>
      <div class="eyebrow" style="color:var(--danger);margin-bottom:6px">SESSION ENDED</div>
      <h2 id="closed-heading" style="margin:0 0 8px;font-size:18px;font-weight:650;color:var(--ink-primary)">${escapeHtml(d.closedHeading)}</h2>
      <p id="closed-reason" style="margin:0;font-size:13px;line-height:1.6;color:var(--ink-secondary)">${escapeHtml(d.closedReason)}</p>
    </div>

    <div id="viewer-workspace" class="workspace">
      <!-- LEFT: Table Deck Carousel + Level Pills + Editorial Tracklist -->
      <section id="col-browse" class="col-browse">
        <div class="mob-search">
          <div class="search-wrap">
            <span class="search-icon" id="icon-search-mob"></span>
            <input id="search-input-mob" class="search-input" style="height:40px" type="text" placeholder="${escapeHtml(d.searchMob)}" />
            <button id="clear-search-mob" type="button" class="search-clear hidden">${escapeHtml(d.clear)}</button>
          </div>
        </div>

        <div id="table-shelf-section" class="shelf-section">
          <div class="shelf-header">
            <div class="shelf-header-left">
              <span class="eyebrow">TABLE DECK</span>
              <div class="shelf-title-line">
                <h2 id="shelf-title-text" class="shelf-title">${escapeHtml(d.shelfTitle)}</h2>
                <span id="table-summary-hint" class="shelf-hint truncate tabular-nums"></span>
              </div>
            </div>
            <div class="shelf-nav">
              <span id="shelf-nav-label-text" class="shelf-nav-label">${escapeHtml(d.shelfDragHint)}</span>
              <button type="button" id="shelf-prev" class="circle-btn" aria-label="${escapeHtml(d.shelfPrevAria)}"><span id="icon-chev-left" style="display:inline-flex"></span></button>
              <button type="button" id="shelf-next" class="circle-btn" aria-label="${escapeHtml(d.shelfNextAria)}"><span id="icon-chev-right" style="display:inline-flex"></span></button>
            </div>
          </div>

          <div class="shelf-viewport">
            <div id="shelf-fade-left" class="edge-fade-l"></div>
            <div id="shelf-fade-right" class="edge-fade-r"></div>
            <div id="table-shelf" class="table-shelf no-scrollbar"></div>
          </div>

          <div id="shelf-track" class="shelf-track" title="${escapeHtml(d.shelfTrackTitle)}">
            <div class="shelf-track-rail">
              <div id="shelf-thumb" class="shelf-thumb" style="width:28%;transform:translateX(0px)"></div>
            </div>
          </div>
        </div>

        <div class="controls-group">
          <div id="level-pills-wrap" class="level-pills-wrap hidden">
            <div id="level-fade-left" class="edge-fade-l" style="width:24px"></div>
            <div id="level-fade-right" class="edge-fade-r" style="width:32px"></div>
            <div id="level-pills" class="level-pills no-scrollbar"></div>
          </div>

          <div class="filter-bar">
            <label class="toggle-label">
              <button type="button" id="switch-eligible" data-on="false" class="pill-switch"><span class="knob"></span></button>
              <span id="label-hide-unavail">${escapeHtml(d.hideUnavailable)}</span>
            </label>
            <select id="sort-select" class="sort-select">
              <option id="opt-sort-default" value="default">${escapeHtml(d.sortDefault)}</option>
              <option id="opt-sort-notes" value="notes_desc">${escapeHtml(d.sortNotes)}</option>
              <option id="opt-sort-unhard" value="unhard">${escapeHtml(d.sortUnhard)}</option>
            </select>
          </div>
        </div>

        <div id="table-notice" class="notice-banner hidden"></div>

        <div class="card">
          <div class="tracklist-head">
            <span id="tracklist-heading" class="tracklist-heading truncate">${escapeHtml(d.headingAll)}</span>
            <span id="tracklist-count" class="tracklist-count tabular-nums"></span>
          </div>
          <div id="tracklist-rows"></div>
          <div id="tracklist-more" class="more-wrap hidden">
            <button type="button" id="btn-load-more" class="btn-more">${escapeHtml(d.loadMore)}</button>
          </div>
        </div>
      </section>

      <!-- RIGHT: Guest Pass + Play Queue + Recent Played -->
      <aside id="col-queue" class="col-queue mob-hide">
        <div class="card card-pad">
          <div class="guest-head">
            <span class="eyebrow">GUEST PASS</span>
            <button type="button" id="btn-rename-open" class="link-btn">${escapeHtml(d.renameBtn)}</button>
          </div>
          <div id="guest-display-row" class="guest-row">
            <div class="guest-left">
              <div id="guest-avatar" class="guest-avatar">${escapeHtml(d.guestAvatar)}</div>
              <div style="min-width:0">
                <div id="guest-name-label" class="guest-name truncate"></div>
                <div class="guest-quota-line">
                  <span id="guest-quota-label" class="guest-quota tabular-nums"></span>
                  <span id="guest-quota-dots" class="quota-dots"></span>
                </div>
              </div>
            </div>
          </div>
          <div id="guest-rename-row" class="rename-row hidden">
            <input id="guest-rename-input" class="text-input" type="text" maxlength="20" placeholder="${escapeHtml(d.renamePlaceholder)}" />
            <button type="button" id="btn-rename-save" class="btn-sm-primary">${escapeHtml(d.saveBtn)}</button>
            <button type="button" id="btn-rename-cancel" class="btn-sm-sec">${escapeHtml(d.cancelBtn)}</button>
          </div>
          <div id="guest-cooldown-bar" class="cooldown-bar tabular-nums hidden"></div>
        </div>

        <div class="card">
          <div class="card-head">
            <div class="card-head-stack">
              <span class="eyebrow">LIVE QUEUE</span>
              <div class="card-head-title">
                <span id="icon-queue-list" style="color:var(--accent);display:inline-flex"></span>
                <span id="queue-heading-text">${escapeHtml(d.queueHeading)}</span>
              </div>
            </div>
            <span id="queue-count-badge" class="count-pill tabular-nums">0</span>
          </div>
          <div id="queue-list" class="queue-scroll custom-scroll"></div>
        </div>

        <div class="card">
          <div class="card-head">
            <div class="card-head-stack">
              <span class="eyebrow">RECENT PLAYED</span>
              <div class="card-head-title">
                <span id="icon-trophy" style="color:var(--ink-secondary);display:inline-flex"></span>
                <span id="history-heading-text">${escapeHtml(d.historyHeading)}</span>
              </div>
            </div>
            <span class="card-head-sub"><span class="live-mini-dot"></span><span id="history-live-text">${escapeHtml(d.liveSync)}</span></span>
          </div>
          <div id="history-list" class="history-scroll custom-scroll"></div>
        </div>
      </aside>
    </div>
  </main>

  <!-- Mobile Bottom Nav -->
  <nav class="mob-nav">
    <div class="mob-nav-inner">
      <button type="button" id="mob-tab-browse" class="mob-tab active">
        <span id="icon-mob-music" style="display:inline-flex"></span>
        <span id="mob-browse-label">${escapeHtml(d.mobBrowse)}</span>
      </button>
      <button type="button" id="mob-tab-queue" class="mob-tab">
        <span id="icon-mob-queue" style="display:inline-flex"></span>
        <span id="mob-queue-label">${escapeHtml(d.mobQueue)}</span>
      </button>
      <button type="button" id="mob-tab-rules" class="mob-tab">
        <span id="icon-mob-rules" style="display:inline-flex"></span>
        <span id="mob-rules-label">${escapeHtml(d.mobRules)}</span>
      </button>
    </div>
  </nav>

  <!-- Request Confirm Modal -->
  <div id="request-modal" class="modal-backdrop hidden">
    <div class="modal-sheet">
      <div class="sheet-handle"></div>
      <div class="modal-head">
        <div style="display:flex;align-items:center;gap:12px;min-width:0">
          <div id="req-modal-swatch" class="track-swatch" style="width:46px;height:46px"></div>
          <div style="min-width:0">
            <div class="eyebrow" style="margin-bottom:2px">CONFIRM REQUEST</div>
            <div id="req-modal-title" style="font-size:14.5px;font-weight:650" class="truncate"></div>
            <div id="req-modal-sub" style="font-size:12px;color:var(--ink-secondary);margin-top:2px" class="truncate"></div>
          </div>
        </div>
        <button type="button" id="req-modal-close" class="modal-close" aria-label="${escapeHtml(d.closeAria)}">✕</button>
      </div>
      <div id="req-modal-stats" class="modal-stats tabular-nums"></div>
      <div class="req-nick-row">
        <div class="req-nick-left">
          <span id="icon-user-req" style="display:inline-flex;color:#7dd3fc;flex-shrink:0"></span>
          <span id="req-modal-nick-label" class="req-nick-label">${escapeHtml(d.reqNickLabel)}</span>
          <span id="req-modal-nick-value" class="req-nick-val truncate"></span>
        </div>
        <button type="button" id="req-modal-edit-nick" class="link-btn">${escapeHtml(d.reqNickEdit)}</button>
      </div>
      <div>
        <label id="req-note-label" for="req-modal-note" style="display:block;font-size:12px;color:var(--ink-secondary);margin-bottom:7px">${escapeHtml(d.noteLabel)}</label>
        <input id="req-modal-note" class="text-input" style="width:100%;height:42px" type="text" maxlength="60" placeholder="${escapeHtml(d.notePlaceholder)}" />
        <div id="req-preset-chips" class="preset-chips"></div>
      </div>
      <div class="modal-actions">
        <button type="button" id="req-modal-cancel" class="btn-cancel-pill">${escapeHtml(d.cancelBtn)}</button>
        <button type="button" id="req-modal-submit" class="btn-submit-pill">${escapeHtml(d.submitReq)}</button>
      </div>
    </div>
  </div>

  <!-- Rules Modal -->
  <div id="rules-modal" class="modal-backdrop hidden">
    <div class="modal-sheet wide">
      <div class="sheet-handle"></div>
      <div class="modal-head-bar">
        <div>
          <div class="eyebrow" style="margin-bottom:2px">ROOM POLICY</div>
          <span id="rules-modal-heading" style="font-size:15px;font-weight:650">${escapeHtml(d.rulesHeading)}</span>
        </div>
        <button type="button" id="rules-modal-close" class="modal-close" aria-label="${escapeHtml(d.closeAria)}">✕</button>
      </div>
      <div id="rules-modal-body" class="rules-body custom-scroll"></div>
    </div>
  </div>

  <!-- Nickname Onboarding / Rename Modal -->
  <div id="nick-modal" class="modal-backdrop modal-top hidden" role="dialog" aria-modal="true" aria-labelledby="nick-modal-heading">
    <div class="modal-sheet">
      <div class="sheet-handle"></div>
      <div class="modal-head">
        <div style="display:flex;align-items:center;gap:12px;min-width:0">
          <div id="icon-nick-modal" class="nick-modal-emblem"></div>
          <div style="min-width:0">
            <div class="eyebrow" style="margin-bottom:2px">GUEST IDENTITY</div>
            <div id="nick-modal-heading" style="font-size:15.5px;font-weight:650;letter-spacing:-0.015em">${escapeHtml(d.nickModalHeading)}</div>
          </div>
        </div>
        <button type="button" id="nick-modal-close" class="modal-close" aria-label="${escapeHtml(d.closeAria)}">✕</button>
      </div>
      <p id="nick-modal-desc" class="nick-modal-desc">${escapeHtml(d.nickModalDesc)}</p>
      <div>
        <div class="nick-field-head">
          <label id="nick-modal-label" for="nick-modal-input" class="nick-field-label">${escapeHtml(d.nickModalLabel)}</label>
          <span id="nick-modal-count" class="mono tabular-nums nick-field-count">0/20</span>
        </div>
        <input id="nick-modal-input" class="text-input" style="width:100%;height:42px;font-size:13.5px" type="text" maxlength="20" autocomplete="nickname" placeholder="${escapeHtml(d.nickModalPlaceholder)}" />
        <div class="nick-storage-meta">
          <span class="nick-storage-dot"></span>
          <span id="nick-modal-storage">${escapeHtml(d.nickModalStorageBadge)}</span>
        </div>
      </div>
      <div class="modal-actions nick-modal-actions">
        <button type="button" id="nick-modal-skip" class="btn-cancel-pill">${escapeHtml(d.nickModalSkip)}</button>
        <button type="button" id="nick-modal-save" class="btn-submit-pill">${escapeHtml(d.nickModalSave)}</button>
      </div>
    </div>
  </div>

  <div id="toast" class="toast hidden"></div>

<script>
const SLUG = ${safeSlugJson};
const INIT_STATE = ${safeInitJson};

const HTML_LANG = { ja: 'ja', en: 'en', zh: 'zh-CN' };

const I18N = {
  ja: {
    pageTitleSuffix: 'BMS リクエスト',
    defaultRoomName: p => p + 'のリクエスト',
    statusOnline: '受付中',
    statusPaused: '受付停止中',
    statusReconnecting: '再接続中',
    syncingLibrary: '配信者の曲ライブラリを同期中...',
    loadingLocalDb: 'ローカル曲DBを読み込み中...',
    intakeRem: mmss => '残り ' + mmss,
    intakeExpired: '締切済',
    capFull: lim => '上限 ' + lim + ' 曲',
    capRem: (rem, lim) => '残 ' + rem + '/' + lim + ' 曲',
    subOpenTables: (previews, total) => total > 3 ? (previews + ' ほか全' + total + '表') : (previews || 'なし'),
    subSummaryLine: (modes, tblSummary, lenText) => modes + ' · 対象 ' + tblSummary + ' · ' + lenText,
    maxLen: mmss => '最大 ' + mmss,
    noTimeLimit: '曲長制限なし',
    searchPlaceholderDesk: '曲名・アーティスト・難易度タグで検索 (例: sl8, st2)...',
    searchPlaceholderMob: '曲名・アーティスト・sl8・st2 を検索...',
    clearBtn: 'クリア',
    rulesBtn: 'ルール',
    closedHeading: 'リクエスト受付は終了しました',
    closedReason: '配信者がゲームを終了したため、このQRコードは無効になりました。次回起動時に配信画面の新しいQRコードをスキャンしてください。',
    shelfTitle: '難易度表・ライブラリ',
    shelfSummary: (total, open) => '全 ' + total + ' 表 · ' + open + ' 表開放',
    shelfDragHint: 'ドラッグ / 横スクロールで切替',
    shelfPrevAria: '左へスクロール',
    shelfNextAria: '右へスクロール',
    shelfTrackTitle: 'バーをドラッグまたはクリックして難易度表を切り替え',
    tileAllTitle: 'すべて表示',
    tileAllSub: '閲覧可能な全譜面',
    tileLockedSub: 'リクエスト不可',
    tileOpenSub: '受付中',
    tileExtraTitle: '難易度表外・その他',
    tileExtraOpen: '全曲ライブラリ開放',
    tileExtraClosed: '表外譜面は制限中',
    levelAll: 'すべて',
    noticeOutsideClosed: '配信者は現在、難易度表外の譜面リクエストをオフにしています。',
    noticeTableClosed: nameHtml => '配信者は現在 <strong>' + nameHtml + '</strong> からのリクエストをオフにしています。',
    noticeOutOfRange: 'この難易度帯は現在設定されている受付範囲外です。',
    hideUnavailable: 'リクエスト不可を隠す',
    sortDefault: 'デフォルト順',
    sortNotes: 'ノーツ数が多い順',
    sortUnhard: '未HARD優先',
    headingSearch: q => '検索結果「' + q + '」',
    headingAll: 'ライブラリ全体',
    headingExtra: '難易度表外・他モード譜面',
    headingDefault: '譜面リスト',
    loadingCharts: '配信者の譜面データを読み込み中...',
    countPartial: (shown, total) => shown + ' / ' + total + ' 譜面',
    countTotal: shown => shown + ' 譜面',
    emptyChartsTitle: '条件に一致する譜面がありません',
    emptyChartsSub: '「リクエスト不可を隠す」をオフにするか、検索ワード・難易度を変更してみてください',
    featLn: 'LN',
    featMine: '地雷',
    featSoflan: 'ソフラン',
    featJudge: '厳判定',
    clearNoPlay: '未プレイ',
    reasonPaused: '現在リクエスト受付停止中です',
    reasonInQueue: 'すでにキューに入っています',
    reasonQueueFull: 'リクエストキューが満員です',
    reasonUserCap: (mine, max) => '一人あたりの上限に達しています (' + mine + '/' + max + ')',
    reasonCooldown: sec => 'クールダウン中 (' + sec + '秒)',
    chipQueued: 'キュー済',
    btnRequest: 'リクエスト',
    chipLocked: '選択不可',
    btnLoadMore: (cur, tot) => 'さらに読み込む (' + cur + '/' + tot + ')',
    loadingMore: '読み込み中...',
    renameBtn: '名前変更',
    defaultNickPrefix: 'ゲスト_',
    guestShort: '客',
    renamePlaceholder: '表示名を入力 (20文字まで)',
    saveBtn: '保存',
    cancelBtn: 'キャンセル',
    guestQuota: (mine, maxStr) => 'キュー枠 ' + mine + '/' + maxStr + ' 曲',
    cooldownBar: sec => 'クールダウン中 · 次のリクエストまで ' + sec + 's',
    queueHeading: 'リクエストキュー',
    queueEmpty: 'まだリクエストはありません。左のリストから1曲選んでみましょう',
    badgeMe: '自分',
    viewerFallback: '視聴者',
    statusPinned: 'ピン留め',
    statusWaiting: '待機中',
    withdrawBtn: '取消',
    quoteNote: s => '「' + s + '」',
    historyHeading: '直前のプレイ結果',
    liveSync: 'リアルタイム',
    historyEmpty: 'プレイ記録はまだありません',
    hostSelfPick: '配信者選曲',
    historyReqBy: who => who + ' のリクエスト',
    mobBrowse: '選曲',
    mobQueue: n => 'キュー (' + n + ')',
    mobRules: 'ルール',
    unknownArtist: 'アーティスト不明',
    statNotes: 'NOTES ノーツ',
    statLength: 'LENGTH 曲長',
    statTempo: 'TEMPO 速度',
    noteLabel: '配信者への一言コメント（任意・キューに表示されます）',
    notePlaceholder: '例：神曲です！ハード応援してます！',
    presets: [
      { label: 'おすすめ曲', text: 'この曲すごく良いのでおすすめです！' },
      { label: '未HARD狙い', text: '未HARDだったので応援リクエスト！' },
      { label: 'アップ用', text: 'ウォーミングアップにどうぞ！' },
    ],
    submitReq: 'リクエストを送信',
    submittingReq: '送信中...',
    closeAria: '閉じる',
    rulesHeading: 'ルームのリクエストルール・対象範囲',
    ruleAllow: '許可',
    ruleBan: '禁止',
    ruleLnOnly: 'LN譜面のみ',
    ruleKeyModes: '対応キーモード',
    ruleModeSep: ' / ',
    ruleLenNotes: '曲長・ノーツ数制限',
    ruleBpmMax: 'BPM 上限',
    ruleUnlimited: '制限なし',
    ruleQuotaCooldown: '一人あたりの上限 / クールダウン',
    ruleQuotaVal: (max, cd) => '最大 ' + (max || '無制限') + ' 曲 · ' + cd + '秒',
    ruleLn: 'ロングノート (LN / CN / HCN)',
    ruleMine: '地雷ノーツ (Mine)',
    ruleSoflan: 'ソフラン・停止 (STOP / SOFLAN)',
    ruleOutside: '難易度表外の譜面検索',
    ruleDuplicates: '同一譜面の重複リクエスト',
    ruleTablesCount: n => '全 ' + n + ' 表',
    ruleTableClosed: '受付対象外',
    ruleTableOpen: '開放中',
    toastReqOk: title => 'リクエスト送信完了：「' + title + '」',
    toastReqFail: 'リクエストに失敗しました',
    toastNetErr: '通信エラーが発生しました。再試行してください',
    toastWithdrawOk: 'リクエストを取り消しました',
    toastWithdrawFail: '取り消しに失敗しました',
    toastWithdrawNetErr: '通信エラーのため取り消せませんでした',
    toastNickEmpty: '表示名を入力してください',
    toastNickSaved: name => '表示名を「' + name + '」に変更しました',
    nickEditTitle: '表示名を変更',
    nickModalHeadingFirst: 'リクエスト表示名を設定',
    nickModalHeadingEdit: 'リクエスト表示名を変更',
    nickModalDesc: 'このブラウザのローカルストレージと Cookie に保存され、次回も自動で記憶されます。いつでも変更できます。',
    nickModalLabel: '表示名（キュー・配信画面に表示されます）',
    nickModalPlaceholder: '表示名を入力（20文字まで）',
    nickModalSave: '保存する',
    nickModalSkip: 'ゲストのまま続ける',
    nickModalStorageBadge: 'ローカル保存 · Cookie (1年)',
    reqNickLabel: 'リクエスト名:',
    reqNickEdit: '変更',
  },
  en: {
    pageTitleSuffix: 'BMS Requests',
    defaultRoomName: p => p + "'s Requests",
    statusOnline: 'Open',
    statusPaused: 'Paused',
    statusReconnecting: 'Reconnecting',
    syncingLibrary: 'Syncing streamer library...',
    loadingLocalDb: 'Loading local song DB...',
    intakeRem: mmss => mmss + ' left',
    intakeExpired: 'Time Up',
    capFull: lim => 'Full (' + lim + ')',
    capRem: (rem, lim) => rem + '/' + lim + ' left',
    subOpenTables: (previews, total) => total > 3 ? (previews + ' +' + (total - 3) + ' more') : (previews || 'None'),
    subSummaryLine: (modes, tblSummary, lenText) => modes + ' · Tables: ' + tblSummary + ' · ' + lenText,
    maxLen: mmss => 'Max ' + mmss,
    noTimeLimit: 'No length cap',
    searchPlaceholderDesk: 'Search title, artist, or difficulty (e.g. sl8, st2)...',
    searchPlaceholderMob: 'Search title, artist, sl8, st2...',
    clearBtn: 'Clear',
    rulesBtn: 'Rules',
    closedHeading: 'Request Session Ended',
    closedReason: 'The streamer closed the game and this QR code has expired. Scan the new QR code when the next session starts.',
    shelfTitle: 'Difficulty Tables',
    shelfSummary: (total, open) => open + ' of ' + total + ' open',
    shelfDragHint: 'Drag or scroll to browse',
    shelfPrevAria: 'Scroll left',
    shelfNextAria: 'Scroll right',
    shelfTrackTitle: 'Drag thumb or click track to scroll tables',
    tileAllTitle: 'All Charts',
    tileAllSub: 'Browse full library',
    tileLockedSub: 'Closed',
    tileOpenSub: 'Open',
    tileExtraTitle: 'Outside Tables',
    tileExtraOpen: 'All library open',
    tileExtraClosed: 'Outside disabled',
    levelAll: 'All',
    noticeOutsideClosed: 'The streamer currently does not accept charts outside difficulty tables.',
    noticeTableClosed: nameHtml => 'Requests from <strong>' + nameHtml + '</strong> are currently disabled.',
    noticeOutOfRange: 'This difficulty level is outside the streamer’s allowed range.',
    hideUnavailable: 'Available only',
    sortDefault: 'Default order',
    sortNotes: 'Most notes',
    sortUnhard: 'Un-HARD first',
    headingSearch: q => 'Search “' + q + '”',
    headingAll: 'Full Song Library',
    headingExtra: 'Outside Tables & Other Modes',
    headingDefault: 'Chart List',
    loadingCharts: 'Loading charts from streamer...',
    countPartial: (shown, total) => shown + ' / ' + total,
    countTotal: shown => shown + (shown === 1 ? ' chart' : ' charts'),
    emptyChartsTitle: 'No matching charts found',
    emptyChartsSub: 'Try turning off “Available only” or changing your keyword / difficulty level',
    featLn: 'LN',
    featMine: 'Mine',
    featSoflan: 'Soflan',
    featJudge: 'Strict',
    clearNoPlay: 'NO PLAY',
    reasonPaused: 'Requests are currently paused',
    reasonInQueue: 'Already in queue',
    reasonQueueFull: 'Queue is full',
    reasonUserCap: (mine, max) => 'Personal queue limit reached (' + mine + '/' + max + ')',
    reasonCooldown: sec => 'Cooldown (' + sec + 's)',
    chipQueued: 'Queued',
    btnRequest: 'Request',
    chipLocked: 'Locked',
    btnLoadMore: (cur, tot) => 'Load more (' + cur + '/' + tot + ')',
    loadingMore: 'Loading...',
    renameBtn: 'Edit',
    defaultNickPrefix: 'Guest_',
    guestShort: 'G',
    renamePlaceholder: 'Enter display name',
    saveBtn: 'Save',
    cancelBtn: 'Cancel',
    guestQuota: (mine, maxStr) => 'Your slots: ' + mine + '/' + maxStr,
    cooldownBar: sec => 'Cooldown · ' + sec + 's until next request',
    queueHeading: 'Play Queue',
    queueEmpty: 'Queue is empty — pick a chart on the left to start!',
    badgeMe: 'You',
    viewerFallback: 'Viewer',
    statusPinned: 'Pinned',
    statusWaiting: 'Waiting',
    withdrawBtn: 'Withdraw',
    quoteNote: s => '“' + s + '”',
    historyHeading: 'Recently Played',
    liveSync: 'Live',
    historyEmpty: 'No completed charts yet',
    hostSelfPick: 'Host Pick',
    historyReqBy: who => 'Req by ' + who,
    mobBrowse: 'Browse',
    mobQueue: n => 'Queue (' + n + ')',
    mobRules: 'Rules',
    unknownArtist: 'Unknown Artist',
    statNotes: 'NOTES',
    statLength: 'LENGTH',
    statTempo: 'TEMPO',
    noteLabel: 'Message to streamer (optional, shown in queue)',
    notePlaceholder: 'e.g. Love this track, good luck on HARD!',
    presets: [
      { label: 'Must-play', text: 'Great chart, highly recommend!' },
      { label: 'HARD snipe', text: 'Saw you haven’t HARD cleared this yet!' },
      { label: 'Warm-up', text: 'Nice warm-up track!' },
    ],
    submitReq: 'Send Request',
    submittingReq: 'Sending...',
    closeAria: 'Close',
    rulesHeading: 'Room Rules & Allowed Tables',
    ruleAllow: 'Allowed',
    ruleBan: 'Blocked',
    ruleLnOnly: 'LN Only',
    ruleKeyModes: 'Key Modes',
    ruleModeSep: ', ',
    ruleLenNotes: 'Length & Note Count',
    ruleBpmMax: 'Max BPM',
    ruleUnlimited: 'Unlimited',
    ruleQuotaCooldown: 'Per-User Cap & Cooldown',
    ruleQuotaVal: (max, cd) => 'Max ' + (max || '∞') + ' / user · ' + cd + 's cd',
    ruleLn: 'Long Notes (LN / CN / HCN)',
    ruleMine: 'Mine Notes',
    ruleSoflan: 'BPM Changes / Stops (Soflan)',
    ruleOutside: 'Charts Outside Tables',
    ruleDuplicates: 'Duplicate Requests',
    ruleTablesCount: n => n + (n === 1 ? ' table' : ' tables'),
    ruleTableClosed: 'Closed',
    ruleTableOpen: 'Open',
    toastReqOk: title => 'Requested: “' + title + '”',
    toastReqFail: 'Request failed',
    toastNetErr: 'Network error — please try again',
    toastWithdrawOk: 'Request withdrawn',
    toastWithdrawFail: 'Failed to withdraw',
    toastWithdrawNetErr: 'Network error — could not withdraw',
    toastNickEmpty: 'Display name cannot be empty',
    toastNickSaved: name => 'Display name updated to “' + name + '”',
    nickEditTitle: 'Change display name',
    nickModalHeadingFirst: 'Set Your Display Name',
    nickModalHeadingEdit: 'Change Display Name',
    nickModalDesc: 'Saved locally in your browser & cookie so you won’t need to enter it again next time. You can change it anytime.',
    nickModalLabel: 'Display name (shown in queue & stream overlay)',
    nickModalPlaceholder: 'Enter display name (max 20 chars)',
    nickModalSave: 'Save Name',
    nickModalSkip: 'Continue as Guest',
    nickModalStorageBadge: 'Local Storage · Cookie (1 yr)',
    reqNickLabel: 'Requesting as:',
    reqNickEdit: 'Edit',
  },
  zh: {
    pageTitleSuffix: 'BMS 远程点歌',
    defaultRoomName: p => p + ' 的点歌台',
    statusOnline: '在线接单中',
    statusPaused: '已暂停接单',
    statusReconnecting: '主播重连中',
    syncingLibrary: '正在同步主播曲库...',
    loadingLocalDb: '正在读取本地曲库...',
    intakeRem: mmss => '剩 ' + mmss,
    intakeExpired: '计时截止',
    capFull: lim => '已满 ' + lim + ' 首',
    capRem: (rem, lim) => '余 ' + rem + '/' + lim + ' 首',
    subOpenTables: (previews, total) => total > 3 ? (previews + ' 等 ' + total + ' 张表') : (previews || '无'),
    subSummaryLine: (modes, tblSummary, lenText) => modes + ' · 开放 ' + tblSummary + ' · ' + lenText,
    maxLen: mmss => '最长 ' + mmss,
    noTimeLimit: '不限时',
    searchPlaceholderDesk: '搜索曲名、曲师、难度标签 (如 sl8、st2)...',
    searchPlaceholderMob: '搜索曲名、曲师、sl8、st2...',
    clearBtn: '清除',
    rulesBtn: '点歌规则',
    closedHeading: '本场点歌已结束',
    closedReason: '主播已关闭游戏，二维码已作废。请等待主播重开游戏后扫描新二维码。',
    shelfTitle: '难度表与曲库',
    shelfSummary: (total, open) => '共 ' + total + ' 张 · 开放 ' + open + ' 张',
    shelfDragHint: '拖拽或横滑切换',
    shelfPrevAria: '向左滑动',
    shelfNextAria: '向右滑动',
    shelfTrackTitle: '按住滑块左右拖动或点击轨道切换难度表',
    tileAllTitle: '推荐全览',
    tileAllSub: '全部可逛曲目',
    tileLockedSub: '未开放点歌',
    tileOpenSub: '已开放',
    tileExtraTitle: '表外与特殊谱面',
    tileExtraOpen: '已开放全曲库',
    tileExtraClosed: '表外已关闭',
    levelAll: '全部',
    noticeOutsideClosed: '房主当前已关闭难度表外谱面点歌。',
    noticeTableClosed: nameHtml => '房主当前已关闭 <strong>' + nameHtml + '</strong> 的点歌权限。',
    noticeOutOfRange: '该档位超出房主当前开放区间。',
    hideUnavailable: '隐藏不可点',
    sortDefault: '默认排序',
    sortNotes: '物量从高到低',
    sortUnhard: '未 HARD 优先狙击',
    headingSearch: q => '搜索结果 “' + q + '”',
    headingAll: '全部曲库总览',
    headingExtra: '表外谱面与其它模式',
    headingDefault: '曲目列表',
    loadingCharts: '正在读取主播曲库...',
    countPartial: (shown, total) => shown + ' / ' + total + ' 首',
    countTotal: shown => shown + ' 首',
    emptyChartsTitle: '没有符合条件的谱面',
    emptyChartsSub: '试试关闭“隐藏不可点”或更换关键词 / 难度表档位',
    featLn: 'LN',
    featMine: '地雷',
    featSoflan: 'STOP/变速',
    featJudge: '严判定',
    clearNoPlay: '未游玩',
    reasonPaused: '房主当前已暂停接单',
    reasonInQueue: '已在播放队列中',
    reasonQueueFull: '房间队列已满',
    reasonUserCap: (mine, max) => '已达个人排队上限 (' + mine + '/' + max + ')',
    reasonCooldown: sec => '冷却中 (' + sec + 's)',
    chipQueued: '已在队列',
    btnRequest: '点歌',
    chipLocked: '不可点',
    btnLoadMore: (cur, tot) => '加载更多谱面 (' + cur + '/' + tot + ')',
    loadingMore: '加载中...',
    renameBtn: '改昵称',
    defaultNickPrefix: '观众_',
    guestShort: '访',
    renamePlaceholder: '输入显示昵称',
    saveBtn: '确定',
    cancelBtn: '取消',
    guestQuota: (mine, maxStr) => '当前占位 ' + mine + '/' + maxStr + ' 首',
    cooldownBar: sec => '冷却倒计时 · 还剩 ' + sec + 's 可点下一首',
    queueHeading: '播放队列',
    queueEmpty: '当前队列空空如也，从左侧挑一首歌开场吧',
    badgeMe: '我',
    viewerFallback: '观众',
    statusPinned: '置顶待打',
    statusWaiting: '待开打',
    withdrawBtn: '撤回',
    quoteNote: s => '“' + s + '”',
    historyHeading: '房主刚打完',
    liveSync: '实时回传',
    historyEmpty: '暂无打完记录',
    hostSelfPick: '主播自选',
    historyReqBy: who => who + ' 点歌',
    mobBrowse: '选歌',
    mobQueue: n => '队列 (' + n + ')',
    mobRules: '规则',
    unknownArtist: '未知曲师',
    statNotes: 'NOTES 物量',
    statLength: 'LENGTH 时长',
    statTempo: 'TEMPO 速度',
    noteLabel: '给房主带句话（可选，会显示在点歌队列里）',
    notePlaceholder: '例如：这首超好听，求个 Hard！',
    presets: [
      { label: '安利推荐', text: '这首超好听，安利一下！' },
      { label: '狙击未Hard', text: '我看你还没 Hard，点来狙击一下' },
      { label: '热手暖场', text: '热手暖场曲～' },
    ],
    submitReq: '发送到房主游戏',
    submittingReq: '发送中...',
    closeAria: '关闭',
    rulesHeading: '房间点歌规则与开放范围',
    ruleAllow: '允许',
    ruleBan: '禁止',
    ruleLnOnly: '仅限长条',
    ruleKeyModes: '支持按键模式',
    ruleModeSep: '、',
    ruleLenNotes: '时长与物量限制',
    ruleBpmMax: 'BPM 上限',
    ruleUnlimited: '不限',
    ruleQuotaCooldown: '排队配额与冷却',
    ruleQuotaVal: (max, cd) => '每人最多 ' + (max || '无限') + ' 首 · 冷却 ' + cd + 's',
    ruleLn: '长条谱面 (LN / CN / HCN)',
    ruleMine: '含地雷音符 (Mine)',
    ruleSoflan: '含停顿 / 变速 (STOP / SOFLAN)',
    ruleOutside: '难度表外谱面搜索',
    ruleDuplicates: '允许重复点播',
    ruleTablesCount: n => '共 ' + n + ' 张表',
    ruleTableClosed: '未开放',
    ruleTableOpen: '已开放',
    toastReqOk: title => '已点歌：《' + title + '》',
    toastReqFail: '点歌失败',
    toastNetErr: '网络异常，请重试',
    toastWithdrawOk: '已撤回你的点歌',
    toastWithdrawFail: '撤回失败',
    toastWithdrawNetErr: '网络异常，撤回失败',
    toastNickEmpty: '昵称不能为空',
    toastNickSaved: name => '昵称已更新为「' + name + '」',
    nickEditTitle: '修改点歌昵称',
    nickModalHeadingFirst: '设置你的点歌昵称',
    nickModalHeadingEdit: '修改点歌昵称',
    nickModalDesc: '保存在浏览器本地与 Cookie 中，下次扫码自动记住，随时可修改。',
    nickModalLabel: '点歌昵称（将显示在队列与直播间画面中）',
    nickModalPlaceholder: '输入你的昵称（最多 20 字）',
    nickModalSave: '保存昵称',
    nickModalSkip: '暂用随机访客名',
    nickModalStorageBadge: '本地配置 · Cookie 记住 1 年',
    reqNickLabel: '点歌署名:',
    reqNickEdit: '修改',
  },
};

function normLang(v) {
  if (typeof v !== 'string') return null;
  const s = v.trim().toLowerCase();
  if (!s) return null;
  if (s === 'ja' || s === 'jp' || s.startsWith('ja-') || s.startsWith('ja_')) return 'ja';
  if (s === 'zh' || s.startsWith('zh-') || s.startsWith('zh_')) return 'zh';
  if (s === 'en' || s.startsWith('en-') || s.startsWith('en_')) return 'en';
  return null;
}

function detectInitialLang() {
  try {
    const q = normLang(new URLSearchParams(location.search).get('lang'));
    if (q) return q;
  } catch (_) {}
  try {
    const saved = normLang(localStorage.getItem('raja_viewer_lang'));
    if (saved) return saved;
  } catch (_) {}
  const nav = normLang((navigator.languages && navigator.languages[0]) || navigator.language || '');
  return nav || 'en';
}

let currentLang = detectInitialLang();

function dict() {
  return I18N[currentLang] || I18N.en;
}

const ICONS = {
  search: '<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="11" cy="11" r="8"/><path d="m21 21-4.3-4.3"/></svg>',
  shield: '<svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z"/></svg>',
  lock: '<svg width="11" height="11" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><rect width="18" height="11" x="3" y="11" rx="2" ry="2"/><path d="M7 11V7a5 5 0 0 1 10 0v4"/></svg>',
  list: '<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M21 15V6"/><path d="M18.5 18a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5Z"/><path d="M12 12H3"/><path d="M16 6H3"/><path d="M12 18H3"/></svg>',
  trophy: '<svg width="15" height="15" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M6 9H4.5a2.5 2.5 0 0 1 0-5H6"/><path d="M18 9h1.5a2.5 2.5 0 0 0 0-5H18"/><path d="M4 22h16"/><path d="M10 14.66V17c0 .55-.47.98-.97 1.21C7.85 18.75 7 20.24 7 22"/><path d="M14 14.66V17c0 .55.47.98.97 1.21C16.15 18.75 17 20.24 17 22"/><path d="M18 2H6v7a6 6 0 0 0 12 0V2Z"/></svg>',
  music: '<svg width="16" height="16" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M9 18V5l12-2v13"/><circle cx="6" cy="18" r="3"/><circle cx="18" cy="16" r="3"/></svg>',
  plus: '<svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><path d="M5 12h14"/><path d="M12 5v14"/></svg>',
  check: '<svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.4" stroke-linecap="round" stroke-linejoin="round"><path d="M20 6 9 17l-5-5"/></svg>',
  ban: '<svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"/><path d="m4.9 4.9 14.2 14.2"/></svg>',
  chevLeft: '<svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="m15 18-6-6 6-6"/></svg>',
  chevRight: '<svg width="14" height="14" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="m9 18 6-6-6-6"/></svg>',
  user: '<svg width="13" height="13" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.1" stroke-linecap="round" stroke-linejoin="round"><path d="M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2"/><circle cx="12" cy="7" r="4"/></svg>',
  userLg: '<svg width="20" height="20" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M19 21v-2a4 4 0 0 0-4-4H9a4 4 0 0 0-4 4v2"/><circle cx="12" cy="7" r="4"/></svg>',
  edit: '<svg width="11" height="11" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"><path d="M17 3a2.85 2.83 0 1 1 4 4L7.5 20.5 2 22l1.5-5.5Z"/></svg>',
};

const MODE_LABELS = { 5: '5K', 7: '7K SP', 9: '9K PMS', 10: '10K DP', 14: '14K DP', 24: '24K', 25: '24K', 50: '48K' };

// Harmonized 11-tier Beatoraja Clear Lamp palette (HARD = incandescent silver-white)
const CLEAR_INFO = {
  0:  { text: 'NO PLAY',    color: '#66738a', bar: 'rgba(148, 163, 184, 0.22)', glow: 'none', dotGlow: 'none' },
  1:  { text: 'FAILED',     color: '#f87171', bar: '#ef4444',                   glow: 'none', dotGlow: 'none' },
  2:  { text: 'ASSIST',     color: '#c084fc', bar: '#a855f7',                   glow: 'none', dotGlow: 'none' },
  3:  { text: 'L-ASSIST',   color: '#d8b4fe', bar: '#c084fc',                   glow: 'none', dotGlow: 'none' },
  4:  { text: 'EASY',       color: '#4ade80', bar: '#22c55e',                   glow: 'none', dotGlow: 'none' },
  5:  { text: 'CLEAR',      color: '#38bdf8', bar: '#38bdf8',                   glow: '0 0 8px rgba(56, 189, 248, 0.45)',  dotGlow: '0 0 6px rgba(56, 189, 248, 0.5)' },
  6:  { text: 'HARD',       color: '#f8fafc', bar: '#ffffff',                   glow: '0 0 10px rgba(248, 250, 252, 0.72)', dotGlow: '0 0 7px rgba(248, 250, 252, 0.85)' },
  7:  { text: 'EX-HARD',    color: '#fbbf24', bar: '#f59e0b',                   glow: '0 0 10px rgba(251, 191, 36, 0.62)', dotGlow: '0 0 7px rgba(251, 191, 36, 0.72)' },
  8:  { text: 'FULL COMBO', color: '#7dd3fc', bar: 'linear-gradient(180deg,#38bdf8,#a78bfa,#f472b6)', glow: '0 0 10px rgba(125, 211, 252, 0.58)', dotGlow: '0 0 7px rgba(125, 211, 252, 0.7)' },
  9:  { text: 'PERFECT',    color: '#93c5fd', bar: 'linear-gradient(180deg,#93c5fd,#c084fc,#f9a8d4)', glow: '0 0 10px rgba(147, 197, 253, 0.60)', dotGlow: '0 0 7px rgba(147, 197, 253, 0.75)' },
  10: { text: 'MAX',        color: '#f9a8d4', bar: 'linear-gradient(180deg,#f9a8d4,#fde047,#7dd3fc)', glow: '0 0 12px rgba(249, 168, 212, 0.68)', dotGlow: '0 0 8px rgba(249, 168, 212, 0.82)' },
};

function clearLabel(val) {
  const n = Number(val) || 0;
  if (n === 0) return dict().clearNoPlay;
  return (CLEAR_INFO[n] || CLEAR_INFO[0]).text;
}

// Dark Jewel Difficulty Table Palette (OBSIDIAN DECK)
const TABLE_PALETTE = [
  { bg: 'rgba(56, 189, 248, 0.13)',  bd: 'rgba(56, 189, 248, 0.34)',  fg: '#7dd3fc', glow: 'rgba(56, 189, 248, 0.20)' },
  { bg: 'rgba(167, 139, 250, 0.14)', bd: 'rgba(167, 139, 250, 0.36)', fg: '#c4b5fd', glow: 'rgba(167, 139, 250, 0.20)' },
  { bg: 'rgba(251, 113, 133, 0.14)', bd: 'rgba(251, 113, 133, 0.36)', fg: '#fda4af', glow: 'rgba(251, 113, 133, 0.20)' },
  { bg: 'rgba(45, 212, 191, 0.13)',  bd: 'rgba(45, 212, 191, 0.34)',  fg: '#5eead4', glow: 'rgba(45, 212, 191, 0.18)' },
  { bg: 'rgba(251, 191, 36, 0.13)',  bd: 'rgba(251, 191, 36, 0.34)',  fg: '#fcd34d', glow: 'rgba(251, 191, 36, 0.18)' },
  { bg: 'rgba(232, 121, 249, 0.13)', bd: 'rgba(232, 121, 249, 0.34)', fg: '#f0abfc', glow: 'rgba(232, 121, 249, 0.18)' },
  { bg: 'rgba(251, 146, 60, 0.14)',  bd: 'rgba(251, 146, 60, 0.36)',  fg: '#fdba74', glow: 'rgba(251, 146, 60, 0.20)' },
  { bg: 'rgba(96, 165, 250, 0.14)',  bd: 'rgba(96, 165, 250, 0.36)',  fg: '#93c5fd', glow: 'rgba(96, 165, 250, 0.20)' },
  { bg: 'rgba(163, 230, 53, 0.12)',  bd: 'rgba(163, 230, 53, 0.32)',  fg: '#bef264', glow: 'rgba(163, 230, 53, 0.16)' },
  { bg: 'rgba(192, 132, 252, 0.13)', bd: 'rgba(192, 132, 252, 0.34)', fg: '#d8b4fe', glow: 'rgba(192, 132, 252, 0.18)' },
  { bg: 'rgba(244, 63, 94, 0.16)',   bd: 'rgba(244, 63, 94, 0.42)',   fg: '#fecdd3', glow: 'rgba(244, 63, 94, 0.24)' },
];
const NEUTRAL_PALETTE = {
  bg: 'rgba(255, 255, 255, 0.06)',
  bd: 'rgba(255, 255, 255, 0.16)',
  fg: '#e2e8f0',
  glow: 'rgba(56, 189, 248, 0.18)',
};
const EXTRA_PALETTE = {
  bg: 'rgba(148, 163, 184, 0.11)',
  bd: 'rgba(148, 163, 184, 0.28)',
  fg: '#cbd5e1',
  glow: 'rgba(148, 163, 184, 0.16)',
};

function getPalette(tag, name) {
  const s = ((tag || '') + ' ' + (name || '')).trim().toLowerCase();
  if (!s) return NEUTRAL_PALETTE;
  if (s.startsWith('sl') || s.includes('satellite')) return TABLE_PALETTE[0];
  if (s.startsWith('st') || s.includes('stella')) return TABLE_PALETTE[1];
  if (s.startsWith('★★') || s.includes('overjoy')) return TABLE_PALETTE[10];
  if (s.startsWith('★') || s.includes('第1発狂') || s.includes('insane')) return TABLE_PALETTE[2];
  if (s.startsWith('▼') || s.includes('第2発狂')) return TABLE_PALETTE[5];
  if (s.startsWith('ln') || s.includes('luminous') || s.includes('long')) return TABLE_PALETTE[3];
  if (s.startsWith('☆') || s.startsWith('▽') || s.includes('通常')) return TABLE_PALETTE[4];
  if (s.includes('皿') || s.includes('◎') || s.includes('scratch')) return TABLE_PALETTE[6];
  if (s.startsWith('sn') || s.includes('supernova')) return TABLE_PALETTE[7];
  if (s.startsWith('so') || s.includes('solar')) return TABLE_PALETTE[8];
  if (s.startsWith('dl') || s.includes('delay') || s.startsWith('///')) return TABLE_PALETTE[9];
  let h = 2166136261;
  for (let i = 0; i < s.length; i++) { h ^= s.charCodeAt(i); h = Math.imul(h, 16777619); }
  return TABLE_PALETTE[Math.abs(h) % TABLE_PALETTE.length];
}

function esc(s) {
  return String(s == null ? '' : s).replace(/[&<>"']/g, c => ({ '&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;' }[c]));
}
function fmtBadge(tag, lvl) {
  const t = String(tag || '').trim(), l = String(lvl || '').trim();
  if (!t) return l;
  if (!l) return t.length > 5 ? t.slice(0, 4) : t;
  if (l.startsWith(t)) return l;
  if (t.length > 4) return l;
  return t + l;
}
function fmtEmblem(tag, name) {
  const t = String(tag || '').trim();
  if (t && t.length <= 4) return t;
  const s = (t || String(name || '?')).replace(/難易度表|[(]仮[)]|（仮）|\\s+/g, '');
  return (s || '?').slice(0, 3);
}
function fmtSec(sec) {
  const n = Math.max(0, Math.round(Number(sec) || 0));
  const m = Math.floor(n / 60), s = n % 60;
  return m + ':' + String(s).padStart(2, '0');
}
function fmtCountdown(sec) {
  const n = Math.max(0, Math.round(Number(sec) || 0));
  const h = Math.floor(n / 3600);
  const m = Math.floor((n % 3600) / 60);
  const s = n % 60;
  if (h > 0) return h + ':' + String(m).padStart(2, '0') + ':' + String(s).padStart(2, '0');
  return String(m).padStart(2, '0') + ':' + String(s).padStart(2, '0');
}
function fmtTime(ms) {
  if (!ms) return '';
  const d = new Date(ms);
  return String(d.getHours()).padStart(2, '0') + ':' + String(d.getMinutes()).padStart(2, '0');
}
function fmtGuestAvatar(name) {
  const s = String(name || '').trim();
  if (!s) return dict().guestShort;
  const m = s.match(/_(\\d{2,4})$/);
  if (m) return m[1].slice(-2);
  return Array.from(s).slice(0, 2).join('').toUpperCase();
}

const NICK_LS_KEY = 'raja_nick_v1';
const NICK_CONFIRMED_KEY = 'raja_nick_confirmed_v1';
const NICK_COOKIE_NAME = 'raja_viewer_nick';
const NICK_SKIPPED_KEY = 'raja_nick_skipped';
const NICK_COOKIE_MAX_AGE = 31536000;
const AUTO_NICK_RE = /^(观众|访客|ゲスト|Guest)_\\d{4}$/;

function readLs(key) {
  try { return localStorage.getItem(key) || ''; } catch (_) { return ''; }
}
function writeLs(key, value) {
  try { localStorage.setItem(key, value); } catch (_) {}
}
function readCookie(name) {
  try {
    const raw = document.cookie || '';
    if (!raw) return '';
    const prefix = name + '=';
    const parts = raw.split(';');
    for (let i = 0; i < parts.length; i++) {
      const part = parts[i].trim();
      if (part.startsWith(prefix)) {
        const val = part.slice(prefix.length);
        try { return decodeURIComponent(val); } catch (_) { return val; }
      }
    }
  } catch (_) {}
  return '';
}
function writeCookie(name, value, maxAgeSec) {
  try {
    const ttl = Number.isFinite(maxAgeSec) ? Math.max(0, Math.floor(maxAgeSec)) : NICK_COOKIE_MAX_AGE;
    let cookie = name + '=' + encodeURIComponent(String(value == null ? '' : value))
      + '; path=/; max-age=' + ttl + '; SameSite=Lax';
    if (typeof location !== 'undefined' && location.protocol === 'https:') {
      cookie += '; Secure';
    }
    document.cookie = cookie;
  } catch (_) {}
}
function isAutoDefaultNick(name) {
  return AUTO_NICK_RE.test(String(name || '').trim());
}
function isNickSkippedInSession() {
  try { return sessionStorage.getItem(NICK_SKIPPED_KEY) === '1'; } catch (_) { return false; }
}

function getFingerprint() {
  let fp = '';
  try { fp = localStorage.getItem('raja_fp_v1') || ''; } catch (_) {}
  if (!fp) {
    const arr = new Uint8Array(12);
    crypto.getRandomValues(arr);
    fp = 'fp_' + Array.from(arr).map(b => b.toString(16).padStart(2, '0')).join('');
    try { localStorage.setItem('raja_fp_v1', fp); } catch (_) {}
  }
  return fp;
}
function initNicknameState() {
  const lsNick = readLs(NICK_LS_KEY).trim().slice(0, 20);
  const lsConfirmed = readLs(NICK_CONFIRMED_KEY) === '1';
  const cookieNick = readCookie(NICK_COOKIE_NAME).trim().slice(0, 20);
  const lsHasCustom = !!lsNick && !isAutoDefaultNick(lsNick);
  const confirmed = !!cookieNick || lsConfirmed || lsHasCustom;

  let resolved = '';
  if (lsNick && (lsConfirmed || lsHasCustom)) {
    resolved = lsNick;
  } else if (cookieNick) {
    resolved = cookieNick;
  } else if (lsNick) {
    resolved = lsNick;
  } else {
    resolved = dict().defaultNickPrefix + Math.floor(1000 + Math.random() * 9000);
    writeLs(NICK_LS_KEY, resolved);
  }

  if (confirmed) {
    if (lsNick !== resolved) writeLs(NICK_LS_KEY, resolved);
    if (!lsConfirmed) writeLs(NICK_CONFIRMED_KEY, '1');
    if (cookieNick !== resolved) writeCookie(NICK_COOKIE_NAME, resolved, NICK_COOKIE_MAX_AGE);
  }
  return { name: resolved, confirmed };
}
function loadMyIds() {
  try {
    const raw = localStorage.getItem('raja_myids_' + SLUG);
    return new Set(raw ? JSON.parse(raw) : []);
  } catch (_) { return new Set(); }
}
function saveMyIds() {
  try { localStorage.setItem('raja_myids_' + SLUG, JSON.stringify(Array.from(myQueueIds))); } catch (_) {}
}

const fpHash = getFingerprint();
const initNick = initNicknameState();
let guestName = initNick.name;
let hasConfirmedNick = initNick.confirmed;
let nickModalFirstVisit = false;
const myQueueIds = loadMyIds();

let roomState = null;
let roomClockOffsetMs = 0;
let roomClosed = false;
let hostOnline = true;
let selectedTable = '__all__';
let selectedFolder = -1;
let searchQuery = '';
let eligibleOnly = false;
let sortBy = 'default';
let mobileView = 'browse';

let curRows = [];
let curTotal = 0;
let curOffset = 0;
let loadingCharts = false;
let lastEpoch = null;
let lastRequestAt = 0;
let lastQuotaDotKey = '';
let modalSong = null;
let submittingReq = false;

const localCache = new Map();
const wsPending = new Map();
let wsRpcSeq = 0;
let ws = null;
let wsPingTimer = null;
let wsReconnectTimer = null;
let wsRetryAttempt = 0;
let fetchSeq = 0;
let searchTimer = null;
let toastTimer = null;

function normTables(raw) {
  if (!Array.isArray(raw)) return [];
  return raw.map(t => ({
    key: t.k != null ? t.k : t.key,
    tag: t.g != null ? t.g : (t.tag || ''),
    name: t.n != null ? t.n : (t.name || ''),
    enabled: t.e !== undefined ? t.e === 1 : true,
    minOrder: t.lo != null ? t.lo : 0,
    maxOrder: t.hi != null ? t.hi : 9999,
    songCount: t.c != null ? t.c : 0,
    folders: (t.f || t.folders || []).map(f => Array.isArray(f) ? { name: f[0], order: f[1] } : f),
  }));
}

function normRow(r) {
  if (Array.isArray(r)) {
    const flags = r[9] || 0;
    return {
      hash: r[0] || '',
      title: r[1] || '',
      artist: r[2] || '',
      badge: r[3] || '',
      clear: r[4] || 0,
      bp: r[5] != null ? r[5] : -1,
      notes: r[6] || 0,
      bpm: r[7] || '',
      lengthSec: r[8] || 0,
      hasLn: (flags & 1) !== 0,
      hasMine: (flags & 2) !== 0,
      hasSoflan: (flags & 4) !== 0,
      hardJudge: (flags & 8) !== 0,
      mode: (flags >> 4) & 0x3f,
    };
  }
  return {
    hash: r.md5 || r.sha256 || '',
    title: r.title || '',
    artist: r.artist || '',
    badge: fmtBadge(r.tableTag, r.tableLevel),
    clear: r.myClear || 0,
    bp: r.myBp != null ? r.myBp : -1,
    notes: r.notes || 0,
    bpm: String(r.bpm || ''),
    lengthSec: r.lengthSec || 0,
    hasLn: !!r.hasLn,
    hasMine: !!r.hasMine,
    hasSoflan: !!r.hasSoflan,
    hardJudge: false,
    mode: r.mode || 7,
  };
}

function getRules() {
  return (roomState && roomState.rules) || {
    maxQueueSize: 20, maxPerUser: 3, cooldownSec: 90,
    allowDuplicates: false, duplicateCooldownMin: 15, allowOutsideTables: true,
    notesMin: 0, notesMax: 99999, bpmMax: 999, lengthMaxSec: 600,
    lnPolicy: 'allow', minePolicy: 'allow', soflanPolicy: 'allow', keyModes: [7]
  };
}

function getCooldownRem() {
  const cd = getRules().cooldownSec || 0;
  if (cd <= 0 || !lastRequestAt) return 0;
  return Math.max(0, Math.ceil((lastRequestAt + cd * 1000 - Date.now()) / 1000));
}

function getQueueSet() {
  const set = new Set();
  const q = (roomState && roomState.queue) || [];
  for (const item of q) {
    if (item.md5) set.add(String(item.md5).toLowerCase());
    if (item.sha256) set.add(String(item.sha256).toLowerCase());
  }
  return set;
}

function getMyQueueCount() {
  const q = (roomState && roomState.queue) || [];
  let n = 0;
  for (const item of q) {
    if (myQueueIds.has(item.id)) n++;
  }
  return n;
}

function showToast(msg, isErr) {
  const el = document.getElementById('toast');
  el.textContent = msg;
  el.className = 'toast' + (isErr ? ' err' : '');
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.classList.add('hidden'), 2800);
}

function renderStaticIcons() {
  document.getElementById('icon-search-desk').innerHTML = ICONS.search;
  document.getElementById('icon-search-mob').innerHTML = ICONS.search;
  document.getElementById('icon-shield').innerHTML = ICONS.shield;
  document.getElementById('icon-queue-list').innerHTML = ICONS.list;
  document.getElementById('icon-trophy').innerHTML = ICONS.trophy;
  document.getElementById('icon-mob-music').innerHTML = ICONS.music;
  document.getElementById('icon-mob-queue').innerHTML = ICONS.list;
  document.getElementById('icon-mob-rules').innerHTML = ICONS.shield;
  document.getElementById('icon-chev-left').innerHTML = ICONS.chevLeft;
  document.getElementById('icon-chev-right').innerHTML = ICONS.chevRight;
  document.getElementById('icon-user-desk').innerHTML = ICONS.user;
  document.getElementById('icon-edit-desk').innerHTML = ICONS.edit;
  document.getElementById('icon-user-mob').innerHTML = ICONS.user;
  document.getElementById('icon-edit-mob').innerHTML = ICONS.edit;
  document.getElementById('icon-user-req').innerHTML = ICONS.user;
  document.getElementById('icon-nick-modal').innerHTML = ICONS.userLg;
}

function renderNickModalCopy() {
  const t = dict();
  document.getElementById('nick-modal-heading').textContent =
    nickModalFirstVisit ? t.nickModalHeadingFirst : t.nickModalHeadingEdit;
  document.getElementById('nick-modal-desc').textContent = t.nickModalDesc;
  document.getElementById('nick-modal-label').textContent = t.nickModalLabel;
  document.getElementById('nick-modal-input').placeholder = t.nickModalPlaceholder;
  document.getElementById('nick-modal-save').textContent = t.nickModalSave;
  document.getElementById('nick-modal-skip').textContent =
    nickModalFirstVisit ? t.nickModalSkip : t.cancelBtn;
  document.getElementById('nick-modal-storage').textContent = t.nickModalStorageBadge;
  document.getElementById('nick-modal-close').setAttribute('aria-label', t.closeAria);
}

function updateNickCharCount() {
  const inp = document.getElementById('nick-modal-input');
  document.getElementById('nick-modal-count').textContent = inp.value.length + '/20';
}

function persistNickname(rawName) {
  const v = String(rawName == null ? '' : rawName).trim().slice(0, 20);
  if (!v) {
    showToast(dict().toastNickEmpty, true);
    return false;
  }
  guestName = v;
  hasConfirmedNick = true;
  writeLs(NICK_LS_KEY, guestName);
  writeLs(NICK_CONFIRMED_KEY, '1');
  writeCookie(NICK_COOKIE_NAME, guestName, NICK_COOKIE_MAX_AGE);
  try { sessionStorage.removeItem(NICK_SKIPPED_KEY); } catch (_) {}
  renderHeaderAndIdentity();
  renderQueueAndHistory();
  if (modalSong && !document.getElementById('request-modal').classList.contains('hidden')) {
    renderRequestModalContent(modalSong);
  }
  showToast(dict().toastNickSaved(guestName), false);
  return true;
}

function openNickModal(isFirstVisit) {
  nickModalFirstVisit = !!isFirstVisit;
  renderNickModalCopy();
  const inp = document.getElementById('nick-modal-input');
  inp.value = nickModalFirstVisit ? '' : guestName;
  updateNickCharCount();
  document.getElementById('nick-modal').classList.remove('hidden');
  setTimeout(() => {
    inp.focus();
    if (!nickModalFirstVisit && inp.value) inp.select();
  }, 40);
}

function closeNickModal(markSkipped) {
  if (markSkipped && nickModalFirstVisit) {
    try { sessionStorage.setItem(NICK_SKIPPED_KEY, '1'); } catch (_) {}
  }
  document.getElementById('nick-modal').classList.add('hidden');
}

function saveNickModal() {
  const inp = document.getElementById('nick-modal-input');
  if (persistNickname(inp.value)) {
    closeNickModal(false);
  } else {
    inp.focus();
  }
}

function applyStaticI18n() {
  const t = dict();
  document.documentElement.lang = HTML_LANG[currentLang] || 'en';
  document.querySelectorAll('#lang-switch [data-lang]').forEach(btn => {
    btn.classList.toggle('active', btn.getAttribute('data-lang') === currentLang);
  });

  document.getElementById('search-input-desk').placeholder = t.searchPlaceholderDesk;
  document.getElementById('search-input-mob').placeholder = t.searchPlaceholderMob;
  document.getElementById('clear-search-desk').textContent = t.clearBtn;
  document.getElementById('clear-search-mob').textContent = t.clearBtn;
  document.getElementById('btn-rules-label').textContent = t.rulesBtn;
  const rulesBtn = document.getElementById('btn-rules');
  rulesBtn.setAttribute('aria-label', t.rulesBtn);
  rulesBtn.title = t.rulesBtn;
  const nickTopBtn = document.getElementById('btn-nick-topbar');
  nickTopBtn.setAttribute('aria-label', t.nickEditTitle);
  nickTopBtn.title = t.nickEditTitle;
  const nickMobBtn = document.getElementById('btn-nick-mob');
  nickMobBtn.setAttribute('aria-label', t.nickEditTitle);
  nickMobBtn.title = t.nickEditTitle;

  document.getElementById('closed-heading').textContent = t.closedHeading;
  document.getElementById('closed-reason').textContent = t.closedReason;

  document.getElementById('shelf-title-text').textContent = t.shelfTitle;
  document.getElementById('shelf-nav-label-text').textContent = t.shelfDragHint;
  document.getElementById('shelf-prev').setAttribute('aria-label', t.shelfPrevAria);
  document.getElementById('shelf-next').setAttribute('aria-label', t.shelfNextAria);
  document.getElementById('shelf-track').title = t.shelfTrackTitle;

  document.getElementById('label-hide-unavail').textContent = t.hideUnavailable;
  document.getElementById('opt-sort-default').textContent = t.sortDefault;
  document.getElementById('opt-sort-notes').textContent = t.sortNotes;
  document.getElementById('opt-sort-unhard').textContent = t.sortUnhard;

  document.getElementById('btn-rename-open').textContent = t.renameBtn;
  document.getElementById('guest-rename-input').placeholder = t.renamePlaceholder;
  document.getElementById('btn-rename-save').textContent = t.saveBtn;
  document.getElementById('btn-rename-cancel').textContent = t.cancelBtn;
  document.getElementById('queue-heading-text').textContent = t.queueHeading;
  document.getElementById('history-heading-text').textContent = t.historyHeading;
  document.getElementById('history-live-text').textContent = t.liveSync;

  document.getElementById('mob-browse-label').textContent = t.mobBrowse;
  document.getElementById('mob-rules-label').textContent = t.mobRules;

  document.getElementById('req-modal-nick-label').textContent = t.reqNickLabel;
  document.getElementById('req-modal-edit-nick').textContent = t.reqNickEdit;
  document.getElementById('req-note-label').textContent = t.noteLabel;
  document.getElementById('req-modal-note').placeholder = t.notePlaceholder;
  document.getElementById('req-modal-cancel').textContent = t.cancelBtn;
  document.getElementById('req-modal-close').setAttribute('aria-label', t.closeAria);
  document.getElementById('rules-modal-heading').textContent = t.rulesHeading;
  document.getElementById('rules-modal-close').setAttribute('aria-label', t.closeAria);
  renderNickModalCopy();

  document.getElementById('req-preset-chips').innerHTML = t.presets.map(p =>
    '<button type="button" class="preset-chip" data-preset="' + esc(p.text) + '">' + esc(p.label) + '</button>'
  ).join('');
}

function setLanguage(next, persist) {
  const lang = I18N[next] ? next : 'en';
  currentLang = lang;
  if (persist) {
    try { localStorage.setItem('raja_viewer_lang', lang); } catch (_) {}
    try {
      const u = new URL(location.href);
      if (u.searchParams.has('lang')) {
        u.searchParams.set('lang', lang);
        history.replaceState(null, '', u.toString());
      }
    } catch (_) {}
  }
  applyStaticI18n();
  renderHeaderAndIdentity();
  renderTableShelf();
  renderLevelPillsAndNotice();
  renderTracklist();
  renderQueueAndHistory();
  if (modalSong && !document.getElementById('request-modal').classList.contains('hidden')) {
    renderRequestModalContent(modalSong);
  }
  if (!document.getElementById('rules-modal').classList.contains('hidden')) {
    renderRulesModalBody();
  }
  if (ws && ws.readyState === WebSocket.OPEN) {
    try { ws.send(JSON.stringify({ type: 'set_lang', lang: currentLang })); } catch (_) {}
  }
}

function renderHeaderAndIdentity() {
  const t = dict();
  const st = roomState || {};
  const rules = getRules();
  const roomOpen = st.roomOpen !== false && hostOnline && !roomClosed;
  const pName = st.playerName || 'BMS';
  const rName = st.roomName || t.defaultRoomName(pName);
  document.title = rName + ' — ' + t.pageTitleSuffix;
  document.getElementById('room-avatar-text').textContent = pName.replace(/\\s+/g, '').slice(0, 2).toUpperCase() || 'BM';
  document.getElementById('room-title').textContent = rName;

  const statusText = !hostOnline ? t.statusReconnecting : roomOpen ? t.statusOnline : t.statusPaused;
  const dot = document.getElementById('live-dot');
  const chip = document.getElementById('room-status-chip');
  dot.className = 'live-dot' + (roomOpen ? '' : ' closed');
  chip.textContent = statusText;
  chip.className = 'status-chip' + (roomOpen ? '' : ' closed');

  const mobDot = document.getElementById('mob-status-dot');
  const mobText = document.getElementById('mob-status-text');
  mobDot.className = 'mob-ribbon-dot' + (roomOpen ? '' : ' closed');
  mobText.textContent = statusText;
  mobText.style.color = roomOpen ? 'var(--ok)' : 'var(--danger)';

  const intakeChip = document.getElementById('room-intake-chip');
  const mobIntakeChip = document.getElementById('mob-intake-chip');
  const intakeParts = [];
  const closeAt = Number(st.intakeCloseAtMs || 0);
  let intakeWarn = false;
  if (closeAt > 0) {
    const remSec = Math.ceil((closeAt - (Date.now() + roomClockOffsetMs)) / 1000);
    if (remSec > 0) {
      intakeParts.push(t.intakeRem(fmtCountdown(remSec)));
      if (remSec <= 60) intakeWarn = true;
    } else {
      intakeParts.push(t.intakeExpired);
      intakeWarn = true;
    }
  }
  const lim = Number(st.sessionRequestLimit || 0);
  const cnt = Number(st.sessionRequestCount || 0);
  if (lim > 0) {
    const rem = Math.max(0, lim - cnt);
    intakeParts.push(rem === 0 ? t.capFull(lim) : t.capRem(rem, lim));
    if (rem <= 2) intakeWarn = true;
  }
  if (intakeParts.length) {
    const intakeStr = intakeParts.join(' · ');
    intakeChip.textContent = intakeStr;
    intakeChip.className = 'status-chip tabular-nums ' + (intakeWarn ? 'warn' : 'intake');
    mobIntakeChip.textContent = intakeStr;
    mobIntakeChip.className = 'mob-ribbon-pill tabular-nums' + (intakeWarn ? ' warn' : '');
  } else {
    intakeChip.classList.add('hidden');
    mobIntakeChip.classList.add('hidden');
  }

  const tables = normTables(st.tables);
  const openTables = tables.filter(tb => tb.enabled);
  const modes = (rules.keyModes || [7]).map(m => MODE_LABELS[m] || (m + 'K')).join('/');
  const previews = openTables.slice(0, 3).map(tb => {
    const fs = tb.folders || [];
    if (!fs.length) return tb.name;
    const lo = fs.find(f => f.order >= tb.minOrder) || fs[0];
    let hi = fs[fs.length - 1];
    for (let i = fs.length - 1; i >= 0; i--) { if (fs[i].order <= tb.maxOrder) { hi = fs[i]; break; } }
    return fmtBadge(tb.tag, lo.name) + '–' + fmtBadge(tb.tag, hi.name);
  });
  const tblSummary = t.subOpenTables(previews.join(' / '), openTables.length);
  const lenText = rules.lengthMaxSec > 0 ? t.maxLen(fmtSec(rules.lengthMaxSec)) : t.noTimeLimit;
  document.getElementById('room-subtitle').textContent =
    !roomState ? t.syncingLibrary : (st.dbReady === false ? t.loadingLocalDb : t.subSummaryLine(modes, tblSummary, lenText));
  document.getElementById('mob-mode-chip').textContent = modes;

  document.getElementById('guest-avatar').textContent = fmtGuestAvatar(guestName);
  document.getElementById('guest-name-label').textContent = guestName;
  document.getElementById('nick-topbar-label').textContent = guestName;
  document.getElementById('nick-mob-label').textContent = guestName;
  document.getElementById('btn-nick-topbar').classList.toggle('unconfirmed', !hasConfirmedNick);
  document.getElementById('btn-nick-mob').classList.toggle('unconfirmed', !hasConfirmedNick);
  const mine = getMyQueueCount();
  const maxU = Number(rules.maxPerUser || 0);
  document.getElementById('guest-quota-label').textContent = t.guestQuota(mine, maxU || '∞');

  const qDotKey = mine + '/' + maxU;
  if (qDotKey !== lastQuotaDotKey) {
    lastQuotaDotKey = qDotKey;
    const dotsEl = document.getElementById('guest-quota-dots');
    if (maxU > 0 && maxU <= 8) {
      const atMax = mine >= maxU;
      let dHtml = '';
      for (let i = 0; i < maxU; i++) {
        const cls = i < mine ? (atMax ? 'q-dot full' : 'q-dot used') : 'q-dot';
        dHtml += '<span class="' + cls + '"></span>';
      }
      dotsEl.innerHTML = dHtml;
      dotsEl.classList.remove('hidden');
    } else {
      dotsEl.innerHTML = '';
      dotsEl.classList.add('hidden');
    }
  }

  const cd = getCooldownRem();
  const cdBar = document.getElementById('guest-cooldown-bar');
  if (cd > 0) {
    cdBar.textContent = t.cooldownBar(cd);
    cdBar.classList.remove('hidden');
  } else {
    cdBar.classList.add('hidden');
  }

  const colBrowse = document.getElementById('col-browse');
  const colQueue = document.getElementById('col-queue');
  const tabBrowse = document.getElementById('mob-tab-browse');
  const tabQueue = document.getElementById('mob-tab-queue');
  if (mobileView === 'queue') {
    colBrowse.classList.add('mob-hide');
    colQueue.classList.remove('mob-hide');
    tabQueue.classList.add('active');
    tabBrowse.classList.remove('active');
  } else {
    colBrowse.classList.remove('mob-hide');
    colQueue.classList.add('mob-hide');
    tabBrowse.classList.add('active');
    tabQueue.classList.remove('active');
  }
  const qLen = (st.queue || []).length;
  document.getElementById('mob-queue-label').textContent = t.mobQueue(qLen);
}

function renderTableShelf() {
  const t = dict();
  const st = roomState || {};
  const rules = getRules();
  const tables = normTables(st.tables);
  const shelf = document.getElementById('table-shelf');
  const prevScroll = shelf.scrollLeft;

  document.getElementById('table-shelf-section').style.opacity = searchQuery.trim() ? '0.52' : '1';
  const openCnt = tables.filter(tb => tb.enabled).length;
  document.getElementById('table-summary-hint').textContent =
    tables.length ? t.shelfSummary(tables.length, openCnt) : '';

  const tiles = [
    { key: '__all__', symbol: 'ALL', title: t.tileAllTitle, sub: t.tileAllSub, pal: NEUTRAL_PALETTE, enabled: true },
  ];
  for (const tb of tables) {
    const fs = tb.folders || [];
    let sub = t.tileLockedSub;
    if (tb.enabled) {
      if (fs.length) {
        const lo = fs.find(f => f.order >= tb.minOrder) || fs[0];
        let hi = fs[fs.length - 1];
        for (let i = fs.length - 1; i >= 0; i--) { if (fs[i].order <= tb.maxOrder) { hi = fs[i]; break; } }
        sub = fmtBadge(tb.tag, lo.name) + ' ~ ' + fmtBadge(tb.tag, hi.name);
      } else {
        sub = t.tileOpenSub;
      }
    }
    tiles.push({
      key: tb.key,
      symbol: fmtEmblem(tb.tag, tb.name),
      title: tb.name || tb.tag,
      sub,
      pal: getPalette(tb.tag, tb.name),
      enabled: tb.enabled,
    });
  }
  tiles.push({
    key: '__extra__',
    symbol: 'DB',
    title: t.tileExtraTitle,
    sub: rules.allowOutsideTables !== false ? t.tileExtraOpen : t.tileExtraClosed,
    pal: EXTRA_PALETTE,
    enabled: rules.allowOutsideTables !== false,
  });

  shelf.innerHTML = tiles.map(it => {
    const active = selectedTable === it.key;
    return '<button type="button" data-table-key="' + esc(it.key) + '" class="table-tile' + (active ? ' active' : '') + (it.enabled ? '' : ' disabled') + '" style="--tile-glow:' + it.pal.glow + '">' +
      '<div class="tile-top">' +
        '<div class="tile-emblem" style="background:' + it.pal.bg + ';border-color:' + it.pal.bd + ';color:' + it.pal.fg + '">' + esc(it.symbol) + '</div>' +
        (!it.enabled ? '<span class="tile-lock">' + ICONS.lock + '</span>' : (active ? '<span class="tile-dot"></span>' : '')) +
      '</div>' +
      '<div class="tile-name truncate">' + esc(it.title) + '</div>' +
      '<div class="tile-sub truncate tabular-nums' + (it.enabled ? '' : ' locked') + '">' + esc(it.sub) + '</div>' +
    '</button>';
  }).join('');

  shelf.scrollLeft = prevScroll;
  requestAnimationFrame(syncShelfScrollUI);
}

function syncShelfScrollUI() {
  const shelf = document.getElementById('table-shelf');
  if (!shelf) return;
  const maxScroll = Math.max(0, shelf.scrollWidth - shelf.clientWidth);
  const sl = shelf.scrollLeft;
  document.getElementById('shelf-prev').disabled = sl <= 2;
  document.getElementById('shelf-next').disabled = sl >= maxScroll - 2;
  document.getElementById('shelf-fade-left').style.opacity = sl > 8 ? '1' : '0';
  document.getElementById('shelf-fade-right').style.opacity = maxScroll - sl > 8 ? '1' : '0';
  const track = document.getElementById('shelf-track');
  const thumb = document.getElementById('shelf-thumb');
  if (maxScroll <= 2) {
    thumb.style.width = '100%';
    thumb.style.transform = 'translateX(0px)';
  } else {
    const tw = track.clientWidth;
    const ratio = shelf.clientWidth / shelf.scrollWidth;
    const thumbW = Math.max(32, Math.round(tw * ratio));
    const thumbX = Math.round((sl / maxScroll) * (tw - thumbW));
    thumb.style.width = thumbW + 'px';
    thumb.style.transform = 'translateX(' + thumbX + 'px)';
  }
}

function syncLevelFadeUI() {
  const pills = document.getElementById('level-pills');
  const maxScroll = Math.max(0, pills.scrollWidth - pills.clientWidth);
  document.getElementById('level-fade-left').style.opacity = pills.scrollLeft > 6 ? '1' : '0';
  document.getElementById('level-fade-right').style.opacity = maxScroll - pills.scrollLeft > 6 ? '1' : '0';
}

function renderLevelPillsAndNotice() {
  const t = dict();
  const wrap = document.getElementById('level-pills-wrap');
  const pills = document.getElementById('level-pills');
  const notice = document.getElementById('table-notice');
  const tables = normTables(roomState && roomState.tables);

  if (searchQuery.trim() || selectedTable === '__all__' || selectedTable === '__extra__') {
    wrap.classList.add('hidden');
    pills.innerHTML = '';
    if (selectedTable === '__extra__' && getRules().allowOutsideTables === false && !searchQuery.trim()) {
      notice.className = 'notice-banner';
      notice.innerHTML = '<span style="color:var(--danger);display:inline-flex">' + ICONS.ban + '</span><span>' + esc(t.noticeOutsideClosed) + '</span>';
    } else {
      notice.classList.add('hidden');
    }
    return;
  }

  const tbl = tables.find(tb => tb.key === selectedTable);
  if (!tbl) {
    wrap.classList.add('hidden');
    notice.classList.add('hidden');
    return;
  }
  const fs = tbl.folders || [];
  if (!fs.length) {
    wrap.classList.add('hidden');
  } else {
    wrap.classList.remove('hidden');
    const allActive = selectedFolder === -1;
    let html = '<button type="button" data-folder-order="-1" class="lvl-pill' + (allActive ? ' active' : '') + '">' + esc(t.levelAll) + '</button>';
    for (const f of fs) {
      const inRange = tbl.enabled && f.order >= tbl.minOrder && f.order <= tbl.maxOrder;
      const active = selectedFolder === f.order;
      html += '<button type="button" data-folder-order="' + f.order + '" class="lvl-pill' + (active ? ' active' : '') + (!inRange && !active ? ' locked' : '') + '">' +
        (!inRange ? ICONS.lock : '') + '<span>' + esc(fmtBadge(tbl.tag, f.name)) + '</span></button>';
    }
    pills.innerHTML = html;
    requestAnimationFrame(syncLevelFadeUI);
  }

  if (!tbl.enabled) {
    notice.className = 'notice-banner';
    notice.innerHTML = '<span style="color:var(--danger);display:inline-flex">' + ICONS.ban + '</span><span>' + t.noticeTableClosed(esc(tbl.name)) + '</span>';
  } else if (selectedFolder >= 0 && (selectedFolder < tbl.minOrder || selectedFolder > tbl.maxOrder)) {
    notice.className = 'notice-banner warn';
    notice.innerHTML = '<span style="color:var(--warn);display:inline-flex">' + ICONS.lock + '</span><span>' + esc(t.noticeOutOfRange) + '</span>';
  } else {
    notice.classList.add('hidden');
  }
}

function evalRowState(row, qSet) {
  const t = dict();
  const st = roomState || {};
  const rules = getRules();
  const inQueue = qSet.has(String(row.hash || '').toLowerCase());
  const reasons = [];
  if (st.roomOpen === false || !hostOnline) reasons.push(t.reasonPaused);
  if (inQueue) reasons.push(t.reasonInQueue);
  if (rules.maxQueueSize > 0 && (st.queue || []).length >= rules.maxQueueSize) reasons.push(t.reasonQueueFull);
  const mine = getMyQueueCount();
  if (rules.maxPerUser > 0 && mine >= rules.maxPerUser) reasons.push(t.reasonUserCap(mine, rules.maxPerUser));
  const cd = getCooldownRem();
  if (cd > 0) reasons.push(t.reasonCooldown(cd));
  return { ok: reasons.length === 0, inQueue, reason: reasons[0] || '' };
}

function renderTracklist() {
  const t = dict();
  const rowsEl = document.getElementById('tracklist-rows');
  const headingEl = document.getElementById('tracklist-heading');
  const countEl = document.getElementById('tracklist-count');
  const moreWrap = document.getElementById('tracklist-more');
  const tables = normTables(roomState && roomState.tables);
  const q = searchQuery.trim();

  if (q) {
    headingEl.textContent = t.headingSearch(q);
  } else if (selectedTable === '__all__') {
    headingEl.textContent = t.headingAll;
  } else if (selectedTable === '__extra__') {
    headingEl.textContent = t.headingExtra;
  } else {
    const tbl = tables.find(tb => tb.key === selectedTable);
    if (tbl) {
      const fld = selectedFolder >= 0 ? (tbl.folders || []).find(f => f.order === selectedFolder) : null;
      headingEl.textContent = fld ? (tbl.name + ' · ' + fmtBadge(tbl.tag, fld.name)) : tbl.name;
    } else {
      headingEl.textContent = t.headingDefault;
    }
  }

  if (loadingCharts && !curRows.length) {
    countEl.textContent = 'SYNC';
    moreWrap.classList.add('hidden');
    rowsEl.innerHTML = '<div class="empty-state"><div class="empty-state-title" style="color:var(--ink-secondary)">' + esc(t.loadingCharts) + '</div></div>';
    return;
  }

  const qSet = getQueueSet();
  let items = curRows.map((row, idx) => ({ row, idx, ev: evalRowState(row, qSet) }));
  if (eligibleOnly) items = items.filter(x => x.ev.ok);
  if (sortBy === 'notes_desc') {
    items.sort((a, b) => (b.row.notes || 0) - (a.row.notes || 0));
  } else if (sortBy === 'unhard') {
    items.sort((a, b) => (a.row.clear >= 6 ? 1 : 0) - (b.row.clear >= 6 ? 1 : 0));
  }

  countEl.textContent = curTotal > items.length ? t.countPartial(items.length, curTotal) : t.countTotal(items.length);

  if (!items.length) {
    moreWrap.classList.add('hidden');
    rowsEl.innerHTML = '<div class="empty-state"><div class="empty-state-title">' + esc(t.emptyChartsTitle) + '</div><div class="empty-state-sub">' + esc(t.emptyChartsSub) + '</div></div>';
    return;
  }

  rowsEl.innerHTML = items.map(({ row: s, idx, ev }) => {
    const pal = getPalette(s.badge, '');
    const cl = CLEAR_INFO[s.clear] || CLEAR_INFO[0];
    const clText = clearLabel(s.clear);
    const tags = [];
    if (s.mode && s.mode !== 7) tags.push({ label: MODE_LABELS[s.mode] || (s.mode + 'K'), cls: 'feat-mode' });
    if (s.hasLn) tags.push({ label: t.featLn, cls: 'feat-ln' });
    if (s.hasMine) tags.push({ label: t.featMine, cls: 'feat-mine' });
    if (s.hasSoflan) tags.push({ label: t.featSoflan, cls: 'feat-soflan' });
    if (s.hardJudge) tags.push({ label: t.featJudge, cls: 'feat-judge' });

    const metaParts = [];
    if (s.artist) metaParts.push('<span class="track-artist truncate">' + esc(s.artist) + '</span>');
    if (s.notes > 0) metaParts.push('<span class="meta-stat">' + s.notes.toLocaleString() + ' notes</span>');
    if (s.lengthSec > 0) metaParts.push('<span class="meta-stat">' + fmtSec(s.lengthSec) + '</span>');
    if (s.bpm) metaParts.push('<span class="meta-stat">' + esc(s.bpm) + ' BPM</span>');
    metaParts.push('<span class="clear-inline" style="color:' + cl.color + '"><span class="clear-dot" style="background:' + cl.color + ';box-shadow:' + cl.dotGlow + '"></span>' + esc(clText) + (s.bp >= 0 ? (' (BP ' + s.bp + ')') : '') + '</span>');

    let actionHtml = '';
    if (ev.inQueue) {
      actionHtml = '<span class="chip-queued">' + ICONS.check + '<span>' + esc(t.chipQueued) + '</span></span>';
    } else if (ev.ok) {
      actionHtml = '<button type="button" data-req-idx="' + idx + '" class="btn-req">' + ICONS.plus + '<span>' + esc(t.btnRequest) + '</span></button>';
    } else {
      actionHtml = '<span class="chip-locked">' + ICONS.lock + '<span>' + esc(t.chipLocked) + '</span></span>';
    }

    return '<div class="track-row ' + (ev.ok ? 'ok' : 'dim') + '">' +
      '<span class="row-lamp" style="background:' + cl.bar + ';box-shadow:' + cl.glow + '"></span>' +
      '<div class="track-swatch" style="background:' + pal.bg + ';border-color:' + pal.bd + ';color:' + pal.fg + '">' + esc(s.badge || 'BMS') + '</div>' +
      '<div class="track-main">' +
        '<div class="track-title-row">' +
          '<span class="track-title truncate">' + esc(s.title) + '</span>' +
          tags.map(tg => '<span class="feat-tag ' + tg.cls + '">' + esc(tg.label) + '</span>').join('') +
        '</div>' +
        '<div class="track-meta tabular-nums">' + metaParts.join('<span class="meta-sep">·</span>') + '</div>' +
        (!ev.ok && !ev.inQueue ? '<div class="track-reason">' + esc(ev.reason) + '</div>' : '') +
      '</div>' +
      actionHtml +
    '</div>';
  }).join('');

  if (!q && curRows.length < curTotal) {
    moreWrap.classList.remove('hidden');
    document.getElementById('btn-load-more').textContent = loadingCharts ? t.loadingMore : t.btnLoadMore(curRows.length, curTotal);
  } else {
    moreWrap.classList.add('hidden');
  }
}

function renderQueueAndHistory() {
  const t = dict();
  const st = roomState || {};
  const rules = getRules();
  const q = st.queue || [];
  document.getElementById('queue-count-badge').textContent = q.length + (rules.maxQueueSize ? ('/' + rules.maxQueueSize) : '');

  const qEl = document.getElementById('queue-list');
  if (!q.length) {
    qEl.innerHTML = '<div style="padding:28px 16px;text-align:center;font-size:12px;color:var(--ink-muted)">' + esc(t.queueEmpty) + '</div>';
  } else {
    qEl.innerHTML = q.map((item, i) => {
      const badge = item.levelBadge || fmtBadge(item.tableTag, item.tableLevel);
      const pal = getPalette(item.tableTag || badge, '');
      const isMine = myQueueIds.has(item.id);
      const who = isMine ? '<span class="me-badge">' + esc(t.badgeMe) + '</span>' : '<span class="truncate">' + esc(item.requesterName || t.viewerFallback) + '</span>';
      const numLabel = String(i + 1).padStart(2, '0');
      return '<div class="queue-item' + (i === 0 ? ' is-first' : '') + '">' +
        '<div class="queue-num" style="background:' + pal.bg + ';border-color:' + pal.bd + ';color:' + pal.fg + '">' + numLabel + '</div>' +
        '<div class="queue-body">' +
          '<div class="queue-top">' +
            '<span class="queue-title truncate">' + esc(item.title) + '</span>' +
            '<span class="queue-lvl mono">' + esc(badge) + '</span>' +
          '</div>' +
          '<div class="queue-sub">' +
            '<span class="queue-meta-left">' +
              (i === 0 ? '<span class="next-badge">NEXT</span>' : '') +
              who +
              '<span style="color:var(--ink-faint)">·</span>' +
              '<span style="color:var(--ink-muted);white-space:nowrap">' + esc(item.pinned ? t.statusPinned : t.statusWaiting) + '</span>' +
            '</span>' +
            (isMine ? '<button type="button" data-withdraw-id="' + esc(item.id) + '" class="withdraw-btn">' + esc(t.withdrawBtn) + '</button>' : '') +
          '</div>' +
          (item.note ? '<div class="queue-note">' + esc(t.quoteNote(item.note)) + '</div>' : '') +
        '</div>' +
      '</div>';
    }).join('');
  }

  const hist = st.history && st.history.length ? st.history : (st.lastResult ? [st.lastResult] : []);
  const hEl = document.getElementById('history-list');
  if (!hist.length) {
    hEl.innerHTML = '<div style="padding:24px 16px;text-align:center;font-size:12px;color:var(--ink-muted)">' + esc(t.historyEmpty) + '</div>';
  } else {
    hEl.innerHTML = hist.slice(0, 6).map(h => {
      const clearVal = h.clear != null ? h.clear : 5;
      const cl = CLEAR_INFO[clearVal] || CLEAR_INFO[5];
      const clText = clearLabel(clearVal);
      const bpTxt = typeof h.minbp === 'number' && h.minbp >= 0 ? (' · BP ' + h.minbp) : '';
      const timeTxt = h.finishedAt ? (' · ' + fmtTime(h.finishedAt)) : '';
      const whoName = h.requesterName || t.hostSelfPick;
      return '<div class="history-item">' +
        '<span class="row-lamp" style="background:' + cl.bar + ';box-shadow:' + cl.glow + '"></span>' +
        '<div style="min-width:0">' +
          '<div class="history-title truncate">' + esc(h.title) + '</div>' +
          '<div class="history-sub">' + esc(t.historyReqBy(whoName)) + timeTxt + '</div>' +
        '</div>' +
        '<div class="history-res tabular-nums" style="color:' + cl.color + '">' + esc(clText) + bpTxt + '</div>' +
      '</div>';
    }).join('');
  }
}

function renderRequestModalContent(row) {
  const t = dict();
  const pal = getPalette(row.badge, '');
  const sw = document.getElementById('req-modal-swatch');
  sw.textContent = row.badge || 'BMS';
  sw.style.background = pal.bg;
  sw.style.borderColor = pal.bd;
  sw.style.color = pal.fg;
  document.getElementById('req-modal-title').textContent = row.title;
  document.getElementById('req-modal-sub').textContent = row.artist || t.unknownArtist;
  document.getElementById('req-modal-stats').innerHTML =
    '<div class="stat-cell"><div class="stat-label">' + esc(t.statNotes) + '</div><div class="stat-val">' + (row.notes ? row.notes.toLocaleString() : '—') + '</div></div>' +
    '<div class="stat-cell"><div class="stat-label">' + esc(t.statLength) + '</div><div class="stat-val">' + (row.lengthSec ? fmtSec(row.lengthSec) : '—') + '</div></div>' +
    '<div class="stat-cell"><div class="stat-label">' + esc(t.statTempo) + '</div><div class="stat-val">' + (row.bpm ? (esc(row.bpm) + ' BPM') : '—') + '</div></div>';
  document.getElementById('req-modal-nick-value').textContent = guestName;
  const submitBtn = document.getElementById('req-modal-submit');
  submitBtn.textContent = submittingReq ? t.submittingReq : t.submitReq;
}

function openRequestModal(row) {
  modalSong = row;
  renderRequestModalContent(row);
  const noteInp = document.getElementById('req-modal-note');
  noteInp.value = '';
  document.getElementById('req-modal-submit').disabled = false;
  document.getElementById('request-modal').classList.remove('hidden');
  setTimeout(() => noteInp.focus(), 40);
}

function closeRequestModal() {
  modalSong = null;
  document.getElementById('request-modal').classList.add('hidden');
}

async function confirmModalRequest() {
  if (!modalSong || submittingReq) return;
  const t = dict();
  submittingReq = true;
  const btn = document.getElementById('req-modal-submit');
  btn.disabled = true;
  btn.textContent = t.submittingReq;
  const note = document.getElementById('req-modal-note').value.trim().slice(0, 60);
  try {
    const resp = await fetch('/api/r/' + encodeURIComponent(SLUG) + '/request', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        hash: modalSong.hash,
        tableKey: (selectedTable === '__all__' || selectedTable === '__extra__') ? '' : selectedTable,
        nickname: guestName,
        note,
        fingerprintHash: fpHash,
        lang: currentLang,
      }),
    });
    const data = await resp.json();
    if (data.ok) {
      if (data.item && data.item.id) {
        myQueueIds.add(data.item.id);
        saveMyIds();
      }
      lastRequestAt = Date.now();
      const title = modalSong.title;
      closeRequestModal();
      showToast(dict().toastReqOk(title), false);
      renderHeaderAndIdentity();
      renderTracklist();
    } else {
      showToast(data.error || dict().toastReqFail, true);
      btn.disabled = false;
      btn.textContent = dict().submitReq;
    }
  } catch (_) {
    showToast(dict().toastNetErr, true);
    btn.disabled = false;
    btn.textContent = dict().submitReq;
  } finally {
    submittingReq = false;
  }
}

async function withdrawMine(id) {
  try {
    const resp = await fetch('/api/r/' + encodeURIComponent(SLUG) + '/withdraw', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ id, fingerprintHash: fpHash, lang: currentLang }),
    });
    const data = await resp.json();
    if (data.ok) {
      myQueueIds.delete(id);
      saveMyIds();
      showToast(dict().toastWithdrawOk, false);
    } else {
      showToast(data.error || dict().toastWithdrawFail, true);
    }
  } catch (_) {
    showToast(dict().toastWithdrawNetErr, true);
  }
}

function renderRulesModalBody() {
  const t = dict();
  const r = getRules();
  const tables = normTables(roomState && roomState.tables);
  const boolRow = (ok, label, extra) =>
    '<div class="rules-row"><span style="color:var(--ink-secondary)">' + esc(label) + '</span><span style="display:inline-flex;align-items:center;gap:4px;font-weight:600;color:' + (ok ? 'var(--ok)' : 'var(--danger)') + '">' + (ok ? ICONS.check : ICONS.ban) + '<span>' + esc(extra || (ok ? t.ruleAllow : t.ruleBan)) + '</span></span></div>';

  const modesStr = (r.keyModes || [7]).map(m => MODE_LABELS[m] || (m + 'K')).join(t.ruleModeSep);
  const lnText = r.lnPolicy === 'only' ? t.ruleLnOnly : (r.lnPolicy === 'ban' ? t.ruleBan : t.ruleAllow);

  document.getElementById('rules-modal-body').innerHTML =
    '<div class="rules-group">' +
      '<div class="rules-row"><span style="color:var(--ink-secondary)">' + esc(t.ruleKeyModes) + '</span><span class="mono" style="font-weight:600;color:var(--ink-primary)">' + esc(modesStr) + '</span></div>' +
      '<div class="rules-row"><span style="color:var(--ink-secondary)">' + esc(t.ruleLenNotes) + '</span><span class="mono tabular-nums" style="font-weight:600;color:var(--ink-primary)">' + esc(r.lengthMaxSec ? ('≤ ' + fmtSec(r.lengthMaxSec)) : t.noTimeLimit) + ' · ' + (r.notesMin || 0) + '–' + (r.notesMax < 99999 ? r.notesMax : '∞') + ' notes</span></div>' +
      '<div class="rules-row"><span style="color:var(--ink-secondary)">' + esc(t.ruleBpmMax) + '</span><span class="mono tabular-nums" style="font-weight:600;color:var(--ink-primary)">' + esc(r.bpmMax && r.bpmMax < 999 ? ('≤ ' + r.bpmMax + ' BPM') : t.ruleUnlimited) + '</span></div>' +
      '<div class="rules-row"><span style="color:var(--ink-secondary)">' + esc(t.ruleQuotaCooldown) + '</span><span class="mono tabular-nums" style="font-weight:600;color:var(--ink-primary)">' + esc(t.ruleQuotaVal(r.maxPerUser, r.cooldownSec || 0)) + '</span></div>' +
    '</div>' +
    '<div class="rules-group">' +
      boolRow(r.lnPolicy !== 'ban', t.ruleLn, lnText) +
      boolRow(r.minePolicy !== 'ban', t.ruleMine) +
      boolRow(r.soflanPolicy !== 'ban', t.ruleSoflan) +
      boolRow(r.allowOutsideTables !== false, t.ruleOutside) +
      boolRow(!!r.allowDuplicates, t.ruleDuplicates) +
    '</div>' +
    '<div>' +
      '<div style="display:flex;align-items:center;justify-content:space-between;margin-bottom:9px">' +
        '<span class="eyebrow">DIFFICULTY TABLE RANGES</span>' +
        '<span style="font-size:11.5px;color:var(--ink-muted)" class="mono tabular-nums">' + esc(t.ruleTablesCount(tables.length)) + '</span>' +
      '</div>' +
      '<div class="rules-tables-grid">' +
        tables.map(tb => {
          const fs = tb.folders || [];
          const pal = getPalette(tb.tag, tb.name);
          let rangeTxt = t.ruleTableClosed;
          if (tb.enabled && fs.length) {
            const lo = fs.find(f => f.order >= tb.minOrder) || fs[0];
            let hi = fs[fs.length - 1];
            for (let i = fs.length - 1; i >= 0; i--) { if (fs[i].order <= tb.maxOrder) { hi = fs[i]; break; } }
            rangeTxt = fmtBadge(tb.tag, lo.name) + ' – ' + fmtBadge(tb.tag, hi.name);
          } else if (tb.enabled) {
            rangeTxt = t.ruleTableOpen;
          }
          return '<div class="rules-table-pill">' +
            '<div class="rules-table-left">' +
              '<span class="rules-mini-badge" style="background:' + pal.bg + ';border-color:' + pal.bd + ';color:' + pal.fg + '">' + esc(fmtEmblem(tb.tag, tb.name)) + '</span>' +
              '<span class="truncate" style="font-weight:550;color:var(--ink-primary)">' + esc(tb.name) + '</span>' +
            '</div>' +
            '<span class="mono tabular-nums" style="flex-shrink:0;font-size:11.5px;font-weight:600;color:' + (tb.enabled ? '#7dd3fc' : 'var(--danger)') + '">' + esc(rangeTxt) + '</span>' +
          '</div>';
        }).join('') +
      '</div>' +
    '</div>';
}

function openRulesModal() {
  renderRulesModalBody();
  document.getElementById('rules-modal').classList.remove('hidden');
}

function fetchEdgeHttp(action, body) {
  return fetch('/api/r/' + encodeURIComponent(SLUG) + '/' + action, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ ...body, lang: currentLang }),
  }).then(r => r.json()).catch(() => ({ r: [], t: 0 }));
}

function callEdge(action, body) {
  const key = action + ':' + JSON.stringify(body);
  if (localCache.has(key)) return Promise.resolve(localCache.get(key));
  const remember = data => {
    if (data && (Array.isArray(data.r) || Array.isArray(data.items))) {
      if (localCache.size >= 120) localCache.delete(localCache.keys().next().value);
      localCache.set(key, data);
    }
    return data;
  };
  if (ws && ws.readyState === WebSocket.OPEN) {
    const id = 'c' + (++wsRpcSeq);
    return new Promise(resolve => {
      const fallbackToHttp = () => {
        fetchEdgeHttp(action, body).then(d => resolve(remember(d)));
      };
      const timer = setTimeout(() => {
        wsPending.delete(id);
        fallbackToHttp();
      }, 6500);
      wsPending.set(id, { resolve: d => resolve(remember(d)), fallback: fallbackToHttp, timer });
      try {
        ws.send(JSON.stringify({ type: action, id, body, lang: currentLang }));
      } catch (_) {
        clearTimeout(timer);
        wsPending.delete(id);
        fallbackToHttp();
      }
    });
  }
  return fetchEdgeHttp(action, body).then(remember);
}

async function loadCharts(append) {
  if (roomClosed) return;
  const seq = ++fetchSeq;
  const q = searchQuery.trim();
  const offset = append ? curOffset : 0;
  loadingCharts = true;
  if (!append) { curRows = []; renderTracklist(); }
  else { renderTracklist(); }

  let data;
  if (q) {
    data = await callEdge('search', { query: q, tableKey: '', limit: 50 });
  } else {
    data = await callEdge('browse', { tableKey: selectedTable, folderOrder: selectedFolder, offset, limit: 60 });
  }
  if (seq !== fetchSeq) return;
  loadingCharts = false;
  if (data && data.ok === false && data.error) {
    showToast(data.error, true);
  }
  const raw = (data && (data.r || data.items)) || [];
  const rows = raw.map(normRow);
  curTotal = (data && (data.t != null ? data.t : data.total)) || rows.length;
  if (append) {
    curRows = curRows.concat(rows);
  } else {
    curRows = rows;
  }
  curOffset = curRows.length;
  renderTracklist();
}

function applyRoomState(st) {
  const prevDbReady = roomState && roomState.dbReady;
  roomState = st;
  if (st && st.serverNowMs) roomClockOffsetMs = st.serverNowMs - Date.now();
  hostOnline = true;
  if (st.cacheEpoch !== undefined && st.cacheEpoch !== lastEpoch) {
    localCache.clear();
    lastEpoch = st.cacheEpoch;
  }
  if (st.initTableKey && st.initPage && Array.isArray(st.initPage.r)) {
    const initKey = 'browse:' + JSON.stringify({ tableKey: st.initTableKey, folderOrder: -1, offset: 0, limit: 60 });
    localCache.set(initKey, st.initPage);
  }

  renderHeaderAndIdentity();
  renderTableShelf();
  renderLevelPillsAndNotice();
  renderQueueAndHistory();

  if (curRows.length === 0 && st.dbReady && !searchQuery.trim()) {
    if (selectedTable === st.initTableKey && selectedFolder === -1 && st.initPage && Array.isArray(st.initPage.r)) {
      curRows = st.initPage.r.map(normRow);
      curTotal = st.initPage.t != null ? st.initPage.t : curRows.length;
      curOffset = curRows.length;
      loadingCharts = false;
      renderTracklist();
    } else {
      loadCharts(false);
    }
  } else if (!prevDbReady && st.dbReady) {
    loadCharts(false);
  } else {
    renderTracklist();
  }
}

function scheduleWsReconnect() {
  if (roomClosed || wsReconnectTimer) return;
  const delays = [1800, 3000, 5000, 8000];
  const waitMs = delays[Math.min(wsRetryAttempt, delays.length - 1)];
  wsRetryAttempt++;
  wsReconnectTimer = setTimeout(() => {
    wsReconnectTimer = null;
    connectWs();
  }, waitMs);
}

function connectWs() {
  if (roomClosed) return;
  if (wsReconnectTimer) { clearTimeout(wsReconnectTimer); wsReconnectTimer = null; }
  if (wsPingTimer) { clearInterval(wsPingTimer); wsPingTimer = null; }
  const proto = location.protocol === 'https:' ? 'wss:' : 'ws:';
  const sock = new WebSocket(proto + '//' + location.host + '/ws/viewer?room=' + encodeURIComponent(SLUG) + '&lang=' + encodeURIComponent(currentLang));
  ws = sock;
  sock.onopen = () => {
    if (ws !== sock) return;
    wsRetryAttempt = 0;
    wsPingTimer = setInterval(() => {
      if (!roomClosed && ws === sock && sock.readyState === WebSocket.OPEN) {
        try { sock.send('ping'); } catch (_) {}
      }
    }, 25000);
  };
  sock.onmessage = evt => {
    try {
      const msg = JSON.parse(evt.data);
      if (msg.type === 'state' && msg.state) {
        applyRoomState(msg.state);
      } else if (msg.type === 'rpc_res' && msg.id) {
        const p = wsPending.get(msg.id);
        if (p) { wsPending.delete(msg.id); clearTimeout(p.timer); p.resolve(msg.data); }
      } else if (msg.type === 'host_offline') {
        hostOnline = false;
        renderHeaderAndIdentity();
        renderTracklist();
      } else if (msg.type === 'room_closed') {
        roomClosed = true;
        if (wsPingTimer) { clearInterval(wsPingTimer); wsPingTimer = null; }
        closeNickModal(false);
        closeRequestModal();
        document.getElementById('viewer-workspace').classList.add('hidden');
        document.getElementById('closed-banner').classList.remove('hidden');
        renderHeaderAndIdentity();
      }
    } catch (_) {}
  };
  sock.onclose = () => {
    if (ws === sock) {
      ws = null;
      if (wsPingTimer) { clearInterval(wsPingTimer); wsPingTimer = null; }
    }
    const pendingList = Array.from(wsPending.entries());
    wsPending.clear();
    for (const [, p] of pendingList) {
      clearTimeout(p.timer);
      if (!roomClosed && p.fallback) p.fallback();
      else p.resolve({ r: [], t: 0 });
    }
    if (!roomClosed) scheduleWsReconnect();
  };
}

function handleSearch(val) {
  searchQuery = val;
  const d = document.getElementById('search-input-desk');
  const m = document.getElementById('search-input-mob');
  if (d.value !== val) d.value = val;
  if (m.value !== val) m.value = val;
  const has = val.trim().length > 0;
  document.getElementById('clear-search-desk').classList.toggle('hidden', !has);
  document.getElementById('clear-search-mob').classList.toggle('hidden', !has);
  renderTableShelf();
  renderLevelPillsAndNotice();
  clearTimeout(searchTimer);
  searchTimer = setTimeout(() => loadCharts(false), has ? 200 : 0);
}

function attachHorizontalScroller(el, onScroll) {
  if (!el) return;
  let down = false, startX = 0, startLeft = 0, dragged = false, suppress = false;
  el.addEventListener('scroll', onScroll, { passive: true });
  el.addEventListener('wheel', e => {
    if (el.scrollWidth <= el.clientWidth + 2) return;
    if (Math.abs(e.deltaY) > Math.abs(e.deltaX)) {
      e.preventDefault();
      el.scrollLeft += e.deltaY;
    }
  }, { passive: false });
  el.addEventListener('mousedown', e => {
    if (e.button !== 0) return;
    down = true; dragged = false; startX = e.pageX; startLeft = el.scrollLeft;
  });
  window.addEventListener('mousemove', e => {
    if (!down) return;
    const dx = e.pageX - startX;
    if (!dragged && Math.abs(dx) > 6) dragged = true;
    if (dragged) el.scrollLeft = startLeft - dx;
  });
  window.addEventListener('mouseup', () => {
    if (!down) return;
    down = false;
    if (dragged) { suppress = true; setTimeout(() => { suppress = false; }, 0); }
  });
  el.addEventListener('click', e => {
    if (suppress) { e.preventDefault(); e.stopPropagation(); suppress = false; }
  }, true);
}

// Wire events
renderStaticIcons();
applyStaticI18n();

document.getElementById('lang-switch').addEventListener('click', e => {
  const btn = e.target.closest('[data-lang]');
  if (!btn) return;
  setLanguage(btn.getAttribute('data-lang'), true);
});

document.getElementById('search-input-desk').addEventListener('input', e => handleSearch(e.target.value));
document.getElementById('search-input-mob').addEventListener('input', e => handleSearch(e.target.value));
document.getElementById('clear-search-desk').addEventListener('click', () => handleSearch(''));
document.getElementById('clear-search-mob').addEventListener('click', () => handleSearch(''));
document.getElementById('btn-rules').addEventListener('click', openRulesModal);
document.getElementById('mob-tab-rules').addEventListener('click', openRulesModal);
document.getElementById('btn-nick-topbar').addEventListener('click', () => openNickModal(false));
document.getElementById('btn-nick-mob').addEventListener('click', () => openNickModal(false));
document.getElementById('req-modal-edit-nick').addEventListener('click', () => openNickModal(false));
document.getElementById('nick-modal-save').addEventListener('click', saveNickModal);
document.getElementById('nick-modal-skip').addEventListener('click', () => closeNickModal(true));
document.getElementById('nick-modal-close').addEventListener('click', () => closeNickModal(true));
document.getElementById('nick-modal').addEventListener('click', e => { if (e.target.id === 'nick-modal') closeNickModal(true); });
document.getElementById('nick-modal-input').addEventListener('input', updateNickCharCount);
document.getElementById('nick-modal-input').addEventListener('keydown', e => {
  if (e.key === 'Enter') { e.preventDefault(); saveNickModal(); }
  if (e.key === 'Escape') { e.stopPropagation(); closeNickModal(true); }
});
document.getElementById('rules-modal-close').addEventListener('click', () => document.getElementById('rules-modal').classList.add('hidden'));
document.getElementById('rules-modal').addEventListener('click', e => { if (e.target.id === 'rules-modal') document.getElementById('rules-modal').classList.add('hidden'); });

document.getElementById('shelf-prev').addEventListener('click', () => {
  const s = document.getElementById('table-shelf');
  s.scrollBy({ left: -Math.max(260, Math.round(s.clientWidth * 0.72)), behavior: 'smooth' });
});
document.getElementById('shelf-next').addEventListener('click', () => {
  const s = document.getElementById('table-shelf');
  s.scrollBy({ left: Math.max(260, Math.round(s.clientWidth * 0.72)), behavior: 'smooth' });
});

// Real drag-to-scrub on scrollbar thumb AND track (mouse + touch via Pointer Events)
(function initShelfTrackScrubber() {
  const track = document.getElementById('shelf-track');
  const thumb = document.getElementById('shelf-thumb');
  const shelf = document.getElementById('table-shelf');
  let scrubbing = false;
  let grabOffset = 0;

  function applyClientX(clientX) {
    const maxScroll = Math.max(0, shelf.scrollWidth - shelf.clientWidth);
    if (maxScroll <= 1) return;
    const rect = track.getBoundingClientRect();
    const thumbW = Math.max(24, thumb.getBoundingClientRect().width);
    const travel = Math.max(1, rect.width - thumbW);
    const leftPx = Math.max(0, Math.min(travel, clientX - rect.left - grabOffset));
    shelf.scrollLeft = (leftPx / travel) * maxScroll;
    syncShelfScrollUI();
  }

  track.addEventListener('pointerdown', e => {
    if (e.button !== 0 && e.pointerType === 'mouse') return;
    e.preventDefault();
    scrubbing = true;
    track.classList.add('dragging');
    const thumbRect = thumb.getBoundingClientRect();
    if (e.clientX >= thumbRect.left && e.clientX <= thumbRect.right) {
      grabOffset = e.clientX - thumbRect.left;
    } else {
      grabOffset = thumbRect.width / 2;
      applyClientX(e.clientX);
    }
    try { track.setPointerCapture(e.pointerId); } catch (_) {}
  });
  track.addEventListener('pointermove', e => {
    if (!scrubbing) return;
    e.preventDefault();
    applyClientX(e.clientX);
  });
  const endScrub = e => {
    if (!scrubbing) return;
    scrubbing = false;
    track.classList.remove('dragging');
    try { track.releasePointerCapture(e.pointerId); } catch (_) {}
  };
  track.addEventListener('pointerup', endScrub);
  track.addEventListener('pointercancel', endScrub);
})();

document.getElementById('table-shelf').addEventListener('click', e => {
  const btn = e.target.closest('[data-table-key]');
  if (!btn) return;
  selectedTable = btn.getAttribute('data-table-key');
  selectedFolder = -1;
  renderTableShelf();
  renderLevelPillsAndNotice();
  const activeTile = document.querySelector('#table-shelf .table-tile.active');
  if (activeTile) activeTile.scrollIntoView({ behavior: 'smooth', inline: 'nearest', block: 'nearest' });
  loadCharts(false);
});

document.getElementById('level-pills').addEventListener('click', e => {
  const btn = e.target.closest('[data-folder-order]');
  if (!btn) return;
  selectedFolder = Number(btn.getAttribute('data-folder-order'));
  renderLevelPillsAndNotice();
  loadCharts(false);
});

document.getElementById('switch-eligible').addEventListener('click', () => {
  eligibleOnly = !eligibleOnly;
  document.getElementById('switch-eligible').setAttribute('data-on', String(eligibleOnly));
  renderTracklist();
});
document.getElementById('sort-select').addEventListener('change', e => {
  sortBy = e.target.value;
  renderTracklist();
});
document.getElementById('btn-load-more').addEventListener('click', () => loadCharts(true));

document.getElementById('tracklist-rows').addEventListener('click', e => {
  const btn = e.target.closest('[data-req-idx]');
  if (!btn) return;
  const idx = Number(btn.getAttribute('data-req-idx'));
  if (curRows[idx]) openRequestModal(curRows[idx]);
});

document.getElementById('queue-list').addEventListener('click', e => {
  const btn = e.target.closest('[data-withdraw-id]');
  if (btn) withdrawMine(btn.getAttribute('data-withdraw-id'));
});

document.getElementById('req-modal-close').addEventListener('click', closeRequestModal);
document.getElementById('req-modal-cancel').addEventListener('click', closeRequestModal);
document.getElementById('req-modal-submit').addEventListener('click', confirmModalRequest);
document.getElementById('request-modal').addEventListener('click', e => { if (e.target.id === 'request-modal') closeRequestModal(); });
document.getElementById('req-modal-note').addEventListener('keydown', e => { if (e.key === 'Enter') confirmModalRequest(); });
document.getElementById('req-preset-chips').addEventListener('click', e => {
  const btn = e.target.closest('[data-preset]');
  if (!btn) return;
  document.getElementById('req-modal-note').value = btn.getAttribute('data-preset') || '';
  document.getElementById('req-modal-note').focus();
});

window.addEventListener('keydown', e => {
  if (e.key !== 'Escape') return;
  if (!document.getElementById('nick-modal').classList.contains('hidden')) {
    closeNickModal(true);
    return;
  }
  if (!document.getElementById('request-modal').classList.contains('hidden')) closeRequestModal();
  if (!document.getElementById('rules-modal').classList.contains('hidden')) document.getElementById('rules-modal').classList.add('hidden');
});

document.getElementById('btn-rename-open').addEventListener('click', () => {
  document.getElementById('guest-display-row').classList.add('hidden');
  document.getElementById('btn-rename-open').classList.add('hidden');
  document.getElementById('guest-rename-row').classList.remove('hidden');
  const inp = document.getElementById('guest-rename-input');
  inp.value = guestName;
  inp.focus();
  inp.select();
});
function closeRename() {
  document.getElementById('guest-rename-row').classList.add('hidden');
  document.getElementById('guest-display-row').classList.remove('hidden');
  document.getElementById('btn-rename-open').classList.remove('hidden');
}
function saveRename() {
  const v = document.getElementById('guest-rename-input').value;
  if (persistNickname(v)) {
    closeRename();
  }
}
document.getElementById('btn-rename-save').addEventListener('click', saveRename);
document.getElementById('btn-rename-cancel').addEventListener('click', closeRename);
document.getElementById('guest-rename-input').addEventListener('keydown', e => {
  if (e.key === 'Enter') saveRename();
  if (e.key === 'Escape') closeRename();
});

document.getElementById('mob-tab-browse').addEventListener('click', () => { mobileView = 'browse'; renderHeaderAndIdentity(); });
document.getElementById('mob-tab-queue').addEventListener('click', () => { mobileView = 'queue'; renderHeaderAndIdentity(); });

attachHorizontalScroller(document.getElementById('table-shelf'), syncShelfScrollUI);
attachHorizontalScroller(document.getElementById('level-pills'), syncLevelFadeUI);
window.addEventListener('resize', () => { syncShelfScrollUI(); syncLevelFadeUI(); });

setInterval(() => {
  const hasTimer = roomState && Number(roomState.intakeCloseAtMs || 0) > 0;
  if (!lastRequestAt && !hasTimer) return;
  const rem = getCooldownRem();
  renderHeaderAndIdentity();
  if (lastRequestAt && rem === 0) {
    lastRequestAt = 0;
    renderTracklist();
  }
}, 1000);

if (INIT_STATE) {
  applyRoomState(INIT_STATE);
} else {
  renderHeaderAndIdentity();
}
if (!roomClosed && !hasConfirmedNick && !isNickSkippedInSession()) {
  openNickModal(true);
}
connectWs();
</script>
</body>
</html>`;
}

function escapeHtml(raw: string): string {
  return raw
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;")
    .replace(/'/g, "&#39;");
}

function safeJson(value: unknown): string {
  return JSON.stringify(value)
    .replace(/</g, "\\u003c")
    .replace(/>/g, "\\u003e")
    .replace(/&/g, "\\u0026")
    .replace(/\u2028/g, "\\u2028")
    .replace(/\u2029/g, "\\u2029");
}
