package raja.songreq;

import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;
import com.badlogic.gdx.graphics.Color;
import com.badlogic.gdx.graphics.GL20;
import com.badlogic.gdx.graphics.g2d.BitmapFont;
import com.badlogic.gdx.graphics.g2d.GlyphLayout;
import com.badlogic.gdx.graphics.g2d.SpriteBatch;
import com.badlogic.gdx.graphics.g2d.freetype.FreeTypeFontGenerator;
import com.badlogic.gdx.graphics.glutils.ShapeRenderer;
import com.badlogic.gdx.math.Matrix4;

import raja.songreq.SongReqModels.BlacklistEntry;
import raja.songreq.SongReqModels.ChartEntry;
import raja.songreq.SongReqModels.ClearTypeMeta;
import raja.songreq.SongReqModels.Config;
import raja.songreq.SongReqModels.FinishedResult;
import raja.songreq.SongReqModels.QueueItem;
import raja.songreq.SongReqModels.TableFolderInfo;
import raja.songreq.SongReqModels.TableInfo;
import raja.songreq.SongReqModels.TableRangeConfig;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Interactive LibGDX overlay backend for Stock Beatoraja (no imgui-java on classpath).
 * Uses a clean 2-pass batched immediate renderer (one ShapeRenderer pass + one SpriteBatch pass)
 * with language-aware incremental FreeType Japanese/Chinese CJK font loading and crisp vector QR rendering.
 */
public final class InGameGdxBackend {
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

    // Beatoraja bms.model.Mode IDs: 5, 7, 9, 10, 14, 25 (24K), 50 (48K)
    private static final int[] ALL_KEY_MODES = { 5, 7, 9, 10, 14, 25, 50 };
    private static final String[] HOTKEY_PRESETS = { "HOME", "END", "PAGE_UP", "PAGE_DOWN", "BACKSLASH", "NONE" };

    // Colors
    private static final Color C_BACKDROP = new Color(0.02f, 0.03f, 0.05f, 0.68f);
    private static final Color C_PANEL = new Color(0.065f, 0.080f, 0.115f, 0.96f);
    private static final Color C_CARD = new Color(0.095f, 0.118f, 0.165f, 0.96f);
    private static final Color C_ROW_ALT = new Color(0.115f, 0.145f, 0.205f, 0.72f);
    private static final Color C_BORDER = new Color(0.22f, 0.29f, 0.42f, 0.85f);
    private static final Color C_BTN = new Color(0.15f, 0.20f, 0.30f, 0.96f);
    private static final Color C_BTN_HOV = new Color(0.23f, 0.32f, 0.48f, 1.0f);
    private static final Color C_ACCENT = new Color(0.17f, 0.45f, 0.84f, 0.98f);
    private static final Color C_ACCENT_HOV = new Color(0.24f, 0.55f, 0.96f, 1.0f);
    private static final Color C_GREEN = new Color(0.10f, 0.56f, 0.32f, 0.96f);
    private static final Color C_GREEN_HOV = new Color(0.14f, 0.68f, 0.40f, 1.0f);
    private static final Color C_RED = new Color(0.66f, 0.17f, 0.22f, 0.96f);
    private static final Color C_RED_HOV = new Color(0.80f, 0.24f, 0.29f, 1.0f);
    private static final Color C_AMBER = new Color(0.72f, 0.46f, 0.08f, 0.96f);
    private static final Color C_AMBER_HOV = new Color(0.85f, 0.56f, 0.12f, 1.0f);
    private static final Color C_TEXT = new Color(0.94f, 0.96f, 0.99f, 1.0f);
    private static final Color C_MUTED = new Color(0.58f, 0.66f, 0.78f, 1.0f);
    private static final Color C_CYAN = new Color(0.42f, 0.84f, 1.0f, 1.0f);
    private static final Color C_GOLD = new Color(0.98f, 0.80f, 0.26f, 1.0f);
    private static final Color C_WHITE = new Color(1f, 1f, 1f, 1f);
    private static final Color C_QR_DARK = new Color(0.06f, 0.09f, 0.16f, 1f);

    private static final class RectCmd {
        float x, y, w, h;
        Color color;
        boolean outline;
        RectCmd(float x, float y, float w, float h, Color c, boolean outline) {
            this.x = x; this.y = y; this.w = w; this.h = h; this.color = c; this.outline = outline;
        }
    }

    private static final class TextCmd {
        float x, y;
        String text;
        Color color;
        TextCmd(float x, float y, String text, Color color) {
            this.x = x; this.y = y; this.text = text; this.color = color;
        }
    }

    private static boolean initialized = false;
    private static boolean cjkReady = false;
    private static String loadedFontPath = "";
    private static String currentLang = I18n.EN;
    private static ShapeRenderer shapes;
    private static SpriteBatch batch;
    private static FreeTypeFontGenerator fontGen;
    private static BitmapFont font;
    private static final Matrix4 ortho = new Matrix4();
    private static final GlyphLayout glyphLayout = new GlyphLayout();

    private static final List<RectCmd> rects = new ArrayList<>(512);
    private static final List<TextCmd> texts = new ArrayList<>(256);

    // Interactive state
    private static int activeTab = 0; // 0=Queue, 1=Timer, 2=Tables, 3=Rules, 4=OBS/Keys
    private static int queuePage = 0;
    private static int tablePage = 0;
    private static boolean prevMouseDown = false;
    private static boolean mouseClicked = false;
    private static float mouseX = 0f;
    private static float mouseY = 0f; // top-down screen pixel Y
    private static float screenW = 1280f;
    private static float screenH = 720f;
    private static long clearConfirmUntilMs = 0L;

    // QR cache
    private static String cachedQrUrl = "";
    private static boolean[][] cachedQrMatrix = null;

    private InGameGdxBackend() {}

    public static boolean isCjkReady() {
        return cjkReady;
    }

    public static void renderFrame() {
        AgentRuntime rt = AgentRuntime.get();
        if (rt == null || Gdx.graphics == null || Gdx.input == null || Gdx.gl == null) return;
        currentLang = rt.effectiveLanguage();
        if (!ensureInit(currentLang)) return;
        maybeHotSwapFont(currentLang);

        screenW = Math.max(640f, Gdx.graphics.getWidth());
        screenH = Math.max(480f, Gdx.graphics.getHeight());
        mouseX = Gdx.input.getX();
        mouseY = Gdx.input.getY();
        boolean mouseDown = Gdx.input.isButtonPressed(Input.Buttons.LEFT);
        mouseClicked = mouseDown && !prevMouseDown;
        prevMouseDown = mouseDown;

        rects.clear();
        texts.clear();

        buildUi(rt);
        flushRender();
    }

    public static void dispose() {
        try { if (shapes != null) shapes.dispose(); } catch (Throwable ignored) {}
        try { if (batch != null) batch.dispose(); } catch (Throwable ignored) {}
        try { if (font != null) font.dispose(); } catch (Throwable ignored) {}
        try { if (fontGen != null) fontGen.dispose(); } catch (Throwable ignored) {}
        shapes = null;
        batch = null;
        font = null;
        fontGen = null;
        initialized = false;
        cjkReady = false;
        loadedFontPath = "";
    }

    private static boolean ensureInit(String lang) {
        if (initialized) return shapes != null && batch != null && font != null;
        initialized = true;
        try {
            shapes = new ShapeRenderer();
            batch = new SpriteBatch();
            font = loadBestFont(lang);
            return font != null;
        } catch (Throwable t) {
            System.err.println("[RajaSongReq] InGameGdxBackend init failed: " + t);
            dispose();
            return false;
        }
    }

    private static void maybeHotSwapFont(String lang) {
        String desired = pickBestFontPath(lang);
        if (desired == null || desired.equalsIgnoreCase(loadedFontPath)) {
            return;
        }
        try {
            FreeTypeFontGenerator gen = new FreeTypeFontGenerator(Gdx.files.absolute(desired));
            FreeTypeFontGenerator.FreeTypeFontParameter p = new FreeTypeFontGenerator.FreeTypeFontParameter();
            p.size = 15;
            p.color = Color.WHITE;
            p.incremental = true;
            BitmapFont nextFont = gen.generateFont(p);
            try { if (font != null) font.dispose(); } catch (Throwable ignored) {}
            try { if (fontGen != null) fontGen.dispose(); } catch (Throwable ignored) {}
            fontGen = gen;
            font = nextFont;
            loadedFontPath = desired;
            cjkReady = true;
            System.out.println("[RajaSongReq] Switched Stock LibGDX incremental CJK font -> " + desired);
        } catch (Throwable ignored) {}
    }

    static String pickBestFontPath(String lang) {
        String[] first = I18n.ZH.equals(lang) ? ZH_FONT_CANDIDATES : JP_FONT_CANDIDATES;
        String[] second = I18n.ZH.equals(lang) ? JP_FONT_CANDIDATES : ZH_FONT_CANDIDATES;
        for (String p : first) {
            try {
                if (Files.isRegularFile(Path.of(p))) return p;
            } catch (Throwable ignored) {}
        }
        for (String p : second) {
            try {
                if (Files.isRegularFile(Path.of(p))) return p;
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private static BitmapFont loadBestFont(String lang) {
        String[] first = I18n.ZH.equals(lang) ? ZH_FONT_CANDIDATES : JP_FONT_CANDIDATES;
        String[] second = I18n.ZH.equals(lang) ? JP_FONT_CANDIDATES : ZH_FONT_CANDIDATES;
        for (String[] group : new String[][] { first, second }) {
            for (String pathStr : group) {
                try {
                    if (!Files.isRegularFile(Path.of(pathStr))) continue;
                    FreeTypeFontGenerator gen = new FreeTypeFontGenerator(Gdx.files.absolute(pathStr));
                    FreeTypeFontGenerator.FreeTypeFontParameter p = new FreeTypeFontGenerator.FreeTypeFontParameter();
                    p.size = 15;
                    p.color = Color.WHITE;
                    p.incremental = true;
                    BitmapFont f = gen.generateFont(p);
                    fontGen = gen;
                    loadedFontPath = pathStr;
                    cjkReady = true;
                    System.out.println("[RajaSongReq] Loaded Stock LibGDX incremental CJK font: " + pathStr);
                    return f;
                } catch (Throwable ignored) {}
            }
        }
        cjkReady = false;
        loadedFontPath = "";
        return new BitmapFont();
    }

    // =========================================================================
    // UI Layout & Controls (top-down coordinate system: y=0 at top)
    // =========================================================================

    private static void buildUi(AgentRuntime rt) {
        // Dimmed backdrop
        addRect(0, 0, screenW, screenH, C_BACKDROP);

        float panelW = Math.min(1040f, screenW - 40f);
        float panelH = Math.min(660f, screenH - 40f);
        float px = (screenW - panelW) * 0.5f;
        float py = (screenH - panelH) * 0.5f;

        addRect(px, py, panelW, panelH, C_PANEL);
        addOutline(px, py, panelW, panelH, C_BORDER);

        float y = py + 12f;
        float innerX = px + 14f;
        float innerW = panelW - 28f;

        // --- Header Bar (right-anchored buttons prevent overlap across resolutions) ---
        Config cfg = rt.getConfig();
        addText(innerX, y + 6f, tr("BMS リクエスト · コンソール", "BMS Song Request · Console", "BMS 点歌台 · 游戏内控制台"), C_CYAN);

        float rightEdge = px + panelW - 14f;

        // Close button
        float closeW = 86f;
        float closeX = rightEdge - closeW;
        if (button(closeX, y, closeW, 26f, tr("閉じる", "Close", "关闭") + " [ESC]", C_BTN, C_BTN_HOV)) {
            InGameMenu.setMenuOpen(false);
        }

        // Compact JA / EN / 中 language selector
        String[] langCodes = { I18n.JA, I18n.EN, I18n.ZH };
        String[] langLabels = { "JA", "EN", cjkReady ? "中" : "ZH" };
        float langW = 30f;
        float langGroupX = closeX - 8f - (langW * 3f + 6f);
        for (int i = 0; i < langCodes.length; i++) {
            boolean act = langCodes[i].equals(currentLang);
            if (button(langGroupX + i * (langW + 3f), y, langW, 26f, langLabels[i],
                act ? C_ACCENT : C_BTN, act ? C_ACCENT_HOV : C_BTN_HOV)) {
                rt.setLanguage(langCodes[i]);
                currentLang = rt.effectiveLanguage();
                maybeHotSwapFont(currentLang);
                InGameMenu.showToast(
                    tr("表示言語を日本語に変更しました", "Language switched to English", "已切换为简体中文"),
                    false
                );
            }
        }

        // Rotate room button
        float rotW = 76f;
        float rotX = langGroupX - 8f - rotW;
        if (button(rotX, y, rotW, 26f, tr("コード更新", "Rotate", "换新码"), C_BTN, C_BTN_HOV)) {
            rt.rotateSession();
            InGameMenu.showToast(tr("ルーム再発行: ", "Rotated: ", "已换新点歌码: ") + rt.getRoomSlug(), false);
        }

        // Copy URL button
        float copyW = 92f;
        float copyX = rotX - 6f - copyW;
        if (button(copyX, y, copyW, 26f, tr("URLコピー", "Copy URL", "复制链接"), C_ACCENT, C_ACCENT_HOV)) {
            InGameMenu.copyToClipboard(
                rt.getPublicViewerUrl(),
                tr("視聴者URLをコピーしました", "Copied Viewer URL", "已复制观众点歌链接")
            );
        }

        // Open / Pause toggle button
        float openW = 128f;
        float openX = copyX - 6f - openW;
        if (cfg.roomOpen) {
            if (button(openX, y, openW, 26f, tr("受付中 (停止)", "OPEN (Pause)", "接单中 (点击暂停)"), C_GREEN, C_GREEN_HOV)) {
                rt.setRoomOpen(false);
                InGameMenu.showToast(tr("リクエスト受付を停止しました", "Room paused", "已暂停接单"), false);
            }
        } else {
            if (button(openX, y, openW, 26f, tr("停止中 (再開)", "PAUSED (Open)", "已暂停 (点击开单)"), C_RED, C_RED_HOV)) {
                rt.setRoomOpen(true);
                InGameMenu.showToast(tr("リクエスト受付を開始しました", "Room opened", "已开启接单"), false);
            }
        }

        y += 32f;

        // Status strip
        String statusLine = (rt.isWorkerConnected()
            ? tr("● 公開オンライン", "● ONLINE", "● 公网在线")
            : tr("● ローカル/接続中", "● LOCAL", "● 仅本地/连接中"))
            + "   |   " + tr("ルーム: ", "Room: ", "房间: ") + rt.getRoomSlug()
            + "   |   " + tr("キー: ", "Key: ", "快捷键: ") + KeyNameMapper.displayLabel(cfg.inGameMenuKey, cjkReady ? currentLang : I18n.EN);
        long remMs = rt.getIntakeCloseAtMs() > 0L ? Math.max(0L, rt.getIntakeCloseAtMs() - System.currentTimeMillis()) : 0L;
        if (remMs > 0L) statusLine += "   |   " + tr("残り ", "Timer ", "倒计时 ") + InGameMenu.formatCountdown(remMs);
        if (rt.getSessionRequestLimit() > 0) {
            statusLine += "   |   " + tr("上限 ", "Cap ", "本轮 ") + rt.getSessionRequestCount() + "/" + rt.getSessionRequestLimit();
        }
        addText(innerX, y, statusLine, rt.isWorkerConnected() ? C_TEXT : C_GOLD);

        String toast = InGameMenu.getActiveToastText();
        if (!toast.isEmpty()) {
            addText(px + panelW - 320f, y, (InGameMenu.isActiveToastError() ? "[!] " : "[OK] ") + truncate(toast, 34),
                InGameMenu.isActiveToastError() ? C_RED_HOV : C_GREEN_HOV);
        }
        y += 22f;

        // Rebind capture banner
        if (InGameMenu.isRebindingKey()) {
            addRect(innerX, y, innerW, 30f, C_AMBER);
            addText(innerX + 10f, y + 7f,
                tr(
                    "新しいホットキーを入力待機中：任意のキーを押してください（ESC でキャンセル）...",
                    "LISTENING FOR HOTKEY: Press any key now (ESC to cancel)...",
                    "正在监听新快捷键：请按下任意键（按 ESC 取消）..."
                ),
                C_WHITE);
            if (button(innerX + innerW - 84f, y + 3f, 76f, 24f, tr("キャンセル", "Cancel", "取消"), C_BTN, C_BTN_HOV)) {
                InGameMenu.cancelKeyRebind();
            }
            y += 36f;
        }

        // Split main deck (left) + QR sidebar (right)
        float sideW = 240f;
        float mainW = innerW - sideW - 12f;
        float bodyH = (py + panelH - 14f) - y;

        // --- Tab Strip (Left) ---
        List<QueueItem> queue = rt.getQueueSnapshot();
        String[] tabNames = {
            tr("待機キュー", "Queue", "待播队列") + " (" + queue.size() + ")",
            tr("タイマー・上限", "Timer", "定时截单"),
            tr("難易度表", "Tables", "难度表"),
            tr("ルール設定", "Rules", "规则防刷"),
            tr("OBS / キー", "OBS & Keys", "OBS / 快捷键")
        };
        float tabW = (mainW - 4f * (tabNames.length - 1)) / tabNames.length;
        for (int i = 0; i < tabNames.length; i++) {
            boolean act = (activeTab == i);
            if (button(innerX + i * (tabW + 4f), y, tabW, 28f, tabNames[i],
                act ? C_ACCENT : C_BTN, act ? C_ACCENT_HOV : C_BTN_HOV)) {
                activeTab = i;
            }
        }

        float contentY = y + 34f;
        float contentH = bodyH - 34f;
        addRect(innerX, contentY, mainW, contentH, C_CARD);
        addOutline(innerX, contentY, mainW, contentH, C_BORDER);

        switch (activeTab) {
            case 0: drawQueueTab(rt, queue, innerX + 10f, contentY + 10f, mainW - 20f, contentH - 20f); break;
            case 1: drawTimerTab(rt, innerX + 10f, contentY + 10f, mainW - 20f, contentH - 20f); break;
            case 2: drawTablesTab(rt, innerX + 10f, contentY + 10f, mainW - 20f, contentH - 20f); break;
            case 3: drawRulesTab(rt, innerX + 10f, contentY + 10f, mainW - 20f, contentH - 20f); break;
            case 4: drawObsKeysTab(rt, innerX + 10f, contentY + 10f, mainW - 20f, contentH - 20f); break;
        }

        // --- Right Sidebar ---
        float sideX = innerX + mainW + 12f;
        addRect(sideX, y, sideW, bodyH, C_CARD);
        addOutline(sideX, y, sideW, bodyH, C_BORDER);
        drawSidebar(rt, sideX + 10f, y + 10f, sideW - 20f, bodyH - 20f);
    }

    private static void drawSidebar(AgentRuntime rt, float x, float y, float w, float h) {
        String viewerUrl = rt.getPublicViewerUrl();
        addText(x, y, tr("リクエスト用 QR コード", "Viewer QR Code", "扫码点歌二维码"), C_CYAN);
        y += 22f;

        float qrDrawnH = drawQrCode(viewerUrl, x, y, Math.min(w, 200f));
        y += qrDrawnH + 10f;

        addText(x, y, truncate(viewerUrl, 28), C_MUTED);
        y += 20f;

        if (button(x, y, w, 26f, tr("視聴者用 URL をコピー", "Copy Viewer URL", "复制观众点歌链接"), C_ACCENT, C_ACCENT_HOV)) {
            InGameMenu.copyToClipboard(viewerUrl, tr("視聴者URLをコピーしました", "Copied Viewer URL", "已复制观众链接"));
        }
        y += 32f;
        if (button(x, y, w, 24f, tr("LAN 管理画面をコピー", "Copy LAN Admin", "复制局域网管理页"), C_BTN, C_BTN_HOV)) {
            InGameMenu.copyToClipboard(rt.getLanAdminUrl(), tr("LAN 管理画面をコピーしました", "Copied LAN Admin", "已复制管理页链接"));
        }
        y += 30f;
        if (button(x, y, w, 24f, tr("OBS オーバーレイをコピー", "Copy OBS URL", "复制 OBS 采集地址"), C_BTN, C_BTN_HOV)) {
            InGameMenu.copyToClipboard(rt.getObsOverlayUrl(), tr("OBS URL をコピーしました", "Copied OBS URL", "已复制 OBS 地址"));
        }
        y += 32f;

        Config cfg = rt.getConfig();
        addText(x, y, tr("管理 PIN: ", "LAN PIN: ", "口令 PIN: ") + safeStr(cfg.lanPin), C_MUTED);
        y += 18f;
        addText(x, y, tr("譜面数: ", "Charts: ", "曲库: ") + rt.getDb().getTotalSongs(), C_MUTED);
        y += 24f;

        FinishedResult last = rt.getLastResult();
        if (last != null) {
            addText(x, y, tr("直近のプレイ結果:", "Last Result:", "上首成绩:"), C_CYAN);
            y += 18f;
            ClearTypeMeta m = SongReqModels.clearMeta(last.clear);
            addText(x, y, "[" + m.shortLabel + "] " + truncate(safeStr(last.title), 18), C_GOLD);
            y += 18f;
            addText(x, y, safeStr(last.requesterName) + (last.minbp >= 0 ? (" · BP " + last.minbp) : ""), C_MUTED);
        }
    }

    private static float drawQrCode(String url, float x, float y, float maxSize) {
        if (url == null || url.isEmpty()) return 0f;
        if (!url.equals(cachedQrUrl) || cachedQrMatrix == null) {
            try {
                cachedQrMatrix = QrSvg.encode(url);
                cachedQrUrl = url;
            } catch (Throwable ignored) {
                return 0f;
            }
        }
        boolean[][] m = cachedQrMatrix;
        int n = m.length;
        int quiet = 1;
        int total = n + quiet * 2;
        int mod = Math.max(2, (int) Math.floor(maxSize / total));
        float size = mod * total;
        float ox = x + Math.max(0f, (maxSize - size) * 0.5f);

        addRect(ox - 3f, y - 3f, size + 6f, size + 6f, C_WHITE);
        for (int row = 0; row < n; row++) {
            int runStart = -1;
            for (int col = 0; col <= n; col++) {
                boolean dark = col < n && m[row][col];
                if (dark && runStart < 0) {
                    runStart = col;
                } else if (!dark && runStart >= 0) {
                    addRect(ox + (runStart + quiet) * mod, y + (row + quiet) * mod, (col - runStart) * mod, mod, C_QR_DARK);
                    runStart = -1;
                }
            }
        }
        return size + 6f;
    }

    // -------------------------------------------------------------------------
    // Tab 1: Queue
    // -------------------------------------------------------------------------

    private static void drawQueueTab(AgentRuntime rt, List<QueueItem> queue, float x, float y, float w, float h) {
        addText(x, y + 4f, tr("待機キュー: ", "Queued: ", "待播队列: ") + queue.size() + " / " + rt.getConfig().maxQueueSize, C_TEXT);

        int pageSize = Math.max(4, (int) ((h - 70f) / 42f));
        int maxPage = Math.max(0, (queue.size() - 1) / pageSize);
        queuePage = Math.max(0, Math.min(queuePage, maxPage));

        if (!queue.isEmpty()) {
            long now = System.currentTimeMillis();
            if (now < clearConfirmUntilMs) {
                if (button(x + w - 120f, y, 120f, 24f, tr("本当に全消去?", "Confirm Clear?", "确认清空?"), C_RED, C_RED_HOV)) {
                    rt.clearQueue();
                    clearConfirmUntilMs = 0L;
                    InGameMenu.showToast(tr("キューを空にしました", "Queue cleared", "已清空队列"), false);
                }
            } else if (button(x + w - 96f, y, 96f, 24f, tr("全消去", "Clear All", "清空队列"), C_BTN, C_BTN_HOV)) {
                clearConfirmUntilMs = now + 4000L;
            }
        }
        y += 32f;

        if (queue.isEmpty()) {
            addText(x, y + 10f, tr(
                "待機中のリクエストはありません — 視聴者が QR からリクエストするとリアルタイムに同期されます。",
                "Queue is empty — scan QR to request songs.",
                "队列为空 — 观众扫码点歌后将实时同步到这里。"
            ), C_MUTED);
            return;
        }

        int start = queuePage * pageSize;
        int end = Math.min(queue.size(), start + pageSize);
        for (int i = start; i < end; i++) {
            QueueItem q = queue.get(i);
            if ((i & 1) == 1) addRect(x, y, w, 38f, C_ROW_ALT);

            String badge = ChartEntry.formatLevelBadge(q.tableTag, q.tableLevel);
            String prefix = (q.pinned ? "★" : "#") + (i + 1) + " [" + badge + "] ";
            addText(x + 6f, y + 4f, prefix + truncate(safeStr(q.title), 36), q.pinned ? C_GOLD : C_TEXT);

            String sub = safeStr(q.requesterName) + " · " + q.bpm + "BPM · " + q.notes + "N";
            if (q.note != null && !q.note.isEmpty()) sub += " · " + truncate(q.note, 24);
            addText(x + 6f, y + 20f, sub, C_MUTED);

            float ax = x + w - 160f;
            if (button(ax, y + 7f, 48f, 24f, tr("先頭", "Top", "置顶"), C_BTN, C_BTN_HOV)) {
                rt.pinQueueItem(q.id);
                InGameMenu.showToast(tr("先頭へ移動しました", "Pinned", "已置顶"), false);
            }
            if (button(ax + 52f, y + 7f, 48f, 24f, tr("削除", "Del", "删"), C_BTN, C_BTN_HOV)) {
                rt.removeQueueItem(q.id);
                InGameMenu.showToast(tr("削除しました", "Removed", "已移除"), false);
            }
            if (button(ax + 104f, y + 7f, 52f, 24f, tr("拒否", "Ban", "拉黑"), C_RED, C_RED_HOV)) {
                rt.banQueueRequester(q.id, I18n.inGameBanReason(currentLang));
                InGameMenu.showToast(tr("ユーザーをブロックしました", "User banned", "已拉黑观众"), true);
            }
            y += 42f;
        }

        if (maxPage > 0) {
            float py = y + 4f;
            if (button(x, py, 72f, 24f, "< " + tr("前へ", "Prev", "上页"), C_BTN, C_BTN_HOV)) queuePage = Math.max(0, queuePage - 1);
            addText(x + 84f, py + 4f, (queuePage + 1) + " / " + (maxPage + 1), C_MUTED);
            if (button(x + 145f, py, 72f, 24f, tr("次へ", "Next", "下页") + " >", C_BTN, C_BTN_HOV)) queuePage = Math.min(maxPage, queuePage + 1);
        }
    }

    // -------------------------------------------------------------------------
    // Tab 2: Timer & Session Cap
    // -------------------------------------------------------------------------

    private static void drawTimerTab(AgentRuntime rt, float x, float y, float w, float h) {
        addText(x, y, tr("時間制限タイマー締切", "Countdown Intake Timer", "限时倒计时截单"), C_CYAN);
        y += 24f;

        long rem = rt.getIntakeCloseAtMs() > 0L ? Math.max(0L, rt.getIntakeCloseAtMs() - System.currentTimeMillis()) : 0L;
        addText(x, y, rem > 0L
            ? (tr("残り受付時間: ", "Remaining: ", "剩余接单时间: ") + InGameMenu.formatCountdown(rem))
            : tr("タイマー未設定", "No active countdown timer", "当前未开启倒计时"),
            rem > 0L ? C_GOLD : C_MUTED);
        y += 26f;

        int[] mins = { 5, 10, 15, 30, 60 };
        float bx = x;
        for (int m : mins) {
            if (button(bx, y, 68f, 28f, m + tr(" 分", "m", " 分"), C_BTN, C_BTN_HOV)) {
                rt.setIntakeTimer(m, 0, false);
                InGameMenu.showToast(tr("タイマー開始 ", "Timer ", "开启倒计时 ") + m + "m", false);
            }
            bx += 74f;
        }
        if (button(bx, y, 64f, 28f, "+5m", C_GREEN, C_GREEN_HOV)) {
            rt.setIntakeTimer(0, 5, false);
        }
        bx += 70f;
        if (button(bx, y, 86f, 28f, tr("停止", "Stop", "停止"), C_RED, C_RED_HOV)) {
            rt.setIntakeTimer(0, 0, true);
        }

        y += 52f;
        addText(x, y, tr("曲数上限で自動締切", "Session Song Limit", "本轮限首截单"), C_CYAN);
        y += 24f;
        int limit = rt.getSessionRequestLimit();
        int cnt = rt.getSessionRequestCount();
        addText(x, y, limit > 0
            ? (tr("現在の受付数: ", "Session Count: ", "本轮已收: ") + cnt + " / " + limit)
            : (tr("無制限（現在 ", "Unlimited (received ", "不限首数（已收 ") + cnt + tr(" 曲）", ")", " 首）")),
            C_TEXT);
        y += 26f;

        int[] caps = { 0, 5, 10, 15, 20, 30 };
        bx = x;
        for (int c : caps) {
            boolean act = (c == limit);
            String lbl = c == 0 ? tr("無制限", "Off", "不限") : (c + tr(" 曲", "", " 首"));
            if (button(bx, y, 70f, 28f, lbl, act ? C_ACCENT : C_BTN, act ? C_ACCENT_HOV : C_BTN_HOV)) {
                rt.setSessionRequestLimit(c, false, c > 0 && cnt < c);
            }
            bx += 76f;
        }
        y += 38f;
        if (button(x, y, 200f, 28f, tr("リセットして受付再開", "Reset & Reopen", "清零计数并重新开单"), C_GREEN, C_GREEN_HOV)) {
            rt.setSessionRequestLimit(limit, true, true);
            InGameMenu.showToast(tr("リセットして再開しました", "Reset & reopened", "已清零并重新开单"), false);
        }
    }

    // -------------------------------------------------------------------------
    // Tab 3: Tables
    // -------------------------------------------------------------------------

    private static void drawTablesTab(AgentRuntime rt, float x, float y, float w, float h) {
        Config cfg = rt.getConfig();
        List<TableInfo> tables = rt.getDb().getTables();

        if (button(x, y, 88f, 26f, tr("全て有効", "Enable All", "全部启用"), C_BTN, C_BTN_HOV)) {
            setAllTablesEnabled(rt, tables, true);
        }
        if (button(x + 94f, y, 88f, 26f, tr("全て無効", "Disable All", "全部关闭"), C_BTN, C_BTN_HOV)) {
            setAllTablesEnabled(rt, tables, false);
        }
        boolean allowOut = cfg.allowOutsideTables;
        if (button(x + 190f, y, 210f, 26f,
            (allowOut ? "[ON] " : "[OFF] ") + tr("表外譜面を許可", "Allow Outside Tables", "允许表外曲目"),
            allowOut ? C_GREEN : C_BTN, allowOut ? C_GREEN_HOV : C_BTN_HOV)) {
            rt.updateConfig(MiniJson.obj("allowOutsideTables", !allowOut));
        }
        y += 34f;

        if (tables.isEmpty()) {
            addText(x, y, tr("難易度表が見つかりません", "No tables loaded.", "未检测到难度表"), C_MUTED);
            return;
        }

        int pageSize = Math.max(5, (int) ((h - 72f) / 32f));
        int maxPage = Math.max(0, (tables.size() - 1) / pageSize);
        tablePage = Math.max(0, Math.min(tablePage, maxPage));

        int start = tablePage * pageSize;
        int end = Math.min(tables.size(), start + pageSize);
        for (int i = start; i < end; i++) {
            TableInfo t = tables.get(i);
            TableRangeConfig r = cfg.tableRanges.get(t.key);
            boolean en = r == null || r.enabled;

            if ((i & 1) == 1) addRect(x, y, w, 28f, C_ROW_ALT);
            int minOrd = t.folders.isEmpty() ? 0 : t.folders.get(0).order;
            int maxOrd = t.folders.isEmpty() ? 0 : t.folders.get(t.folders.size() - 1).order;
            int lo = r != null ? Math.max(minOrd, Math.min(r.minOrder, maxOrd)) : minOrd;
            int hi = r != null ? Math.max(lo, Math.min(r.maxOrder, maxOrd)) : maxOrd;

            if (button(x + 2f, y + 2f, 48f, 24f, en ? "ON" : "OFF", en ? C_GREEN : C_BTN, en ? C_GREEN_HOV : C_BTN_HOV)) {
                updateTableRange(rt, t.key, !en, lo, r != null ? r.maxOrder : 9999);
            }
            addText(x + 58f, y + 6f, truncate("[" + safeStr(t.tag) + "] " + safeStr(t.name), 34), en ? C_TEXT : C_MUTED);

            if (!t.folders.isEmpty()) {
                // Step by list index so skipped empty-folder order gaps in .bmt never jump to first/last
                int loIdx = findFolderIndex(t.folders, lo, true);
                int hiIdx = findFolderIndex(t.folders, hi, false);
                if (hiIdx < loIdx) hiIdx = loIdx;

                float rx = x + w - 210f;
                if (button(rx, y + 2f, 24f, 24f, "-", C_BTN, C_BTN_HOV)) {
                    int nLo = Math.max(0, loIdx - 1);
                    updateTableRange(rt, t.key, en, t.folders.get(nLo).order, t.folders.get(hiIdx).order);
                }
                addText(rx + 28f, y + 6f, truncate(t.folders.get(loIdx).name, 7), C_CYAN);
                if (button(rx + 84f, y + 2f, 24f, 24f, "+", C_BTN, C_BTN_HOV)) {
                    int nLo = Math.min(t.folders.size() - 1, loIdx + 1);
                    int nHi = Math.max(nLo, hiIdx);
                    updateTableRange(rt, t.key, en, t.folders.get(nLo).order, t.folders.get(nHi).order);
                }

                if (button(rx + 114f, y + 2f, 24f, 24f, "-", C_BTN, C_BTN_HOV)) {
                    int nHi = Math.max(0, hiIdx - 1);
                    int nLo = Math.min(loIdx, nHi);
                    updateTableRange(rt, t.key, en, t.folders.get(nLo).order, t.folders.get(nHi).order);
                }
                addText(rx + 142f, y + 6f, truncate(t.folders.get(hiIdx).name, 6), C_CYAN);
                if (button(rx + 186f, y + 2f, 24f, 24f, "+", C_BTN, C_BTN_HOV)) {
                    int nHi = Math.min(t.folders.size() - 1, hiIdx + 1);
                    updateTableRange(rt, t.key, en, t.folders.get(loIdx).order, t.folders.get(nHi).order);
                }
            }
            y += 32f;
        }

        if (maxPage > 0) {
            float py = y + 4f;
            if (button(x, py, 72f, 24f, "< " + tr("前へ", "Prev", "上页"), C_BTN, C_BTN_HOV)) tablePage = Math.max(0, tablePage - 1);
            addText(x + 84f, py + 4f, (tablePage + 1) + " / " + (maxPage + 1), C_MUTED);
            if (button(x + 145f, py, 72f, 24f, tr("次へ", "Next", "下页") + " >", C_BTN, C_BTN_HOV)) tablePage = Math.min(maxPage, tablePage + 1);
        }
    }

    // -------------------------------------------------------------------------
    // Tab 4: Rules
    // -------------------------------------------------------------------------

    private static void drawRulesTab(AgentRuntime rt, float x, float y, float w, float h) {
        Config cfg = rt.getConfig();
        addText(x, y, tr("キーモード (Key Modes):", "Key Modes:", "键数模式 (Key Modes):"), C_CYAN);
        y += 22f;

        float bx = x;
        for (int mode : ALL_KEY_MODES) {
            boolean has = cfg.keyModes.contains(mode);
            if (button(bx, y, 54f, 26f, SongReqModels.formatKeyMode(mode), has ? C_ACCENT : C_BTN, has ? C_ACCENT_HOV : C_BTN_HOV)) {
                List<Integer> next = new ArrayList<>(cfg.keyModes);
                if (has) {
                    if (next.size() > 1) next.remove(Integer.valueOf(mode));
                } else {
                    next.add(mode);
                }
                rt.updateConfig(MiniJson.obj("keyModes", next));
            }
            bx += 60f;
        }
        y += 36f;

        int maxQ = stepperRow(x, y, tr("キュー上限 (maxQueueSize)", "Max Queue Size", "队列上限 (maxQueueSize)"), cfg.maxQueueSize, 5, 1, 100);
        if (maxQ != cfg.maxQueueSize) rt.updateConfig(MiniJson.obj("maxQueueSize", maxQ));
        y += 30f;

        int maxPer = stepperRow(x, y, tr("1人あたり上限 (maxPerUser)", "Max Per User", "每人上限 (maxPerUser)"), cfg.maxPerUser, 1, 1, 20);
        if (maxPer != cfg.maxPerUser) rt.updateConfig(MiniJson.obj("maxPerUser", maxPer));
        y += 30f;

        int cd = stepperRow(x, y, tr("クールダウン秒 (cooldownSec)", "Cooldown (sec)", "冷却秒数 (cooldownSec)"), cfg.cooldownSec, 15, 0, 600);
        if (cd != cfg.cooldownSec) rt.updateConfig(MiniJson.obj("cooldownSec", cd));
        y += 30f;

        int nMin = stepperRow(x, y, tr("最小ノーツ数 (notesMin)", "Min Notes", "最少物量 (notesMin)"), cfg.notesMin, 200, 0, 50000);
        if (nMin != cfg.notesMin) rt.updateConfig(MiniJson.obj("notesMin", nMin));
        y += 30f;

        int nMax = stepperRow(x, y, tr("最大ノーツ数 (notesMax)", "Max Notes", "最多物量 (notesMax)"), cfg.notesMax, 500, nMin, 99999);
        if (nMax != cfg.notesMax) rt.updateConfig(MiniJson.obj("notesMax", nMax));
        y += 30f;

        int bpmMax = stepperRow(x, y, tr("最大 BPM (bpmMax)", "Max BPM", "最高 BPM (bpmMax)"), cfg.bpmMax, 20, 0, 999);
        if (bpmMax != cfg.bpmMax) rt.updateConfig(MiniJson.obj("bpmMax", bpmMax));
        y += 30f;

        int lenMax = stepperRow(x, y, tr("最大曲長・秒 (lengthMaxSec)", "Max Length (sec)", "最长时长秒 (lengthMaxSec)"), cfg.lengthMaxSec, 30, 0, 1200);
        if (lenMax != cfg.lengthMaxSec) rt.updateConfig(MiniJson.obj("lengthMaxSec", lenMax));
        y += 34f;

        // Policies & Game integration toggles
        if (button(x, y, 145f, 26f, "LN: " + policyLabel(cfg.lnPolicy), C_BTN, C_BTN_HOV)) {
            String next = "allow".equals(cfg.lnPolicy) ? "only" : ("only".equals(cfg.lnPolicy) ? "ban" : "allow");
            rt.updateConfig(MiniJson.obj("lnPolicy", next));
        }
        if (button(x + 153f, y, 145f, 26f, tr("地雷: ", "Mine: ", "地雷: ") + policyLabel(cfg.minePolicy), C_BTN, C_BTN_HOV)) {
            rt.updateConfig(MiniJson.obj("minePolicy", "allow".equals(cfg.minePolicy) ? "ban" : "allow"));
        }
        if (button(x + 306f, y, 165f, 26f, tr("ソフラン: ", "Soflan: ", "变速: ") + policyLabel(cfg.soflanPolicy), C_BTN, C_BTN_HOV)) {
            rt.updateConfig(MiniJson.obj("soflanPolicy", "allow".equals(cfg.soflanPolicy) ? "ban" : "allow"));
        }
        y += 34f;

        if (button(x, y, 220f, 26f, (cfg.autoRemoveOnFinish ? "[ON] " : "[OFF] ") + tr("プレイ後自動削除", "Auto-remove finished", "打完自动移出"),
            cfg.autoRemoveOnFinish ? C_GREEN : C_BTN, cfg.autoRemoveOnFinish ? C_GREEN_HOV : C_BTN_HOV)) {
            rt.updateConfig(MiniJson.obj("autoRemoveOnFinish", !cfg.autoRemoveOnFinish));
        }
        if (button(x + 228f, y, 220f, 26f, (cfg.removeOnlyOnClear ? "[ON] " : "[OFF] ") + tr("クリア時のみ削除", "Only on Clear", "仅通关才移出"),
            cfg.removeOnlyOnClear ? C_GREEN : C_BTN, cfg.removeOnlyOnClear ? C_GREEN_HOV : C_BTN_HOV)) {
            rt.updateConfig(MiniJson.obj("removeOnlyOnClear", !cfg.removeOnlyOnClear));
        }
    }

    // -------------------------------------------------------------------------
    // Tab 5: Hotkey Rebind + OBS + Blacklist
    // -------------------------------------------------------------------------

    private static void drawObsKeysTab(AgentRuntime rt, float x, float y, float w, float h) {
        Config cfg = rt.getConfig();

        // 1) Hotkey Rebind
        addText(x, y, tr("ゲーム内ホットキー設定 (mod/songreq/songreq-config.json)", "In-Game Menu Hotkey", "游戏内快捷键设置 (mod/songreq/songreq-config.json)"), C_GOLD);
        y += 22f;
        addText(x, y + 4f,
            tr("現在のキー: ", "Current: ", "当前快捷键: ")
                + KeyNameMapper.displayLabel(cfg.inGameMenuKey, cjkReady ? currentLang : I18n.EN),
            C_CYAN);
        if (InGameMenu.isRebindingKey()) {
            if (button(x + 220f, y, 170f, 26f, tr("待機中... (キャンセル)", "Listening... (Cancel)", "监听中... (取消)"), C_AMBER, C_AMBER_HOV)) {
                InGameMenu.cancelKeyRebind();
            }
        } else {
            if (button(x + 220f, y, 170f, 26f, tr("ホットキー変更 (録音)", "Rebind Hotkey", "修改快捷键 (按键录制)"), C_ACCENT, C_ACCENT_HOV)) {
                InGameMenu.startKeyRebind();
            }
        }
        y += 30f;

        float bx = x;
        for (String p : HOTKEY_PRESETS) {
            boolean sel = p.equalsIgnoreCase(cfg.inGameMenuKey);
            String lbl = "NONE".equals(p) ? tr("無効", "Off", "禁用") : p;
            if (button(bx, y, 88f, 24f, lbl, sel ? C_GREEN : C_BTN, sel ? C_GREEN_HOV : C_BTN_HOV)) {
                String saved = rt.setInGameMenuKey(p);
                InGameMenu.showToast(tr("ホットキー設定: ", "Hotkey: ", "快捷键已设为: ") + saved, false);
            }
            bx += 94f;
        }
        y += 28f;

        String hint = KeyNameMapper.conflictHint(cfg.inGameMenuKey, cjkReady ? currentLang : I18n.EN);
        if (hint != null) {
            addText(x, y, truncate(hint, 64), C_GOLD);
            y += 18f;
        } else {
            y += 6f;
        }

        // 2) OBS Settings
        addText(x, y, tr("OBS 配信オーバーレイ設定", "OBS Broadcast Overlay", "OBS 透明采集组件设置"), C_CYAN);
        y += 22f;

        String[] resKeys = { "compact", "720p", "1080p" };
        int[] resQrSizes = { 132, 180, 240 };
        String[] resLabels = { "380x560", "720p", "1080p" };
        bx = x;
        for (int i = 0; i < resKeys.length; i++) {
            String r = resKeys[i];
            boolean act = r.equals(cfg.obsResolution);
            if (button(bx, y, 74f, 24f, resLabels[i], act ? C_ACCENT : C_BTN, act ? C_ACCENT_HOV : C_BTN_HOV)) {
                rt.updateConfig(MiniJson.obj("obsResolution", r, "obsQrSize", resQrSizes[i]));
            }
            bx += 78f;
        }
        String[] styles = { "v1", "v2", "v3" };
        String[] styleLabels = {
            tr("V1 ガラス", "V1 Obs", "V1 玻璃"),
            tr("V2 透過", "V2 Strk", "V2 描边"),
            tr("V3 ライト", "V3 Lite", "V3 浅色")
        };
        for (int i = 0; i < styles.length; i++) {
            String s = styles[i];
            boolean act = s.equals(cfg.defaultOverlayStyle);
            if (button(bx, y, 72f, 24f, styleLabels[i], act ? C_ACCENT : C_BTN, act ? C_ACCENT_HOV : C_BTN_HOV)) {
                rt.updateConfig(MiniJson.obj("defaultOverlayStyle", s));
            }
            bx += 76f;
        }
        y += 30f;

        String[] modes = { "all", "queue", "qr" };
        String[] modeLabels = { tr("全て", "ALL", "完整"), tr("キュー", "QUEUE", "仅队列"), tr("QR", "QR", "仅码") };
        bx = x;
        for (int i = 0; i < modes.length; i++) {
            String m = modes[i];
            boolean act = m.equals(cfg.obsOverlayMode);
            if (button(bx, y, 82f, 24f, modeLabels[i], act ? C_ACCENT : C_BTN, act ? C_ACCENT_HOV : C_BTN_HOV)) {
                rt.updateConfig(MiniJson.obj("obsOverlayMode", m));
            }
            bx += 88f;
        }
        if (button(bx, y, 130f, 24f, (cfg.obsShowTimer ? "[ON] " : "[OFF] ") + tr("タイマー", "Timer", "显示倒计时"),
            cfg.obsShowTimer ? C_GREEN : C_BTN, cfg.obsShowTimer ? C_GREEN_HOV : C_BTN_HOV)) {
            rt.updateConfig(MiniJson.obj("obsShowTimer", !cfg.obsShowTimer));
        }
        bx += 136f;
        if (button(bx, y, 130f, 24f, (cfg.obsShowLastResult ? "[ON] " : "[OFF] ") + tr("直近結果", "Result", "上首成绩"),
            cfg.obsShowLastResult ? C_GREEN : C_BTN, cfg.obsShowLastResult ? C_GREEN_HOV : C_BTN_HOV)) {
            rt.updateConfig(MiniJson.obj("obsShowLastResult", !cfg.obsShowLastResult));
        }
        y += 32f;

        int qrSz = stepperRow(x, y, tr("QR サイズ (px)", "QR Size (px)", "二维码尺寸 (px)"), cfg.obsQrSize, 20, 100, 320);
        if (qrSz != cfg.obsQrSize) rt.updateConfig(MiniJson.obj("obsQrSize", qrSz));
        y += 28f;
        int op = stepperRow(x, y, tr("背景不透明度 (%)", "Opacity (%)", "背景不透明度 (%)"), cfg.obsOpacity, 5, 25, 100);
        if (op != cfg.obsOpacity) rt.updateConfig(MiniJson.obj("obsOpacity", op));
        y += 28f;
        int maxQ = stepperRow(x, y, tr("OBS 最大表示件数", "OBS Max Items", "OBS 最多显示条数"), cfg.obsMaxQueueItems, 1, 1, 10);
        if (maxQ != cfg.obsMaxQueueItems) rt.updateConfig(MiniJson.obj("obsMaxQueueItems", maxQ));
        y += 32f;

        // 3) Blacklist
        List<BlacklistEntry> banned = rt.getBlacklistSnapshot();
        addText(x, y, tr("ブロックリスト", "Blacklist", "观众黑名单") + " (" + banned.size() + ")", C_RED_HOV);
        y += 22f;
        if (banned.isEmpty()) {
            addText(x, y, tr("ブロック済みのユーザーはいません", "No banned users.", "暂无拉黑观众"), C_MUTED);
        } else {
            int maxShow = Math.min(banned.size(), 4);
            for (int i = 0; i < maxShow; i++) {
                BlacklistEntry b = banned.get(i);
                addText(x, y + 4f, truncate(safeStr(b.nickname) + " (" + safeStr(b.reason) + ")", 40), C_TEXT);
                if (button(x + w - 80f, y, 76f, 22f, tr("解除", "Unban", "解封"), C_BTN, C_BTN_HOV)) {
                    rt.unbanEntry(b.fingerprintHash, b.ipHash);
                    InGameMenu.showToast(tr("ブロック解除: ", "Unbanned: ", "已解封: ") + safeStr(b.nickname), false);
                }
                y += 26f;
            }
        }
    }

    // =========================================================================
    // Widget Primitives & 2-Pass GL Flush
    // =========================================================================

    private static int stepperRow(float x, float y, String label, int val, int step, int min, int max) {
        addText(x, y + 4f, label, C_TEXT);
        float rx = x + 240f;
        if (button(rx, y, 32f, 24f, "-", C_BTN, C_BTN_HOV)) {
            return Math.max(min, val - step);
        }
        addText(rx + 42f, y + 4f, String.valueOf(val), C_CYAN);
        if (button(rx + 106f, y, 32f, 24f, "+", C_BTN, C_BTN_HOV)) {
            return Math.min(max, val + step);
        }
        return val;
    }

    private static boolean button(float x, float y, float w, float h, String label, Color bg, Color hoverBg) {
        boolean hovered = mouseX >= x && mouseX <= x + w && mouseY >= y && mouseY <= y + h;
        addRect(x, y, w, h, hovered ? hoverBg : bg);
        addOutline(x, y, w, h, C_BORDER);
        glyphLayout.setText(font, label);
        float tx = x + Math.max(4f, (w - glyphLayout.width) * 0.5f);
        float ty = y + Math.max(3f, (h - glyphLayout.height) * 0.5f);
        addText(tx, ty, label, C_TEXT);
        return hovered && mouseClicked;
    }

    private static void addRect(float x, float y, float w, float h, Color c) {
        rects.add(new RectCmd(x, y, w, h, c, false));
    }

    private static void addOutline(float x, float y, float w, float h, Color c) {
        rects.add(new RectCmd(x, y, w, h, c, true));
    }

    private static void addText(float x, float y, String text, Color c) {
        if (text == null || text.isEmpty()) return;
        texts.add(new TextCmd(x, y, text, c));
    }

    private static void flushRender() {
        ortho.setToOrtho2D(0f, 0f, screenW, screenH);
        Gdx.gl.glEnable(GL20.GL_BLEND);
        Gdx.gl.glBlendFunc(GL20.GL_SRC_ALPHA, GL20.GL_ONE_MINUS_SRC_ALPHA);

        // Pass 1: Filled rectangles
        shapes.setProjectionMatrix(ortho);
        shapes.begin(ShapeRenderer.ShapeType.Filled);
        for (int i = 0; i < rects.size(); i++) {
            RectCmd r = rects.get(i);
            if (r.outline) continue;
            shapes.setColor(r.color);
            shapes.rect(r.x, screenH - r.y - r.h, r.w, r.h);
        }
        shapes.end();

        // Pass 2: Outline borders
        shapes.begin(ShapeRenderer.ShapeType.Line);
        for (int i = 0; i < rects.size(); i++) {
            RectCmd r = rects.get(i);
            if (!r.outline) continue;
            shapes.setColor(r.color);
            shapes.rect(r.x, screenH - r.y - r.h, r.w, r.h);
        }
        shapes.end();

        // Pass 3: Text batch
        batch.setProjectionMatrix(ortho);
        batch.begin();
        for (int i = 0; i < texts.size(); i++) {
            TextCmd t = texts.get(i);
            font.setColor(t.color);
            font.draw(batch, t.text, t.x, screenH - t.y);
        }
        batch.end();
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
    }

    private static void updateTableRange(AgentRuntime rt, String key, boolean enabled, int lo, int hi) {
        Config cfg = rt.getConfig();
        Map<String, Object> ranges = new LinkedHashMap<>();
        for (Map.Entry<String, TableRangeConfig> e : cfg.tableRanges.entrySet()) {
            ranges.put(e.getKey(), e.getValue().toMap());
        }
        ranges.put(key, MiniJson.obj("enabled", enabled, "minOrder", Math.max(0, lo), "maxOrder", Math.max(lo, hi)));
        rt.updateConfig(MiniJson.obj("tableRanges", ranges));
    }

    private static int findFolderIndex(List<TableFolderInfo> folders, int order, boolean preferLower) {
        for (int i = 0; i < folders.size(); i++) {
            if (folders.get(i).order == order) return i;
            if (folders.get(i).order > order) {
                return preferLower ? Math.max(0, i - 1) : i;
            }
        }
        return preferLower ? 0 : Math.max(0, folders.size() - 1);
    }

    private static String policyLabel(String policy) {
        if ("only".equalsIgnoreCase(policy)) return tr("のみ", "only", "仅限");
        if ("ban".equalsIgnoreCase(policy)) return tr("禁止", "ban", "禁止");
        return tr("許可", "allow", "允许");
    }

    private static String tr(String ja, String en, String zh) {
        if (!cjkReady) return en;
        return I18n.pick(currentLang, ja, en, zh);
    }

    private static String safeStr(String s) {
        return s != null ? s : "";
    }

    private static String truncate(String s, int maxChars) {
        if (s == null || s.length() <= maxChars) return s == null ? "" : s;
        return s.substring(0, Math.max(1, maxChars - 1)) + "…";
    }
}
