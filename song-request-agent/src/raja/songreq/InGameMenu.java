package raja.songreq;

import bms.player.beatoraja.MainController;
import bms.player.beatoraja.MainState;
import bms.player.beatoraja.input.BMSPlayerInputProcessor;
import com.badlogic.gdx.Gdx;
import com.badlogic.gdx.Input;

import java.awt.Toolkit;
import java.awt.datatransfer.StringSelection;
import java.lang.reflect.Method;

/**
 * Central in-game Host Console controller and bytecode hook target.
 * Works seamlessly on both Endless Dream (native ImGui backend inside ImGuiRenderer)
 * and Stock Beatoraja (interactive LibGDX ShapeRenderer + SpriteBatch fallback backend)
 * with zero compile-time or Stock-runtime dependency on imgui.*.
 */
public final class InGameMenu {
    private static volatile boolean menuOpen = false;
    private static volatile boolean rebindingKey = false;
    private static volatile boolean imGuiDetected = false;
    private static volatile boolean imGuiCapturingInput = false;
    private static volatile boolean inPlayScreen = false;

    private static volatile String cachedKeyToken = "";
    private static volatile int cachedKeycode = -1;
    private static volatile long suppressToggleUntilMs = 0L;

    // Post-close / post-rebind release latches preventing same-frame & held-key leaks into MainState.input()/isMousePressed()
    private static volatile boolean suppressUntilEscReleased = false;
    private static volatile boolean suppressUntilMouseReleased = false;
    private static volatile int suppressUntilKeyReleased = -1;
    private static volatile long suppressInputUntilMs = 0L;

    private static boolean prevToggleKeyDown = false;
    private static boolean prevEscKeyDown = false;
    private static boolean[] prevCaptureState = null;

    private static volatile String toastText = "";
    private static volatile boolean toastError = false;
    private static volatile long toastExpireMs = 0L;

    // Reflection caches for optional game classes (Endless Dream vs Stock LWJGL2)
    private static volatile boolean edMethodsResolved = false;
    private static Method edGetShowModMenuMethod;
    private static Method edRenderNotificationsMethod;
    private static volatile boolean lwjgl2Resolved = false;
    private static Method lwjgl2SetGrabbedMethod;

    private InGameMenu() {}

    // =========================================================================
    // Public state & helper API shared by ImGui and LibGDX backends
    // =========================================================================

    public static boolean isMenuOpen() {
        return menuOpen;
    }

    public static void setMenuOpen(boolean open) {
        if (menuOpen == open) return;
        menuOpen = open;
        if (!open) {
            rebindingKey = false;
            imGuiCapturingInput = false;
            prevCaptureState = null;
            // Prevent Close button click or ESC/hotkey tap from leaking into MainState.input()/skin.mousePressed()
            suppressInputUntilMs = Math.max(suppressInputUntilMs, System.currentTimeMillis() + 120L);
            try {
                if (Gdx.input != null && Gdx.input.isButtonPressed(Input.Buttons.LEFT)) {
                    suppressUntilMouseReleased = true;
                }
            } catch (Throwable ignored) {}
        }
        // Immediately ensure cursor is visible when opening in fullscreen
        if (open) {
            try {
                if (Gdx.input != null) {
                    Gdx.input.setCursorCatched(false);
                }
            } catch (Throwable ignored) {}
        }
    }

    public static void toggleMenu() {
        setMenuOpen(!menuOpen);
    }

    public static boolean isRebindingKey() {
        return rebindingKey;
    }

    public static void startKeyRebind() {
        rebindingKey = true;
        int[] codes = KeyNameMapper.capturableKeycodes();
        boolean[] snap = new boolean[codes.length];
        if (Gdx.input != null) {
            for (int i = 0; i < codes.length; i++) {
                try {
                    snap[i] = Gdx.input.isKeyPressed(codes[i]);
                } catch (Throwable ignored) {}
            }
            try {
                prevEscKeyDown = Gdx.input.isKeyPressed(KeyNameMapper.escapeKeycode());
            } catch (Throwable ignored) {}
        }
        prevCaptureState = snap;
    }

    public static void cancelKeyRebind() {
        rebindingKey = false;
        prevCaptureState = null;
    }

    public static boolean isImGuiActive() {
        return imGuiDetected;
    }

    public static boolean isInPlayScreen() {
        return inPlayScreen;
    }

    public static void setImGuiCapturingInput(boolean capturing) {
        imGuiCapturingInput = capturing;
    }

    public static void showToast(String msg, boolean isError) {
        if (msg == null || msg.isEmpty()) return;
        toastText = msg;
        toastError = isError;
        toastExpireMs = System.currentTimeMillis() + 3200L;
    }

    public static String getActiveToastText() {
        if (System.currentTimeMillis() > toastExpireMs) return "";
        return toastText;
    }

    public static boolean isActiveToastError() {
        return toastError;
    }

    public static void copyToClipboard(String text, String toastLabel) {
        if (text == null || text.isEmpty()) return;
        boolean ok = false;
        try {
            if (Gdx.app != null && Gdx.app.getClipboard() != null) {
                Gdx.app.getClipboard().setContents(text);
                ok = true;
            }
        } catch (Throwable ignored) {}
        if (!ok) {
            try {
                Toolkit.getDefaultToolkit().getSystemClipboard().setContents(new StringSelection(text), null);
                ok = true;
            } catch (Throwable ignored) {}
        }
        if (toastLabel != null && !toastLabel.isEmpty()) {
            String errMsg = I18n.pick(activeUiLang(), "クリップボードを利用できません", "Clipboard unavailable", "剪贴板不可用");
            showToast(ok ? toastLabel : errMsg, !ok);
        }
    }

    public static String formatCountdown(long remainingMs) {
        if (remainingMs <= 0L) return "00:00";
        long totalSec = (remainingMs + 999L) / 1000L;
        long h = totalSec / 3600L;
        long m = (totalSec % 3600L) / 60L;
        long s = totalSec % 60L;
        if (h > 0) {
            return String.format("%d:%02d:%02d", h, m, s);
        }
        return String.format("%02d:%02d", m, s);
    }

    public static String formatDurationSec(int sec) {
        if (sec <= 0) return "--:--";
        int m = sec / 60;
        int s = sec % 60;
        return String.format("%d:%02d", m, s);
    }

    // =========================================================================
    // Bytecode Hook Entry Points (called from ClassPatcher-rewritten sites)
    // =========================================================================

    /**
     * Hook replacing System.currentTimeMillis() in MainController.render().
     * Runs once per frame on BOTH Stock Beatoraja and Endless Dream right after game rendering.
     */
    public static long onMainRenderTick() {
        try {
            pollKeyboardAndHotkey();
            // Keep OS cursor visible while menu is open across all builds (Stock, ED 0.4.0, and ED pre0.4.1)
            if (menuOpen && Gdx.input != null && Gdx.input.isCursorCatched()) {
                Gdx.input.setCursorCatched(false);
            }
            if (menuOpen && !imGuiDetected) {
                InGameGdxBackend.renderFrame();
            }
        } catch (Throwable ignored) {}
        return System.currentTimeMillis();
    }

    /**
     * Hook replacing MainState.input() in MainController.render().
     */
    public static void onMainStateInput(MainState current) {
        try {
            inPlayScreen = current != null && "BMSPlayer".equals(current.getClass().getSimpleName());
            if (shouldSuppressGameInput()) {
                return;
            }
        } catch (Throwable ignored) {}
        if (current != null) {
            current.input();
        }
    }

    /**
     * Hook replacing BMSPlayerInputProcessor.isMousePressed() in MainController.render().
     */
    public static boolean onIsMousePressed(BMSPlayerInputProcessor input) {
        if (input == null) return false;
        try {
            if (shouldSuppressGameMouse()) {
                if (input.isMousePressed()) {
                    input.setMousePressed();
                }
                return false;
            }
        } catch (Throwable ignored) {}
        return input.isMousePressed();
    }

    /**
     * Hook replacing org.lwjgl.input.Mouse.setGrabbed(boolean) on Stock Beatoraja.
     */
    public static void onLwjgl2SetGrabbed(boolean grabbed) {
        boolean effective = menuOpen ? false : grabbed;
        try {
            if (!lwjgl2Resolved) {
                lwjgl2Resolved = true;
                Class<?> mouseCls = Class.forName("org.lwjgl.input.Mouse");
                lwjgl2SetGrabbedMethod = mouseCls.getMethod("setGrabbed", boolean.class);
            }
            if (lwjgl2SetGrabbedMethod != null) {
                lwjgl2SetGrabbedMethod.invoke(null, effective);
            }
        } catch (Throwable ignored) {}
    }

    /**
     * Hook replacing ImGuiRenderer.getShowModMenu() inside Endless Dream's MainController.setCursorCatched(long).
     * Ensures OS cursor stays visible and uncatched while our in-game menu is open in fullscreen.
     */
    public static Boolean onGetShowModMenu() {
        if (menuOpen) {
            return Boolean.TRUE;
        }
        try {
            ensureEndlessDreamMethods();
            if (edGetShowModMenuMethod != null) {
                Object res = edGetShowModMenuMethod.invoke(null);
                if (res instanceof Boolean) {
                    return (Boolean) res;
                }
            }
        } catch (Throwable ignored) {}
        return Boolean.FALSE;
    }

    /**
     * Hook replacing ImFontAtlas.build() inside Endless Dream's ImGuiRenderer.init().
     * Injects a crisp CJK font into ImGui's font atlas before the GPU texture is built.
     */
    public static boolean onImGuiFontAtlasBuild(Object fontAtlas) {
        imGuiDetected = true;
        try {
            return InGameImGuiBackend.onFontAtlasBuild(fontAtlas);
        } catch (Throwable t) {
            System.err.println("[RajaSongReq] ImGui font hook fallback: " + t);
            try {
                Method build = fontAtlas.getClass().getMethod("build");
                Object res = build.invoke(fontAtlas);
                return res instanceof Boolean && (Boolean) res;
            } catch (Throwable ignored) {
                return true;
            }
        }
    }

    /**
     * Hook replacing ImGuiNotify.renderNotifications() inside Endless Dream's ImGuiRenderer.render().
     * Draws our native ImGui Host Console inside Endless Dream's active ImGui frame.
     */
    public static void onImGuiRenderHook() {
        imGuiDetected = true;
        try {
            InGameImGuiBackend.renderFrame();
        } catch (Throwable t) {
            System.err.println("[RajaSongReq] InGameImGuiBackend render error: " + t);
            imGuiCapturingInput = false;
        }
        try {
            ensureEndlessDreamMethods();
            if (edRenderNotificationsMethod != null) {
                edRenderNotificationsMethod.invoke(null);
            }
        } catch (Throwable ignored) {}
    }

    /**
     * Hook replacing MainController.saveConfig() inside MainController.dispose().
     */
    public static void onMainDisposeSaveConfig(MainController controller) {
        try {
            InGameGdxBackend.dispose();
        } catch (Throwable ignored) {}
        if (controller != null) {
            controller.saveConfig();
        }
    }

    // =========================================================================
    // Internal input & hotkey handling
    // =========================================================================

    private static boolean shouldSuppressGameInput() {
        if (rebindingKey || suppressUntilEscReleased || suppressUntilKeyReleased >= 0) return true;
        if (System.currentTimeMillis() < suppressInputUntilMs) return true;
        if (!menuOpen) return false;
        if (!imGuiDetected) return true; // Stock Beatoraja GDX menu owns input when open
        return imGuiCapturingInput;
    }

    private static boolean shouldSuppressGameMouse() {
        if (suppressUntilMouseReleased || System.currentTimeMillis() < suppressInputUntilMs) return true;
        if (!menuOpen) return false;
        if (!imGuiDetected) return true;
        return imGuiCapturingInput;
    }

    private static void pollKeyboardAndHotkey() {
        if (Gdx.input == null) return;
        AgentRuntime rt = AgentRuntime.get();
        if (rt == null) return;

        long now = System.currentTimeMillis();

        // Release post-close / post-rebind suppression latches once physical inputs are released
        if (suppressUntilEscReleased && !safeKeyPressed(KeyNameMapper.escapeKeycode())) {
            suppressUntilEscReleased = false;
        }
        if (suppressUntilMouseReleased) {
            try {
                if (!Gdx.input.isButtonPressed(Input.Buttons.LEFT)) {
                    suppressUntilMouseReleased = false;
                }
            } catch (Throwable ignored) {
                suppressUntilMouseReleased = false;
            }
        }
        if (suppressUntilKeyReleased >= 0 && !safeKeyPressed(suppressUntilKeyReleased)) {
            suppressUntilKeyReleased = -1;
        }

        // 1) Interactive Hotkey Rebind Capture Mode
        if (rebindingKey) {
            int escCode = KeyNameMapper.escapeKeycode();
            boolean escDown = safeKeyPressed(escCode);
            if (escDown && !prevEscKeyDown) {
                prevEscKeyDown = true;
                suppressUntilEscReleased = true;
                suppressInputUntilMs = Math.max(suppressInputUntilMs, now + 150L);
                cancelKeyRebind();
                showToast(
                    I18n.pick(activeUiLang(), "ホットキー変更をキャンセルしました", "Hotkey rebind cancelled", "已取消修改快捷键"),
                    false
                );
                return;
            }
            prevEscKeyDown = escDown;

            int[] codes = KeyNameMapper.capturableKeycodes();
            if (prevCaptureState == null || prevCaptureState.length != codes.length) {
                prevCaptureState = new boolean[codes.length];
            }
            for (int i = 0; i < codes.length; i++) {
                boolean down = safeKeyPressed(codes[i]);
                if (down && !prevCaptureState[i]) {
                    String token = KeyNameMapper.canonicalName(codes[i]);
                    if (token != null && !token.isEmpty()) {
                        String saved = rt.setInGameMenuKey(token);
                        cachedKeyToken = saved;
                        cachedKeycode = KeyNameMapper.resolveKeycode(saved);
                        prevToggleKeyDown = true;
                        suppressToggleUntilMs = now + 350L;
                        suppressUntilKeyReleased = codes[i];
                        suppressInputUntilMs = Math.max(suppressInputUntilMs, now + 150L);
                        rebindingKey = false;
                        prevCaptureState = null;
                        showToast(
                            I18n.pick(
                                activeUiLang(),
                                "新しいホットキーを保存しました: " + saved,
                                "Hotkey saved: " + saved,
                                "已保存新快捷键: " + saved
                            ),
                            false
                        );
                        return;
                    }
                }
                prevCaptureState[i] = down;
            }
            return;
        }

        // 2) Keep hotkey synced with runtime config (live updates from Web /admin or file)
        String cfgKey = rt.getInGameMenuKey();
        if (cfgKey == null) cfgKey = KeyNameMapper.DEFAULT_KEY;
        if (!cfgKey.equals(cachedKeyToken)) {
            cachedKeyToken = cfgKey;
            cachedKeycode = KeyNameMapper.resolveKeycode(cfgKey);
            prevToggleKeyDown = cachedKeycode >= 0 && safeKeyPressed(cachedKeycode);
        }

        // 3) Toggle menu on rising edge of configured hotkey (unless typing inside an ImGui InputText)
        if (cachedKeycode >= 0) {
            boolean down = safeKeyPressed(cachedKeycode);
            boolean typingInImGui = menuOpen && imGuiDetected && InGameImGuiBackend.isTextInputActive();
            if (down && !prevToggleKeyDown && now >= suppressToggleUntilMs && !typingInImGui) {
                toggleMenu();
                suppressToggleUntilMs = now + 180L;
            }
            prevToggleKeyDown = down;
        }

        // 4) In Stock Beatoraja GDX fallback mode, allow ESC to close the menu quickly without leaking ESC to game
        if (menuOpen && !imGuiDetected) {
            int escCode = KeyNameMapper.escapeKeycode();
            boolean escDown = safeKeyPressed(escCode);
            if (escDown && !prevEscKeyDown && now >= suppressToggleUntilMs) {
                suppressUntilEscReleased = true;
                suppressInputUntilMs = Math.max(suppressInputUntilMs, now + 150L);
                setMenuOpen(false);
                suppressToggleUntilMs = now + 180L;
            }
            prevEscKeyDown = escDown;
        } else {
            prevEscKeyDown = safeKeyPressed(KeyNameMapper.escapeKeycode());
        }
    }

    private static String activeUiLang() {
        boolean cjk = imGuiDetected ? InGameImGuiBackend.isCjkReady() : InGameGdxBackend.isCjkReady();
        if (!cjk) return I18n.EN;
        AgentRuntime rt = AgentRuntime.get();
        return rt != null ? rt.effectiveLanguage() : I18n.detectSystemLanguage();
    }

    private static boolean safeKeyPressed(int keycode) {
        if (keycode < 0 || Gdx.input == null) return false;
        try {
            return Gdx.input.isKeyPressed(keycode);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static void ensureEndlessDreamMethods() {
        if (edMethodsResolved) return;
        edMethodsResolved = true;
        try {
            Class<?> rendererCls = Class.forName("bms.player.beatoraja.modmenu.ImGuiRenderer");
            edGetShowModMenuMethod = rendererCls.getMethod("getShowModMenu");
        } catch (Throwable ignored) {}
        try {
            Class<?> notifyCls = Class.forName("bms.player.beatoraja.modmenu.ImGuiNotify");
            edRenderNotificationsMethod = notifyCls.getMethod("renderNotifications");
        } catch (Throwable ignored) {}
    }
}
