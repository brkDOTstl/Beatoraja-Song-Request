package raja.songreq;

import raja.songreq.SongReqModels.BlacklistEntry;
import raja.songreq.SongReqModels.ChartEntry;
import raja.songreq.SongReqModels.ClearTypeMeta;
import raja.songreq.SongReqModels.Config;
import raja.songreq.SongReqModels.FinishedResult;
import raja.songreq.SongReqModels.QueueItem;
import raja.songreq.SongReqModels.TableFolderInfo;
import raja.songreq.SongReqModels.TableInfo;
import raja.songreq.SongReqModels.TableRangeConfig;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Native Dear ImGui Host Console rendered inside Endless Dream's ImGuiRenderer frame.
 * Uses cached MethodHandles exclusively so songrequest.jar compiles against Stock beatoraja.jar
 * with --release 11 and zero compile-time dependency on imgui.*.
 * Supports Japanese (ja), English (en), and Simplified Chinese (zh) with native Japanese and
 * Chinese Windows/macOS/Linux system font discovery and ImFontConfig mergeMode dual-script loading.
 */
public final class InGameImGuiBackend {
    // ImGuiCol constants (verified via javap on Endless Dream pre0.4.1)
    private static final int COL_TEXT = 0;
    private static final int COL_TEXT_DISABLED = 1;
    private static final int COL_WINDOW_BG = 2;
    private static final int COL_CHILD_BG = 3;
    private static final int COL_POPUP_BG = 4;
    private static final int COL_BORDER = 5;
    private static final int COL_FRAME_BG = 7;
    private static final int COL_FRAME_BG_HOVERED = 8;
    private static final int COL_FRAME_BG_ACTIVE = 9;
    private static final int COL_TITLE_BG = 10;
    private static final int COL_TITLE_BG_ACTIVE = 11;
    private static final int COL_SCROLLBAR_BG = 14;
    private static final int COL_SCROLLBAR_GRAB = 15;
    private static final int COL_SCROLLBAR_GRAB_HOVERED = 16;
    private static final int COL_CHECK_MARK = 18;
    private static final int COL_SLIDER_GRAB = 19;
    private static final int COL_SLIDER_GRAB_ACTIVE = 20;
    private static final int COL_BUTTON = 21;
    private static final int COL_BUTTON_HOVERED = 22;
    private static final int COL_BUTTON_ACTIVE = 23;
    private static final int COL_HEADER = 24;
    private static final int COL_HEADER_HOVERED = 25;
    private static final int COL_HEADER_ACTIVE = 26;
    private static final int COL_SEPARATOR = 27;
    private static final int COL_TAB = 33;
    private static final int COL_TAB_HOVERED = 34;
    private static final int COL_TAB_ACTIVE = 35;
    private static final int COL_TABLE_HEADER_BG = 44;
    private static final int COL_TABLE_BORDER_STRONG = 45;
    private static final int COL_TABLE_BORDER_LIGHT = 46;
    private static final int COL_TABLE_ROW_BG = 47;
    private static final int COL_TABLE_ROW_BG_ALT = 48;

    // ImGuiStyleVar constants
    private static final int VAR_WINDOW_PADDING = 2;
    private static final int VAR_WINDOW_ROUNDING = 3;
    private static final int VAR_WINDOW_BORDER_SIZE = 4;
    private static final int VAR_CHILD_ROUNDING = 7;
    private static final int VAR_CHILD_BORDER_SIZE = 8;
    private static final int VAR_POPUP_ROUNDING = 9;
    private static final int VAR_FRAME_PADDING = 11;
    private static final int VAR_FRAME_ROUNDING = 12;
    private static final int VAR_ITEM_SPACING = 14;
    private static final int VAR_SCROLLBAR_ROUNDING = 19;
    private static final int VAR_GRAB_ROUNDING = 21;
    private static final int VAR_TAB_ROUNDING = 22;

    // ImGuiWindowFlags / ImGuiCond / ImGuiTableFlags / ImGuiTableColumnFlags
    private static final int WIN_NO_COLLAPSE = 32;
    private static final int WIN_NO_SAVED_SETTINGS = 256;
    private static final int COND_FIRST_USE_EVER = 4;
    private static final int TBL_ROW_BG = 64;
    private static final int TBL_BORDERS_INNER_H = 128;
    private static final int TBL_SIZING_STRETCH_PROP = 24576;
    private static final int COL_WIDTH_STRETCH = 8;
    private static final int COL_WIDTH_FIXED = 16;

    // Guaranteed Japanese UI glyphs & symbols rasterized in our CJK font atlas
    private static final String EXTRA_UI_GLYPHS_JA =
        "リクエストコンソールゲーム内メニュー待機キュータイマー上限難易度表ルール連投制限"
        + "ブロックキー設定受付中停止クリックで開く閉じる公開オンラインローカル接続中残り"
        + "譜面曲数視聴者リンクをコピー新規ルーム発行確認発行済変更言語日本語切替"
        + "新しいホットキー入力待機任意のキー押下キャンセル無効"
        + "ルームコード管理画面配信オーバーレイタイトル呼出直近プレイ成績"
        + "全消去本当に消去空スキャンすると自動同期フォルダ先頭削除操作コメント"
        + "時間制限カウントダウン分延長手動制御今回の上限無制限リセットして再開"
        + "フィルタ全て有効全て無効表外の譜面を許可最低最高未検出読み込み完了後表示"
        + "キーモード最大待機数人あたりクールダウン秒重複許可済みの曲"
        + "ノーツ数最小最大上限曲長戦略のみ禁止地雷ソフラン"
        + "プレイ後自動除外クリア時のみ選曲フォルダ名適用更新"
        + "ホットキーを録音推奨プリセット設定ファイル注意表示更新お気に入り投稿"
        + "解像度スタイルモードサイズ全体拡大率背景不透明度表示件数"
        + "黒曜ガラス枠線透過ライト全てのみ"
        + "ブロックリスト解除登録なしワード曲名作曲者追加登録済み"
        + "★☆◆◇▼▲●○✓✕×–—…·：、。！？（）【】「」〜";

    // Guaranteed Simplified Chinese UI glyphs & symbols rasterized in our CJK font atlas
    private static final String EXTRA_UI_GLYPHS_ZH =
        "观众点歌控制台游戏内菜单待播队列定时截单难度表规则防刷采集黑名单快捷键设置"
        + "接单中已暂停开启暂停关闭复制链接观众页局域网管理页换新房间码刷新状态在线离线连接"
        + "二维码扫码置顶移除拉黑清空确认取消最近游玩记录成绩通过失败无数据空队列"
        + "限时倒计时分钟延长停止本轮限首不限清零计数并重新开单当前进度已收首"
        + "搜索筛选全部启用全部关闭允许表外曲目最低最高难度区间文件夹名称房间标题应用保存"
        + "键数模式队列上限每人上限点歌冷却秒重复点歌重复冷却最少最多物量最高时长"
        + "策略允许仅限禁止地雷变速打完自动移出仅通关才移出"
        + "修改快捷键请按下任意新按键按取消当前绑定禁用配置文件路径冲突提示"
        + "分辨率预设样式模式二维码尺寸整体缩放背景不透明度显示条数显示倒计时显示上首成绩"
        + "黑曜玻璃悬浮描边纯净浅色语言切换简体中文"
        + "用户黑名单解封禁歌关键词添加删除原因匿名主播自选曲库谱面条"
        + "★☆◆◇▼▲●○✓✕×–—…·：，。！？（）【】";

    private static final String[] JP_FONT_CANDIDATES = {
        "C:\\Windows\\Fonts\\YuGothM.ttc",
        "C:\\Windows\\Fonts\\meiryo.ttc",
        "C:\\Windows\\Fonts\\YuGothR.ttc",
        "C:\\Windows\\Fonts\\BIZ-UDGothicR.ttc",
        "C:\\Windows\\Fonts\\msgothic.ttc",
        "/System/Library/Fonts/ヒラギノ角ゴシック W3.ttc",
        "/System/Library/Fonts/Hiragino Sans GB.ttc",
        "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
        "/usr/share/fonts/truetype/noto/NotoSansCJK-Regular.ttc",
        "/usr/share/fonts/noto-cjk/NotoSansCJK-Regular.ttc"
    };

    private static final String[] ZH_FONT_CANDIDATES = {
        "C:\\Windows\\Fonts\\msyh.ttc",
        "C:\\Windows\\Fonts\\Deng.ttf",
        "C:\\Windows\\Fonts\\simhei.ttf",
        "C:\\Windows\\Fonts\\simsun.ttc",
        "/System/Library/Fonts/PingFang.ttc",
        "/usr/share/fonts/opentype/noto/NotoSansCJK-Regular.ttc",
        "/usr/share/fonts/truetype/noto/NotoSansCJK-Regular.ttc",
        "/usr/share/fonts/noto-cjk/NotoSansCJK-Regular.ttc"
    };

    // Beatoraja bms.model.Mode IDs: BEAT_5K=5, BEAT_7K=7, POPN_9K=9, BEAT_10K=10, BEAT_14K=14, 24K=25, 48K=50
    private static final int[] ALL_KEY_MODES = { 5, 7, 9, 10, 14, 25, 50 };
    private static final String[] HOTKEY_PRESETS = { "HOME", "END", "PAGE_UP", "PAGE_DOWN", "BACKSLASH", "NONE" };

    // Cached ImGui font state
    private static volatile Object cjkFont = null;
    private static volatile boolean cjkReady = false;
    private static volatile String loadedPrimaryFontPath = "";
    private static volatile String loadedMergedFontPath = "";

    // Active frame language (refreshed every frame from AgentRuntime)
    private static String currentLang = I18n.EN;

    // Cached MethodHandles
    private static volatile boolean initAttempted = false;
    private static volatile boolean available = false;
    private static volatile boolean textInputActive = false;

    private static MethodHandle mhSetNextWindowPos;
    private static MethodHandle mhSetNextWindowSize;
    private static MethodHandle mhSetNextWindowSizeConstraints;
    private static MethodHandle mhBegin;
    private static MethodHandle mhEnd;
    private static MethodHandle mhBeginChild;
    private static MethodHandle mhEndChild;
    private static MethodHandle mhPushFont;
    private static MethodHandle mhPopFont;
    private static MethodHandle mhPushStyleColor;
    private static MethodHandle mhPopStyleColor;
    private static MethodHandle mhPushStyleVar1;
    private static MethodHandle mhPushStyleVar2;
    private static MethodHandle mhPopStyleVar;
    private static MethodHandle mhPushIdStr;
    private static MethodHandle mhPushIdInt;
    private static MethodHandle mhPopId;
    private static MethodHandle mhSetNextItemWidth;
    private static MethodHandle mhGetContentRegionAvailX;
    private static MethodHandle mhGetContentRegionAvailY;
    private static MethodHandle mhGetCursorScreenPosX;
    private static MethodHandle mhGetCursorScreenPosY;
    private static MethodHandle mhSetCursorPosX;
    private static MethodHandle mhGetWindowDrawList;
    private static MethodHandle mhGetIO;
    private static MethodHandle mhSeparator;
    private static MethodHandle mhSameLine;
    private static MethodHandle mhSameLineEx;
    private static MethodHandle mhSpacing;
    private static MethodHandle mhDummy;
    private static MethodHandle mhText;
    private static MethodHandle mhTextColored;
    private static MethodHandle mhTextDisabled;
    private static MethodHandle mhTextWrapped;
    private static MethodHandle mhButton;
    private static MethodHandle mhButtonSized;
    private static MethodHandle mhSmallButton;
    private static MethodHandle mhCheckbox;
    private static MethodHandle mhSliderInt;
    private static MethodHandle mhInputInt;
    private static MethodHandle mhInputText;
    private static MethodHandle mhBeginCombo;
    private static MethodHandle mhEndCombo;
    private static MethodHandle mhSelectable;
    private static MethodHandle mhBeginTabBar;
    private static MethodHandle mhEndTabBar;
    private static MethodHandle mhBeginTabItem;
    private static MethodHandle mhEndTabItem;
    private static MethodHandle mhBeginTable;
    private static MethodHandle mhEndTable;
    private static MethodHandle mhTableSetupColumn;
    private static MethodHandle mhTableHeadersRow;
    private static MethodHandle mhTableNextRow;
    private static MethodHandle mhTableSetColumnIndex;
    private static MethodHandle mhIsItemHovered;
    private static MethodHandle mhIsItemActive;
    private static MethodHandle mhIsItemDeactivatedAfterEdit;
    private static MethodHandle mhSetTooltip;
    private static MethodHandle mhCollapsingHeader;

    // ImDrawList / ImGuiIO / wrapper handles
    private static MethodHandle mhDrawRectFilled;
    private static MethodHandle mhDrawRect;
    private static MethodHandle mhIoWantMouse;
    private static MethodHandle mhIoWantKeyboard;
    private static MethodHandle mhIoWantTextInput;
    private static MethodHandle mhIoDisplayX;
    private static MethodHandle mhIoDisplayY;

    private static MethodHandle mhImBoolCtor;
    private static MethodHandle mhImBoolGet;
    private static MethodHandle mhImBoolSet;
    private static MethodHandle mhImIntCtor;
    private static MethodHandle mhImIntGet;
    private static MethodHandle mhImIntSet;
    private static MethodHandle mhImStringCtor;
    private static MethodHandle mhImStringGet;
    private static MethodHandle mhImStringSet;

    // Persistent UI widget buffers (allocated once on ImGui render thread)
    private static Object imOpenFlag;
    private static Object imTableFilter;
    private static Object imFolderName;
    private static Object imRoomName;
    private static Object imKeywordInput;
    private static Object imIntScratch;
    private static final int[] SLIDER_SCRATCH = new int[1];
    private static final Map<String, Integer> PENDING_SLIDERS = new HashMap<>();

    private static String syncedFolderName = null;
    private static String syncedRoomName = null;
    private static long clearConfirmUntilMs = 0L;
    private static long rotateConfirmUntilMs = 0L;

    // Cached QR matrix so we only re-encode when publicViewerUrl actually changes
    private static String cachedQrUrl = "";
    private static boolean[][] cachedQrMatrix = null;

    private InGameImGuiBackend() {}

    public static boolean isCjkReady() {
        return cjkReady;
    }

    public static String getLoadedPrimaryFontPath() {
        return loadedPrimaryFontPath;
    }

    public static String getLoadedMergedFontPath() {
        return loadedMergedFontPath;
    }

    public static boolean isTextInputActive() {
        return textInputActive;
    }

    /**
     * Resolves primary and optional secondary (mergeMode) system CJK font paths for the given language.
     * Ensures Japanese Windows (YuGothM/meiryo/msgothic/BIZ-UDGothic) and Chinese Windows (msyh/Deng/simhei)
     * both render cleanly without tofu boxes, and merges both scripts when both font families are installed.
     */
    static String[] resolveFontPlan(String lang) {
        String jp = findFirstExisting(JP_FONT_CANDIDATES);
        String zh = findFirstExisting(ZH_FONT_CANDIDATES);
        if (I18n.ZH.equals(lang)) {
            String primary = zh != null ? zh : jp;
            String secondary = (zh != null && jp != null && !zh.equalsIgnoreCase(jp)) ? jp : null;
            return new String[] { primary, secondary, "zh" };
        }
        String primary = jp != null ? jp : zh;
        String secondary = (jp != null && zh != null && !jp.equalsIgnoreCase(zh)) ? zh : null;
        return new String[] { primary, secondary, "ja" };
    }

    /**
     * Called from hooked ImGuiRenderer.init() right before ImFontAtlas.build().
     */
    public static boolean onFontAtlasBuild(Object atlas) {
        cjkFont = null;
        cjkReady = false;
        loadedPrimaryFontPath = "";
        loadedMergedFontPath = "";

        try {
            AgentRuntime rt = AgentRuntime.get();
            String startLang = rt != null ? rt.effectiveLanguage() : I18n.detectSystemLanguage();
            String[] plan = resolveFontPlan(startLang);
            String primaryPath = plan[0];
            String secondaryPath = plan[1];
            boolean primaryIsZh = "zh".equals(plan[2]);

            if (primaryPath != null) {
                Class<?> atlasCls = atlas.getClass();
                Class<?> builderCls = Class.forName("imgui.ImFontGlyphRangesBuilder");
                Class<?> cfgCls = Class.forName("imgui.ImFontConfig");

                var addRanges = builderCls.getMethod("addRanges", short[].class);
                var addText = builderCls.getMethod("addText", String.class);
                var buildRanges = builderCls.getMethod("buildRanges");
                var addFontMethod = atlasCls.getMethod(
                    "addFontFromFileTTF", String.class, float.class, cfgCls, short[].class
                );

                short[] defaultRange = (short[]) atlasCls.getMethod("getGlyphRangesDefault").invoke(atlas);
                short[] jpRange = (short[]) atlasCls.getMethod("getGlyphRangesJapanese").invoke(atlas);
                short[] zhRange = (short[]) atlasCls.getMethod("getGlyphRangesChineseSimplifiedCommon").invoke(atlas);

                // Build primary font ranges
                Object primaryBuilder = builderCls.getConstructor().newInstance();
                addRanges.invoke(primaryBuilder, defaultRange);
                if (secondaryPath != null) {
                    // Dual-font merge: primary supplies its native script; secondary fills missing glyphs of the other script
                    addRanges.invoke(primaryBuilder, primaryIsZh ? zhRange : jpRange);
                    addText.invoke(primaryBuilder, primaryIsZh ? EXTRA_UI_GLYPHS_ZH : EXTRA_UI_GLYPHS_JA);
                } else {
                    // Single-font OS (e.g. Japanese Windows without msyh.ttc, or Chinese Windows without YuGothM.ttc):
                    // load both JP and ZH ranges from the available CJK font so both scripts render cleanly.
                    addRanges.invoke(primaryBuilder, jpRange);
                    addRanges.invoke(primaryBuilder, zhRange);
                    addText.invoke(primaryBuilder, EXTRA_UI_GLYPHS_JA);
                    addText.invoke(primaryBuilder, EXTRA_UI_GLYPHS_ZH);
                }
                short[] primaryRanges = (short[]) buildRanges.invoke(primaryBuilder);

                Object primaryCfg = cfgCls.getConstructor().newInstance();
                Object loaded = null;
                try {
                    cfgCls.getMethod("setMergeMode", boolean.class).invoke(primaryCfg, false);
                    cfgCls.getMethod("setOversampleH", int.class).invoke(primaryCfg, 1);
                    cfgCls.getMethod("setOversampleV", int.class).invoke(primaryCfg, 1);
                    cfgCls.getMethod("setPixelSnapH", boolean.class).invoke(primaryCfg, true);
                    cfgCls.getMethod("setFontNo", int.class).invoke(primaryCfg, 0);

                    loaded = addFontMethod.invoke(atlas, primaryPath, 16.0f, primaryCfg, primaryRanges);
                } finally {
                    try { cfgCls.getMethod("destroy").invoke(primaryCfg); } catch (Throwable ignored) {}
                }

                if (loaded != null) {
                    cjkFont = loaded;
                    cjkReady = true;
                    loadedPrimaryFontPath = primaryPath;
                    System.out.println("[RajaSongReq] Loaded ImGui primary CJK font: " + primaryPath);

                    // Optional secondary merge pass for missing glyphs of the complementary script
                    if (secondaryPath != null) {
                        Object secBuilder = builderCls.getConstructor().newInstance();
                        addRanges.invoke(secBuilder, primaryIsZh ? jpRange : zhRange);
                        addText.invoke(secBuilder, primaryIsZh ? EXTRA_UI_GLYPHS_JA : EXTRA_UI_GLYPHS_ZH);
                        short[] secRanges = (short[]) buildRanges.invoke(secBuilder);

                        Object secCfg = cfgCls.getConstructor().newInstance();
                        try {
                            cfgCls.getMethod("setMergeMode", boolean.class).invoke(secCfg, true);
                            cfgCls.getMethod("setOversampleH", int.class).invoke(secCfg, 1);
                            cfgCls.getMethod("setOversampleV", int.class).invoke(secCfg, 1);
                            cfgCls.getMethod("setPixelSnapH", boolean.class).invoke(secCfg, true);
                            cfgCls.getMethod("setFontNo", int.class).invoke(secCfg, 0);

                            Object merged = addFontMethod.invoke(atlas, secondaryPath, 16.0f, secCfg, secRanges);
                            if (merged != null) {
                                loadedMergedFontPath = secondaryPath;
                                System.out.println("[RajaSongReq] Merged ImGui secondary CJK font: " + secondaryPath);
                            }
                        } catch (Throwable mergeErr) {
                            System.err.println("[RajaSongReq] Secondary CJK font merge skipped: " + mergeErr);
                        } finally {
                            try { cfgCls.getMethod("destroy").invoke(secCfg); } catch (Throwable ignored) {}
                        }
                    }
                }
            }
        } catch (Throwable t) {
            cjkFont = null;
            cjkReady = false;
            System.err.println("[RajaSongReq] ImGui CJK font injection skipped (using ASCII fallback): " + t);
        }

        try {
            Object res = atlas.getClass().getMethod("build").invoke(atlas);
            boolean ok = res instanceof Boolean && (Boolean) res;
            if (!ok) {
                cjkFont = null;
                cjkReady = false;
            }
            return ok;
        } catch (Throwable t) {
            cjkFont = null;
            cjkReady = false;
            return true;
        }
    }

    /**
     * Called every frame inside Endless Dream's ImGuiRenderer.render().
     */
    public static void renderFrame() {
        if (!ensureInitialized()) return;

        // Track ImGui IO state cleanly every frame
        try {
            Object io = mhGetIO.invoke();
            boolean wantMouse = (boolean) mhIoWantMouse.invoke(io);
            boolean wantKb = (boolean) mhIoWantKeyboard.invoke(io);
            textInputActive = (boolean) mhIoWantTextInput.invoke(io);
            InGameMenu.setImGuiCapturingInput(InGameMenu.isMenuOpen() && (wantMouse || wantKb || InGameMenu.isRebindingKey()));
        } catch (Throwable ignored) {
            textInputActive = false;
        }

        if (!InGameMenu.isMenuOpen()) {
            PENDING_SLIDERS.clear();
            return;
        }

        AgentRuntime rt = AgentRuntime.get();
        if (rt == null) return;

        try {
            drawHostConsoleWindow(rt);
            // Re-read IO after submitting our window so capture reflects this frame immediately
            Object io = mhGetIO.invoke();
            boolean wantMouse = (boolean) mhIoWantMouse.invoke(io);
            boolean wantKb = (boolean) mhIoWantKeyboard.invoke(io);
            textInputActive = (boolean) mhIoWantTextInput.invoke(io);
            InGameMenu.setImGuiCapturingInput(wantMouse || wantKb || InGameMenu.isRebindingKey());
        } catch (Throwable t) {
            System.err.println("[RajaSongReq] ImGui frame exception: " + t);
        }
    }

    // =========================================================================
    // Main Host Console Window
    // =========================================================================

    private static void drawHostConsoleWindow(AgentRuntime rt) throws Throwable {
        currentLang = rt.effectiveLanguage();
        Object io = mhGetIO.invoke();
        float dispW = Math.max(640f, (float) mhIoDisplayX.invoke(io));
        float dispH = Math.max(480f, (float) mhIoDisplayY.invoke(io));

        float initW = Math.min(1060f, dispW * 0.88f);
        float initH = Math.min(690f, dispH * 0.86f);
        mhSetNextWindowPos.invoke(dispW * 0.5f, dispH * 0.5f, COND_FIRST_USE_EVER, 0.5f, 0.5f);
        mhSetNextWindowSize.invoke(initW, initH, COND_FIRST_USE_EVER);
        mhSetNextWindowSizeConstraints.invoke(620f, 440f, dispW * 0.98f, dispH * 0.96f);

        mhImBoolSet.invoke(imOpenFlag, true);

        int pushedColors = pushConsoleThemeColors();
        int pushedVars = pushConsoleThemeVars();
        boolean fontPushed = false;
        if (cjkReady && cjkFont != null) {
            mhPushFont.invoke(cjkFont);
            fontPushed = true;
        }

        try {
            String winTitle = tr(
                "BMS リクエスト · ゲーム内コンソール",
                "BMS Song Request · In-Game Console",
                "BMS 点歌台 · 游戏内控制台"
            ) + "###RajaSongReqConsole";
            boolean visible = (boolean) mhBegin.invoke(winTitle, imOpenFlag, WIN_NO_COLLAPSE | WIN_NO_SAVED_SETTINGS);
            try {
                if (visible) {
                    drawHeaderBar(rt);
                    drawRebindBannerIfActive(rt);
                    drawToastBannerIfActive();
                    mhSeparator.invoke();
                    mhSpacing.invoke();

                    float availW = (float) mhGetContentRegionAvailX.invoke();
                    float availH = Math.max(240f, (float) mhGetContentRegionAvailY.invoke());
                    boolean showSidePanel = availW >= 780f;
                    float sidebarW = showSidePanel ? Math.min(276f, Math.max(236f, availW * 0.27f)) : 0f;
                    float mainW = showSidePanel ? Math.max(460f, availW - sidebarW - 10f) : availW;

                    // Left: 5-Tab Main Console Deck
                    boolean leftOpen = (boolean) mhBeginChild.invoke("##SR_MainDeck", mainW, availH, false, 0);
                    try {
                        if (leftOpen) {
                            drawMainTabs(rt, !showSidePanel);
                        }
                    } finally {
                        mhEndChild.invoke();
                    }

                    // Right: Persistent Live QR + Intake Summary + Last Result Sidebar
                    if (showSidePanel) {
                        mhSameLine.invoke();
                        boolean rightOpen = (boolean) mhBeginChild.invoke("##SR_Sidebar", sidebarW, availH, true, 0);
                        try {
                            if (rightOpen) {
                                drawRightSidebar(rt);
                            }
                        } finally {
                            mhEndChild.invoke();
                        }
                    }
                }
            } finally {
                mhEnd.invoke();
            }

            if (!(boolean) mhImBoolGet.invoke(imOpenFlag)) {
                InGameMenu.setMenuOpen(false);
            }
        } finally {
            if (fontPushed) {
                mhPopFont.invoke();
            }
            mhPopStyleVar.invoke(pushedVars);
            mhPopStyleColor.invoke(pushedColors);
        }
    }

    // =========================================================================
    // Header Bar, Language Switcher, Rebind Capture Banner & Inline Toast
    // =========================================================================

    private static void drawHeaderBar(AgentRuntime rt) throws Throwable {
        Config cfg = rt.getConfig();
        boolean open = cfg.roomOpen;
        boolean connected = rt.isWorkerConnected();
        long closeAt = rt.getIntakeCloseAtMs();
        long remMs = closeAt > 0L ? Math.max(0L, closeAt - System.currentTimeMillis()) : 0L;
        int limit = rt.getSessionRequestLimit();
        int count = rt.getSessionRequestCount();

        // Open / Pause primary toggle button
        if (open) {
            if (accentButton(
                tr("● 受付中 (停止)", "● OPEN (Pause)", "● 接单中 (点击暂停)"),
                0.08f, 0.56f, 0.30f, 0.12f, 0.68f, 0.37f, 0f, 0f
            )) {
                rt.setRoomOpen(false);
                InGameMenu.showToast(tr("リクエスト受付を停止しました", "Room paused", "已暂停接单"), false);
            }
        } else {
            if (accentButton(
                tr("● 受付停止 (再開)", "● PAUSED (Open)", "● 已暂停 (点击开单)"),
                0.68f, 0.16f, 0.22f, 0.80f, 0.22f, 0.28f, 0f, 0f
            )) {
                rt.setRoomOpen(true);
                InGameMenu.showToast(tr("リクエスト受付を開始しました", "Room opened", "已开启接单"), false);
            }
        }

        mhSameLine.invoke();
        if (connected) {
            mhTextColored.invoke(0.22f, 0.86f, 0.56f, 1.0f, tr("公開オンライン", "RELAY ONLINE", "公网在线"));
        } else {
            mhTextColored.invoke(0.96f, 0.68f, 0.18f, 1.0f, tr("ローカル/接続中", "LOCAL / SYNCING", "仅本地/连接中"));
        }

        if (remMs > 0L) {
            mhSameLine.invoke();
            mhTextColored.invoke(0.98f, 0.78f, 0.22f, 1.0f,
                " | " + tr("残り ", "Timer ", "倒计时 ") + InGameMenu.formatCountdown(remMs));
        }

        if (limit > 0) {
            mhSameLine.invoke();
            float r = count >= limit ? 0.96f : 0.38f;
            float g = count >= limit ? 0.36f : 0.80f;
            float b = count >= limit ? 0.36f : 0.98f;
            mhTextColored.invoke(r, g, b, 1.0f,
                " | " + tr("上限 ", "Cap ", "本轮 ") + count + "/" + limit);
        }

        mhSameLine.invoke();
        mhTextDisabled.invoke(" | " + rt.getDb().getTotalSongs() + tr(" 譜面", " charts", " 谱"));

        // Quick actions on the right of the header
        mhSameLine.invoke();
        mhDummy.invoke(6f, 0f);
        mhSameLine.invoke();
        if ((boolean) mhButton.invoke(tr("URLコピー", "Copy URL", "复制点歌链接"))) {
            InGameMenu.copyToClipboard(
                rt.getPublicViewerUrl(),
                tr("視聴者リクエストURLをコピーしました", "Copied Viewer URL", "已复制观众点歌链接")
            );
        }
        mhSameLine.invoke();
        long now = System.currentTimeMillis();
        boolean confirmRotate = now < rotateConfirmUntilMs;
        if (confirmRotate) {
            if (accentButton(
                tr("新規発行?", "Confirm?", "确认换码?"),
                0.72f, 0.44f, 0.08f, 0.84f, 0.54f, 0.12f, 0f, 0f
            )) {
                rt.rotateSession();
                rotateConfirmUntilMs = 0L;
                InGameMenu.showToast(
                    tr("ルームコードを再発行しました: ", "Rotated room: ", "已换新点歌码: ") + rt.getRoomSlug(),
                    false
                );
            }
        } else if ((boolean) mhButton.invoke(tr("コード更新", "Rotate", "换新码"))) {
            rotateConfirmUntilMs = now + 4000L;
        }

        // Compact JA / EN / 中 language selector in top header
        mhSameLine.invoke();
        mhDummy.invoke(4f, 0f);
        String[] langCodes = { I18n.JA, I18n.EN, I18n.ZH };
        String[] langLabels = { "JA", "EN", cjkReady ? "中" : "ZH" };
        for (int i = 0; i < langCodes.length; i++) {
            mhSameLineEx.invoke(0f, i == 0 ? -1f : 3f);
            boolean active = langCodes[i].equals(currentLang);
            if (choiceChip(langLabels[i] + "##sr_lang_" + langCodes[i], active)) {
                rt.setLanguage(langCodes[i]);
                currentLang = rt.effectiveLanguage();
                InGameMenu.showToast(
                    tr("表示言語を日本語に変更しました", "Language switched to English", "已切换为简体中文"),
                    false
                );
            }
        }

        mhSameLine.invoke();
        String keyHint = KeyNameMapper.displayLabel(rt.getInGameMenuKey(), I18n.EN);
        if ((boolean) mhButton.invoke(tr("閉じる", "Close", "关闭") + " [" + keyHint + "]")) {
            InGameMenu.setMenuOpen(false);
        }
    }

    private static void drawRebindBannerIfActive(AgentRuntime rt) throws Throwable {
        if (!InGameMenu.isRebindingKey()) return;
        mhSpacing.invoke();
        mhPushStyleColor.invoke(COL_CHILD_BG, 0.36f, 0.24f, 0.05f, 0.96f);
        mhPushStyleColor.invoke(COL_BORDER, 0.96f, 0.72f, 0.16f, 1.0f);
        try {
            boolean open = (boolean) mhBeginChild.invoke("##SR_RebindBanner", 0f, 40f, true, 0);
            try {
                if (open) {
                    mhTextColored.invoke(1.0f, 0.88f, 0.40f, 1.0f,
                        tr(
                            "新しいホットキーを入力待機中：任意のキーを押してください（ESC でキャンセル）...",
                            "LISTENING FOR HOTKEY: Press any key now (ESC to cancel)...",
                            "正在监听新快捷键：请按下任意键（按 ESC 取消）..."
                        ));
                    mhSameLine.invoke();
                    if ((boolean) mhSmallButton.invoke(tr("キャンセル", "Cancel", "取消"))) {
                        InGameMenu.cancelKeyRebind();
                    }
                }
            } finally {
                mhEndChild.invoke();
            }
        } finally {
            mhPopStyleColor.invoke(2);
        }
    }

    private static void drawToastBannerIfActive() throws Throwable {
        String msg = InGameMenu.getActiveToastText();
        if (msg == null || msg.isEmpty()) return;
        boolean err = InGameMenu.isActiveToastError();
        if (err) {
            mhTextColored.invoke(0.98f, 0.42f, 0.42f, 1.0f, "[!] " + msg);
        } else {
            mhTextColored.invoke(0.32f, 0.88f, 0.62f, 1.0f, "[OK] " + msg);
        }
    }

    // =========================================================================
    // Right Sidebar: Scannable Vector QR + Room Info + Last Clear Lamp
    // =========================================================================

    private static void drawRightSidebar(AgentRuntime rt) throws Throwable {
        Config cfg = rt.getConfig();
        String viewerUrl = rt.getPublicViewerUrl();

        mhTextColored.invoke(0.55f, 0.82f, 1.0f, 1.0f,
            tr("リクエスト用 QR コード", "Viewer QR Code", "扫码点歌二维码"));
        mhTextDisabled.invoke(tr("ルーム: ", "Room: ", "房间码: ") + rt.getRoomSlug());
        mhSpacing.invoke();

        // Pixel-sharp vector QR rendered via ImDrawList.addRectFilled (zero texture leaks)
        float availW = (float) mhGetContentRegionAvailX.invoke();
        float qrBoxSize = Math.min(220f, Math.max(150f, availW - 6f));
        drawVectorQrCode(viewerUrl, qrBoxSize, availW);

        mhSpacing.invoke();
        mhTextWrapped.invoke(viewerUrl);
        mhSpacing.invoke();

        if (accentButton(
            tr("視聴者用 URL をコピー", "Copy Viewer URL", "复制观众点歌链接"),
            0.16f, 0.42f, 0.78f, 0.22f, 0.50f, 0.90f, -1f, 0f
        )) {
            InGameMenu.copyToClipboard(viewerUrl,
                tr("視聴者リクエストURLをコピーしました", "Copied Viewer URL", "已复制观众点歌链接"));
        }
        if ((boolean) mhButtonSized.invoke(tr("LAN 管理画面 URL をコピー", "Copy LAN Admin URL", "复制局域网管理页"), -1f, 0f)) {
            InGameMenu.copyToClipboard(rt.getLanAdminUrl(),
                tr("LAN 管理画面URLをコピーしました", "Copied LAN Admin URL", "已复制局域网管理页链接"));
        }
        if ((boolean) mhButtonSized.invoke(tr("OBS オーバーレイ URL をコピー", "Copy OBS Overlay URL", "复制 OBS 采集地址"), -1f, 0f)) {
            InGameMenu.copyToClipboard(rt.getObsOverlayUrl(),
                tr("OBS オーバーレイURLをコピーしました", "Copied OBS URL", "已复制 OBS 地址"));
        }

        mhSpacing.invoke();
        mhSeparator.invoke();
        mhSpacing.invoke();

        mhTextDisabled.invoke(tr("ルーム名: ", "Room Name: ", "房间标题: ") + rt.effectiveRoomName());
        mhTextDisabled.invoke(tr("管理 PIN: ", "LAN PIN: ", "管理口令 PIN: ") + cfg.lanPin);
        mhTextDisabled.invoke(
            tr("呼出キー: ", "Menu Key: ", "呼出快捷键: ")
                + KeyNameMapper.displayLabel(cfg.inGameMenuKey, cjkReady ? currentLang : I18n.EN)
        );

        FinishedResult last = rt.getLastResult();
        if (last != null) {
            mhSpacing.invoke();
            mhSeparator.invoke();
            mhSpacing.invoke();
            mhTextColored.invoke(0.55f, 0.82f, 1.0f, 1.0f,
                tr("直近のプレイ結果", "Last Play Result", "最近游玩成绩"));
            ClearTypeMeta meta = SongReqModels.clearMeta(last.clear);
            float[] rgb = parseHexRgb(meta.color);
            mhTextColored.invoke(rgb[0], rgb[1], rgb[2], 1.0f, "[" + meta.shortLabel + "] " + safeStr(last.title));
            String bpStr = last.minbp >= 0 ? ("BP " + last.minbp) : "";
            String reqStr = safeStr(last.requesterName);
            mhTextDisabled.invoke(reqStr + (bpStr.isEmpty() ? "" : "  |  " + bpStr));
        }
    }

    private static void drawVectorQrCode(String url, float desiredSize, float availW) throws Throwable {
        if (url == null || url.isEmpty()) return;
        if (!url.equals(cachedQrUrl) || cachedQrMatrix == null) {
            try {
                cachedQrMatrix = QrSvg.encode(url);
                cachedQrUrl = url;
            } catch (Throwable ignored) {
                return;
            }
        }
        boolean[][] matrix = cachedQrMatrix;
        int n = matrix.length;
        int quiet = 1; // Tight quiet zone matching web/OBS overlays
        int totalMods = n + quiet * 2;
        float modPx = (float) Math.max(2, (int) Math.floor(desiredSize / totalMods));
        float actualSize = modPx * totalMods;

        // Center horizontally inside available width
        float offsetX = Math.max(0f, (availW - actualSize) * 0.5f);
        if (offsetX > 1f) {
            mhDummy.invoke(offsetX, 1f);
            mhSameLineEx.invoke(0f, 0f);
        }

        float originX = (float) mhGetCursorScreenPosX.invoke();
        float originY = (float) mhGetCursorScreenPosY.invoke();
        Object dl = mhGetWindowDrawList.invoke();

        int colWhite = abgr(255, 255, 255, 255);
        int colDark = abgr(15, 23, 42, 255);
        int colBorder = abgr(56, 189, 248, 120);

        // Crisp white card background
        mhDrawRectFilled.invoke(dl, originX - 3f, originY - 3f, originX + actualSize + 3f, originY + actualSize + 3f, colWhite, 6f);
        mhDrawRect.invoke(dl, originX - 3f, originY - 3f, originX + actualSize + 3f, originY + actualSize + 3f, colBorder, 6f);

        // Run-length horizontal spans for minimal draw vertices & razor-sharp edges
        for (int y = 0; y < n; y++) {
            int runStart = -1;
            for (int x = 0; x <= n; x++) {
                boolean dark = x < n && matrix[y][x];
                if (dark && runStart < 0) {
                    runStart = x;
                } else if (!dark && runStart >= 0) {
                    float x0 = originX + (runStart + quiet) * modPx;
                    float y0 = originY + (y + quiet) * modPx;
                    float x1 = originX + (x + quiet) * modPx;
                    float y1 = y0 + modPx;
                    mhDrawRectFilled.invoke(dl, x0, y0, x1, y1, colDark, 0f);
                    runStart = -1;
                }
            }
        }

        // Advance ImGui cursor past the drawn QR box
        mhDummy.invoke(actualSize + 6f, actualSize + 6f);
    }

    // =========================================================================
    // 5-Tab Main Console Deck
    // =========================================================================

    private static void drawMainTabs(AgentRuntime rt, boolean compactIncludeQr) throws Throwable {
        List<QueueItem> queue = rt.getQueueSnapshot();

        if ((boolean) mhBeginTabBar.invoke("##SR_Tabs")) {
            try {
                // Tab 1: Queue
                String tab1 = tr("待機キュー", "Queue", "待播队列") + " (" + queue.size() + ")###TabQueue";
                if ((boolean) mhBeginTabItem.invoke(tab1)) {
                    try {
                        drawQueueTab(rt, queue);
                    } finally {
                        mhEndTabItem.invoke();
                    }
                }

                // Tab 2: Timer & Intake Cap
                String tab2 = tr("タイマー・上限", "Timer & Cap", "定时截单") + "###TabTimer";
                if ((boolean) mhBeginTabItem.invoke(tab2)) {
                    try {
                        drawTimerTab(rt);
                    } finally {
                        mhEndTabItem.invoke();
                    }
                }

                // Tab 3: Tables
                String tab3 = tr("難易度表", "Tables", "难度表") + "###TabTables";
                if ((boolean) mhBeginTabItem.invoke(tab3)) {
                    try {
                        drawTablesTab(rt);
                    } finally {
                        mhEndTabItem.invoke();
                    }
                }

                // Tab 4: Rules
                String tab4 = tr("ルール設定", "Rules", "规则防刷") + "###TabRules";
                if ((boolean) mhBeginTabItem.invoke(tab4)) {
                    try {
                        drawRulesTab(rt);
                    } finally {
                        mhEndTabItem.invoke();
                    }
                }

                // Tab 5: OBS & Blacklist & Hotkey
                String tab5 = tr("OBS / ブロック / キー", "OBS / Ban / Keys", "OBS / 黑名单 / 快捷键") + "###TabObsKeys";
                if ((boolean) mhBeginTabItem.invoke(tab5)) {
                    try {
                        drawObsBlacklistHotkeyTab(rt, compactIncludeQr);
                    } finally {
                        mhEndTabItem.invoke();
                    }
                }
            } finally {
                mhEndTabBar.invoke();
            }
        }
    }

    // -------------------------------------------------------------------------
    // Tab 1: Queue & Recent Play History
    // -------------------------------------------------------------------------

    private static void drawQueueTab(AgentRuntime rt, List<QueueItem> queue) throws Throwable {
        mhSpacing.invoke();
        Config cfg = rt.getConfig();
        mhText.invoke(
            tr("待機中: ", "Queued: ", "当前待播: ") + queue.size() + " / " + cfg.maxQueueSize
                + "   |   " + tr("選曲フォルダ: ", "Folder: ", "游戏文件夹: ") + safeStr(cfg.folderName)
        );

        if (!queue.isEmpty()) {
            mhSameLine.invoke();
            long now = System.currentTimeMillis();
            if (now < clearConfirmUntilMs) {
                if (accentButton(
                    tr("本当に全消去?", "Confirm Clear All?", "确认清空全部?"),
                    0.78f, 0.16f, 0.20f, 0.90f, 0.22f, 0.26f, 0f, 0f
                )) {
                    rt.clearQueue();
                    clearConfirmUntilMs = 0L;
                    InGameMenu.showToast(tr("待機キューを空にしました", "Queue cleared", "已清空待播队列"), false);
                }
                mhSameLine.invoke();
                if ((boolean) mhSmallButton.invoke(tr("キャンセル", "Cancel", "取消"))) {
                    clearConfirmUntilMs = 0L;
                }
            } else if ((boolean) mhSmallButton.invoke(tr("キュー全消去", "Clear All", "清空队列"))) {
                clearConfirmUntilMs = now + 4000L;
            }
        }

        mhSpacing.invoke();
        float availH = Math.max(180f, (float) mhGetContentRegionAvailY.invoke());
        List<FinishedResult> history = rt.getHistorySnapshot();
        float queueHeight = history.isEmpty() ? availH : Math.max(160f, availH * 0.66f);

        boolean qOpen = (boolean) mhBeginChild.invoke("##SR_QueueScroll", 0f, queueHeight, true, 0);
        try {
            if (qOpen) {
                if (queue.isEmpty()) {
                    mhSpacing.invoke();
                    mhTextDisabled.invoke(tr(
                        "待機中のリクエストはありません — 視聴者が QR からリクエストすると、ここと選曲フォルダへ即座に同期されます。",
                        "Queue is empty — viewer requests appear here and in your [REQUEST] folder live.",
                        "当前队列为空 — 观众扫码点歌后将实时同步到这里和 [REQUEST] 文件夹。"
                    ));
                } else {
                    int flags = TBL_ROW_BG | TBL_BORDERS_INNER_H | TBL_SIZING_STRETCH_PROP;
                    if ((boolean) mhBeginTable.invoke("##SR_QueueTable", 5, flags)) {
                        try {
                            mhTableSetupColumn.invoke("#", COL_WIDTH_FIXED, 36f);
                            mhTableSetupColumn.invoke(tr("難易度", "Lv", "难度"), COL_WIDTH_FIXED, 68f);
                            mhTableSetupColumn.invoke(tr("譜面 / コメント", "Chart / Note", "曲目 / 留言"), COL_WIDTH_STRETCH, 1.0f);
                            mhTableSetupColumn.invoke(tr("リクエスト者", "Requester", "点歌人"), COL_WIDTH_FIXED, 108f);
                            mhTableSetupColumn.invoke(tr("操作", "Actions", "操作"), COL_WIDTH_FIXED, 158f);
                            mhTableHeadersRow.invoke();

                            for (int i = 0; i < queue.size(); i++) {
                                QueueItem item = queue.get(i);
                                mhPushIdStr.invoke(safeStr(item.id) + "_" + i);
                                try {
                                    mhTableNextRow.invoke();

                                    // Col 0: Index / Pin
                                    mhTableSetColumnIndex.invoke(0);
                                    if (item.pinned) {
                                        mhTextColored.invoke(0.98f, 0.78f, 0.20f, 1.0f, "★" + (i + 1));
                                    } else {
                                        mhTextDisabled.invoke("#" + (i + 1));
                                    }

                                    // Col 1: Difficulty Badge
                                    mhTableSetColumnIndex.invoke(1);
                                    String badge = ChartEntry.formatLevelBadge(item.tableTag, item.tableLevel);
                                    mhTextColored.invoke(0.42f, 0.84f, 1.0f, 1.0f, badge);

                                    // Col 2: Title + meta + note
                                    mhTableSetColumnIndex.invoke(2);
                                    mhText.invoke(safeStr(item.title));
                                    ClearTypeMeta prevMeta = SongReqModels.clearMeta(item.prevClear);
                                    String metaLine = safeStr(item.artist)
                                        + " | " + item.bpm + "BPM · " + item.notes + "N · "
                                        + InGameMenu.formatDurationSec(item.lengthSec)
                                        + " · " + prevMeta.shortLabel
                                        + (item.prevBp >= 0 ? (" BP" + item.prevBp) : "");
                                    mhTextDisabled.invoke(metaLine);
                                    if (item.note != null && !item.note.isEmpty()) {
                                        mhTextColored.invoke(0.96f, 0.82f, 0.36f, 1.0f,
                                            tr("コメント: ", "Note: ", "留言: ") + item.note);
                                    }

                                    // Col 3: Requester
                                    mhTableSetColumnIndex.invoke(3);
                                    mhTextWrapped.invoke(safeStr(item.requesterName));

                                    // Col 4: Actions (Pin / Remove / Ban)
                                    mhTableSetColumnIndex.invoke(4);
                                    if ((boolean) mhSmallButton.invoke(tr("先頭", "Top", "置顶"))) {
                                        rt.pinQueueItem(item.id);
                                        InGameMenu.showToast(tr("先頭へ移動: ", "Pinned: ", "已置顶: ") + safeStr(item.title), false);
                                    }
                                    mhSameLine.invoke();
                                    if ((boolean) mhSmallButton.invoke(tr("削除", "Del", "删"))) {
                                        rt.removeQueueItem(item.id);
                                        InGameMenu.showToast(tr("キューから削除しました", "Removed from queue", "已移出队列"), false);
                                    }
                                    mhSameLine.invoke();
                                    mhPushStyleColor.invoke(COL_BUTTON, 0.62f, 0.16f, 0.20f, 0.85f);
                                    mhPushStyleColor.invoke(COL_BUTTON_HOVERED, 0.78f, 0.22f, 0.26f, 1.0f);
                                    try {
                                        if ((boolean) mhSmallButton.invoke(tr("拒否", "Ban", "拉黑"))) {
                                            rt.banQueueRequester(item.id, I18n.inGameBanReason(currentLang));
                                            InGameMenu.showToast(tr("ブロックしました: ", "Banned: ", "已拉黑: ") + safeStr(item.requesterName), true);
                                        }
                                    } finally {
                                        mhPopStyleColor.invoke(2);
                                    }
                                } finally {
                                    mhPopId.invoke();
                                }
                            }
                        } finally {
                            mhEndTable.invoke();
                        }
                    }
                }
            }
        } finally {
            mhEndChild.invoke();
        }

        // Bottom: Recent Play History
        if (!history.isEmpty()) {
            mhSpacing.invoke();
            mhTextColored.invoke(0.55f, 0.82f, 1.0f, 1.0f,
                tr("最近のプレイ履歴", "Recent Played History", "最近游玩记录"));
            boolean hOpen = (boolean) mhBeginChild.invoke("##SR_HistoryScroll", 0f, 0f, true, 0);
            try {
                if (hOpen) {
                    int maxShow = Math.min(history.size(), 12);
                    for (int i = 0; i < maxShow; i++) {
                        FinishedResult res = history.get(i);
                        ClearTypeMeta m = SongReqModels.clearMeta(res.clear);
                        float[] rgb = parseHexRgb(m.color);
                        mhTextColored.invoke(rgb[0], rgb[1], rgb[2], 1.0f, String.format("%-8s", m.shortLabel));
                        mhSameLine.invoke();
                        String bp = res.minbp >= 0 ? ("BP " + res.minbp) : "";
                        mhText.invoke(safeStr(res.title));
                        mhSameLine.invoke();
                        mhTextDisabled.invoke("  [" + safeStr(res.requesterName) + (bp.isEmpty() ? "" : " · " + bp) + "]");
                    }
                }
            } finally {
                mhEndChild.invoke();
            }
        }
    }

    // -------------------------------------------------------------------------
    // Tab 2: Timer & Session Song Cap
    // -------------------------------------------------------------------------

    private static void drawTimerTab(AgentRuntime rt) throws Throwable {
        Config cfg = rt.getConfig();
        long closeAt = rt.getIntakeCloseAtMs();
        long remMs = closeAt > 0L ? Math.max(0L, closeAt - System.currentTimeMillis()) : 0L;

        mhSpacing.invoke();
        mhTextColored.invoke(0.55f, 0.82f, 1.0f, 1.0f,
            tr("時間制限タイマー締切", "Countdown Intake Timer", "限时倒计时截单"));
        mhSeparator.invoke();
        mhSpacing.invoke();

        if (remMs > 0L) {
            mhTextColored.invoke(0.98f, 0.78f, 0.22f, 1.0f,
                tr("残り受付時間: ", "Time Remaining: ", "剩余接单时间: ") + InGameMenu.formatCountdown(remMs));
        } else {
            mhTextDisabled.invoke(tr(
                "タイマー未設定（手動で受付 ON / OFF を制御します）",
                "No active countdown timer (manual open/close)",
                "当前未开启倒计时（手动控制开/关单）"
            ));
        }

        mhSpacing.invoke();
        int[] minutePresets = { 5, 10, 15, 30, 60 };
        for (int i = 0; i < minutePresets.length; i++) {
            int mins = minutePresets[i];
            if (i > 0) mhSameLine.invoke();
            if ((boolean) mhButton.invoke(mins + tr(" 分", "m", " 分钟"))) {
                rt.setIntakeTimer(mins, 0, false);
                InGameMenu.showToast(
                    tr("タイマー開始: ", "Timer started: ", "已开启倒计时: ") + mins + tr(" 分", "m", " 分钟"),
                    false
                );
            }
        }
        mhSameLine.invoke();
        if (accentButton("+5" + tr(" 分", "m", " 分"), 0.14f, 0.48f, 0.32f, 0.18f, 0.60f, 0.40f, 0f, 0f)) {
            rt.setIntakeTimer(0, 5, false);
            InGameMenu.showToast(tr("受付時間を 5 分延長しました", "Extended +5m", "已延长 5 分钟"), false);
        }
        mhSameLine.invoke();
        if (accentButton(tr("タイマー停止", "Stop Timer", "停止倒计时"), 0.62f, 0.18f, 0.22f, 0.76f, 0.24f, 0.28f, 0f, 0f)) {
            rt.setIntakeTimer(0, 0, true);
            InGameMenu.showToast(tr("タイマーを停止しました", "Timer stopped", "已取消倒计时"), false);
        }

        mhSpacing.invoke();
        mhSpacing.invoke();
        mhTextColored.invoke(0.55f, 0.82f, 1.0f, 1.0f,
            tr("曲数上限で自動締切", "Session Song Limit", "本轮限首截单"));
        mhSeparator.invoke();
        mhSpacing.invoke();

        int count = rt.getSessionRequestCount();
        int limit = rt.getSessionRequestLimit();
        if (limit > 0) {
            mhTextColored.invoke(0.42f, 0.84f, 1.0f, 1.0f,
                tr("現在の受付数: ", "Session Count: ", "本轮已收: ") + count + " / " + limit + tr(" 曲", " songs", " 首"));
        } else {
            mhTextDisabled.invoke(
                tr("曲数上限なし（現在 ", "Unlimited (received ", "当前不限首数（已收 ")
                    + count + tr(" 曲受付済み）", " this session)", " 首）")
            );
        }

        mhSpacing.invoke();
        int[] capPresets = { 0, 5, 10, 15, 20, 30 };
        for (int i = 0; i < capPresets.length; i++) {
            int cap = capPresets[i];
            if (i > 0) mhSameLine.invoke();
            String label = cap == 0 ? tr("無制限", "Off", "不限") : (cap + tr(" 曲", " songs", " 首"));
            boolean active = cap == limit;
            if (active) {
                if (accentButton(label, 0.18f, 0.46f, 0.82f, 0.24f, 0.54f, 0.92f, 0f, 0f)) {
                    rt.setSessionRequestLimit(cap, false, false);
                }
            } else if ((boolean) mhButton.invoke(label)) {
                rt.setSessionRequestLimit(cap, false, cap > 0 && count < cap);
                InGameMenu.showToast(
                    cap == 0
                        ? tr("曲数上限を解除しました", "Song cap disabled", "已取消限首")
                        : (tr("曲数上限を設定: ", "Song cap: ", "本轮限首设为 ") + cap),
                    false
                );
            }
        }

        mhSpacing.invoke();
        if (accentButton(
            tr("カウントをリセットして再開", "Reset Count & Reopen", "清零计数并重新开单"),
            0.10f, 0.52f, 0.34f, 0.15f, 0.64f, 0.42f, 0f, 0f
        )) {
            rt.setSessionRequestLimit(limit, true, true);
            InGameMenu.showToast(
                tr("カウントをリセットし受付を再開しました", "Session count reset & room reopened", "已清零计数并重新开单"),
                false
            );
        }

        mhSpacing.invoke();
        mhSpacing.invoke();
        mhTextColored.invoke(0.55f, 0.82f, 1.0f, 1.0f,
            tr("ルーム設定", "Room Identity", "房间信息"));
        mhSeparator.invoke();
        mhSpacing.invoke();

        syncStringBuffers(cfg);
        mhSetNextItemWidth.invoke(280f);
        mhInputText.invoke(tr("ルーム名", "Room Title", "房间标题") + "##RoomName", imRoomName);
        mhSameLine.invoke();
        if ((boolean) mhButton.invoke(tr("保存", "Apply", "保存标题") + "##SaveRoomName")) {
            String nextRoom = ((String) mhImStringGet.invoke(imRoomName)).trim();
            rt.updateConfig(MiniJson.obj("roomName", nextRoom));
            syncedRoomName = nextRoom;
            InGameMenu.showToast(tr("ルーム名を保存しました", "Room title saved", "房间标题已保存"), false);
        }

        mhTextDisabled.invoke(
            tr("LAN 管理画面: ", "LAN Admin: ", "局域网管理页: ") + rt.getLanAdminUrl()
                + "   |   PIN: " + safeStr(cfg.lanPin)
        );
    }

    // -------------------------------------------------------------------------
    // Tab 3: Difficulty Tables
    // -------------------------------------------------------------------------

    private static void drawTablesTab(AgentRuntime rt) throws Throwable {
        Config cfg = rt.getConfig();
        List<TableInfo> tables = rt.getDb().getTables();

        mhSpacing.invoke();
        mhSetNextItemWidth.invoke(220f);
        mhInputText.invoke(tr("難易度表フィルタ", "Filter", "筛选难度表") + "##TblFilter", imTableFilter);
        String query = ((String) mhImStringGet.invoke(imTableFilter)).trim().toLowerCase(Locale.ROOT);

        mhSameLine.invoke();
        if ((boolean) mhButton.invoke(tr("全て有効", "Enable All", "全部启用"))) {
            setAllTablesEnabled(rt, tables, true);
        }
        mhSameLine.invoke();
        if ((boolean) mhButton.invoke(tr("全て無効", "Disable All", "全部关闭"))) {
            setAllTablesEnabled(rt, tables, false);
        }

        if ((boolean) mhCheckbox.invoke(
            tr("難易度表外の譜面も許可する (allowOutsideTables)", "Allow songs outside tables", "允许点表外曲目 (allowOutsideTables)"),
            cfg.allowOutsideTables
        )) {
            rt.updateConfig(MiniJson.obj("allowOutsideTables", !cfg.allowOutsideTables));
        }

        mhSpacing.invoke();
        boolean scrollOpen = (boolean) mhBeginChild.invoke("##SR_TablesScroll", 0f, 0f, true, 0);
        try {
            if (scrollOpen) {
                if (tables.isEmpty()) {
                    mhTextDisabled.invoke(tr(
                        "難易度表が見つかりません（データベース読込完了後に表示されます）",
                        "No difficulty tables loaded yet.",
                        "未检测到难度表（曲库加载完成后自动显示）"
                    ));
                } else {
                    int flags = TBL_ROW_BG | TBL_BORDERS_INNER_H | TBL_SIZING_STRETCH_PROP;
                    if ((boolean) mhBeginTable.invoke("##SR_TablesTbl", 4, flags)) {
                        try {
                            mhTableSetupColumn.invoke(tr("有効", "On", "启用"), COL_WIDTH_FIXED, 44f);
                            mhTableSetupColumn.invoke(tr("難易度表", "Table", "难度表"), COL_WIDTH_STRETCH, 1.0f);
                            mhTableSetupColumn.invoke(tr("最低難易度", "Min", "最低难度"), COL_WIDTH_FIXED, 110f);
                            mhTableSetupColumn.invoke(tr("最高難易度", "Max", "最高难度"), COL_WIDTH_FIXED, 110f);
                            mhTableHeadersRow.invoke();

                            for (int i = 0; i < tables.size(); i++) {
                                TableInfo t = tables.get(i);
                                if (!query.isEmpty()) {
                                    String hay = (safeStr(t.tag) + " " + safeStr(t.name) + " " + safeStr(t.key)).toLowerCase(Locale.ROOT);
                                    if (!hay.contains(query)) continue;
                                }

                                TableRangeConfig range = cfg.tableRanges.get(t.key);
                                boolean enabled = range == null || range.enabled;
                                int minAvailable = t.folders.isEmpty() ? 0 : t.folders.get(0).order;
                                int maxAvailable = t.folders.isEmpty() ? 0 : t.folders.get(t.folders.size() - 1).order;
                                int curMin = range != null ? Math.max(minAvailable, Math.min(range.minOrder, maxAvailable)) : minAvailable;
                                int curMax = range != null ? Math.max(curMin, Math.min(range.maxOrder, maxAvailable)) : maxAvailable;

                                mhPushIdStr.invoke(t.key);
                                try {
                                    mhTableNextRow.invoke();

                                    // Col 0: Checkbox
                                    mhTableSetColumnIndex.invoke(0);
                                    if ((boolean) mhCheckbox.invoke("##en", enabled)) {
                                        updateTableRange(rt, t.key, !enabled, curMin, range != null ? range.maxOrder : 9999);
                                    }

                                    // Col 1: Name
                                    mhTableSetColumnIndex.invoke(1);
                                    String tag = safeStr(t.tag);
                                    String label = (tag.isEmpty() ? "" : ("[" + tag + "] ")) + safeStr(t.name);
                                    if (enabled) {
                                        mhText.invoke(label);
                                    } else {
                                        mhTextDisabled.invoke(label);
                                    }

                                    // Col 2: Min folder selector
                                    mhTableSetColumnIndex.invoke(2);
                                    if (!t.folders.isEmpty()) {
                                        mhSetNextItemWidth.invoke(-1f);
                                        String minLabel = folderNameByOrder(t.folders, curMin, true);
                                        if ((boolean) mhBeginCombo.invoke("##min", minLabel)) {
                                            try {
                                                for (TableFolderInfo f : t.folders) {
                                                    boolean sel = f.order == curMin;
                                                    if ((boolean) mhSelectable.invoke(f.name + "##min_" + f.order, sel)) {
                                                        int nextMax = Math.max(f.order, curMax);
                                                        updateTableRange(rt, t.key, enabled, f.order, nextMax);
                                                    }
                                                }
                                            } finally {
                                                mhEndCombo.invoke();
                                            }
                                        }
                                    }

                                    // Col 3: Max folder selector
                                    mhTableSetColumnIndex.invoke(3);
                                    if (!t.folders.isEmpty()) {
                                        mhSetNextItemWidth.invoke(-1f);
                                        String maxLabel = folderNameByOrder(t.folders, curMax, false);
                                        if ((boolean) mhBeginCombo.invoke("##max", maxLabel)) {
                                            try {
                                                for (TableFolderInfo f : t.folders) {
                                                    boolean sel = f.order == curMax;
                                                    if ((boolean) mhSelectable.invoke(f.name + "##max_" + f.order, sel)) {
                                                        int nextMin = Math.min(curMin, f.order);
                                                        updateTableRange(rt, t.key, enabled, nextMin, f.order);
                                                    }
                                                }
                                            } finally {
                                                mhEndCombo.invoke();
                                            }
                                        }
                                    }
                                } finally {
                                    mhPopId.invoke();
                                }
                            }
                        } finally {
                            mhEndTable.invoke();
                        }
                    }
                }
            }
        } finally {
            mhEndChild.invoke();
        }
    }

    // -------------------------------------------------------------------------
    // Tab 4: Rules & Anti-Spam
    // -------------------------------------------------------------------------

    private static void drawRulesTab(AgentRuntime rt) throws Throwable {
        Config cfg = rt.getConfig();
        boolean scrollOpen = (boolean) mhBeginChild.invoke("##SR_RulesScroll", 0f, 0f, false, 0);
        try {
            if (!scrollOpen) return;

            mhSpacing.invoke();
            mhTextColored.invoke(0.55f, 0.82f, 1.0f, 1.0f,
                tr("許可キーモード (Key Modes)", "Allowed Key Modes", "允许键数模式 (Key Modes)"));
            for (int i = 0; i < ALL_KEY_MODES.length; i++) {
                int mode = ALL_KEY_MODES[i];
                if (i > 0) mhSameLine.invoke();
                boolean has = cfg.keyModes.contains(mode);
                if ((boolean) mhCheckbox.invoke(SongReqModels.formatKeyMode(mode) + "##km_" + mode, has)) {
                    List<Integer> next = new ArrayList<>(cfg.keyModes);
                    if (has) {
                        if (next.size() > 1) {
                            next.remove(Integer.valueOf(mode));
                        } else {
                            InGameMenu.showToast(
                                tr("少なくとも1つのキーモードを有効にしてください", "Keep at least one key mode", "至少保留一种键数模式"),
                                true
                            );
                        }
                    } else {
                        next.add(mode);
                    }
                    rt.updateConfig(MiniJson.obj("keyModes", next));
                }
            }

            mhSpacing.invoke();
            mhSeparator.invoke();
            mhSpacing.invoke();
            mhTextColored.invoke(0.55f, 0.82f, 1.0f, 1.0f,
                tr("キュー・連投制限", "Queue & Anti-Spam", "队列与防刷限制"));

            int maxQ = sliderIntRow(tr("キュー最大曲数", "Max Queue Size", "队列最大曲数") + "##maxQ", cfg.maxQueueSize, 1, 100, "%d");
            if (maxQ != cfg.maxQueueSize) rt.updateConfig(MiniJson.obj("maxQueueSize", maxQ));

            int maxPer = sliderIntRow(tr("1人あたり上限", "Max Per User", "每人排队上限") + "##maxPer", cfg.maxPerUser, 1, 20, "%d");
            if (maxPer != cfg.maxPerUser) rt.updateConfig(MiniJson.obj("maxPerUser", maxPer));

            int cd = sliderIntRow(tr("クールダウン (秒)", "Cooldown (sec)", "点歌冷却 (秒)") + "##cd", cfg.cooldownSec, 0, 600, "%d s");
            if (cd != cfg.cooldownSec) rt.updateConfig(MiniJson.obj("cooldownSec", cd));

            if ((boolean) mhCheckbox.invoke(
                tr("プレイ済み譜面の重複リクエストを許可", "Allow Duplicate Songs", "允许重复点已打过的歌"),
                cfg.allowDuplicates
            )) {
                rt.updateConfig(MiniJson.obj("allowDuplicates", !cfg.allowDuplicates));
            }
            if (!cfg.allowDuplicates) {
                int dupCd = sliderIntRow(
                    tr("重複クールダウン (分)", "Dup Cooldown (min)", "重复冷却 (分钟)") + "##dupCd",
                    cfg.duplicateCooldownMin, 0, 240, "%d min"
                );
                if (dupCd != cfg.duplicateCooldownMin) rt.updateConfig(MiniJson.obj("duplicateCooldownMin", dupCd));
            }

            mhSpacing.invoke();
            mhSeparator.invoke();
            mhSpacing.invoke();
            mhTextColored.invoke(0.55f, 0.82f, 1.0f, 1.0f,
                tr("譜面フィルタ条件", "Chart Constraints", "谱面属性过滤"));

            int nMin = inputIntRow(tr("最小ノーツ数", "Min Notes", "最少物量 (notesMin)") + "##nMin", cfg.notesMin, 100, 500, 0, 99999);
            if (nMin != cfg.notesMin) rt.updateConfig(MiniJson.obj("notesMin", nMin));

            int nMax = inputIntRow(tr("最大ノーツ数", "Max Notes", "最多物量 (notesMax)") + "##nMax", cfg.notesMax, 100, 500, nMin, 99999);
            if (nMax != cfg.notesMax) rt.updateConfig(MiniJson.obj("notesMax", nMax));

            int bpmMax = inputIntRow(tr("最大 BPM 上限", "Max BPM", "最高 BPM 上限") + "##bpmMax", cfg.bpmMax, 10, 50, 0, 9999);
            if (bpmMax != cfg.bpmMax) rt.updateConfig(MiniJson.obj("bpmMax", bpmMax));

            int lenMax = sliderIntRow(tr("最大曲長 (秒)", "Max Length (sec)", "最长时长 (秒)") + "##lenMax", cfg.lengthMaxSec, 0, 1200, "%d s");
            if (lenMax != cfg.lengthMaxSec) rt.updateConfig(MiniJson.obj("lengthMaxSec", lenMax));

            String ln = policyComboRow(tr("LN 譜面ポリシー", "LN Policy", "长条 LN 策略") + "##lnPol", cfg.lnPolicy, true);
            if (!ln.equals(cfg.lnPolicy)) rt.updateConfig(MiniJson.obj("lnPolicy", ln));

            String mine = policyComboRow(tr("地雷ノートポリシー", "Mine Policy", "地雷 Mine 策略") + "##minePol", cfg.minePolicy, false);
            if (!mine.equals(cfg.minePolicy)) rt.updateConfig(MiniJson.obj("minePolicy", mine));

            String sof = policyComboRow(tr("ソフランポリシー", "Soflan Policy", "变速 Soflan 策略") + "##sofPol", cfg.soflanPolicy, false);
            if (!sof.equals(cfg.soflanPolicy)) rt.updateConfig(MiniJson.obj("soflanPolicy", sof));

            mhSpacing.invoke();
            mhSeparator.invoke();
            mhSpacing.invoke();
            mhTextColored.invoke(0.55f, 0.82f, 1.0f, 1.0f,
                tr("beatoraja 連携設定", "Beatoraja Integration", "游戏内联动"));

            if ((boolean) mhCheckbox.invoke(
                tr("プレイ終了後にキューから自動削除", "Auto-remove finished song from queue", "打完自动移出待播队列"),
                cfg.autoRemoveOnFinish
            )) {
                rt.updateConfig(MiniJson.obj("autoRemoveOnFinish", !cfg.autoRemoveOnFinish));
            }
            if ((boolean) mhCheckbox.invoke(
                tr("クリア時 (EASY 以上) のみ自動削除", "Remove only when Cleared (EASY+)", "仅通关 (EASY 及以上) 才自动移出"),
                cfg.removeOnlyOnClear
            )) {
                rt.updateConfig(MiniJson.obj("removeOnlyOnClear", !cfg.removeOnlyOnClear));
            }

            syncStringBuffers(cfg);
            mhSetNextItemWidth.invoke(220f);
            mhInputText.invoke(tr("選曲フォルダ名", "Folder Name", "选歌文件夹名") + "##FolderName", imFolderName);
            mhSameLine.invoke();
            if ((boolean) mhButton.invoke(tr("適用", "Apply", "应用") + "##ApplyFolder")) {
                String nextFolder = ((String) mhImStringGet.invoke(imFolderName)).trim();
                if (nextFolder.isEmpty()) nextFolder = "[REQUEST]";
                rt.updateConfig(MiniJson.obj("folderName", nextFolder));
                syncedFolderName = nextFolder;
                InGameMenu.showToast(tr("フォルダ名を更新しました: ", "Folder updated: ", "文件夹名称已更新: ") + nextFolder, false);
            }
        } finally {
            mhEndChild.invoke();
        }
    }

    // -------------------------------------------------------------------------
    // Tab 5: Hotkey Rebind + OBS Overlay Settings + Blacklist
    // -------------------------------------------------------------------------

    private static void drawObsBlacklistHotkeyTab(AgentRuntime rt, boolean compactIncludeQr) throws Throwable {
        Config cfg = rt.getConfig();
        boolean scrollOpen = (boolean) mhBeginChild.invoke("##SR_ObsKeysScroll", 0f, 0f, false, 0);
        try {
            if (!scrollOpen) return;

            // --- 1. Interactive Hotkey Rebind ---
            mhSpacing.invoke();
            mhTextColored.invoke(0.98f, 0.78f, 0.28f, 1.0f,
                tr("ゲーム内メニュー ホットキー設定", "In-Game Menu Hotkey", "游戏内菜单快捷键设置"));
            mhSeparator.invoke();
            mhSpacing.invoke();

            String curKey = safeStr(cfg.inGameMenuKey);
            mhText.invoke(tr("現在のキー: ", "Current Hotkey: ", "当前快捷键: "));
            mhSameLine.invoke();
            mhTextColored.invoke(0.42f, 0.88f, 1.0f, 1.0f,
                KeyNameMapper.displayLabel(curKey, cjkReady ? currentLang : I18n.EN));
            mhSameLine.invoke();
            mhDummy.invoke(8f, 0f);
            mhSameLine.invoke();

            if (InGameMenu.isRebindingKey()) {
                if (accentButton(
                    tr("キー入力待機中... (キャンセル)", "Listening... (Cancel)", "正在监听按键... (点此取消)"),
                    0.78f, 0.48f, 0.08f, 0.90f, 0.58f, 0.14f, 0f, 0f
                )) {
                    InGameMenu.cancelKeyRebind();
                }
            } else {
                if (accentButton(
                    tr("ホットキーを変更 (キー録音)", "Rebind Hotkey", "修改快捷键 (按键录制)"),
                    0.16f, 0.44f, 0.82f, 0.22f, 0.54f, 0.94f, 0f, 0f
                )) {
                    InGameMenu.startKeyRebind();
                }
            }

            // One-click safe presets
            mhTextDisabled.invoke(tr("競合しにくい推奨プリセット:", "Safe presets:", "常用无冲突预设:"));
            for (int i = 0; i < HOTKEY_PRESETS.length; i++) {
                String preset = HOTKEY_PRESETS[i];
                if (i > 0) mhSameLine.invoke();
                boolean selected = preset.equalsIgnoreCase(curKey);
                String btnLabel = "NONE".equals(preset) ? tr("無効", "Disable", "禁用") : preset;
                if (selected) {
                    accentButton(btnLabel + "##hk_" + preset, 0.16f, 0.50f, 0.34f, 0.20f, 0.60f, 0.42f, 0f, 0f);
                } else if ((boolean) mhSmallButton.invoke(btnLabel + "##hk_" + preset)) {
                    String saved = rt.setInGameMenuKey(preset);
                    InGameMenu.showToast(tr("ホットキーを設定: ", "Hotkey set: ", "快捷键已设为: ") + saved, false);
                }
            }

            String hint = KeyNameMapper.conflictHint(curKey, cjkReady ? currentLang : I18n.EN);
            if (hint != null) {
                mhTextColored.invoke(0.98f, 0.72f, 0.22f, 1.0f, hint);
            }
            mhTextDisabled.invoke(tr("設定ファイル: ", "Config file: ", "配置文件: ") + rt.getConfigFile().toString() + "  (inGameMenuKey)");

            // Compact mode fallback QR button
            if (compactIncludeQr) {
                mhSpacing.invoke();
                if ((boolean) mhCollapsingHeader.invoke(tr("リクエスト用 QR コード", "Viewer QR Code", "观众点歌二维码"))) {
                    drawVectorQrCode(rt.getPublicViewerUrl(), 180f, (float) mhGetContentRegionAvailX.invoke());
                }
            }

            // --- 2. OBS Overlay Settings ---
            mhSpacing.invoke();
            mhSpacing.invoke();
            mhTextColored.invoke(0.55f, 0.82f, 1.0f, 1.0f,
                tr("OBS 配信オーバーレイ設定", "OBS Broadcast Overlay", "OBS 透明采集组件设置"));
            mhSeparator.invoke();
            mhSpacing.invoke();

            String obsUrl = rt.getObsOverlayUrl();
            mhText.invoke("OBS URL: " + obsUrl);
            mhSameLine.invoke();
            if ((boolean) mhSmallButton.invoke(tr("コピー", "Copy", "复制") + "##CopyObs")) {
                InGameMenu.copyToClipboard(obsUrl,
                    tr("OBS オーバーレイURLをコピーしました", "Copied OBS URL", "已复制 OBS 地址"));
            }

            // Resolution presets (always sync matching obsQrSize to match admin.html & overlay.html)
            mhText.invoke(tr("解像度プリセット:", "Resolution:", "分辨率预设:"));
            String[] resKeys = { "compact", "720p", "1080p" };
            int[] resQrSizes = { 132, 180, 240 };
            String[] resLabels = { "Compact (380x560)", "720p (540x720)", "1080p HD (720x1080)" };
            for (int i = 0; i < resKeys.length; i++) {
                mhSameLine.invoke();
                boolean active = resKeys[i].equals(cfg.obsResolution);
                if (choiceChip(resLabels[i] + "##res_" + resKeys[i], active)) {
                    PENDING_SLIDERS.remove("##obsQr");
                    rt.updateConfig(MiniJson.obj("obsResolution", resKeys[i], "obsQrSize", resQrSizes[i]));
                }
            }

            // Style presets (matching overlay.html V1 Obsidian / V2 Stroke / V3 Light)
            mhText.invoke(tr("デザイン:  ", "Style:     ", "界面样式:  "));
            String[] styleKeys = { "v1", "v2", "v3" };
            String[] styleLabels = {
                tr("V1 黒曜ガラス", "V1 Obsidian", "V1 黑曜玻璃"),
                tr("V2 透過枠線", "V2 Stroke", "V2 悬浮描边"),
                tr("V3 ライト", "V3 Light", "V3 纯净浅色")
            };
            for (int i = 0; i < styleKeys.length; i++) {
                mhSameLine.invoke();
                boolean active = styleKeys[i].equals(cfg.defaultOverlayStyle);
                if (choiceChip(styleLabels[i] + "##sty_" + styleKeys[i], active)) {
                    rt.updateConfig(MiniJson.obj("defaultOverlayStyle", styleKeys[i]));
                }
            }

            // Display Mode
            mhText.invoke(tr("表示モード:", "Mode:      ", "显示模式:  "));
            String[] modeKeys = { "all", "queue", "qr" };
            String[] modeLabels = {
                tr("全て(キュー+QR)", "All", "完整(队列+码)"),
                tr("キューのみ", "Queue Only", "仅队列"),
                tr("QR のみ", "QR Only", "仅二维码")
            };
            for (int i = 0; i < modeKeys.length; i++) {
                mhSameLine.invoke();
                boolean active = modeKeys[i].equals(cfg.obsOverlayMode);
                if (choiceChip(modeLabels[i] + "##mod_" + modeKeys[i], active)) {
                    rt.updateConfig(MiniJson.obj("obsOverlayMode", modeKeys[i]));
                }
            }

            int qrSize = sliderIntRow(tr("QR サイズ", "QR Size", "二维码尺寸") + "##obsQr", cfg.obsQrSize, 100, 320, "%d px");
            if (qrSize != cfg.obsQrSize) rt.updateConfig(MiniJson.obj("obsQrSize", qrSize));

            int scale = sliderIntRow(tr("全体スケール", "Scale", "整体缩放") + "##obsScale", cfg.obsScale, 75, 160, "%d %%");
            if (scale != cfg.obsScale) rt.updateConfig(MiniJson.obj("obsScale", scale));

            int opacity = sliderIntRow(tr("背景不透明度", "Opacity", "背景不透明度") + "##obsOp", cfg.obsOpacity, 25, 100, "%d %%");
            if (opacity != cfg.obsOpacity) rt.updateConfig(MiniJson.obj("obsOpacity", opacity));

            int maxItems = sliderIntRow(tr("最大表示件数", "Max Queue Items", "最多显示条数") + "##obsMaxQ", cfg.obsMaxQueueItems, 1, 10, "%d");
            if (maxItems != cfg.obsMaxQueueItems) rt.updateConfig(MiniJson.obj("obsMaxQueueItems", maxItems));

            if ((boolean) mhCheckbox.invoke(tr("OBS に締切タイマーを表示", "Show Timer in OBS", "OBS 显示截单倒计时"), cfg.obsShowTimer)) {
                rt.updateConfig(MiniJson.obj("obsShowTimer", !cfg.obsShowTimer));
            }
            mhSameLine.invoke();
            if ((boolean) mhCheckbox.invoke(tr("OBS に直前のプレイ結果を表示", "Show Last Result in OBS", "OBS 显示上首成绩"), cfg.obsShowLastResult)) {
                rt.updateConfig(MiniJson.obj("obsShowLastResult", !cfg.obsShowLastResult));
            }

            // --- 3. User Blacklist ---
            mhSpacing.invoke();
            mhSpacing.invoke();
            List<BlacklistEntry> banned = rt.getBlacklistSnapshot();
            mhTextColored.invoke(0.96f, 0.45f, 0.48f, 1.0f,
                tr("ブロック済みユーザー", "User Blacklist", "观众黑名单") + " (" + banned.size() + ")");
            mhSeparator.invoke();
            mhSpacing.invoke();

            if (banned.isEmpty()) {
                mhTextDisabled.invoke(tr("ブロック済みのユーザーはいません", "No banned users.", "暂无拉黑观众"));
            } else {
                for (int i = 0; i < banned.size(); i++) {
                    BlacklistEntry b = banned.get(i);
                    mhPushIdInt.invoke(10000 + i);
                    try {
                        mhText.invoke(safeStr(b.nickname) + "  (" + safeStr(b.reason) + ")");
                        mhSameLine.invoke();
                        if ((boolean) mhSmallButton.invoke(tr("解除", "Unban", "解封"))) {
                            rt.unbanEntry(b.fingerprintHash, b.ipHash);
                            InGameMenu.showToast(tr("ブロック解除: ", "Unbanned: ", "已解封: ") + safeStr(b.nickname), false);
                        }
                    } finally {
                        mhPopId.invoke();
                    }
                }
            }

            // --- 4. Song Keyword Blacklist ---
            mhSpacing.invoke();
            mhSpacing.invoke();
            mhTextColored.invoke(0.96f, 0.45f, 0.48f, 1.0f,
                tr("NG ワード（禁止曲名・作曲者）", "Song Keyword Blacklist", "禁歌关键词黑名单") + " (" + cfg.songBlacklist.size() + ")");
            mhSeparator.invoke();
            mhSpacing.invoke();

            mhSetNextItemWidth.invoke(240f);
            mhInputText.invoke(tr("曲名・作曲者ワード", "Keyword", "输入曲名/作者关键词") + "##KwInput", imKeywordInput);
            mhSameLine.invoke();
            if ((boolean) mhButton.invoke(tr("NG ワード追加", "Add Keyword", "添加禁歌词"))) {
                String kw = ((String) mhImStringGet.invoke(imKeywordInput)).trim();
                if (!kw.isEmpty() && rt.addSongBlacklistKeyword(kw)) {
                    mhImStringSet.invoke(imKeywordInput, "");
                    InGameMenu.showToast(tr("NG ワードを追加: ", "Blocked keyword: ", "已添加禁歌关键词: ") + kw, false);
                }
            }

            if (cfg.songBlacklist.isEmpty()) {
                mhTextDisabled.invoke(tr("登録済みの NG ワードはありません", "No blocked song keywords.", "暂无禁歌关键词"));
            } else {
                List<String> kws = new ArrayList<>(cfg.songBlacklist);
                for (int i = 0; i < kws.size(); i++) {
                    String kw = kws.get(i);
                    mhPushIdInt.invoke(20000 + i);
                    try {
                        mhText.invoke("· " + kw);
                        mhSameLine.invoke();
                        if ((boolean) mhSmallButton.invoke(tr("削除", "Remove", "删除"))) {
                            rt.removeSongBlacklistKeyword(kw);
                            InGameMenu.showToast(tr("NG ワードを削除: ", "Removed keyword: ", "已移除关键词: ") + kw, false);
                        }
                    } finally {
                        mhPopId.invoke();
                    }
                }
            }
        } finally {
            mhEndChild.invoke();
        }
    }

    // =========================================================================
    // Widget & Config Mutation Helpers
    // =========================================================================

    private static boolean accentButton(
        String label,
        float r, float g, float b,
        float hr, float hg, float hb,
        float w, float h
    ) throws Throwable {
        mhPushStyleColor.invoke(COL_BUTTON, r, g, b, 0.94f);
        mhPushStyleColor.invoke(COL_BUTTON_HOVERED, hr, hg, hb, 1.0f);
        mhPushStyleColor.invoke(COL_BUTTON_ACTIVE, r * 0.85f, g * 0.85f, b * 0.85f, 1.0f);
        try {
            if (w == 0f && h == 0f) {
                return (boolean) mhButton.invoke(label);
            }
            return (boolean) mhButtonSized.invoke(label, w, h);
        } finally {
            mhPopStyleColor.invoke(3);
        }
    }

    private static boolean choiceChip(String label, boolean active) throws Throwable {
        if (active) {
            return accentButton(label, 0.16f, 0.44f, 0.80f, 0.22f, 0.52f, 0.90f, 0f, 0f);
        }
        return (boolean) mhSmallButton.invoke(label);
    }

    private static String stableWidgetKey(String label) {
        int idx = label.indexOf("##");
        return idx >= 0 ? label.substring(idx) : label;
    }

    private static int sliderIntRow(String label, int current, int min, int max, String fmt) throws Throwable {
        String key = stableWidgetKey(label);
        Integer staged = PENDING_SLIDERS.get(key);
        SLIDER_SCRATCH[0] = staged != null ? Math.max(min, Math.min(max, staged)) : current;
        mhSetNextItemWidth.invoke(220f);
        boolean changed = (boolean) mhSliderInt.invoke(label, SLIDER_SCRATCH, min, max, fmt);
        int clamped = Math.max(min, Math.min(max, SLIDER_SCRATCH[0]));
        boolean active = (boolean) mhIsItemActive.invoke();
        boolean deactivatedAfterEdit = (boolean) mhIsItemDeactivatedAfterEdit.invoke();

        if (deactivatedAfterEdit) {
            PENDING_SLIDERS.remove(key);
            return clamped;
        }
        if (active) {
            if (changed || staged != null) {
                PENDING_SLIDERS.put(key, clamped);
            }
            return current; // Defer disk/JSON/SSE commit until user releases slider
        }
        if (staged != null) {
            PENDING_SLIDERS.remove(key);
            return clamped;
        }
        return changed ? clamped : current;
    }

    private static int inputIntRow(String label, int current, int step, int stepFast, int min, int max) throws Throwable {
        String key = stableWidgetKey(label);
        Integer staged = PENDING_SLIDERS.get(key);
        mhImIntSet.invoke(imIntScratch, staged != null ? Math.max(min, Math.min(max, staged)) : current);
        mhSetNextItemWidth.invoke(180f);
        boolean changed = (boolean) mhInputInt.invoke(label, imIntScratch, step, stepFast);
        int clamped = Math.max(min, Math.min(max, (int) mhImIntGet.invoke(imIntScratch)));
        boolean active = (boolean) mhIsItemActive.invoke();
        boolean deactivatedAfterEdit = (boolean) mhIsItemDeactivatedAfterEdit.invoke();

        if (deactivatedAfterEdit) {
            PENDING_SLIDERS.remove(key);
            return clamped;
        }
        if (active) {
            if (changed || staged != null) {
                PENDING_SLIDERS.put(key, clamped);
            }
            return current;
        }
        if (staged != null) {
            PENDING_SLIDERS.remove(key);
            return clamped;
        }
        return changed ? clamped : current;
    }

    private static String policyComboRow(String label, String current, boolean allowOnly) throws Throwable {
        String[] vals = allowOnly ? new String[] { "allow", "only", "ban" } : new String[] { "allow", "ban" };
        String[] names = allowOnly
            ? new String[] {
                tr("許可 (allow)", "Allow", "允许 (allow)"),
                tr("のみ (only)", "Only", "仅限 (only)"),
                tr("禁止 (ban)", "Ban", "禁止 (ban)")
            }
            : new String[] {
                tr("許可 (allow)", "Allow", "允许 (allow)"),
                tr("禁止 (ban)", "Ban", "禁止 (ban)")
            };
        String preview = names[0];
        for (int i = 0; i < vals.length; i++) {
            if (vals[i].equalsIgnoreCase(current)) preview = names[i];
        }
        String result = current;
        mhSetNextItemWidth.invoke(180f);
        if ((boolean) mhBeginCombo.invoke(label, preview)) {
            try {
                for (int i = 0; i < vals.length; i++) {
                    boolean sel = vals[i].equalsIgnoreCase(current);
                    if ((boolean) mhSelectable.invoke(names[i] + "##pol_" + vals[i], sel)) {
                        result = vals[i];
                    }
                }
            } finally {
                mhEndCombo.invoke();
            }
        }
        return result;
    }

    private static void setAllTablesEnabled(AgentRuntime rt, List<TableInfo> tables, boolean enabled) {
        Config cfg = rt.getConfig();
        Map<String, Object> ranges = new LinkedHashMap<>();
        for (Map.Entry<String, TableRangeConfig> e : cfg.tableRanges.entrySet()) {
            ranges.put(e.getKey(), e.getValue().toMap());
        }
        for (TableInfo t : tables) {
            TableRangeConfig cur = cfg.tableRanges.get(t.key);
            int lo = cur != null ? cur.minOrder : 0;
            int hi = cur != null ? cur.maxOrder : 9999;
            ranges.put(t.key, MiniJson.obj("enabled", enabled, "minOrder", lo, "maxOrder", hi));
        }
        rt.updateConfig(MiniJson.obj("tableRanges", ranges));
        InGameMenu.showToast(
            enabled
                ? tr("全ての難易度表を有効にしました", "All tables enabled", "已启用全部难度表")
                : tr("全ての難易度表を無効にしました", "All tables disabled", "已关闭全部难度表"),
            false
        );
    }

    private static void updateTableRange(AgentRuntime rt, String key, boolean enabled, int minOrder, int maxOrder) {
        Config cfg = rt.getConfig();
        Map<String, Object> ranges = new LinkedHashMap<>();
        for (Map.Entry<String, TableRangeConfig> e : cfg.tableRanges.entrySet()) {
            ranges.put(e.getKey(), e.getValue().toMap());
        }
        ranges.put(key, MiniJson.obj("enabled", enabled, "minOrder", Math.max(0, minOrder), "maxOrder", Math.max(minOrder, maxOrder)));
        rt.updateConfig(MiniJson.obj("tableRanges", ranges));
    }

    private static String folderNameByOrder(List<TableFolderInfo> folders, int order, boolean isMin) {
        if (folders.isEmpty()) return "-";
        for (TableFolderInfo f : folders) {
            if (f.order == order) return f.name;
        }
        return isMin ? folders.get(0).name : folders.get(folders.size() - 1).name;
    }

    private static void syncStringBuffers(Config cfg) throws Throwable {
        if (syncedFolderName == null || !syncedFolderName.equals(cfg.folderName)) {
            mhImStringSet.invoke(imFolderName, safeStr(cfg.folderName));
            syncedFolderName = cfg.folderName;
        }
        if (syncedRoomName == null || !syncedRoomName.equals(cfg.roomName)) {
            mhImStringSet.invoke(imRoomName, safeStr(cfg.roomName));
            syncedRoomName = cfg.roomName;
        }
    }

    // =========================================================================
    // Theme Push & Styling
    // =========================================================================

    private static int pushConsoleThemeColors() throws Throwable {
        mhPushStyleColor.invoke(COL_TEXT, 0.93f, 0.95f, 0.99f, 1.00f);
        mhPushStyleColor.invoke(COL_TEXT_DISABLED, 0.54f, 0.61f, 0.72f, 1.00f);
        mhPushStyleColor.invoke(COL_WINDOW_BG, 0.055f, 0.068f, 0.095f, 0.96f);
        mhPushStyleColor.invoke(COL_CHILD_BG, 0.085f, 0.105f, 0.145f, 0.88f);
        mhPushStyleColor.invoke(COL_POPUP_BG, 0.080f, 0.098f, 0.138f, 0.98f);
        mhPushStyleColor.invoke(COL_BORDER, 0.19f, 0.25f, 0.36f, 0.75f);
        mhPushStyleColor.invoke(COL_FRAME_BG, 0.115f, 0.145f, 0.205f, 0.95f);
        mhPushStyleColor.invoke(COL_FRAME_BG_HOVERED, 0.16f, 0.21f, 0.30f, 1.00f);
        mhPushStyleColor.invoke(COL_FRAME_BG_ACTIVE, 0.20f, 0.27f, 0.38f, 1.00f);
        mhPushStyleColor.invoke(COL_TITLE_BG, 0.045f, 0.058f, 0.085f, 1.00f);
        mhPushStyleColor.invoke(COL_TITLE_BG_ACTIVE, 0.075f, 0.105f, 0.165f, 1.00f);
        mhPushStyleColor.invoke(COL_SCROLLBAR_BG, 0.05f, 0.06f, 0.09f, 0.60f);
        mhPushStyleColor.invoke(COL_SCROLLBAR_GRAB, 0.22f, 0.30f, 0.44f, 0.85f);
        mhPushStyleColor.invoke(COL_SCROLLBAR_GRAB_HOVERED, 0.30f, 0.42f, 0.62f, 1.00f);
        mhPushStyleColor.invoke(COL_CHECK_MARK, 0.28f, 0.78f, 0.98f, 1.00f);
        mhPushStyleColor.invoke(COL_SLIDER_GRAB, 0.24f, 0.66f, 0.96f, 1.00f);
        mhPushStyleColor.invoke(COL_SLIDER_GRAB_ACTIVE, 0.36f, 0.78f, 1.00f, 1.00f);
        mhPushStyleColor.invoke(COL_BUTTON, 0.15f, 0.20f, 0.29f, 0.95f);
        mhPushStyleColor.invoke(COL_BUTTON_HOVERED, 0.21f, 0.30f, 0.44f, 1.00f);
        mhPushStyleColor.invoke(COL_BUTTON_ACTIVE, 0.16f, 0.38f, 0.66f, 1.00f);
        mhPushStyleColor.invoke(COL_HEADER, 0.16f, 0.26f, 0.42f, 0.82f);
        mhPushStyleColor.invoke(COL_HEADER_HOVERED, 0.22f, 0.38f, 0.62f, 0.95f);
        mhPushStyleColor.invoke(COL_HEADER_ACTIVE, 0.25f, 0.46f, 0.76f, 1.00f);
        mhPushStyleColor.invoke(COL_SEPARATOR, 0.20f, 0.26f, 0.38f, 0.65f);
        mhPushStyleColor.invoke(COL_TAB, 0.10f, 0.14f, 0.21f, 0.95f);
        mhPushStyleColor.invoke(COL_TAB_HOVERED, 0.18f, 0.34f, 0.58f, 0.95f);
        mhPushStyleColor.invoke(COL_TAB_ACTIVE, 0.16f, 0.40f, 0.74f, 1.00f);
        mhPushStyleColor.invoke(COL_TABLE_HEADER_BG, 0.11f, 0.15f, 0.22f, 1.00f);
        mhPushStyleColor.invoke(COL_TABLE_BORDER_STRONG, 0.20f, 0.26f, 0.38f, 0.85f);
        mhPushStyleColor.invoke(COL_TABLE_BORDER_LIGHT, 0.16f, 0.20f, 0.30f, 0.55f);
        mhPushStyleColor.invoke(COL_TABLE_ROW_BG, 0.0f, 0.0f, 0.0f, 0.0f);
        mhPushStyleColor.invoke(COL_TABLE_ROW_BG_ALT, 0.14f, 0.18f, 0.26f, 0.28f);
        return 32;
    }

    private static int pushConsoleThemeVars() throws Throwable {
        mhPushStyleVar2.invoke(VAR_WINDOW_PADDING, 14f, 12f);
        mhPushStyleVar1.invoke(VAR_WINDOW_ROUNDING, 10f);
        mhPushStyleVar1.invoke(VAR_WINDOW_BORDER_SIZE, 1f);
        mhPushStyleVar1.invoke(VAR_CHILD_ROUNDING, 8f);
        mhPushStyleVar1.invoke(VAR_CHILD_BORDER_SIZE, 1f);
        mhPushStyleVar1.invoke(VAR_POPUP_ROUNDING, 6f);
        mhPushStyleVar2.invoke(VAR_FRAME_PADDING, 9f, 5f);
        mhPushStyleVar1.invoke(VAR_FRAME_ROUNDING, 6f);
        mhPushStyleVar2.invoke(VAR_ITEM_SPACING, 8f, 6f);
        mhPushStyleVar1.invoke(VAR_SCROLLBAR_ROUNDING, 6f);
        mhPushStyleVar1.invoke(VAR_GRAB_ROUNDING, 5f);
        mhPushStyleVar1.invoke(VAR_TAB_ROUNDING, 6f);
        return 12;
    }

    // =========================================================================
    // Reflection / MethodHandle Bootstrap (zero compile-time imgui.* deps)
    // =========================================================================

    private static boolean ensureInitialized() {
        if (initAttempted) return available;
        initAttempted = true;
        try {
            MethodHandles.Lookup l = MethodHandles.publicLookup();
            Class<?> imGui = Class.forName("imgui.ImGui");
            Class<?> drawList = Class.forName("imgui.ImDrawList");
            Class<?> imIo = Class.forName("imgui.ImGuiIO");
            Class<?> imFont = Class.forName("imgui.ImFont");
            Class<?> imBool = Class.forName("imgui.type.ImBoolean");
            Class<?> imInt = Class.forName("imgui.type.ImInt");
            Class<?> imStr = Class.forName("imgui.type.ImString");

            mhSetNextWindowPos = l.findStatic(imGui, "setNextWindowPos", MethodType.methodType(void.class, float.class, float.class, int.class, float.class, float.class));
            mhSetNextWindowSize = l.findStatic(imGui, "setNextWindowSize", MethodType.methodType(void.class, float.class, float.class, int.class));
            mhSetNextWindowSizeConstraints = l.findStatic(imGui, "setNextWindowSizeConstraints", MethodType.methodType(void.class, float.class, float.class, float.class, float.class));
            mhBegin = l.findStatic(imGui, "begin", MethodType.methodType(boolean.class, String.class, imBool, int.class));
            mhEnd = l.findStatic(imGui, "end", MethodType.methodType(void.class));
            mhBeginChild = l.findStatic(imGui, "beginChild", MethodType.methodType(boolean.class, String.class, float.class, float.class, boolean.class, int.class));
            mhEndChild = l.findStatic(imGui, "endChild", MethodType.methodType(void.class));
            mhPushFont = l.findStatic(imGui, "pushFont", MethodType.methodType(void.class, imFont));
            mhPopFont = l.findStatic(imGui, "popFont", MethodType.methodType(void.class));
            mhPushStyleColor = l.findStatic(imGui, "pushStyleColor", MethodType.methodType(void.class, int.class, float.class, float.class, float.class, float.class));
            mhPopStyleColor = l.findStatic(imGui, "popStyleColor", MethodType.methodType(void.class, int.class));
            mhPushStyleVar1 = l.findStatic(imGui, "pushStyleVar", MethodType.methodType(void.class, int.class, float.class));
            mhPushStyleVar2 = l.findStatic(imGui, "pushStyleVar", MethodType.methodType(void.class, int.class, float.class, float.class));
            mhPopStyleVar = l.findStatic(imGui, "popStyleVar", MethodType.methodType(void.class, int.class));
            mhPushIdStr = l.findStatic(imGui, "pushID", MethodType.methodType(void.class, String.class));
            mhPushIdInt = l.findStatic(imGui, "pushID", MethodType.methodType(void.class, int.class));
            mhPopId = l.findStatic(imGui, "popID", MethodType.methodType(void.class));
            mhSetNextItemWidth = l.findStatic(imGui, "setNextItemWidth", MethodType.methodType(void.class, float.class));
            mhGetContentRegionAvailX = l.findStatic(imGui, "getContentRegionAvailX", MethodType.methodType(float.class));
            mhGetContentRegionAvailY = l.findStatic(imGui, "getContentRegionAvailY", MethodType.methodType(float.class));
            mhGetCursorScreenPosX = l.findStatic(imGui, "getCursorScreenPosX", MethodType.methodType(float.class));
            mhGetCursorScreenPosY = l.findStatic(imGui, "getCursorScreenPosY", MethodType.methodType(float.class));
            mhSetCursorPosX = l.findStatic(imGui, "setCursorPosX", MethodType.methodType(void.class, float.class));
            mhGetWindowDrawList = l.findStatic(imGui, "getWindowDrawList", MethodType.methodType(drawList));
            mhGetIO = l.findStatic(imGui, "getIO", MethodType.methodType(imIo));
            mhSeparator = l.findStatic(imGui, "separator", MethodType.methodType(void.class));
            mhSameLine = l.findStatic(imGui, "sameLine", MethodType.methodType(void.class));
            mhSameLineEx = l.findStatic(imGui, "sameLine", MethodType.methodType(void.class, float.class, float.class));
            mhSpacing = l.findStatic(imGui, "spacing", MethodType.methodType(void.class));
            mhDummy = l.findStatic(imGui, "dummy", MethodType.methodType(void.class, float.class, float.class));
            mhText = l.findStatic(imGui, "text", MethodType.methodType(void.class, String.class));
            mhTextColored = l.findStatic(imGui, "textColored", MethodType.methodType(void.class, float.class, float.class, float.class, float.class, String.class));
            mhTextDisabled = l.findStatic(imGui, "textDisabled", MethodType.methodType(void.class, String.class));
            mhTextWrapped = l.findStatic(imGui, "textWrapped", MethodType.methodType(void.class, String.class));
            mhButton = l.findStatic(imGui, "button", MethodType.methodType(boolean.class, String.class));
            mhButtonSized = l.findStatic(imGui, "button", MethodType.methodType(boolean.class, String.class, float.class, float.class));
            mhSmallButton = l.findStatic(imGui, "smallButton", MethodType.methodType(boolean.class, String.class));
            mhCheckbox = l.findStatic(imGui, "checkbox", MethodType.methodType(boolean.class, String.class, boolean.class));
            mhSliderInt = l.findStatic(imGui, "sliderInt", MethodType.methodType(boolean.class, String.class, int[].class, int.class, int.class, String.class));
            mhInputInt = l.findStatic(imGui, "inputInt", MethodType.methodType(boolean.class, String.class, imInt, int.class, int.class));
            mhInputText = l.findStatic(imGui, "inputText", MethodType.methodType(boolean.class, String.class, imStr));
            mhBeginCombo = l.findStatic(imGui, "beginCombo", MethodType.methodType(boolean.class, String.class, String.class));
            mhEndCombo = l.findStatic(imGui, "endCombo", MethodType.methodType(void.class));
            mhSelectable = l.findStatic(imGui, "selectable", MethodType.methodType(boolean.class, String.class, boolean.class));
            mhBeginTabBar = l.findStatic(imGui, "beginTabBar", MethodType.methodType(boolean.class, String.class));
            mhEndTabBar = l.findStatic(imGui, "endTabBar", MethodType.methodType(void.class));
            mhBeginTabItem = l.findStatic(imGui, "beginTabItem", MethodType.methodType(boolean.class, String.class));
            mhEndTabItem = l.findStatic(imGui, "endTabItem", MethodType.methodType(void.class));
            mhBeginTable = l.findStatic(imGui, "beginTable", MethodType.methodType(boolean.class, String.class, int.class, int.class));
            mhEndTable = l.findStatic(imGui, "endTable", MethodType.methodType(void.class));
            mhTableSetupColumn = l.findStatic(imGui, "tableSetupColumn", MethodType.methodType(void.class, String.class, int.class, float.class));
            mhTableHeadersRow = l.findStatic(imGui, "tableHeadersRow", MethodType.methodType(void.class));
            mhTableNextRow = l.findStatic(imGui, "tableNextRow", MethodType.methodType(void.class));
            mhTableSetColumnIndex = l.findStatic(imGui, "tableSetColumnIndex", MethodType.methodType(boolean.class, int.class));
            mhIsItemHovered = l.findStatic(imGui, "isItemHovered", MethodType.methodType(boolean.class));
            mhIsItemActive = l.findStatic(imGui, "isItemActive", MethodType.methodType(boolean.class));
            mhIsItemDeactivatedAfterEdit = l.findStatic(imGui, "isItemDeactivatedAfterEdit", MethodType.methodType(boolean.class));
            mhSetTooltip = l.findStatic(imGui, "setTooltip", MethodType.methodType(void.class, String.class));
            mhCollapsingHeader = l.findStatic(imGui, "collapsingHeader", MethodType.methodType(boolean.class, String.class));

            mhDrawRectFilled = l.findVirtual(drawList, "addRectFilled", MethodType.methodType(void.class, float.class, float.class, float.class, float.class, int.class, float.class));
            mhDrawRect = l.findVirtual(drawList, "addRect", MethodType.methodType(void.class, float.class, float.class, float.class, float.class, int.class, float.class));

            mhIoWantMouse = l.findVirtual(imIo, "getWantCaptureMouse", MethodType.methodType(boolean.class));
            mhIoWantKeyboard = l.findVirtual(imIo, "getWantCaptureKeyboard", MethodType.methodType(boolean.class));
            mhIoWantTextInput = l.findVirtual(imIo, "getWantTextInput", MethodType.methodType(boolean.class));
            mhIoDisplayX = l.findVirtual(imIo, "getDisplaySizeX", MethodType.methodType(float.class));
            mhIoDisplayY = l.findVirtual(imIo, "getDisplaySizeY", MethodType.methodType(float.class));

            mhImBoolCtor = l.findConstructor(imBool, MethodType.methodType(void.class, boolean.class));
            mhImBoolGet = l.findVirtual(imBool, "get", MethodType.methodType(boolean.class));
            mhImBoolSet = l.findVirtual(imBool, "set", MethodType.methodType(void.class, boolean.class));

            mhImIntCtor = l.findConstructor(imInt, MethodType.methodType(void.class, int.class));
            mhImIntGet = l.findVirtual(imInt, "get", MethodType.methodType(int.class));
            mhImIntSet = l.findVirtual(imInt, "set", MethodType.methodType(void.class, int.class));

            mhImStringCtor = l.findConstructor(imStr, MethodType.methodType(void.class, int.class));
            mhImStringGet = l.findVirtual(imStr, "get", MethodType.methodType(String.class));
            mhImStringSet = l.findVirtual(imStr, "set", MethodType.methodType(void.class, String.class));

            imOpenFlag = mhImBoolCtor.invoke(true);
            imTableFilter = mhImStringCtor.invoke(128);
            imFolderName = mhImStringCtor.invoke(64);
            imRoomName = mhImStringCtor.invoke(128);
            imKeywordInput = mhImStringCtor.invoke(128);
            imIntScratch = mhImIntCtor.invoke(0);

            available = true;
            System.out.println("[RajaSongReq] InGameImGuiBackend initialized (cjkReady=" + cjkReady + ")");
        } catch (Throwable t) {
            available = false;
            System.err.println("[RajaSongReq] InGameImGuiBackend init failed: " + t);
        }
        return available;
    }

    private static String findFirstExisting(String[] candidates) {
        for (String p : candidates) {
            try {
                if (Files.isRegularFile(Path.of(p))) {
                    return p;
                }
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private static String tr(String ja, String en, String zh) {
        if (!cjkReady) return en;
        return I18n.pick(currentLang, ja, en, zh);
    }

    private static String safeStr(String s) {
        return s != null ? s : "";
    }

    private static int abgr(int r, int g, int b, int a) {
        return ((a & 0xFF) << 24) | ((b & 0xFF) << 16) | ((g & 0xFF) << 8) | (r & 0xFF);
    }

    private static float[] parseHexRgb(String hex) {
        if (hex != null && hex.startsWith("#") && hex.length() == 7) {
            try {
                int r = Integer.parseInt(hex.substring(1, 3), 16);
                int g = Integer.parseInt(hex.substring(3, 5), 16);
                int b = Integer.parseInt(hex.substring(5, 7), 16);
                return new float[] { r / 255f, g / 255f, b / 255f };
            } catch (Throwable ignored) {}
        }
        return new float[] { 0.85f, 0.90f, 0.96f };
    }
}
