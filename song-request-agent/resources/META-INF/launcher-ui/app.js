(function () {
  "use strict";

  const DEFAULT_WORKER_PUBLIC_URL = "https://req.otogame-lab.com";
  const DEFAULT_WORKER_WS_URL = "wss://req.otogame-lab.com";
  const DEFAULT_IN_GAME_MENU_KEY = "HOME";
  const DEFAULT_FOLDER_NAME = "[REQUEST]";

  const CLEAR_LABELS = [
    { label: "NO PLAY", tone: "neutral" },
    { label: "FAILED", tone: "danger" },
    { label: "ASSIST", tone: "warn" },
    { label: "L-ASSIST", tone: "warn" },
    { label: "EASY", tone: "success" },
    { label: "NORMAL", tone: "accent" },
    { label: "HARD", tone: "neutral" },
    { label: "EX-HARD", tone: "warn" },
    { label: "FULL COMBO", tone: "accent" },
    { label: "PERFECT", tone: "accent" },
    { label: "MAX", tone: "accent" },
  ];

  const KEY_MODES = [
    { id: 5, label: "5K" },
    { id: 7, label: "7K" },
    { id: 9, label: "9K" },
    { id: 14, label: "14K" },
  ];

  const I18N = {
    zh: {
      loading: "正在加载点歌插件配置与难度表...",
      standaloneTitle: "观众点歌插件设置界面",
      standaloneDesc:
        "此页面由 RajaLauncher 动态挂载，需要通过 RajaLauncher 宿主桥接 (window.RajaLauncher) 读取本地配置、难度表并与游戏内点歌服务通信。请在 RajaLauncher 左侧栏中启用并打开本插件。",
      title: "直播间远程点歌与 OBS 挂件",
      subtitle:
        "无需额外开窗口或重启游戏：通过 JavaAgent 在游戏内动态同步 [REQUEST] 文件夹，并自动捕获所有 11 种 Clear Lamp 状态。",
      statusRunning: "运行中",
      statusGameStopped: "游戏未启动",
      refresh: "刷新",
      enablePluginTitle: "启用点歌 JavaAgent 插件",
      enablePluginAria: "启用点歌插件",
      enablePluginDesc:
        "兼容原版 beatoraja 与 Endless Dream · 每次启动游戏自动生成一次性随机点歌链接，退出即销毁。",
      inGameMenuBadge: "游戏内菜单",
      rotateRoom: "重置本局房间码",
      workerOnline: "公网点歌房在线",
      statusWaitingGame: "等待游戏启动后生成本局随机点歌码",
      statusStandby: "待启动",
      statusNoRelay: "未配置公网 Worker 地址（仅本地 OBS / 局域网可用）",
      statusConnecting: "正在连接公网点歌中转...",
      statusConnectFailed: "连接失败，重试中",
      statusInvalidRelay: "中转地址无效",
      statusReconnecting: "中转连接已断开，重连中...",
      statusRelayError: "中转连接异常，重连中...",
      statusInitializing: "初始化中",
      toastMounted: "已挂载点歌 JavaAgent 插件",
      toastUnmounted: "已停用点歌插件",
      toastSaved: "点歌配置与规则已保存",
      toastRotated: "已生成本局新点歌链接",
      toastActionDone: "操作已生效",
      toastCopied: "已复制到剪贴板",
      errStartGameFirst: "请先启动游戏，服务随游戏开启后再打开网页控制台",
      errGameNotRunning: "游戏当前未运行，该实时队列操作需在 Beatoraja 启动后执行",
      tabOverview: "二维码与 OBS 挂件",
      tabQueue: "待播队列 & 历史",
      tabTables: "难度表区间",
      tabRules: "规则设置 & 黑名单",
      roomIntakeLabel: "点歌开关",
      roomOpenBadge: "开放点歌中",
      roomPausedBadge: "已暂停收歌",
      timerLabel: "定时截止",
      timerClear: "清除定时",
      timerLeftPrefix: "剩余",
      sessionCountLabel: "本场已点",
      qrWaitHint: "打开开关并启动游戏后，自动生成本局专属点歌码",
      viewerEntryTitle: "观众扫码点歌入口",
      viewerEntryDesc:
        "观众扫码即可浏览你启用的难度表并搜索本机已有谱面；本场游戏结束后自动作废防灌水。",
      viewerUrlPlaceholder: "未启动或未配置 Worker 公网域名",
      copy: "复制",
      copied: "已复制",
      lanAdminTitle: "手机局域网房主控制台",
      lanAdminDesc:
        "同一 Wi-Fi 下手机扫码打开，直接触控置顶、切歌、改难度表或拉黑设备指纹。",
      openAdminTitle: "在浏览器中打开本机控制台",
      obsTitle: "OBS 浏览器源透明挂件",
      obsHint:
        "建议尺寸：540 × 720（720p 默认）/ 720 × 1080（1080p 高清），透明底且随控制台实时联动",
      obsStyleLabel: "视觉风格：",
      obsStyleV1: "V1 毛玻璃暗色",
      obsStyleV2: "V2 极简描边",
      obsStyleV3: "V3 浅色卡片",
      obsModeLabel: "显示内容：",
      obsModeAll: "二维码与队列并排",
      obsModeQueue: "仅状态与队列",
      obsModeQr: "仅二维码",
      obsResLabel: "分辨率预设：",
      obsResCompact: "紧凑 380×560",
      obsQrBaseSize: "二维码尺寸",
      obsScaleLabel: "整体缩放",
      obsOpacityLabel: "背景不透明度",
      obsMaxQueueLabel: "最多显示队列",
      obsShowTimerLabel: "显示倒计时 / 限量进度",
      obsShowLastResultLabel: "显示刚打完成绩",
      copyObsUrl: "复制 OBS 地址",
      copyQrSource: "复制二维码源",
      copyQueueSource: "复制队列源",
      obsSplitHint:
        "分开摆放时，在 OBS 添加两个浏览器源，分别粘贴二维码和队列地址。",
      obsScaleNote:
        "并排时二维码随布局缩放，独立二维码源按基准尺寸显示。修改参数会自动保存并实时同步到 OBS。",
      quickGuideTitle: "快速上手指南",
      quickGuideSubtitle: "3 步开启直播点歌，支持游戏内快捷键与手机控场",
      quickStep1:
        "打开上方插件开关并启动 Beatoraja / Endless Dream，系统将自动生成本局一次性公网点歌链接与二维码。",
      quickStep2:
        "在 OBS 添加「浏览器源」，粘贴上方 OBS 地址（建议 540×720 或 720×1080），即可展示透明底点歌挂件。",
      quickStep3:
        "游戏内按快捷键（默认 HOME）可随时呼出点歌管理菜单；也可扫码在手机端置顶、切歌或调整难度表。",
      lastPlayedPrefix: "刚打完：",
      requesterPrefix: "点歌：",
      liveQueueTitle: "实时待播队列",
      clearQueue: "清空待播",
      pinnedBadge: "置顶",
      pinAction: "置顶",
      removeAction: "移除",
      removeActionTitle: "移出队列",
      banAction: "拉黑",
      banActionTitle: "拉黑该用户设备指纹",
      defaultBanReason: "主播拉黑",
      queueEmptyRunning: "当前暂无待播点歌",
      queueEmptyStopped:
        "游戏未启动；启动游戏后观众点歌将自动加入 [REQUEST] 文件夹",
      historyTitle: "近期演奏历史",
      historyEmpty: "本场游戏暂无已完成的演奏记录",
      tablesTitle: "本机难度表与开放星级范围",
      tablesDesc:
        "仅启用与框定范围内的谱面才会在观众点歌页出现并被允许点播。",
      allowOutsideTablesLabel: "允许点播未收录在任何难度表中的本地谱面",
      allowOutsideTablesDesc:
        "关闭后，观众仅能搜索并点播下方已启用难度表与星级范围内的谱面。",
      tablesEmpty: "未在当前实例目录检测到 .bmt 难度表文件。",
      saving: "保存中...",
      saveTables: "保存表区间",
      rulesTitle: "规则过滤、网络与快捷键",
      saveAndSync: "保存并同步",
      roomNameLabel: "自定义房间名称（留空自动使用玩家名）",
      roomNamePlaceholder: "例如：今夜发狂 BMS 点歌房",
      folderNameLabel: "游戏内文件夹名称",
      pluginLangLabel: "插件 / 挂件语言",
      langAuto: "自动跟随系统 (auto)",
      workerUrlLabel: "公网点歌中转地址（已默认就绪）",
      portLabel: "本地服务端口 (默认 2626)",
      lanPinLabel: "局域网控制台 PIN 码",
      lanPinPlaceholder: "4位数字",
      menuKeyLabel: "游戏内管理菜单快捷键（默认 HOME，无冲突）",
      menuKeyHome: "HOME（推荐默认 · 无冲突）",
      menuKeyEnd: "END（无冲突）",
      menuKeyInsert: "INSERT（ED 与 ModMenu 共用）",
      menuKeyNone: "NONE（禁用游戏内菜单快捷键）",
      menuKeyCustomSuffix: "（游戏内自定义）",
      maxQueueLabel: "总队列上限",
      maxPerUserLabel: "每人同时在列上限",
      cooldownLabel: "单人点歌冷却 (秒)",
      sessionLimitLabel: "本场总点歌限量 (0=不限)",
      dupCooldownLabel: "同曲防重复冷却 (分钟)",
      notesMinLabel: "最小物量 (Notes)",
      notesMaxLabel: "最大物量 (Notes)",
      bpmMaxLabel: "BPM 上限 (0=不限)",
      lengthMaxLabel: "最长时长 (秒, 0=不限)",
      lnPolicyLabel: "长条 (LN / CN / HCN)",
      policyAllow: "允许",
      lnBan: "禁用长条",
      lnOnly: "仅限长条",
      minePolicyLabel: "地雷谱面",
      mineBan: "禁用地雷",
      soflanPolicyLabel: "变速 / 停顿 (Soflan)",
      soflanBan: "禁用变速",
      keyModesLabel: "允许的键位模式",
      allowDuplicatesLabel: "允许队列或冷却期内重复点同一首歌",
      autoRemoveLabel: "歌曲打完自动从队列消单",
      removeOnlyOnClearLabel: "仅当过关 (Easy 及以上) 才消单，失败留在队列中",
      songBlacklistLabel: "屏蔽曲名 / 关键词黑名单",
      songBlacklistPlaceholder: "输入屏蔽关键词后点击添加",
      addKeyword: "添加",
      songBlacklistEmpty: "未设置曲名关键词屏蔽",
      blacklistTitle: "设备指纹 & IP 黑名单",
      fingerprintLabel: "指纹",
      ipHashLabel: "IP散列",
      unbanAction: "解除拉黑",
      blacklistEmpty: "暂无黑名单用户",
      advancedTitle: "高级选项：自建或更换 Cloudflare Workers 中转域名",
      advancedSubtitle: "默认已连接内置公网 Workers 中转服务，通常无需改动",
      advancedStep1Prefix: "如需自建或修改中转页面源码，可编辑 ",
      advancedStep1Suffix: "（位于 Beatoraja-Song-Request 独立仓库）。",
      advancedStep2Prefix: "在该目录执行 ",
      advancedStep2Suffix: " 即可部署到你自己的 Cloudflare 账号。",
      advancedStep3:
        "如需切换新域名，把新地址填入上方「公网点歌中转地址」并保存即可。",
    },
    ja: {
      loading: "リクエストプラグインの設定と難易度表を読み込み中...",
      standaloneTitle: "リクエスト配信プラグイン設定",
      standaloneDesc:
        "このページは RajaLauncher のプラグインホスト（window.RajaLauncher）経由で動作します。RajaLauncher のサイドバーからプラグインを有効化して開いてください。",
      title: "配信リクエスト・OBS オーバーレイ",
      subtitle:
        "別ウィンドウや再起動不要：JavaAgent でゲーム内の [REQUEST] フォルダをリアルタイム同期し、全 11 種の Clear Lamp を自動取得します。",
      statusRunning: "稼働中",
      statusGameStopped: "ゲーム未起動",
      refresh: "更新",
      enablePluginTitle: "リクエスト JavaAgent プラグインを有効化",
      enablePluginAria: "リクエストプラグインを有効化",
      enablePluginDesc:
        "本家 beatoraja・Endless Dream 対応 · ゲーム起動ごとに使い捨てのランダムリクエスト URL を自動発行し、終了時に自動破棄します。",
      inGameMenuBadge: "ゲーム内メニュー",
      rotateRoom: "ルームコードを再発行",
      workerOnline: "公開リクエストルーム稼働中",
      statusWaitingGame: "ゲーム起動後に今回のリクエストコードを発行",
      statusStandby: "待機中",
      statusNoRelay: "公開リレー URL 未設定（ローカル OBS・LAN 管理のみ）",
      statusConnecting: "公開リレーに接続中...",
      statusConnectFailed: "接続失敗・再試行中",
      statusInvalidRelay: "リレー URL が無効です",
      statusReconnecting: "リレー切断・再接続中...",
      statusRelayError: "リレー通信エラー・再接続中...",
      statusInitializing: "準備中",
      toastMounted: "リクエスト JavaAgent プラグインを有効にしました",
      toastUnmounted: "リクエストプラグインを無効にしました",
      toastSaved: "リクエスト設定とルールを保存しました",
      toastRotated: "新しいリクエスト URL を発行しました",
      toastActionDone: "操作を反映しました",
      toastCopied: "クリップボードにコピーしました",
      errStartGameFirst:
        "先にゲームを起動してください（管理コンソールはゲーム起動中に利用できます）",
      errGameNotRunning:
        "ゲームが起動していません。キュー操作は Beatoraja 起動中に行ってください。",
      tabOverview: "QR・OBS オーバーレイ",
      tabQueue: "キュー・履歴",
      tabTables: "難易度表の範囲",
      tabRules: "ルール・ブロック",
      roomIntakeLabel: "受付状態",
      roomOpenBadge: "受付中",
      roomPausedBadge: "一時停止中",
      timerLabel: "受付タイマー",
      timerClear: "解除",
      timerLeftPrefix: "残り",
      sessionCountLabel: "今回受付",
      qrWaitHint:
        "プラグインを有効にしてゲームを起動すると、専用 QR コードが自動生成されます",
      viewerEntryTitle: "視聴者向けリクエスト QR",
      viewerEntryDesc:
        "QR を読み取るだけで有効な難易度表から所持譜面を検索・リクエストできます。終了後は自動失効します。",
      viewerUrlPlaceholder: "未起動または公開リレー URL 未設定",
      copy: "コピー",
      copied: "コピー済",
      lanAdminTitle: "スマホ LAN 管理コンソール",
      lanAdminDesc:
        "同じ Wi-Fi のスマホから QR で開き、先頭固定・スキップ・難易度表変更・ブロックを操作できます。",
      openAdminTitle: "ブラウザでローカル管理コンソールを開く",
      obsTitle: "OBS ブラウザソース透過オーバーレイ",
      obsHint:
        "推奨サイズ：540 × 720（720p 標準）/ 720 × 1080（1080p 高精細）、透過背景・リアルタイム連動",
      obsStyleLabel: "スタイル：",
      obsStyleV1: "V1 ダークグラス",
      obsStyleV2: "V2 ミニマル枠線",
      obsStyleV3: "V3 ライトカード",
      obsModeLabel: "表示モード：",
      obsModeAll: "QR + キュー並べて表示",
      obsModeQueue: "状態・キューのみ",
      obsModeQr: "QR のみ",
      obsResLabel: "解像度プリセット：",
      obsResCompact: "コンパクト 380×560",
      obsQrBaseSize: "QR サイズ",
      obsScaleLabel: "全体スケール",
      obsOpacityLabel: "背景不透明度",
      obsMaxQueueLabel: "最大表示件数",
      obsShowTimerLabel: "タイマー・上限数を表示",
      obsShowLastResultLabel: "直前のリザルトを表示",
      copyObsUrl: "OBS URL をコピー",
      copyQrSource: "QR ソースをコピー",
      copyQueueSource: "キューソースをコピー",
      obsSplitHint:
        "個別に配置する場合は、OBS にブラウザソースを 2 つ追加して QR 用とキュー用 URL をそれぞれ設定してください。",
      obsScaleNote:
        "並列表示ではレイアウトに合わせて QR が拡縮し、単独 QR ソースは基準サイズで表示されます。変更は自動保存され OBS に即時反映されます。",
      quickGuideTitle: "クイックセットアップガイド",
      quickGuideSubtitle: "3 ステップでリクエスト配信を開始",
      quickStep1:
        "上のスイッチを有効にして Beatoraja / Endless Dream を起動すると、今回の配信専用リクエスト URL と QR が自動生成されます。",
      quickStep2:
        "OBS に「ブラウザ」ソースを追加し、上の OBS URL を設定（推奨 540×720 または 720×1080）すると透過オーバーレイが表示されます。",
      quickStep3:
        "ゲーム中はショートカットキー（既定 HOME）で管理メニューを開けます。同じ Wi-Fi のスマホからも操作できます。",
      lastPlayedPrefix: "直前のプレイ：",
      requesterPrefix: "リクエスト：",
      liveQueueTitle: "リアルタイム待ちキュー",
      clearQueue: "キューを空にする",
      pinnedBadge: "先頭固定",
      pinAction: "先頭へ",
      removeAction: "削除",
      removeActionTitle: "キューから削除",
      banAction: "ブロック",
      banActionTitle: "このユーザーの端末フィンガープリントをブロック",
      defaultBanReason: "ホストによるブロック",
      queueEmptyRunning: "現在待機中のリクエストはありません",
      queueEmptyStopped:
        "ゲーム未起動です。起動すると視聴者のリクエストが自動で [REQUEST] フォルダに追加されます",
      historyTitle: "最近のプレイ履歴",
      historyEmpty: "このセッションのプレイ履歴はまだありません",
      tablesTitle: "ローカル難易度表と許可レベル範囲",
      tablesDesc:
        "チェックを入れた難易度表と指定レベル範囲内の譜面のみ、視聴者ページに表示されリクエスト可能になります。",
      allowOutsideTablesLabel: "難易度表に含まれない所持譜面のリクエストも許可",
      allowOutsideTablesDesc:
        "オフにすると、下で有効にした難易度表・レベル範囲内の譜面のみリクエスト可能になります。",
      tablesEmpty: "現在のインスタンス内に .bmt 難易度表が見つかりませんでした。",
      saving: "保存中...",
      saveTables: "表の範囲を保存",
      rulesTitle: "リクエストルール・ネットワーク・キー設定",
      saveAndSync: "保存して同期",
      roomNameLabel: "ルーム名（空欄時はプレイヤー名を使用）",
      roomNamePlaceholder: "例：発狂BMSリクエスト配信",
      folderNameLabel: "ゲーム内フォルダ名",
      pluginLangLabel: "プラグイン・オーバーレイ言語",
      langAuto: "自動 (auto)",
      workerUrlLabel: "公開リクエストリレー URL（既定値利用可）",
      portLabel: "ローカルポート (既定 2626)",
      lanPinLabel: "LAN 管理コンソール PIN",
      lanPinPlaceholder: "4桁の数字",
      menuKeyLabel: "ゲーム内管理メニューキー（既定 HOME・競合なし）",
      menuKeyHome: "HOME（推奨・競合なし）",
      menuKeyEnd: "END（競合なし）",
      menuKeyInsert: "INSERT（ED / ModMenu と競合する場合あり）",
      menuKeyNone: "NONE（ゲーム内ショートカット無効）",
      menuKeyCustomSuffix: "（ゲーム内で設定済み）",
      maxQueueLabel: "キュー最大曲数",
      maxPerUserLabel: "1人あたりの同時上限",
      cooldownLabel: "リクエスト間隔 (秒)",
      sessionLimitLabel: "配信合計の上限数 (0=無制限)",
      dupCooldownLabel: "同曲の再リクエスト制限 (分)",
      notesMinLabel: "最小ノーツ数 (Notes)",
      notesMaxLabel: "最大ノーツ数 (Notes)",
      bpmMaxLabel: "最大 BPM (0=制限なし)",
      lengthMaxLabel: "最大曲長 (秒, 0=制限なし)",
      lnPolicyLabel: "ロングノート (LN / CN / HCN)",
      policyAllow: "許可",
      lnBan: "LN 禁止",
      lnOnly: "LN のみ許可",
      minePolicyLabel: "地雷譜面",
      mineBan: "地雷禁止",
      soflanPolicyLabel: "ソフラン・停止 (Soflan)",
      soflanBan: "ソフラン禁止",
      keyModesLabel: "許可するキーモード",
      allowDuplicatesLabel: "キュー内・クールダウン中の重複リクエストを許可",
      autoRemoveLabel: "プレイ完了後に自動でキューから消去",
      removeOnlyOnClearLabel: "クリア時（EASY 以上）のみ消去し、閉店時はキューに残す",
      songBlacklistLabel: "曲名キーワード除外リスト",
      songBlacklistPlaceholder: "除外キーワードを入力して追加",
      addKeyword: "追加",
      songBlacklistEmpty: "曲名キーワード除外は設定されていません",
      blacklistTitle: "端末フィンガープリント・IP ブロック一覧",
      fingerprintLabel: "指紋",
      ipHashLabel: "IPハッシュ",
      unbanAction: "ブロック解除",
      blacklistEmpty: "ブロック中のユーザーはいません",
      advancedTitle: "詳細設定：独自の Cloudflare Workers ドメインへ切り替え",
      advancedSubtitle:
        "既定の公開 Workers リレーに接続済みのため、通常は変更不要です",
      advancedStep1Prefix: "リレー画面をカスタマイズする場合は ",
      advancedStep1Suffix:
        "（Beatoraja-Song-Request リポジトリ内）を編集します。",
      advancedStep2Prefix: "そのディレクトリで ",
      advancedStep2Suffix:
        " を実行すると自身の Cloudflare アカウントへデプロイできます。",
      advancedStep3:
        "新しいドメインに切り替える場合は、上の「公開リクエストリレー URL」に入力して保存してください。",
    },
    en: {
      loading: "Loading song request configuration and difficulty tables...",
      standaloneTitle: "Song Request Plugin Settings",
      standaloneDesc:
        "This UI runs inside the RajaLauncher Plugin Host (window.RajaLauncher) to manage local settings, difficulty tables, and live Beatoraja song request state. Please enable and open this plugin from the RajaLauncher sidebar.",
      title: "Stream Song Requests & OBS Overlay",
      subtitle:
        "No extra window or game restart needed: dynamically syncs the in-game [REQUEST] folder via JavaAgent and captures all 11 Clear Lamp states.",
      statusRunning: "Running",
      statusGameStopped: "Game Stopped",
      refresh: "Refresh",
      enablePluginTitle: "Enable Song Request JavaAgent",
      enablePluginAria: "Enable Song Request Plugin",
      enablePluginDesc:
        "Compatible with stock beatoraja & Endless Dream · Generates a fresh one-time request link each session and expires automatically on exit.",
      inGameMenuBadge: "In-Game Menu",
      rotateRoom: "Rotate Room Code",
      workerOnline: "Public Room Online",
      statusWaitingGame: "Waiting for game launch to generate room code",
      statusStandby: "Standby",
      statusNoRelay: "Public relay URL not set (local OBS / LAN only)",
      statusConnecting: "Connecting to public relay...",
      statusConnectFailed: "Connection failed, retrying",
      statusInvalidRelay: "Invalid relay URL",
      statusReconnecting: "Relay disconnected, reconnecting...",
      statusRelayError: "Relay error, reconnecting...",
      statusInitializing: "Initializing",
      toastMounted: "Song Request JavaAgent enabled",
      toastUnmounted: "Song Request JavaAgent disabled",
      toastSaved: "Song request settings and rules saved",
      toastRotated: "Generated new session request link",
      toastActionDone: "Action applied",
      toastCopied: "Copied to clipboard",
      errStartGameFirst:
        "Please launch the game first; the web console is available while the game is running.",
      errGameNotRunning:
        "Game is not running; live queue actions require Beatoraja to be active.",
      tabOverview: "Overview & OBS",
      tabQueue: "Queue & History",
      tabTables: "Difficulty Tables",
      tabRules: "Rules & Blacklist",
      roomIntakeLabel: "Intake",
      roomOpenBadge: "Accepting Requests",
      roomPausedBadge: "Paused",
      timerLabel: "Intake Timer",
      timerClear: "Clear",
      timerLeftPrefix: "Left",
      sessionCountLabel: "Session",
      qrWaitHint:
        "Enable the plugin and launch the game to generate this session's QR code",
      viewerEntryTitle: "Viewer Request QR",
      viewerEntryDesc:
        "Viewers scan to browse your enabled tables and search owned charts; link expires automatically when the session ends.",
      viewerUrlPlaceholder: "Not running or public relay URL not configured",
      copy: "Copy",
      copied: "Copied",
      lanAdminTitle: "LAN Host Console (Mobile)",
      lanAdminDesc:
        "Scan from your phone on the same Wi-Fi to pin, skip, adjust tables, or block abusive devices.",
      openAdminTitle: "Open local host console in browser",
      obsTitle: "OBS Browser Source Overlay",
      obsHint:
        "Recommended size: 540 × 720 (720p default) / 720 × 1080 (1080p HD), transparent background synced live",
      obsStyleLabel: "Style:",
      obsStyleV1: "V1 Dark Glass",
      obsStyleV2: "V2 Minimal Outline",
      obsStyleV3: "V3 Light Card",
      obsModeLabel: "Layout:",
      obsModeAll: "QR & Queue",
      obsModeQueue: "Queue Only",
      obsModeQr: "QR Only",
      obsResLabel: "Resolution:",
      obsResCompact: "Compact 380×560",
      obsQrBaseSize: "QR Size",
      obsScaleLabel: "Overlay Scale",
      obsOpacityLabel: "Opacity",
      obsMaxQueueLabel: "Max Queue Items",
      obsShowTimerLabel: "Show Timer / Limit",
      obsShowLastResultLabel: "Show Last Play Result",
      copyObsUrl: "Copy OBS URL",
      copyQrSource: "Copy QR Source",
      copyQueueSource: "Copy Queue Source",
      obsSplitHint:
        "To position them separately, add two OBS Browser Sources using the QR and Queue URLs.",
      obsScaleNote:
        "Side-by-side mode scales the QR to fit; standalone QR source uses the base size. Changes save and sync live to OBS.",
      quickGuideTitle: "Quick Setup Guide",
      quickGuideSubtitle: "3 steps to start accepting live viewer requests",
      quickStep1:
        "Enable the plugin toggle above and launch Beatoraja / Endless Dream. A fresh one-time viewer link and QR code will be generated automatically.",
      quickStep2:
        "Add a Browser Source in OBS pointing to the OBS URL above (540×720 or 720×1080 recommended) for a transparent real-time overlay.",
      quickStep3:
        "Press your In-Game Menu hotkey (default HOME) anytime in-game, or scan the LAN Admin QR on your phone to manage the queue.",
      lastPlayedPrefix: "Just played:",
      requesterPrefix: "Requested by:",
      liveQueueTitle: "Live Request Queue",
      clearQueue: "Clear Queue",
      pinnedBadge: "Pinned",
      pinAction: "Pin",
      removeAction: "Remove",
      removeActionTitle: "Remove from queue",
      banAction: "Block",
      banActionTitle: "Block this requester's device fingerprint",
      defaultBanReason: "Blocked by host",
      queueEmptyRunning: "No songs in the queue yet",
      queueEmptyStopped:
        "Game not running; viewer requests will appear in the [REQUEST] folder once launched",
      historyTitle: "Recent Play History",
      historyEmpty: "No completed plays recorded in this session yet",
      tablesTitle: "Local Difficulty Tables & Allowed Levels",
      tablesDesc:
        "Only charts within enabled tables and selected level ranges appear on the viewer page and can be requested.",
      allowOutsideTablesLabel: "Allow requests for local charts outside difficulty tables",
      allowOutsideTablesDesc:
        "When disabled, viewers can only search and request charts inside the enabled tables and level ranges below.",
      tablesEmpty: "No .bmt difficulty tables found in this instance directory.",
      saving: "Saving...",
      saveTables: "Save Table Ranges",
      rulesTitle: "Request Filters, Network & Hotkeys",
      saveAndSync: "Save & Sync",
      roomNameLabel: "Custom Room Name (blank uses player name)",
      roomNamePlaceholder: "e.g. Late Night Insane BMS Requests",
      folderNameLabel: "In-Game Folder Name",
      pluginLangLabel: "Plugin / Overlay Language",
      langAuto: "Auto (follow system)",
      workerUrlLabel: "Public Relay URL (Ready by default)",
      portLabel: "Local Service Port (Default 2626)",
      lanPinLabel: "LAN Console PIN",
      lanPinPlaceholder: "4 digits",
      menuKeyLabel: "In-Game Menu Hotkey (Default HOME, conflict-free)",
      menuKeyHome: "HOME (Recommended · No conflict)",
      menuKeyEnd: "END (No conflict)",
      menuKeyInsert: "INSERT (Shared with ED / ModMenu)",
      menuKeyNone: "NONE (Disable in-game menu hotkey)",
      menuKeyCustomSuffix: " (Custom in-game)",
      maxQueueLabel: "Max Total Queue Size",
      maxPerUserLabel: "Max Active per User",
      cooldownLabel: "Per-User Cooldown (sec)",
      sessionLimitLabel: "Session Request Limit (0 = Unlimited)",
      dupCooldownLabel: "Duplicate Cooldown (min)",
      notesMinLabel: "Min Notes",
      notesMaxLabel: "Max Notes",
      bpmMaxLabel: "Max BPM (0 = Unlimited)",
      lengthMaxLabel: "Max Length (sec, 0 = Unlimited)",
      lnPolicyLabel: "Long Notes (LN / CN / HCN)",
      policyAllow: "Allow",
      lnBan: "Ban LN",
      lnOnly: "LN Only",
      minePolicyLabel: "Mine Charts",
      mineBan: "Ban Mines",
      soflanPolicyLabel: "BPM Changes / Stops (Soflan)",
      soflanBan: "Ban Soflan",
      keyModesLabel: "Allowed Key Modes",
      allowDuplicatesLabel: "Allow duplicate requests while in queue / cooldown",
      autoRemoveLabel: "Automatically remove chart from queue after playing",
      removeOnlyOnClearLabel:
        "Only remove on clear (Easy or higher); keep failed charts in queue",
      songBlacklistLabel: "Blocked Song Title Keywords",
      songBlacklistPlaceholder: "Enter keyword to block",
      addKeyword: "Add",
      songBlacklistEmpty: "No song title keywords blocked",
      blacklistTitle: "Device Fingerprint & IP Blacklist",
      fingerprintLabel: "FP",
      ipHashLabel: "IP Hash",
      unbanAction: "Unblock",
      blacklistEmpty: "No blocked users",
      advancedTitle: "Advanced: Deploy or Switch to Your Own Cloudflare Workers Relay",
      advancedSubtitle:
        "Connected to the default public Workers relay — usually no changes needed",
      advancedStep1Prefix: "To self-host or customize the relay page, edit ",
      advancedStep1Suffix:
        " (in the standalone Beatoraja-Song-Request repository).",
      advancedStep2Prefix: "Run ",
      advancedStep2Suffix:
        " in that directory to deploy to your Cloudflare account.",
      advancedStep3:
        "Paste your new domain into the Public Relay URL field above and click Save & Sync.",
    },
  };

  // Crisp inline SVG icons (100% offline, Lucide geometry)
  const ICONS = {
    radio:
      '<svg class="icon-lg" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M4.9 19.1C1 15.2 1 8.8 4.9 4.9"/><path d="M7.8 16.2c-2.3-2.3-2.3-6.1 0-8.5"/><circle cx="12" cy="12" r="2"/><path d="M16.2 7.8c2.3 2.3 2.3 6.1 0 8.5"/><path d="M19.1 4.9C23 8.8 23 15.1 19.1 19"/></svg>',
    radioSm:
      '<svg class="icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M4.9 19.1C1 15.2 1 8.8 4.9 4.9"/><path d="M7.8 16.2c-2.3-2.3-2.3-6.1 0-8.5"/><circle cx="12" cy="12" r="2"/><path d="M16.2 7.8c2.3 2.3 2.3 6.1 0 8.5"/><path d="M19.1 4.9C23 8.8 23 15.1 19.1 19"/></svg>',
    refresh:
      '<svg class="icon-sm" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8"/><path d="M21 3v5h-5"/><path d="M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16"/><path d="M8 16H3v5"/></svg>',
    qr:
      '<svg class="icon-sm" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect width="5" height="5" x="3" y="3" rx="1"/><rect width="5" height="5" x="16" y="3" rx="1"/><rect width="5" height="5" x="3" y="16" rx="1"/><path d="M21 16h-3a2 2 0 0 0-2 2v3"/><path d="M21 21v.01"/><path d="M12 7v3a2 2 0 0 1-2 2H7"/><path d="M3 12h.01"/><path d="M12 3h.01"/><path d="M12 16v.01"/><path d="M16 12h1"/><path d="M21 12v.01"/><path d="M12 21v-1"/></svg>',
    queue:
      '<svg class="icon-sm" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M21 15V6"/><path d="M18.5 18a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5Z"/><path d="M12 12H3"/><path d="M16 6H3"/><path d="M12 18H3"/></svg>',
    table:
      '<svg class="icon-sm" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M9 3H5a2 2 0 0 0-2 2v4m6-6h10a2 2 0 0 1 2 2v4M9 3v18m0 0h10a2 2 0 0 0 2-2V9M9 21H5a2 2 0 0 1-2-2V9m0 0h18"/></svg>',
    sliders:
      '<svg class="icon-sm" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><line x1="21" x2="14" y1="4" y2="4"/><line x1="10" x2="3" y1="4" y2="4"/><line x1="21" x2="12" y1="12" y2="12"/><line x1="8" x2="3" y1="12" y2="12"/><line x1="21" x2="16" y1="20" y2="20"/><line x1="12" x2="3" y1="20" y2="20"/><line x1="14" x2="14" y1="2" y2="6"/><line x1="8" x2="8" y1="10" y2="14"/><line x1="16" x2="16" y1="18" y2="22"/></svg>',
    copy:
      '<svg class="icon-sm" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect width="14" height="14" x="8" y="8" rx="2" ry="2"/><path d="M4 16c-1.1 0-2-.9-2-2V4c0-1.1.9-2 2-2h10c1.1 0 2 .9 2 2"/></svg>',
    check:
      '<svg class="icon-sm" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M20 6 9 17l-5-5"/></svg>',
    external:
      '<svg class="icon-sm" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M15 3h6v6"/><path d="M10 14 21 3"/><path d="M18 13v6a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2h6"/></svg>',
    monitor:
      '<svg class="icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><rect width="20" height="14" x="2" y="3" rx="2"/><line x1="8" x2="16" y1="21" y2="21"/><line x1="12" x2="12" y1="17" y2="21"/></svg>',
    pin:
      '<svg class="icon-sm" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M5 3h14"/><path d="m18 13-6-6-6 6"/><path d="M12 7v14"/></svg>',
    trash:
      '<svg class="icon-sm" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M3 6h18"/><path d="M19 6v14c0 1-1 2-2 2H7c-1 0-2-1-2-2V6"/><path d="M8 6V4c0-1 1-2 2-2h4c1 0 2 1 2 2v2"/></svg>',
    ban:
      '<svg class="icon-sm" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"/><path d="m4.9 4.9 14.2 14.2"/></svg>',
    shieldBan:
      '<svg class="icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z"/><path d="m4.243 5.21 14.39 12.472"/></svg>',
    clock:
      '<svg class="icon-sm" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><circle cx="12" cy="12" r="10"/><polyline points="12 6 12 12 16 14"/></svg>',
    book:
      '<svg class="icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="M4 19.5v-15A2.5 2.5 0 0 1 6.5 2H19a1 1 0 0 1 1 1v18a1 1 0 0 1-1 1H6.5a1 1 0 0 1 0-5H20"/></svg>',
    chevronDown:
      '<svg class="icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="m6 9 6 6 6-6"/></svg>',
    chevronRight:
      '<svg class="icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="m9 18 6-6-6-6"/></svg>',
  };

  const state = {
    ctx: {
      schemaVersion: 1,
      theme: "light",
      language: "en",
      cssVars: {},
      instanceId: "",
      instanceName: "",
      gameDir: "",
      pluginDir: "",
      jarPath: "",
      modId: "",
      modEnabled: true,
      gameRunning: false,
      lanIp: "127.0.0.1",
    },
    subTab: "overview",
    overview: null,
    draftConfig: null,
    dirty: false,
    loading: true,
    saving: false,
    copiedKey: null,
    quickGuideOpen: false,
    advancedGuideOpen: false,
    pollTimer: null,
    copyTimer: null,
    obsDebounceTimer: null,
    pollInFlight: false,
    newKeyword: "",
  };

  function getBridge() {
    return typeof window !== "undefined" ? window.RajaLauncher : null;
  }

  function normLang(lang) {
    const raw = String(lang || "").toLowerCase();
    if (raw.startsWith("zh")) return "zh";
    if (raw.startsWith("ja")) return "ja";
    return "en";
  }

  function t() {
    return I18N[normLang(state.ctx.language)] || I18N.en;
  }

  function escHtml(val) {
    return String(val == null ? "" : val)
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&#39;");
  }

  function clamp(val, lo, hi, fallback) {
    const n = Number(val);
    if (!Number.isFinite(n)) return fallback;
    return Math.max(lo, Math.min(hi, Math.round(n)));
  }

  function trimSlash(url) {
    return String(url || "").trim().replace(/\/+$/, "");
  }

  function deriveWsUrl(publicUrl) {
    const clean = trimSlash(publicUrl);
    if (!clean) return "";
    if (clean.startsWith("https://")) return "wss://" + clean.slice(8);
    if (clean.startsWith("http://")) return "ws://" + clean.slice(7);
    return clean;
  }

  function normalizeMenuKey(raw) {
    if (!raw) return DEFAULT_IN_GAME_MENU_KEY;
    const trimmed = String(raw).trim();
    if (trimmed === "`" || trimmed === "~") return "GRAVE";
    if (trimmed === "\\") return "BACKSLASH";
    const token = trimmed
      .toUpperCase()
      .replace(/[-\s]+/g, "_")
      .replace(/[^A-Z0-9_]/g, "")
      .slice(0, 24);
    if (!token) return DEFAULT_IN_GAME_MENU_KEY;
    if (token === "OFF" || token === "DISABLED") return "NONE";
    return token;
  }

  function generateRandomPin() {
    return String(Math.floor(1000 + Math.random() * 9000));
  }

  function createDefaultConfig() {
    return {
      enabled: true,
      roomOpen: true,
      roomName: "",
      folderName: DEFAULT_FOLDER_NAME,
      language: "auto",
      inGameMenuKey: DEFAULT_IN_GAME_MENU_KEY,
      allowOutsideTables: true,
      port: 2626,
      workerPublicUrl: DEFAULT_WORKER_PUBLIC_URL,
      workerWsUrl: DEFAULT_WORKER_WS_URL,
      lanPin: generateRandomPin(),
      maxQueueSize: 20,
      maxPerUser: 3,
      cooldownSec: 90,
      allowDuplicates: false,
      duplicateCooldownMin: 15,
      minLevel: 0,
      maxLevel: 99,
      notesMin: 0,
      notesMax: 99999,
      bpmMax: 999,
      lengthMaxSec: 600,
      lnPolicy: "allow",
      minePolicy: "allow",
      soflanPolicy: "allow",
      keyModes: [7],
      defaultOverlayStyle: "v1",
      obsOverlayMode: "all",
      obsResolution: "720p",
      obsQrSize: 180,
      obsScale: 100,
      obsOpacity: 82,
      obsMaxQueueItems: 4,
      obsShowTimer: true,
      obsShowLastResult: true,
      sessionRequestLimit: 0,
      autoRemoveOnFinish: true,
      removeOnlyOnClear: false,
      clearReqText: "EASY",
      tableRanges: {},
      songBlacklist: [],
    };
  }

  function normalizeConfig(raw) {
    const base = createDefaultConfig();
    const src = raw && typeof raw === "object" ? raw : {};
    const cfg = Object.assign({}, base, src);

    cfg.enabled = cfg.enabled !== false;
    cfg.roomOpen = cfg.roomOpen !== false;
    cfg.roomName = String(cfg.roomName || "").trim();
    const rawFolder = String(cfg.folderName || "").trim();
    cfg.folderName =
      !rawFolder || rawFolder === "[观众点歌]"
        ? DEFAULT_FOLDER_NAME
        : rawFolder.slice(0, 32);

    const lang = String(cfg.language || "auto").toLowerCase();
    cfg.language = lang === "ja" || lang === "en" || lang === "zh" ? lang : "auto";
    cfg.inGameMenuKey = normalizeMenuKey(cfg.inGameMenuKey);
    cfg.allowOutsideTables = cfg.allowOutsideTables !== false;
    cfg.port = clamp(cfg.port, 1024, 65535, 2626);

    const pub = trimSlash(cfg.workerPublicUrl);
    if (!pub) {
      cfg.workerPublicUrl = DEFAULT_WORKER_PUBLIC_URL;
      cfg.workerWsUrl = DEFAULT_WORKER_WS_URL;
    } else {
      cfg.workerPublicUrl = pub;
      const ws = trimSlash(cfg.workerWsUrl);
      cfg.workerWsUrl = ws || deriveWsUrl(pub);
    }

    const pin = String(cfg.lanPin || "").trim();
    cfg.lanPin = pin || generateRandomPin();

    cfg.maxQueueSize = clamp(cfg.maxQueueSize, 1, 200, 20);
    cfg.maxPerUser = clamp(cfg.maxPerUser, 1, 50, 3);
    cfg.cooldownSec = clamp(cfg.cooldownSec, 0, 3600, 90);
    cfg.allowDuplicates = Boolean(cfg.allowDuplicates);
    cfg.duplicateCooldownMin = clamp(cfg.duplicateCooldownMin, 0, 1440, 15);
    cfg.minLevel = clamp(cfg.minLevel, 0, 999, 0);
    cfg.maxLevel = Math.max(cfg.minLevel, clamp(cfg.maxLevel, 0, 999, 99));
    cfg.notesMin = clamp(cfg.notesMin, 0, 999999, 0);
    cfg.notesMax = Math.max(cfg.notesMin, clamp(cfg.notesMax, 0, 999999, 99999));
    cfg.bpmMax = clamp(cfg.bpmMax, 0, 99999, 999);
    cfg.lengthMaxSec = clamp(cfg.lengthMaxSec, 0, 7200, 600);

    cfg.lnPolicy =
      cfg.lnPolicy === "ban" || cfg.lnPolicy === "only" ? cfg.lnPolicy : "allow";
    cfg.minePolicy = cfg.minePolicy === "ban" ? "ban" : "allow";
    cfg.soflanPolicy = cfg.soflanPolicy === "ban" ? "ban" : "allow";

    if (Array.isArray(cfg.keyModes) && cfg.keyModes.length > 0) {
      const cleaned = [];
      for (let i = 0; i < cfg.keyModes.length; i++) {
        const mv = Number(cfg.keyModes[i]);
        if (Number.isFinite(mv) && mv > 0 && cleaned.indexOf(mv) === -1) {
          cleaned.push(Math.round(mv));
        }
      }
      cfg.keyModes = cleaned.length > 0 ? cleaned : [7];
    } else {
      cfg.keyModes = [7];
    }

    cfg.defaultOverlayStyle =
      cfg.defaultOverlayStyle === "v2" || cfg.defaultOverlayStyle === "v3"
        ? cfg.defaultOverlayStyle
        : "v1";
    cfg.obsOverlayMode =
      cfg.obsOverlayMode === "queue" || cfg.obsOverlayMode === "qr"
        ? cfg.obsOverlayMode
        : "all";
    cfg.obsResolution =
      cfg.obsResolution === "compact" || cfg.obsResolution === "1080p"
        ? cfg.obsResolution
        : "720p";
    cfg.obsQrSize = clamp(cfg.obsQrSize, 100, 320, 180);
    cfg.obsScale = clamp(cfg.obsScale, 75, 160, 100);
    cfg.obsOpacity = clamp(cfg.obsOpacity, 25, 100, 82);
    cfg.obsMaxQueueItems = clamp(cfg.obsMaxQueueItems, 1, 10, 4);
    cfg.obsShowTimer = cfg.obsShowTimer !== false;
    cfg.obsShowLastResult = cfg.obsShowLastResult !== false;
    cfg.sessionRequestLimit = clamp(cfg.sessionRequestLimit, 0, 500, 0);
    cfg.autoRemoveOnFinish = cfg.autoRemoveOnFinish !== false;
    cfg.removeOnlyOnClear = Boolean(cfg.removeOnlyOnClear);
    cfg.clearReqText = String(cfg.clearReqText || "EASY");

    const ranges = {};
    if (cfg.tableRanges && typeof cfg.tableRanges === "object") {
      Object.keys(cfg.tableRanges).forEach(function (k) {
        const r = cfg.tableRanges[k];
        if (r && typeof r === "object") {
          const minOrder = clamp(r.minOrder, 0, 9999, 0);
          const maxOrder = Math.max(minOrder, clamp(r.maxOrder, 0, 9999, 9999));
          ranges[k] = {
            enabled: r.enabled !== false,
            minOrder: minOrder,
            maxOrder: maxOrder,
          };
        }
      });
    }
    cfg.tableRanges = ranges;

    const sb = [];
    if (Array.isArray(cfg.songBlacklist)) {
      cfg.songBlacklist.forEach(function (kw) {
        const s = String(kw || "").trim();
        if (s && sb.indexOf(s) === -1) sb.push(s);
      });
    }
    cfg.songBlacklist = sb;

    return cfg;
  }

  function cloneConfig(cfg) {
    return JSON.parse(JSON.stringify(cfg));
  }

  function fmtLevelBadge(tag, lvl) {
    const tg = String(tag || "").trim();
    const lv = String(lvl || "").trim();
    if (!tg) return lv;
    if (!lv) return tg.length > 5 ? tg.slice(0, 4) : tg;
    if (lv.startsWith(tg)) return lv;
    if (tg.length > 4) return lv;
    return tg + lv;
  }

  function formatRemainingTime(closeAtMs, nowMs) {
    if (!closeAtMs || closeAtMs <= nowMs) return "";
    const totalSec = Math.max(0, Math.ceil((closeAtMs - nowMs) / 1000));
    const hrs = Math.floor(totalSec / 3600);
    const mins = Math.floor((totalSec % 3600) / 60);
    const secs = totalSec % 60;
    const pad = function (n) {
      return n < 10 ? "0" + n : String(n);
    };
    return hrs > 0 ? hrs + ":" + pad(mins) + ":" + pad(secs) : pad(mins) + ":" + pad(secs);
  }

  function localizeWorkerStatus(raw) {
    const tr = t();
    const s = String(raw || "").trim();
    if (!s) return tr.statusStandby;
    if (s === "waiting_for_game" || s === "等待游戏启动后生成本局随机点歌码") {
      return tr.statusWaitingGame;
    }
    if (
      s === "未配置公网 Worker 地址（仅本地 OBS / 局域网可用）" ||
      s === "公開リレーURL未設定（ローカルOBS・LAN管理のみ利用可）" ||
      s === "Public relay URL not configured (local OBS / LAN only)"
    ) {
      return tr.statusNoRelay;
    }
    if (
      s === "正在连接公网点歌中转..." ||
      s === "公開リレーに接続中..." ||
      s === "Connecting to public relay..."
    ) {
      return tr.statusConnecting;
    }
    if (
      s === "已连接公网点歌房" ||
      s === "公開リクエストルームに接続済み" ||
      s === "Connected to public request room"
    ) {
      return tr.workerOnline;
    }
    if (
      s === "中转连接已断开，重连中..." ||
      s === "リレー接続が切断されました（再接続中...）" ||
      s === "Relay disconnected, reconnecting..."
    ) {
      return tr.statusReconnecting;
    }
    if (
      s === "中转连接异常，重连中..." ||
      s === "リレー通信エラー（再接続中...）" ||
      s === "Relay error, reconnecting..."
    ) {
      return tr.statusRelayError;
    }
    if (s === "游戏未运行" || s === "ゲーム未起動" || s === "Game not running") {
      return tr.statusGameStopped;
    }
    if (s === "初始化中" || s === "準備中" || s === "Initializing") {
      return tr.statusInitializing;
    }
    const failPrefixes = ["连接失败，重试中: ", "接続失敗・再試行中: ", "Connection failed, retrying: "];
    for (let i = 0; i < failPrefixes.length; i++) {
      if (s.startsWith(failPrefixes[i])) {
        return tr.statusConnectFailed + ": " + s.slice(failPrefixes[i].length);
      }
    }
    const invalidPrefixes = ["中转地址无效: ", "リレーURLが無効です: ", "Invalid relay URL: "];
    for (let i = 0; i < invalidPrefixes.length; i++) {
      if (s.startsWith(invalidPrefixes[i])) {
        return tr.statusInvalidRelay + ": " + s.slice(invalidPrefixes[i].length);
      }
    }
    return s;
  }

  function getMenuKeyOptions() {
    const tr = t();
    return [
      { value: "HOME", label: tr.menuKeyHome },
      { value: "END", label: tr.menuKeyEnd },
      { value: "PAGE_UP", label: "PAGE_UP" },
      { value: "PAGE_DOWN", label: "PAGE_DOWN" },
      { value: "BACKSLASH", label: "BACKSLASH (\\)" },
      { value: "GRAVE", label: "GRAVE (`)" },
      { value: "PAUSE", label: "PAUSE" },
      { value: "INSERT", label: tr.menuKeyInsert },
      { value: "F8", label: "F8" },
      { value: "F9", label: "F9" },
      { value: "F10", label: "F10" },
      { value: "F11", label: "F11" },
      { value: "F12", label: "F12" },
      { value: "NONE", label: tr.menuKeyNone },
    ];
  }

  function applyThemeAndContext(ctx) {
    const root = document.documentElement;
    const isDark = ctx && ctx.theme === "dark";
    root.classList.toggle("dark", isDark);
    root.lang = normLang(ctx && ctx.language);

    if (ctx && ctx.cssVars && typeof ctx.cssVars === "object") {
      Object.keys(ctx.cssVars).forEach(function (key) {
        if (key && key.startsWith("--") && typeof ctx.cssVars[key] === "string") {
          root.style.setProperty(key, ctx.cssVars[key]);
        }
      });
    }
  }

  function parseResponseJson(resp) {
    if (!resp) return null;
    if (resp.json && typeof resp.json === "object") return resp.json;
    if (typeof resp.body === "string" && resp.body.trim()) {
      try {
        return JSON.parse(resp.body);
      } catch (_) {
        return null;
      }
    }
    return null;
  }

  function buildAdminHeaders(pin) {
    const headers = {
      "Content-Type": "application/json",
      "X-Lang": normLang(state.ctx.language),
    };
    if (pin) {
      headers["X-Admin-Pin"] = String(pin);
    }
    return headers;
  }

  async function readOrInitConfig() {
    const bridge = getBridge();
    let rawText = null;
    try {
      rawText = await bridge.readDataFile("songreq-config.json");
    } catch (_) {
      rawText = null;
    }

    let parsed = null;
    if (typeof rawText === "string" && rawText.trim()) {
      try {
        parsed = JSON.parse(rawText);
      } catch (_) {
        parsed = null;
      }
    }

    const hadPin = Boolean(parsed && typeof parsed.lanPin === "string" && parsed.lanPin.trim());
    const cfg = normalizeConfig(parsed);

    if (!parsed || !hadPin) {
      try {
        await bridge.writeDataFile("songreq-config.json", JSON.stringify(cfg, null, 2));
      } catch (_) {
        // Non-fatal if read-only
      }
    }
    return cfg;
  }

  async function readLocalBlacklist() {
    const bridge = getBridge();
    try {
      const raw = await bridge.readDataFile("songreq-blacklist.json");
      if (typeof raw === "string" && raw.trim()) {
        const parsed = JSON.parse(raw);
        if (Array.isArray(parsed)) return parsed;
      }
    } catch (_) {}
    return [];
  }

  async function readRuntimeStateFile() {
    const bridge = getBridge();
    try {
      const raw = await bridge.readDataFile("runtime-state.json");
      if (typeof raw === "string" && raw.trim()) {
        const parsed = JSON.parse(raw);
        if (parsed && typeof parsed === "object") return parsed;
      }
    } catch (_) {}
    return null;
  }

  async function fetchLocalTables() {
    const bridge = getBridge();
    try {
      const list = await bridge.listTables();
      return Array.isArray(list) ? list : [];
    } catch (_) {
      return [];
    }
  }

  async function probeLiveState(port, pin, timeoutMs) {
    const bridge = getBridge();
    try {
      const resp = await bridge.httpRequest({
        url: "http://127.0.0.1:" + port + "/api/admin/state",
        method: "GET",
        headers: buildAdminHeaders(pin),
        timeoutMs: timeoutMs || 550,
      });
      if (resp && resp.ok) {
        const data = parseResponseJson(resp);
        if (data && typeof data === "object") {
          return data;
        }
      }
    } catch (_) {}
    return null;
  }

  async function loadOverview(options) {
    const opts = options || {};
    const silent = Boolean(opts.silent);
    const forceProbe = Boolean(opts.forceProbe);
    const resetDraft = Boolean(opts.resetDraft);
    const bridge = getBridge();
    if (!bridge) return;
    if (silent && state.pollInFlight) return;
    state.pollInFlight = true;

    if (!silent) {
      state.loading = true;
      if (!state.overview) render();
    }

    try {
      const diskCfg = await readOrInitConfig();
      const port = diskCfg.port || 2626;
      const lanIp = state.ctx.lanIp || "127.0.0.1";
      const rtFile = await readRuntimeStateFile();
      const shouldProbe =
        forceProbe ||
        Boolean(state.ctx.gameRunning) ||
        Boolean(rtFile && rtFile.running);

      let live = null;
      if (shouldProbe) {
        live = await probeLiveState(port, diskCfg.lanPin, forceProbe ? 600 : 450);
      }

      if (live) {
        const liveCfg = normalizeConfig(live.config || diskCfg);
        let tables = Array.isArray(live.tables) ? live.tables : [];
        if (tables.length === 0) {
          tables = await fetchLocalTables();
        }
        state.overview = {
          agentEnabled: Boolean(state.ctx.modEnabled),
          running: true,
          port: live.port || liveCfg.port || port,
          lanIp: live.lanIp || lanIp,
          lanAdminUrl:
            live.lanAdminUrl || "http://" + (live.lanIp || lanIp) + ":" + (live.port || port) + "/admin",
          obsOverlayUrl:
            live.obsOverlayUrl || "http://127.0.0.1:" + (live.port || port) + "/overlay",
          roomSlug: live.roomSlug || "",
          publicViewerUrl: live.publicViewerUrl || "",
          workerConnected: Boolean(live.workerConnected),
          workerStatusText: live.workerStatusText || "",
          totalSongs: Number(live.totalSongs || 0),
          serverNowMs: Number(live.serverNowMs || Date.now()),
          intakeCloseAtMs: Number(live.intakeCloseAtMs || 0),
          sessionRequestCount: Number(live.sessionRequestCount || 0),
          sessionRequestLimit: Number(live.sessionRequestLimit || liveCfg.sessionRequestLimit || 0),
          config: liveCfg,
          queue: Array.isArray(live.queue) ? live.queue : [],
          blacklist: Array.isArray(live.blacklist) ? live.blacklist : [],
          history: Array.isArray(live.history) ? live.history : [],
          lastResult: live.lastResult || null,
          tables: tables,
        };
        if (!state.draftConfig || resetDraft || (!silent && !state.dirty) || !state.dirty) {
          state.draftConfig = cloneConfig(liveCfg);
          if (resetDraft) state.dirty = false;
        }
      } else {
        const results = await Promise.all([readLocalBlacklist(), fetchLocalTables()]);
        state.overview = {
          agentEnabled: Boolean(state.ctx.modEnabled),
          running: false,
          port: port,
          lanIp: lanIp,
          lanAdminUrl: "http://" + lanIp + ":" + port + "/admin",
          obsOverlayUrl: "http://127.0.0.1:" + port + "/overlay",
          roomSlug: "",
          publicViewerUrl: "",
          workerConnected: false,
          workerStatusText: "waiting_for_game",
          totalSongs: 0,
          serverNowMs: Date.now(),
          intakeCloseAtMs: 0,
          sessionRequestCount: 0,
          sessionRequestLimit: diskCfg.sessionRequestLimit || 0,
          config: diskCfg,
          queue: [],
          blacklist: results[0],
          history: [],
          lastResult: null,
          tables: results[1],
        };
        if (!state.draftConfig || resetDraft || (!silent && !state.dirty) || !state.dirty) {
          state.draftConfig = cloneConfig(diskCfg);
          if (resetDraft) state.dirty = false;
        }
      }
    } catch (err) {
      if (!silent) {
        safeNotify(String(err), true);
      }
    } finally {
      state.loading = false;
      state.pollInFlight = false;
      scheduleNextPoll();
      if (!silent || !isTypingInForm()) {
        render();
      } else {
        patchHeaderStatusOnly();
      }
    }
  }

  function isTypingInForm() {
    const el = document.activeElement;
    if (!el) return false;
    const tag = el.tagName;
    if (tag === "SELECT" || tag === "TEXTAREA") return true;
    if (tag === "INPUT") {
      const type = (el.getAttribute("type") || "text").toLowerCase();
      if (type !== "checkbox" && type !== "radio" && type !== "button" && !el.readOnly) {
        return true;
      }
    }
    return false;
  }

  function patchHeaderStatusOnly() {
    const ov = state.overview;
    if (!ov) return;
    const tr = t();
    const badge = document.getElementById("header-status-badge");
    if (badge) {
      badge.className = "badge " + (ov.running ? "badge-success" : "badge-neutral");
      badge.innerHTML =
        '<span class="status-dot ' +
        (ov.running ? "running" : "") +
        '"></span>' +
        escHtml(ov.running ? tr.statusRunning + " :" + ov.port : tr.statusGameStopped);
    }
  }

  function scheduleNextPoll() {
    if (state.pollTimer) {
      window.clearTimeout(state.pollTimer);
      state.pollTimer = null;
    }
    const isRunning = Boolean(
      (state.overview && state.overview.running) || state.ctx.gameRunning
    );
    const interval = isRunning ? 2500 : 6000;
    state.pollTimer = window.setTimeout(function () {
      loadOverview({ silent: true });
    }, interval);
  }

  async function safeNotify(msg, isError) {
    const bridge = getBridge();
    if (bridge && typeof bridge.notify === "function") {
      try {
        await bridge.notify(String(msg), Boolean(isError));
      } catch (_) {}
    }
  }

  async function handleCopy(key, text) {
    if (!text) return;
    const bridge = getBridge();
    let ok = false;
    if (bridge && typeof bridge.copyText === "function") {
      try {
        await bridge.copyText(text);
        ok = true;
      } catch (_) {}
    }
    if (!ok && navigator.clipboard && navigator.clipboard.writeText) {
      try {
        await navigator.clipboard.writeText(text);
        ok = true;
      } catch (_) {}
    }
    if (ok) {
      state.copiedKey = key;
      render();
      if (state.copyTimer) window.clearTimeout(state.copyTimer);
      state.copyTimer = window.setTimeout(function () {
        state.copiedKey = null;
        render();
      }, 1600);
      safeNotify(t().toastCopied, false);
    }
  }

  async function handleTogglePlugin(nextEnabled) {
    const bridge = getBridge();
    if (!bridge || typeof bridge.setModEnabled !== "function") return;
    try {
      const result = await bridge.setModEnabled(Boolean(nextEnabled));
      const effective = typeof result === "boolean" ? result : Boolean(nextEnabled);
      state.ctx.modEnabled = effective;
      if (state.overview) {
        state.overview.agentEnabled = effective;
      }
      render();
      safeNotify(effective ? t().toastMounted : t().toastUnmounted, false);
    } catch (err) {
      safeNotify(String(err), true);
    }
  }

  async function saveConfig(cfgOverride, opts) {
    const options = opts || {};
    const bridge = getBridge();
    const rawTarget = cfgOverride || state.draftConfig;
    if (!bridge || !rawTarget) return;

    const prevPort = state.overview ? state.overview.port : rawTarget.port;
    const normalized = normalizeConfig(rawTarget);
    normalized.workerWsUrl = deriveWsUrl(normalized.workerPublicUrl);

    state.saving = true;
    if (!options.silentUi) render();

    try {
      await bridge.writeDataFile(
        "songreq-config.json",
        JSON.stringify(normalized, null, 2)
      );

      // Push live update to running HTTP server (best effort)
      const targetPort = prevPort || normalized.port || 2626;
      try {
        await bridge.httpRequest({
          url: "http://127.0.0.1:" + targetPort + "/api/admin/config",
          method: "POST",
          headers: buildAdminHeaders(normalized.lanPin),
          body: JSON.stringify(normalized),
          timeoutMs: 800,
        });
      } catch (_) {}

      state.draftConfig = cloneConfig(normalized);
      state.dirty = false;
      if (state.overview) {
        state.overview.config = cloneConfig(normalized);
      }
      await loadOverview({ silent: true, forceProbe: Boolean(state.overview && state.overview.running), resetDraft: true });
      if (!options.quietToast) {
        safeNotify(t().toastSaved, false);
      }
    } catch (err) {
      safeNotify(String(err), true);
    } finally {
      state.saving = false;
      render();
    }
  }

  function updateObsPatch(patch, debounce) {
    const cfg = state.draftConfig || (state.overview && state.overview.config);
    if (!cfg) return;
    const nextCfg = Object.assign({}, cfg, patch);
    state.draftConfig = nextCfg;
    state.dirty = false;
    if (debounce) {
      if (state.obsDebounceTimer) window.clearTimeout(state.obsDebounceTimer);
      state.obsDebounceTimer = window.setTimeout(function () {
        saveConfig(state.draftConfig, { silentUi: true, quietToast: true });
      }, 240);
    } else {
      saveConfig(nextCfg, { silentUi: false, quietToast: false });
    }
  }

  async function runAction(action, payload) {
    const bridge = getBridge();
    if (!bridge) return;
    const body = payload || {};
    const cfg = state.draftConfig || (state.overview && state.overview.config) || createDefaultConfig();
    const port = (state.overview && state.overview.port) || cfg.port || 2626;

    const endpoints = {
      pin: "/queue/pin",
      remove: "/queue/remove",
      clear: "/queue/clear",
      ban: "/queue/ban",
      unban: "/blacklist/unban",
      rotate: "/session/rotate",
      timer: "/intake/timer",
    };
    const ep = endpoints[action];
    if (!ep) return;

    let liveOk = false;
    try {
      const resp = await bridge.httpRequest({
        url: "http://127.0.0.1:" + port + "/api/admin" + ep,
        method: "POST",
        headers: buildAdminHeaders(cfg.lanPin),
        body: JSON.stringify(body),
        timeoutMs: 1200,
      });
      if (resp && resp.ok) {
        liveOk = true;
      }
    } catch (_) {}

    if (liveOk) {
      await loadOverview({ silent: true, forceProbe: true });
      safeNotify(action === "rotate" ? t().toastRotated : t().toastActionDone, false);
      return;
    }

    // Offline fallback for unbanning when Beatoraja is stopped
    if (action === "unban") {
      try {
        const targetFp = String(body.fingerprintHash || "");
        const targetIp = String(body.ipHash || "");
        const list = await readLocalBlacklist();
        const filtered = list.filter(function (item) {
          const fp = String((item && item.fingerprintHash) || "");
          const ip = String((item && item.ipHash) || "");
          const hitFp = Boolean(targetFp) && fp === targetFp;
          const hitIp = Boolean(targetIp) && ip === targetIp;
          return !(hitFp || hitIp);
        });
        await bridge.writeDataFile("songreq-blacklist.json", JSON.stringify(filtered, null, 2));
        await loadOverview({ silent: true });
        safeNotify(t().toastActionDone, false);
        return;
      } catch (err) {
        safeNotify(String(err), true);
        return;
      }
    }

    safeNotify(t().errGameNotRunning, true);
  }

  async function handleOpenAdmin() {
    const ov = state.overview;
    const cfg = state.draftConfig || (ov && ov.config);
    if (!ov || !ov.running) {
      safeNotify(t().errStartGameFirst, true);
      return;
    }
    const port = ov.port || (cfg && cfg.port) || 2626;
    const url = "http://127.0.0.1:" + port + "/admin";
    const bridge = getBridge();
    if (bridge && typeof bridge.openExternal === "function") {
      try {
        await bridge.openExternal(url);
        return;
      } catch (_) {}
    }
    window.open(url, "_blank");
  }

  function renderQrMarkup(url, waitHint) {
    if (!url) {
      return '<span class="qr-wait-text">' + escHtml(waitHint) + "</span>";
    }
    if (window.SongReqQr && typeof window.SongReqQr.renderQrSvg === "function") {
      return window.SongReqQr.renderQrSvg(url, { size: 118, quietZone: 1 });
    }
    return '<span class="qr-wait-text">QR</span>';
  }

  function renderBadge(text, tone, extraClass) {
    return (
      '<span class="badge badge-' +
      (tone || "neutral") +
      (extraClass ? " " + extraClass : "") +
      '">' +
      text +
      "</span>"
    );
  }

  function renderToggleSwitch(checked, dataAction, ariaLabel, disabled) {
    return (
      '<button type="button" role="switch" class="toggle-switch" aria-checked="' +
      (checked ? "true" : "false") +
      '" aria-label="' +
      escHtml(ariaLabel) +
      '" data-action="' +
      escHtml(dataAction) +
      '"' +
      (disabled ? " disabled" : "") +
      '><span class="toggle-thumb"></span></button>'
    );
  }

  function renderOverviewTab(ov, cfg) {
    const tr = t();
    const effectivePort = (cfg && cfg.port) || ov.port || 2626;
    const obsUrl = "http://127.0.0.1:" + effectivePort + "/overlay";
    const lanUrl = ov.lanAdminUrl || "http://" + (ov.lanIp || "127.0.0.1") + ":" + effectivePort + "/admin";
    const publicUrl = ov.publicViewerUrl || "";

    const activeStyle = (cfg && cfg.defaultOverlayStyle) || "v1";
    const activeMode = (cfg && cfg.obsOverlayMode) || "all";
    const activeRes = (cfg && cfg.obsResolution) || "720p";
    const activeQrSize = cfg && cfg.obsQrSize != null ? cfg.obsQrSize : 180;
    const activeScale = cfg && cfg.obsScale != null ? cfg.obsScale : 100;
    const activeOpacity = cfg && cfg.obsOpacity != null ? cfg.obsOpacity : 82;
    const activeMaxQueue = cfg && cfg.obsMaxQueueItems != null ? cfg.obsMaxQueueItems : 4;
    const showTimer = cfg ? cfg.obsShowTimer !== false : true;
    const showLastResult = cfg ? cfg.obsShowLastResult !== false : true;

    let sessionBarHtml = "";
    if (ov.running && cfg) {
      const remStr = formatRemainingTime(ov.intakeCloseAtMs, ov.serverNowMs || Date.now());
      const limit = ov.sessionRequestLimit || cfg.sessionRequestLimit || 0;
      const count = ov.sessionRequestCount || 0;
      sessionBarHtml =
        '<div class="fluent-card session-bar">' +
        '  <div class="session-group">' +
        '    <span class="session-label">' + escHtml(tr.roomIntakeLabel) + "</span>" +
        renderToggleSwitch(cfg.roomOpen !== false, "toggle-room-open", tr.roomIntakeLabel, state.saving) +
        renderBadge(
          escHtml(cfg.roomOpen !== false ? tr.roomOpenBadge : tr.roomPausedBadge),
          cfg.roomOpen !== false ? "success" : "warn"
        ) +
        (limit > 0
          ? renderBadge(
              escHtml(tr.sessionCountLabel + ": " + count + " / " + limit),
              count >= limit ? "danger" : "neutral",
              "font-mono tabular-nums"
            )
          : "") +
        "  </div>" +
        '  <div class="session-group">' +
        '    <span class="session-label" style="display:inline-flex;align-items:center;gap:4px;">' +
        ICONS.clock +
        escHtml(tr.timerLabel) +
        "</span>" +
        (remStr
          ? renderBadge(escHtml(tr.timerLeftPrefix + " " + remStr), "accent", "font-mono tabular-nums")
          : "") +
        '    <button type="button" class="fluent-btn-secondary sm" data-action="timer-add" data-minutes="15">+15m</button>' +
        '    <button type="button" class="fluent-btn-secondary sm" data-action="timer-add" data-minutes="30">+30m</button>' +
        '    <button type="button" class="fluent-btn-secondary sm" data-action="timer-add" data-minutes="60">+60m</button>' +
        (remStr
          ? '    <button type="button" class="fluent-btn-secondary sm" data-action="timer-clear">' +
            escHtml(tr.timerClear) +
            "</button>"
          : "") +
        "  </div>" +
        "</div>";
    }

    const styles = [
      { id: "v1", label: tr.obsStyleV1 },
      { id: "v2", label: tr.obsStyleV2 },
      { id: "v3", label: tr.obsStyleV3 },
    ];
    const modes = [
      { id: "all", label: tr.obsModeAll },
      { id: "queue", label: tr.obsModeQueue },
      { id: "qr", label: tr.obsModeQr },
    ];
    const resolutions = [
      { id: "compact", label: tr.obsResCompact, qr: 132 },
      { id: "720p", label: "720p 540×720", qr: 180 },
      { id: "1080p", label: "1080p 720×1080", qr: 240 },
    ];

    return (
      '<div class="stack-lg">' +
      sessionBarHtml +
      '  <div class="grid-2">' +
      // Public Viewer QR Card
      '    <div class="fluent-card qr-card">' +
      '      <div class="qr-frame">' +
      renderQrMarkup(publicUrl, tr.qrWaitHint) +
      "      </div>" +
      '      <div class="qr-info">' +
      '        <div class="qr-title-row">' +
      '          <span class="qr-title">' + escHtml(tr.viewerEntryTitle) + "</span>" +
      (ov.roomSlug ? renderBadge(escHtml(ov.roomSlug), "accent", "font-mono") : "") +
      "        </div>" +
      '        <p class="qr-desc">' + escHtml(tr.viewerEntryDesc) + "</p>" +
      '        <div class="url-row">' +
      '          <input type="text" readonly class="fluent-input sm font-mono" value="' +
      escHtml(publicUrl || tr.viewerUrlPlaceholder) +
      '" />' +
      '          <button type="button" class="fluent-btn-secondary sm" data-action="copy" data-copy-key="pub" data-copy-val="' +
      escHtml(publicUrl) +
      '"' +
      (!publicUrl ? " disabled" : "") +
      ">" +
      (state.copiedKey === "pub" ? ICONS.check : ICONS.copy) +
      escHtml(state.copiedKey === "pub" ? tr.copied : tr.copy) +
      "</button>" +
      "        </div>" +
      "      </div>" +
      "    </div>" +
      // LAN Admin QR Card
      '    <div class="fluent-card qr-card">' +
      '      <div class="qr-frame">' +
      renderQrMarkup(lanUrl, "") +
      "      </div>" +
      '      <div class="qr-info">' +
      '        <div class="qr-title-row">' +
      '          <span class="qr-title">' + escHtml(tr.lanAdminTitle) + "</span>" +
      renderBadge("PIN: " + escHtml((cfg && cfg.lanPin) || "----"), "warn", "font-mono") +
      "        </div>" +
      '        <p class="qr-desc">' + escHtml(tr.lanAdminDesc) + "</p>" +
      '        <div class="url-row">' +
      '          <input type="text" readonly class="fluent-input sm font-mono" value="' +
      escHtml(lanUrl) +
      '" />' +
      '          <button type="button" class="fluent-btn-secondary sm" data-action="copy" data-copy-key="lan" data-copy-val="' +
      escHtml(lanUrl) +
      '">' +
      (state.copiedKey === "lan" ? ICONS.check : ICONS.copy) +
      escHtml(state.copiedKey === "lan" ? tr.copied : tr.copy) +
      "</button>" +
      '          <button type="button" class="fluent-btn-secondary sm" data-action="open-admin" title="' +
      escHtml(tr.openAdminTitle) +
      '">' +
      ICONS.external +
      "</button>" +
      "        </div>" +
      "      </div>" +
      "    </div>" +
      "  </div>" +
      // OBS Browser Source Card
      '  <div class="fluent-card card-pad stack-md">' +
      '    <div class="obs-header">' +
      '      <div class="obs-title"><span style="color:var(--accent);display:inline-flex;">' +
      ICONS.monitor +
      "</span>" +
      escHtml(tr.obsTitle) +
      "</div>" +
      '      <span class="obs-hint">' + escHtml(tr.obsHint) + "</span>" +
      "    </div>" +
      '    <div class="obs-controls-row">' +
      '      <div class="obs-group">' +
      '        <span class="obs-group-label">' + escHtml(tr.obsStyleLabel) + "</span>" +
      styles
        .map(function (s) {
          return (
            '<button type="button" class="chip-btn ' +
            (activeStyle === s.id ? "active" : "") +
            '" data-action="obs-style" data-val="' +
            s.id +
            '"' +
            (state.saving ? " disabled" : "") +
            ">" +
            escHtml(s.label) +
            "</button>"
          );
        })
        .join("") +
      "      </div>" +
      '      <div class="obs-group">' +
      '        <span class="obs-group-label">' + escHtml(tr.obsModeLabel) + "</span>" +
      modes
        .map(function (m) {
          return (
            '<button type="button" class="chip-btn ' +
            (activeMode === m.id ? "active" : "") +
            '" data-action="obs-mode" data-val="' +
            m.id +
            '"' +
            (state.saving ? " disabled" : "") +
            ">" +
            escHtml(m.label) +
            "</button>"
          );
        })
        .join("") +
      "      </div>" +
      '      <div class="obs-group">' +
      '        <span class="obs-group-label">' + escHtml(tr.obsResLabel) + "</span>" +
      resolutions
        .map(function (r) {
          return (
            '<button type="button" class="chip-btn ' +
            (activeRes === r.id ? "active" : "") +
            '" data-action="obs-res" data-val="' +
            r.id +
            '" data-qr="' +
            r.qr +
            '"' +
            (state.saving ? " disabled" : "") +
            ">" +
            escHtml(r.label) +
            "</button>"
          );
        })
        .join("") +
      "      </div>" +
      "    </div>" +
      // OBS Live Sliders Grid
      '    <div class="obs-sliders-grid">' +
      '      <div class="slider-field">' +
      '        <div class="slider-head"><span>' + escHtml(tr.obsQrBaseSize) + '</span><span class="slider-val font-mono tabular-nums" id="val-obsQrSize">' + activeQrSize + "px</span></div>" +
      '        <input type="range" class="fluent-range" min="100" max="320" step="4" value="' + activeQrSize + '" data-obs-range="obsQrSize" data-unit="px" />' +
      "      </div>" +
      '      <div class="slider-field">' +
      '        <div class="slider-head"><span>' + escHtml(tr.obsScaleLabel) + '</span><span class="slider-val font-mono tabular-nums" id="val-obsScale">' + activeScale + "%</span></div>" +
      '        <input type="range" class="fluent-range" min="75" max="160" step="5" value="' + activeScale + '" data-obs-range="obsScale" data-unit="%" />' +
      "      </div>" +
      '      <div class="slider-field">' +
      '        <div class="slider-head"><span>' + escHtml(tr.obsOpacityLabel) + '</span><span class="slider-val font-mono tabular-nums" id="val-obsOpacity">' + activeOpacity + "%</span></div>" +
      '        <input type="range" class="fluent-range" min="25" max="100" step="1" value="' + activeOpacity + '" data-obs-range="obsOpacity" data-unit="%" />' +
      "      </div>" +
      '      <div class="slider-field">' +
      '        <div class="slider-head"><span>' + escHtml(tr.obsMaxQueueLabel) + '</span><span class="slider-val font-mono tabular-nums" id="val-obsMaxQueueItems">' + activeMaxQueue + "</span></div>" +
      '        <input type="range" class="fluent-range" min="1" max="10" step="1" value="' + activeMaxQueue + '" data-obs-range="obsMaxQueueItems" data-unit="" />' +
      "      </div>" +
      "    </div>" +
      '    <div class="obs-toggles-row">' +
      '      <label class="check-label"><input type="checkbox" data-obs-check="obsShowTimer"' +
      (showTimer ? " checked" : "") +
      " /><span>" +
      escHtml(tr.obsShowTimerLabel) +
      "</span></label>" +
      '      <label class="check-label"><input type="checkbox" data-obs-check="obsShowLastResult"' +
      (showLastResult ? " checked" : "") +
      " /><span>" +
      escHtml(tr.obsShowLastResultLabel) +
      "</span></label>" +
      "    </div>" +
      '    <div class="url-row">' +
      '      <input type="text" readonly class="fluent-input font-mono" value="' +
      escHtml(obsUrl) +
      '" />' +
      '      <button type="button" class="fluent-btn-primary" data-action="copy" data-copy-key="obs" data-copy-val="' +
      escHtml(obsUrl) +
      '">' +
      (state.copiedKey === "obs" ? ICONS.check : ICONS.copy) +
      escHtml(tr.copyObsUrl) +
      "</button>" +
      "    </div>" +
      '    <div class="obs-controls-row">' +
      '      <button type="button" class="fluent-btn-secondary" data-action="copy" data-copy-key="qr" data-copy-val="' +
      escHtml(obsUrl + "?mode=qr") +
      '">' +
      (state.copiedKey === "qr" ? ICONS.check : ICONS.copy) +
      escHtml(tr.copyQrSource) +
      "</button>" +
      '      <button type="button" class="fluent-btn-secondary" data-action="copy" data-copy-key="queue" data-copy-val="' +
      escHtml(obsUrl + "?mode=queue") +
      '">' +
      (state.copiedKey === "queue" ? ICONS.check : ICONS.copy) +
      escHtml(tr.copyQueueSource) +
      "</button>" +
      '      <span class="obs-hint">' + escHtml(tr.obsSplitHint) + "</span>" +
      "    </div>" +
      '    <p class="obs-note">' + escHtml(tr.obsScaleNote) + "</p>" +
      "  </div>" +
      // Collapsible Quick Setup Guide
      '  <div class="fluent-card expander">' +
      '    <button type="button" class="expander-head" data-action="toggle-quick-guide">' +
      '      <div class="expander-left">' +
      '        <div class="expander-icon">' + ICONS.book + "</div>" +
      '        <div style="min-width:0;">' +
      '          <div class="expander-title">' + escHtml(tr.quickGuideTitle) + "</div>" +
      '          <div class="expander-subtitle">' + escHtml(tr.quickGuideSubtitle) + "</div>" +
      "        </div>" +
      "      </div>" +
      '      <span class="expander-chevron">' +
      (state.quickGuideOpen ? ICONS.chevronDown : ICONS.chevronRight) +
      "</span>" +
      "    </button>" +
      (state.quickGuideOpen
        ? '    <div class="expander-body"><ol>' +
          "      <li>" + escHtml(tr.quickStep1) + "</li>" +
          "      <li>" + escHtml(tr.quickStep2) + "</li>" +
          "      <li>" + escHtml(tr.quickStep3) + "</li>" +
          "    </ol></div>"
        : "") +
      "  </div>" +
      "</div>"
    );
  }

  function renderQueueTab(ov) {
    const tr = t();
    const queue = ov.queue || [];
    const history = ov.history || [];
    let lastHtml = "";

    if (ov.lastResult) {
      const lr = ov.lastResult;
      const meta = CLEAR_LABELS[lr.clear] || CLEAR_LABELS[0];
      const lvl = fmtLevelBadge(lr.tableTag, lr.tableLevel);
      lastHtml =
        '<div class="fluent-card last-result-card">' +
        '  <div class="last-result-left">' +
        renderBadge(escHtml(meta.label), meta.tone) +
        '    <div style="min-width:0;">' +
        '      <div class="item-title truncate">' +
        escHtml(tr.lastPlayedPrefix) +
        (lvl ? "[" + escHtml(lvl) + "] " : "") +
        escHtml(lr.title || "") +
        "</div>" +
        '      <div class="item-sub">' +
        escHtml(tr.requesterPrefix) +
        escHtml(lr.requesterName || "-") +
        " · BP " +
        escHtml(lr.minbp != null ? lr.minbp : "-") +
        " · EX " +
        escHtml(lr.exscore != null ? lr.exscore : 0) +
        "</div>" +
        "    </div>" +
        "  </div>" +
        "</div>";
    }

    const queueRows =
      queue.length > 0
        ? '<div class="stack-sm">' +
          queue
            .map(function (item, idx) {
              const lvl = fmtLevelBadge(item.tableTag, item.tableLevel);
              return (
                '<div class="item-row">' +
                '  <div class="item-main">' +
                '    <div class="item-title-row">' +
                '      <span class="item-idx font-mono">#' + (idx + 1) + "</span>" +
                (lvl ? renderBadge(escHtml(lvl), "accent") : "") +
                (item.pinned ? renderBadge(escHtml(tr.pinnedBadge), "warn") : "") +
                '      <span class="item-title truncate">' + escHtml(item.title || "") + "</span>" +
                "    </div>" +
                '    <div class="item-sub">' +
                escHtml(tr.requesterPrefix) +
                escHtml(item.requesterName || "-") +
                " · BPM " +
                escHtml(item.bpm || 0) +
                " · " +
                escHtml(item.notes || 0) +
                " notes" +
                (item.note ? " · " + escHtml(item.note) : "") +
                "</div>" +
                "  </div>" +
                '  <div class="item-actions">' +
                '    <button type="button" class="fluent-btn-secondary sm" data-action="queue-pin" data-id="' +
                escHtml(item.id) +
                '" title="' + escHtml(tr.pinAction) + '">' +
                ICONS.pin +
                escHtml(tr.pinAction) +
                "</button>" +
                '    <button type="button" class="fluent-btn-secondary sm" data-action="queue-remove" data-id="' +
                escHtml(item.id) +
                '" title="' + escHtml(tr.removeActionTitle) + '">' +
                ICONS.trash +
                escHtml(tr.removeAction) +
                "</button>" +
                '    <button type="button" class="fluent-btn-secondary sm btn-danger-text" data-action="queue-ban" data-id="' +
                escHtml(item.id) +
                '" title="' + escHtml(tr.banActionTitle) + '">' +
                ICONS.ban +
                escHtml(tr.banAction) +
                "</button>" +
                "  </div>" +
                "</div>"
              );
            })
            .join("") +
          "</div>"
        : '<div class="empty-state">' +
          escHtml(ov.running ? tr.queueEmptyRunning : tr.queueEmptyStopped) +
          "</div>";

    const historyRows =
      history.length > 0
        ? '<div class="stack-sm">' +
          history
            .map(function (h) {
              const meta = CLEAR_LABELS[h.clear] || CLEAR_LABELS[0];
              const lvl = fmtLevelBadge(h.tableTag, h.tableLevel);
              return (
                '<div class="item-row">' +
                '  <div class="item-main">' +
                '    <div class="item-title-row">' +
                renderBadge(escHtml(meta.label), meta.tone) +
                (lvl ? renderBadge(escHtml(lvl), "neutral") : "") +
                '      <span class="item-title truncate">' + escHtml(h.title || "") + "</span>" +
                "    </div>" +
                '    <div class="item-sub">' +
                escHtml(tr.requesterPrefix) +
                escHtml(h.requesterName || "-") +
                " · BP " +
                escHtml(h.minbp != null ? h.minbp : "-") +
                " · EX " +
                escHtml(h.exscore != null ? h.exscore : 0) +
                "</div>" +
                "  </div>" +
                "</div>"
              );
            })
            .join("") +
          "</div>"
        : '<div class="empty-state">' + escHtml(tr.historyEmpty) + "</div>";

    return (
      '<div class="stack-lg">' +
      lastHtml +
      '  <div class="fluent-card card-pad stack-md">' +
      '    <div class="section-title-row">' +
      '      <h2 class="section-title">' + escHtml(tr.liveQueueTitle) + " (" + queue.length + ")</h2>" +
      '      <button type="button" class="fluent-btn-secondary sm btn-danger-text" data-action="queue-clear"' +
      (!queue.length || !ov.running ? " disabled" : "") +
      ">" +
      escHtml(tr.clearQueue) +
      "</button>" +
      "    </div>" +
      queueRows +
      "  </div>" +
      '  <div class="fluent-card card-pad stack-md">' +
      '    <div class="section-title-row">' +
      '      <h2 class="section-title">' + escHtml(tr.historyTitle) + " (" + history.length + ")</h2>" +
      "    </div>" +
      historyRows +
      "  </div>" +
      "</div>"
    );
  }

  function renderTablesTab(ov, cfg) {
    const tr = t();
    const tables = ov.tables || [];
    const allowOutside = cfg ? cfg.allowOutsideTables !== false : true;

    const tableRows =
      tables.length > 0
        ? '<div class="stack-sm">' +
          tables
            .map(function (tItem) {
              const folders = Array.isArray(tItem.folders) ? tItem.folders : [];
              const maxF = folders.length > 0 ? folders[folders.length - 1].order : 999;
              const range = (cfg && cfg.tableRanges && cfg.tableRanges[tItem.key]) || {
                enabled: true,
                minOrder: 0,
                maxOrder: maxF,
              };
              const minVal = range.minOrder || 0;
              const maxVal = Math.min(range.maxOrder != null ? range.maxOrder : maxF, maxF);

              const makeOpts = function (selectedVal) {
                return folders
                  .map(function (f) {
                    const label = fmtLevelBadge(tItem.tag, f.name) + " (" + (f.songCount || 0) + ")";
                    return (
                      '<option value="' +
                      f.order +
                      '"' +
                      (Number(f.order) === Number(selectedVal) ? " selected" : "") +
                      ">" +
                      escHtml(label) +
                      "</option>"
                    );
                  })
                  .join("");
              };

              return (
                '<div class="table-row">' +
                '  <label class="table-name-label">' +
                '    <input type="checkbox" data-table-enabled="' + escHtml(tItem.key) + '"' +
                (range.enabled !== false ? " checked" : "") +
                " />" +
                '    <span class="item-title">' + escHtml(tItem.name || tItem.key) + "</span>" +
                renderBadge(escHtml(tItem.tag || ""), "neutral") +
                "  </label>" +
                '  <div class="table-select-group">' +
                '    <select class="fluent-input sm" data-table-min="' + escHtml(tItem.key) + '">' +
                makeOpts(minVal) +
                "    </select>" +
                '    <span style="color:var(--text-tertiary);">~</span>' +
                '    <select class="fluent-input sm" data-table-max="' + escHtml(tItem.key) + '">' +
                makeOpts(maxVal) +
                "    </select>" +
                "  </div>" +
                "</div>"
              );
            })
            .join("") +
          "</div>"
        : '<div class="empty-state">' + escHtml(tr.tablesEmpty) + "</div>";

    return (
      '<div class="fluent-card card-pad stack-md">' +
      '  <div class="section-title-row">' +
      '    <div>' +
      '      <h2 class="section-title">' + escHtml(tr.tablesTitle) + " (" + tables.length + ")</h2>" +
      '      <p class="activation-desc">' + escHtml(tr.tablesDesc) + "</p>" +
      "    </div>" +
      '    <button type="button" class="fluent-btn-primary" data-action="save-config"' +
      (state.saving ? " disabled" : "") +
      ">" +
      escHtml(state.saving ? tr.saving : tr.saveTables) +
      "</button>" +
      "  </div>" +
      '  <div class="item-row">' +
      '    <div class="item-main">' +
      '      <div class="item-title">' + escHtml(tr.allowOutsideTablesLabel) + "</div>" +
      '      <div class="item-sub">' + escHtml(tr.allowOutsideTablesDesc) + "</div>" +
      "    </div>" +
      renderToggleSwitch(allowOutside, "toggle-outside-tables", tr.allowOutsideTablesLabel, false) +
      "  </div>" +
      tableRows +
      "</div>"
    );
  }

  function renderRulesTab(ov, cfg) {
    const tr = t();
    if (!cfg) return "";
    const currentMenuKey = normalizeMenuKey(cfg.inGameMenuKey);
    const menuOptions = getMenuKeyOptions();
    const hasMenuKey = menuOptions.some(function (opt) {
      return opt.value === currentMenuKey;
    });
    const blacklist = ov.blacklist || [];
    const songBlacklist = Array.isArray(cfg.songBlacklist) ? cfg.songBlacklist : [];
    const activeModes = Array.isArray(cfg.keyModes) ? cfg.keyModes : [7];

    const blacklistRows =
      blacklist.length > 0
        ? '<div class="stack-sm">' +
          blacklist
            .map(function (b) {
              const fp = String(b.fingerprintHash || "");
              const ip = String(b.ipHash || "");
              return (
                '<div class="item-row">' +
                '  <div class="item-main">' +
                '    <div class="item-title">' + escHtml(b.nickname || "-") + "</div>" +
                '    <div class="item-sub font-mono">' +
                escHtml(tr.fingerprintLabel) + ": " + escHtml(fp.slice(0, 14) || "-") +
                " · " +
                escHtml(tr.ipHashLabel) + ": " + escHtml(ip.slice(0, 12) || "-") +
                " · " +
                escHtml(b.reason || "") +
                "</div>" +
                "  </div>" +
                '  <button type="button" class="fluent-btn-secondary sm" data-action="unban" data-fp="' +
                escHtml(fp) +
                '" data-ip="' +
                escHtml(ip) +
                '">' +
                escHtml(tr.unbanAction) +
                "</button>" +
                "</div>"
              );
            })
            .join("") +
          "</div>"
        : '<div class="item-sub">' + escHtml(tr.blacklistEmpty) + "</div>";

    return (
      '<div class="stack-lg">' +
      '  <div class="fluent-card card-pad stack-lg">' +
      '    <div class="section-title-row">' +
      '      <h2 class="section-title">' + escHtml(tr.rulesTitle) + "</h2>" +
      '      <button type="button" class="fluent-btn-primary" data-action="save-config"' +
      (state.saving ? " disabled" : "") +
      ">" +
      escHtml(state.saving ? tr.saving : tr.saveAndSync) +
      "</button>" +
      "    </div>" +
      '    <div class="grid-3">' +
      // Room & General
      '      <label class="field">' +
      '        <span class="field-label">' + escHtml(tr.roomNameLabel) + "</span>" +
      '        <input type="text" class="fluent-input full" data-field="roomName" value="' + escHtml(cfg.roomName || "") + '" placeholder="' + escHtml(tr.roomNamePlaceholder) + '" />' +
      "      </label>" +
      '      <label class="field">' +
      '        <span class="field-label">' + escHtml(tr.folderNameLabel) + "</span>" +
      '        <input type="text" class="fluent-input full font-mono" data-field="folderName" value="' + escHtml(cfg.folderName || DEFAULT_FOLDER_NAME) + '" />' +
      "      </label>" +
      '      <label class="field">' +
      '        <span class="field-label">' + escHtml(tr.pluginLangLabel) + "</span>" +
      '        <select class="fluent-input full" data-field="language">' +
      '          <option value="auto"' + (cfg.language === "auto" ? " selected" : "") + ">" + escHtml(tr.langAuto) + "</option>" +
      '          <option value="ja"' + (cfg.language === "ja" ? " selected" : "") + ">日本語 (ja)</option>" +
      '          <option value="en"' + (cfg.language === "en" ? " selected" : "") + ">English (en)</option>" +
      '          <option value="zh"' + (cfg.language === "zh" ? " selected" : "") + ">中文 (zh)</option>" +
      "        </select>" +
      "      </label>" +
      // Network & Relay
      '      <label class="field">' +
      '        <span class="field-label">' + escHtml(tr.workerUrlLabel) + "</span>" +
      '        <input type="text" class="fluent-input full font-mono" data-field="workerPublicUrl" value="' + escHtml(cfg.workerPublicUrl || "") + '" placeholder="' + DEFAULT_WORKER_PUBLIC_URL + '" />' +
      "      </label>" +
      '      <label class="field">' +
      '        <span class="field-label">' + escHtml(tr.portLabel) + "</span>" +
      '        <input type="number" min="1024" max="65535" class="fluent-input full font-mono" data-field="port" data-type="int" value="' + escHtml(cfg.port) + '" />' +
      "      </label>" +
      '      <label class="field">' +
      '        <span class="field-label">' + escHtml(tr.lanPinLabel) + "</span>" +
      '        <input type="text" class="fluent-input full font-mono" data-field="lanPin" value="' + escHtml(cfg.lanPin || "") + '" placeholder="' + escHtml(tr.lanPinPlaceholder) + '" />' +
      "      </label>" +
      // Hotkey
      '      <label class="field field-span-3">' +
      '        <span class="field-label">' + escHtml(tr.menuKeyLabel) + "</span>" +
      '        <select class="fluent-input font-mono" style="max-width:340px;" data-field="inGameMenuKey">' +
      (!hasMenuKey
        ? '<option value="' + escHtml(currentMenuKey) + '" selected>' + escHtml(currentMenuKey + tr.menuKeyCustomSuffix) + "</option>"
        : "") +
      menuOptions
        .map(function (opt) {
          return (
            '<option value="' +
            escHtml(opt.value) +
            '"' +
            (opt.value === currentMenuKey ? " selected" : "") +
            ">" +
            escHtml(opt.label) +
            "</option>"
          );
        })
        .join("") +
      "        </select>" +
      "      </label>" +
      // Queue Limits
      '      <label class="field">' +
      '        <span class="field-label">' + escHtml(tr.maxQueueLabel) + "</span>" +
      '        <input type="number" min="1" max="200" class="fluent-input full" data-field="maxQueueSize" data-type="int" value="' + escHtml(cfg.maxQueueSize) + '" />' +
      "      </label>" +
      '      <label class="field">' +
      '        <span class="field-label">' + escHtml(tr.maxPerUserLabel) + "</span>" +
      '        <input type="number" min="1" max="50" class="fluent-input full" data-field="maxPerUser" data-type="int" value="' + escHtml(cfg.maxPerUser) + '" />' +
      "      </label>" +
      '      <label class="field">' +
      '        <span class="field-label">' + escHtml(tr.cooldownLabel) + "</span>" +
      '        <input type="number" min="0" max="3600" class="fluent-input full" data-field="cooldownSec" data-type="int" value="' + escHtml(cfg.cooldownSec) + '" />' +
      "      </label>" +
      '      <label class="field">' +
      '        <span class="field-label">' + escHtml(tr.sessionLimitLabel) + "</span>" +
      '        <input type="number" min="0" max="500" class="fluent-input full" data-field="sessionRequestLimit" data-type="int" value="' + escHtml(cfg.sessionRequestLimit) + '" />' +
      "      </label>" +
      '      <label class="field">' +
      '        <span class="field-label">' + escHtml(tr.dupCooldownLabel) + "</span>" +
      '        <input type="number" min="0" max="1440" class="fluent-input full" data-field="duplicateCooldownMin" data-type="int" value="' + escHtml(cfg.duplicateCooldownMin) + '" />' +
      "      </label>" +
      '      <label class="field">' +
      '        <span class="field-label">' + escHtml(tr.lengthMaxLabel) + "</span>" +
      '        <input type="number" min="0" max="7200" class="fluent-input full" data-field="lengthMaxSec" data-type="int" value="' + escHtml(cfg.lengthMaxSec) + '" />' +
      "      </label>" +
      // Chart Filters
      '      <label class="field">' +
      '        <span class="field-label">' + escHtml(tr.notesMinLabel) + "</span>" +
      '        <input type="number" min="0" class="fluent-input full" data-field="notesMin" data-type="int" value="' + escHtml(cfg.notesMin) + '" />' +
      "      </label>" +
      '      <label class="field">' +
      '        <span class="field-label">' + escHtml(tr.notesMaxLabel) + "</span>" +
      '        <input type="number" min="0" class="fluent-input full" data-field="notesMax" data-type="int" value="' + escHtml(cfg.notesMax) + '" />' +
      "      </label>" +
      '      <label class="field">' +
      '        <span class="field-label">' + escHtml(tr.bpmMaxLabel) + "</span>" +
      '        <input type="number" min="0" class="fluent-input full" data-field="bpmMax" data-type="int" value="' + escHtml(cfg.bpmMax) + '" />' +
      "      </label>" +
      '      <label class="field">' +
      '        <span class="field-label">' + escHtml(tr.lnPolicyLabel) + "</span>" +
      '        <select class="fluent-input full" data-field="lnPolicy">' +
      '          <option value="allow"' + (cfg.lnPolicy === "allow" ? " selected" : "") + ">" + escHtml(tr.policyAllow) + "</option>" +
      '          <option value="ban"' + (cfg.lnPolicy === "ban" ? " selected" : "") + ">" + escHtml(tr.lnBan) + "</option>" +
      '          <option value="only"' + (cfg.lnPolicy === "only" ? " selected" : "") + ">" + escHtml(tr.lnOnly) + "</option>" +
      "        </select>" +
      "      </label>" +
      '      <label class="field">' +
      '        <span class="field-label">' + escHtml(tr.minePolicyLabel) + "</span>" +
      '        <select class="fluent-input full" data-field="minePolicy">' +
      '          <option value="allow"' + (cfg.minePolicy === "allow" ? " selected" : "") + ">" + escHtml(tr.policyAllow) + "</option>" +
      '          <option value="ban"' + (cfg.minePolicy === "ban" ? " selected" : "") + ">" + escHtml(tr.mineBan) + "</option>" +
      "        </select>" +
      "      </label>" +
      '      <label class="field">' +
      '        <span class="field-label">' + escHtml(tr.soflanPolicyLabel) + "</span>" +
      '        <select class="fluent-input full" data-field="soflanPolicy">' +
      '          <option value="allow"' + (cfg.soflanPolicy === "allow" ? " selected" : "") + ">" + escHtml(tr.policyAllow) + "</option>" +
      '          <option value="ban"' + (cfg.soflanPolicy === "ban" ? " selected" : "") + ">" + escHtml(tr.soflanBan) + "</option>" +
      "        </select>" +
      "      </label>" +
      "    </div>" +
      // Key Modes
      '    <div class="divider-top stack-sm">' +
      '      <span class="field-label">' + escHtml(tr.keyModesLabel) + "</span>" +
      '      <div class="keymode-pills">' +
      KEY_MODES.map(function (km) {
        const checked = activeModes.indexOf(km.id) !== -1;
        return (
          '<label class="keymode-pill ' +
          (checked ? "checked" : "") +
          '"><input type="checkbox" data-keymode="' +
          km.id +
          '"' +
          (checked ? " checked" : "") +
          " /><span>" +
          km.label +
          "</span></label>"
        );
      }).join("") +
      "      </div>" +
      "    </div>" +
      // Boolean Checkboxes
      '    <div class="divider-top obs-toggles-row">' +
      '      <label class="check-label"><input type="checkbox" data-field-bool="allowDuplicates"' +
      (cfg.allowDuplicates ? " checked" : "") +
      " /><span>" +
      escHtml(tr.allowDuplicatesLabel) +
      "</span></label>" +
      '      <label class="check-label"><input type="checkbox" data-field-bool="autoRemoveOnFinish"' +
      (cfg.autoRemoveOnFinish ? " checked" : "") +
      " /><span>" +
      escHtml(tr.autoRemoveLabel) +
      "</span></label>" +
      (cfg.autoRemoveOnFinish
        ? '      <label class="check-label"><input type="checkbox" data-field-bool="removeOnlyOnClear"' +
          (cfg.removeOnlyOnClear ? " checked" : "") +
          " /><span>" +
          escHtml(tr.removeOnlyOnClearLabel) +
          "</span></label>"
        : "") +
      "    </div>" +
      // Song Keyword Blacklist
      '    <div class="divider-top stack-sm">' +
      '      <span class="field-label">' + escHtml(tr.songBlacklistLabel) + "</span>" +
      '      <div class="url-row" style="max-width:420px;">' +
      '        <input type="text" id="input-song-kw" class="fluent-input sm" value="' + escHtml(state.newKeyword) + '" placeholder="' + escHtml(tr.songBlacklistPlaceholder) + '" />' +
      '        <button type="button" class="fluent-btn-secondary sm" data-action="add-song-kw">' + escHtml(tr.addKeyword) + "</button>" +
      "      </div>" +
      (songBlacklist.length > 0
        ? '      <div class="kw-tags">' +
          songBlacklist
            .map(function (kw) {
              return (
                '<span class="kw-tag">' +
                escHtml(kw) +
                '<button type="button" data-action="remove-song-kw" data-kw="' +
                escHtml(kw) +
                '" title="Remove">&times;</button></span>'
              );
            })
            .join("") +
          "</div>"
        : '      <div class="item-sub">' + escHtml(tr.songBlacklistEmpty) + "</div>") +
      "    </div>" +
      "  </div>" +
      // Device Fingerprint & IP Blacklist Card
      '  <div class="fluent-card card-pad stack-md">' +
      '    <div class="section-title-row">' +
      '      <h2 class="section-title"><span style="color:var(--danger-text);display:inline-flex;">' +
      ICONS.shieldBan +
      "</span>" +
      escHtml(tr.blacklistTitle) +
      " (" +
      blacklist.length +
      ")</h2>" +
      "    </div>" +
      blacklistRows +
      "  </div>" +
      // Advanced Cloudflare Workers Self-Hosting Expander
      '  <div class="fluent-card expander">' +
      '    <button type="button" class="expander-head" data-action="toggle-advanced-guide">' +
      '      <div class="expander-left">' +
      '        <div class="expander-icon">' + ICONS.radioSm + "</div>" +
      '        <div style="min-width:0;">' +
      '          <div class="expander-title">' + escHtml(tr.advancedTitle) + "</div>" +
      '          <div class="expander-subtitle">' + escHtml(tr.advancedSubtitle) + "</div>" +
      "        </div>" +
      "      </div>" +
      '      <span class="expander-chevron">' +
      (state.advancedGuideOpen ? ICONS.chevronDown : ICONS.chevronRight) +
      "</span>" +
      "    </button>" +
      (state.advancedGuideOpen
        ? '    <div class="expander-body"><ol>' +
          "      <li>" + escHtml(tr.advancedStep1Prefix) + '<code class="inline-code">song-request-worker</code>' + escHtml(tr.advancedStep1Suffix) + "</li>" +
          "      <li>" + escHtml(tr.advancedStep2Prefix) + '<code class="inline-code">npx wrangler deploy</code>' + escHtml(tr.advancedStep2Suffix) + "</li>" +
          "      <li>" + escHtml(tr.advancedStep3) + "</li>" +
          "    </ol></div>"
        : "") +
      "  </div>" +
      "</div>"
    );
  }

  function render() {
    const root = document.getElementById("app");
    if (!root) return;
    const tr = t();

    if (!getBridge()) {
      root.innerHTML =
        '<div class="standalone-card">' +
        "  <h1>" + escHtml(tr.standaloneTitle) + "</h1>" +
        "  <p>" + escHtml(tr.standaloneDesc) + "</p>" +
        "</div>";
      return;
    }

    if (state.loading && !state.overview) {
      root.innerHTML = '<div class="loading-shell">' + escHtml(tr.loading) + "</div>";
      return;
    }

    const ov = state.overview;
    const cfg = state.draftConfig || (ov && ov.config) || createDefaultConfig();
    const currentMenuKey = normalizeMenuKey(cfg.inGameMenuKey);

    const tabs = [
      { id: "overview", label: tr.tabOverview, icon: ICONS.qr },
      { id: "queue", label: tr.tabQueue + " (" + ((ov && ov.queue && ov.queue.length) || 0) + ")", icon: ICONS.queue },
      { id: "tables", label: tr.tabTables + " (" + ((ov && ov.tables && ov.tables.length) || 0) + ")", icon: ICONS.table },
      { id: "rules", label: tr.tabRules, icon: ICONS.sliders },
    ];

    let tabBody = "";
    if (state.subTab === "overview") tabBody = renderOverviewTab(ov, cfg);
    else if (state.subTab === "queue") tabBody = renderQueueTab(ov);
    else if (state.subTab === "tables") tabBody = renderTablesTab(ov, cfg);
    else if (state.subTab === "rules") tabBody = renderRulesTab(ov, cfg);

    root.innerHTML =
      '<div class="page-wrap">' +
      // PageHeader
      '  <div class="page-header">' +
      '    <div class="page-header-main">' +
      '      <h1 class="page-title">' + escHtml(tr.title) + "</h1>" +
      '      <p class="page-subtitle">' + escHtml(tr.subtitle) + "</p>" +
      "    </div>" +
      '    <div class="page-actions">' +
      '      <span id="header-status-badge" class="badge ' +
      (ov.running ? "badge-success" : "badge-neutral") +
      '"><span class="status-dot ' +
      (ov.running ? "running" : "") +
      '"></span>' +
      escHtml(ov.running ? tr.statusRunning + " :" + ov.port : tr.statusGameStopped) +
      "</span>" +
      '      <button type="button" class="fluent-btn-secondary" data-action="refresh">' +
      ICONS.refresh +
      escHtml(tr.refresh) +
      "</button>" +
      "    </div>" +
      "  </div>" +
      // Top Activation Card
      '  <div class="fluent-card activation-card">' +
      '    <div class="activation-left">' +
      '      <div class="icon-box-accent">' + ICONS.radio + "</div>" +
      '      <div style="min-width:0;">' +
      '        <div class="activation-title-row">' +
      "          <span>" + escHtml(tr.enablePluginTitle) + "</span>" +
      (ov.workerConnected
        ? renderBadge(escHtml(tr.workerOnline), "success")
        : renderBadge(escHtml(localizeWorkerStatus(ov.workerStatusText)), "neutral")) +
      (currentMenuKey && currentMenuKey !== "NONE"
        ? renderBadge(escHtml(tr.inGameMenuBadge + ": " + currentMenuKey), "accent", "font-mono")
        : "") +
      "        </div>" +
      '        <div class="activation-desc">' + escHtml(tr.enablePluginDesc) + "</div>" +
      "      </div>" +
      "    </div>" +
      '    <div class="activation-right">' +
      (ov.running
        ? '      <button type="button" class="fluent-btn-secondary" data-action="rotate-room">' +
          escHtml(tr.rotateRoom) +
          "</button>"
        : "") +
      renderToggleSwitch(Boolean(ov.agentEnabled), "toggle-plugin", tr.enablePluginAria, false) +
      "    </div>" +
      "  </div>" +
      // Sub-navigation Tabs
      '  <div class="subtabs" role="tablist">' +
      tabs
        .map(function (tab) {
          const active = state.subTab === tab.id;
          return (
            '<button type="button" role="tab" aria-selected="' +
            (active ? "true" : "false") +
            '" class="subtab-btn ' +
            (active ? "active" : "") +
            '" data-tab="' +
            tab.id +
            '">' +
            tab.icon +
            escHtml(tab.label) +
            "</button>"
          );
        })
        .join("") +
      "  </div>" +
      // Active Tab Panel
      tabBody +
      "</div>";
  }

  function updateTableRange(tableKey, patch) {
    if (!state.draftConfig) return;
    const tables = (state.overview && state.overview.tables) || [];
    const tbl = tables.find(function (tItem) {
      return tItem.key === tableKey;
    });
    const maxDefault =
      tbl && Array.isArray(tbl.folders) && tbl.folders.length > 0
        ? tbl.folders[tbl.folders.length - 1].order
        : 999;
    const prev = state.draftConfig.tableRanges[tableKey] || {
      enabled: true,
      minOrder: 0,
      maxOrder: maxDefault,
    };
    state.draftConfig.tableRanges[tableKey] = Object.assign({}, prev, patch);
    state.dirty = true;
  }

  function bindEvents() {
    const root = document.getElementById("app");
    if (!root) return;

    root.addEventListener("click", function (ev) {
      const tabBtn = ev.target.closest("[data-tab]");
      if (tabBtn) {
        const nextTab = tabBtn.getAttribute("data-tab");
        if (nextTab && nextTab !== state.subTab) {
          state.subTab = nextTab;
          render();
        }
        return;
      }

      const btn = ev.target.closest("[data-action]");
      if (!btn || btn.disabled) return;
      const action = btn.getAttribute("data-action");

      if (action === "refresh") {
        loadOverview({ silent: false, forceProbe: true, resetDraft: true });
      } else if (action === "toggle-plugin") {
        handleTogglePlugin(!(state.overview && state.overview.agentEnabled));
      } else if (action === "toggle-room-open") {
        const cfg = state.draftConfig || (state.overview && state.overview.config);
        if (cfg) {
          updateObsPatch({ roomOpen: !(cfg.roomOpen !== false) }, false);
        }
      } else if (action === "rotate-room") {
        runAction("rotate", {});
      } else if (action === "copy") {
        handleCopy(btn.getAttribute("data-copy-key"), btn.getAttribute("data-copy-val"));
      } else if (action === "open-admin") {
        handleOpenAdmin();
      } else if (action === "obs-style") {
        updateObsPatch({ defaultOverlayStyle: btn.getAttribute("data-val") }, false);
      } else if (action === "obs-mode") {
        updateObsPatch({ obsOverlayMode: btn.getAttribute("data-val") }, false);
      } else if (action === "obs-res") {
        updateObsPatch(
          {
            obsResolution: btn.getAttribute("data-val"),
            obsQrSize: Number(btn.getAttribute("data-qr")) || 180,
          },
          false
        );
      } else if (action === "timer-add") {
        const mins = Number(btn.getAttribute("data-minutes")) || 15;
        runAction("timer", { addMinutes: mins });
      } else if (action === "timer-clear") {
        runAction("timer", { clear: true });
      } else if (action === "toggle-quick-guide") {
        state.quickGuideOpen = !state.quickGuideOpen;
        render();
      } else if (action === "toggle-advanced-guide") {
        state.advancedGuideOpen = !state.advancedGuideOpen;
        render();
      } else if (action === "queue-pin") {
        runAction("pin", { id: btn.getAttribute("data-id") });
      } else if (action === "queue-remove") {
        runAction("remove", { id: btn.getAttribute("data-id") });
      } else if (action === "queue-ban") {
        runAction("ban", { id: btn.getAttribute("data-id"), reason: t().defaultBanReason });
      } else if (action === "queue-clear") {
        runAction("clear", {});
      } else if (action === "unban") {
        runAction("unban", {
          fingerprintHash: btn.getAttribute("data-fp") || "",
          ipHash: btn.getAttribute("data-ip") || "",
        });
      } else if (action === "save-config") {
        saveConfig();
      } else if (action === "toggle-outside-tables") {
        if (state.draftConfig) {
          state.draftConfig.allowOutsideTables = !(state.draftConfig.allowOutsideTables !== false);
          state.dirty = true;
          render();
        }
      } else if (action === "add-song-kw") {
        const input = document.getElementById("input-song-kw");
        const val = String((input && input.value) || state.newKeyword || "").trim();
        if (val && state.draftConfig) {
          if (!Array.isArray(state.draftConfig.songBlacklist)) {
            state.draftConfig.songBlacklist = [];
          }
          if (state.draftConfig.songBlacklist.indexOf(val) === -1) {
            state.draftConfig.songBlacklist.push(val);
            state.dirty = true;
          }
          state.newKeyword = "";
          render();
        }
      } else if (action === "remove-song-kw") {
        const kw = btn.getAttribute("data-kw");
        if (state.draftConfig && Array.isArray(state.draftConfig.songBlacklist)) {
          state.draftConfig.songBlacklist = state.draftConfig.songBlacklist.filter(function (k) {
            return k !== kw;
          });
          state.dirty = true;
          render();
        }
      }
    });

    root.addEventListener("input", function (ev) {
      const target = ev.target;
      if (!target) return;

      if (target.id === "input-song-kw") {
        state.newKeyword = target.value;
        return;
      }

      const obsRangeKey = target.getAttribute("data-obs-range");
      if (obsRangeKey) {
        const numVal = Number(target.value);
        const unit = target.getAttribute("data-unit") || "";
        const valEl = document.getElementById("val-" + obsRangeKey);
        if (valEl) valEl.textContent = numVal + unit;
        const patch = {};
        patch[obsRangeKey] = numVal;
        updateObsPatch(patch, true);
        return;
      }

      const field = target.getAttribute("data-field");
      if (field && state.draftConfig) {
        const dtype = target.getAttribute("data-type");
        if (dtype === "int") {
          const parsed = parseInt(target.value, 10);
          if (Number.isFinite(parsed)) {
            state.draftConfig[field] = parsed;
            state.dirty = true;
          }
        } else {
          state.draftConfig[field] = target.value;
          state.dirty = true;
        }
      }
    });

    root.addEventListener("change", function (ev) {
      const target = ev.target;
      if (!target) return;

      const obsCheck = target.getAttribute("data-obs-check");
      if (obsCheck) {
        const patch = {};
        patch[obsCheck] = Boolean(target.checked);
        updateObsPatch(patch, false);
        return;
      }

      const tblEn = target.getAttribute("data-table-enabled");
      if (tblEn) {
        updateTableRange(tblEn, { enabled: Boolean(target.checked) });
        return;
      }
      const tblMin = target.getAttribute("data-table-min");
      if (tblMin) {
        updateTableRange(tblMin, { minOrder: Math.max(0, Number(target.value) || 0) });
        return;
      }
      const tblMax = target.getAttribute("data-table-max");
      if (tblMax) {
        updateTableRange(tblMax, { maxOrder: Math.max(0, Number(target.value) || 0) });
        return;
      }

      const kmAttr = target.getAttribute("data-keymode");
      if (kmAttr && state.draftConfig) {
        const modeId = Number(kmAttr);
        const list = Array.isArray(state.draftConfig.keyModes)
          ? state.draftConfig.keyModes.slice()
          : [7];
        const idx = list.indexOf(modeId);
        if (target.checked && idx === -1) {
          list.push(modeId);
        } else if (!target.checked && idx !== -1) {
          if (list.length > 1) {
            list.splice(idx, 1);
          } else {
            target.checked = true;
            return;
          }
        }
        state.draftConfig.keyModes = list;
        state.dirty = true;
        render();
        return;
      }

      const fieldBool = target.getAttribute("data-field-bool");
      if (fieldBool && state.draftConfig) {
        state.draftConfig[fieldBool] = Boolean(target.checked);
        state.dirty = true;
        render();
        return;
      }

      const field = target.getAttribute("data-field");
      if (field && state.draftConfig && target.tagName === "SELECT") {
        state.draftConfig[field] = target.value;
        state.dirty = true;
      }
    });

    root.addEventListener("keydown", function (ev) {
      if (ev.key === "Enter" && ev.target && ev.target.id === "input-song-kw") {
        ev.preventDefault();
        const addBtn = root.querySelector('[data-action="add-song-kw"]');
        if (addBtn) addBtn.click();
      }
    });
  }

  async function boot() {
    bindEvents();
    const bridge = getBridge();
    if (!bridge) {
      render();
      return;
    }

    try {
      const ctx = await bridge.getContext();
      if (ctx && typeof ctx === "object") {
        state.ctx = Object.assign({}, state.ctx, ctx);
        applyThemeAndContext(state.ctx);
      }
    } catch (_) {}

    if (typeof bridge.onContextChange === "function") {
      bridge.onContextChange(function (nextCtx) {
        if (!nextCtx || typeof nextCtx !== "object") return;
        const prevRunning = state.ctx.gameRunning;
        const prevEnabled = state.ctx.modEnabled;
        const prevInstance = state.ctx.instanceId;
        state.ctx = Object.assign({}, state.ctx, nextCtx);
        applyThemeAndContext(state.ctx);
        if (state.overview && typeof nextCtx.modEnabled === "boolean") {
          state.overview.agentEnabled = nextCtx.modEnabled;
        }
        if (prevInstance && nextCtx.instanceId && prevInstance !== nextCtx.instanceId) {
          state.draftConfig = null;
          state.dirty = false;
          loadOverview({ silent: false, forceProbe: true, resetDraft: true });
          return;
        }
        if (prevRunning !== state.ctx.gameRunning || prevEnabled !== state.ctx.modEnabled) {
          loadOverview({ silent: true, forceProbe: Boolean(state.ctx.gameRunning) });
        } else if (!isTypingInForm()) {
          render();
        }
      });
    }

    await loadOverview({ silent: false, forceProbe: true, resetDraft: true });
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", boot);
  } else {
    boot();
  }
})();
