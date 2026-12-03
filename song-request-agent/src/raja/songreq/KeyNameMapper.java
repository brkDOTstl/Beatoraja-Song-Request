package raja.songreq;

import com.badlogic.gdx.Input;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Runtime-dynamic LibGDX Input.Keys mapper.
 * IMPORTANT: Stock Beatoraja uses LibGDX 1.9 (e.g. F1=244, ESC=131, END=132, INSERT=133)
 * while Endless Dream uses LibGDX 1.12+ (e.g. F1=131, ESC=111, END=123, INSERT=124).
 * Never rely on javac-inlined Input.Keys.* constants — always resolve dynamically via reflection.
 */
public final class KeyNameMapper {
    public static final String DEFAULT_KEY = "HOME";
    public static final String NONE_KEY = "NONE";

    private static final Map<String, Integer> NAME_TO_CODE = new HashMap<>();
    private static final Map<Integer, String> CODE_TO_NAME = new LinkedHashMap<>();
    private static final int[] CAPTURABLE_CODES;
    private static final int ESCAPE_CODE;

    // Preferred desktop keys registered first so CODE_TO_NAME never picks obscure Android aliases.
    private static final String[] PREFERRED_CAPTURABLE_FIELDS = {
        "HOME", "END", "INSERT", "PAGE_UP", "PAGE_DOWN",
        "F1", "F2", "F3", "F4", "F5", "F6", "F7", "F8", "F9", "F10", "F11", "F12",
        "F13", "F14", "F15", "F16", "F17", "F18", "F19", "F20", "F21", "F22", "F23", "F24",
        "GRAVE", "BACKSLASH", "TAB", "PAUSE", "SCROLL_LOCK", "PRINT_SCREEN", "FORWARD_DEL", "DEL",
        "MINUS", "EQUALS", "LEFT_BRACKET", "RIGHT_BRACKET", "SEMICOLON", "APOSTROPHE", "COMMA", "PERIOD", "SLASH",
        "NUMPAD_0", "NUMPAD_1", "NUMPAD_2", "NUMPAD_3", "NUMPAD_4",
        "NUMPAD_5", "NUMPAD_6", "NUMPAD_7", "NUMPAD_8", "NUMPAD_9",
        "NUMPAD_DIVIDE", "NUMPAD_MULTIPLY", "NUMPAD_SUBTRACT", "NUMPAD_ADD", "NUMPAD_DOT",
        "A", "B", "C", "D", "E", "F", "G", "H", "I", "J", "K", "L", "M",
        "N", "O", "P", "Q", "R", "S", "T", "U", "V", "W", "X", "Y", "Z",
        "NUM_0", "NUM_1", "NUM_2", "NUM_3", "NUM_4", "NUM_5", "NUM_6", "NUM_7", "NUM_8", "NUM_9"
    };

    static {
        Map<String, Integer> fieldMap = new HashMap<>();
        try {
            for (Field f : Input.Keys.class.getFields()) {
                int mod = f.getModifiers();
                if (Modifier.isPublic(mod) && Modifier.isStatic(mod) && Modifier.isFinal(mod) && f.getType() == int.class) {
                    String name = f.getName().toUpperCase(Locale.ROOT);
                    if ("ANY_KEY".equals(name) || "UNKNOWN".equals(name) || "MAX_KEYCODE".equals(name)) {
                        continue;
                    }
                    int val = f.getInt(null);
                    if (val >= 0 && val <= 255) {
                        fieldMap.put(name, val);
                    }
                }
            }
        } catch (Throwable ignored) {}

        ESCAPE_CODE = fieldMap.getOrDefault("ESCAPE", 111);

        List<Integer> captureList = new ArrayList<>();
        for (String fieldName : PREFERRED_CAPTURABLE_FIELDS) {
            Integer code = fieldMap.get(fieldName);
            if (code == null || code == ESCAPE_CODE) continue;
            String canonical = canonicalTokenFromField(fieldName);
            NAME_TO_CODE.put(fieldName, code);
            NAME_TO_CODE.put(canonical, code);
            if (!CODE_TO_NAME.containsKey(code)) {
                CODE_TO_NAME.put(code, canonical);
                captureList.add(code);
            }
        }

        // Also register remaining fields for manual config lookups
        for (Map.Entry<String, Integer> e : fieldMap.entrySet()) {
            NAME_TO_CODE.putIfAbsent(e.getKey(), e.getValue());
        }

        // Friendly aliases users might type in mod/songreq/songreq-config.json
        addAlias("INS", "INSERT");
        addAlias("PGUP", "PAGE_UP");
        addAlias("PG_UP", "PAGE_UP");
        addAlias("PAGEUP", "PAGE_UP");
        addAlias("PGDN", "PAGE_DOWN");
        addAlias("PG_DN", "PAGE_DOWN");
        addAlias("PAGEDOWN", "PAGE_DOWN");
        addAlias("DELETE", "FORWARD_DEL");
        addAlias("BACKSPACE", "DEL");
        addAlias("TILDE", "GRAVE");
        addAlias("BACKQUOTE", "GRAVE");
        addAlias("`", "GRAVE");
        addAlias("\\", "BACKSLASH");
        addAlias("SCRLK", "SCROLL_LOCK");
        addAlias("SCROLLLOCK", "SCROLL_LOCK");
        addAlias("PRTSC", "PRINT_SCREEN");
        addAlias("PRINTSCREEN", "PRINT_SCREEN");
        addAlias("ESC", "ESCAPE");

        CAPTURABLE_CODES = new int[captureList.size()];
        for (int i = 0; i < captureList.size(); i++) {
            CAPTURABLE_CODES[i] = captureList.get(i);
        }
    }

    private KeyNameMapper() {}

    private static String canonicalTokenFromField(String fieldName) {
        if ("FORWARD_DEL".equals(fieldName)) return "DELETE";
        if ("DEL".equals(fieldName)) return "BACKSPACE";
        return fieldName;
    }

    private static void addAlias(String alias, String targetField) {
        Integer code = NAME_TO_CODE.get(targetField);
        if (code != null) {
            NAME_TO_CODE.put(alias, code);
        }
    }

    public static String normalizeToken(String raw) {
        if (raw == null) return DEFAULT_KEY;
        String s = raw.trim().toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
        if (s.isEmpty()) return DEFAULT_KEY;
        if ("NONE".equals(s) || "OFF".equals(s) || "DISABLED".equals(s)) return NONE_KEY;
        Integer code = NAME_TO_CODE.get(s);
        if (code != null) {
            String canon = CODE_TO_NAME.get(code);
            return canon != null ? canon : s;
        }
        // Try LibGDX Input.Keys.valueOf fallback (handles e.g. "Home", "Page Down", "Numpad 0")
        try {
            int gdxCode = Input.Keys.valueOf(raw.trim());
            if (gdxCode >= 0) {
                String canon = CODE_TO_NAME.get(gdxCode);
                return canon != null ? canon : s;
            }
        } catch (Throwable ignored) {}
        return DEFAULT_KEY;
    }

    public static int resolveKeycode(String token) {
        if (token == null) return NAME_TO_CODE.getOrDefault(DEFAULT_KEY, 3);
        String s = token.trim().toUpperCase(Locale.ROOT).replace(' ', '_').replace('-', '_');
        if (s.isEmpty()) return NAME_TO_CODE.getOrDefault(DEFAULT_KEY, 3);
        if ("NONE".equals(s) || "OFF".equals(s) || "DISABLED".equals(s)) return -1;
        Integer code = NAME_TO_CODE.get(s);
        if (code != null) return code;
        try {
            int gdxCode = Input.Keys.valueOf(token.trim());
            if (gdxCode >= 0) return gdxCode;
        } catch (Throwable ignored) {}
        return NAME_TO_CODE.getOrDefault(DEFAULT_KEY, 3);
    }

    public static String canonicalName(int keycode) {
        if (keycode < 0) return NONE_KEY;
        String name = CODE_TO_NAME.get(keycode);
        if (name != null) return name;
        try {
            String gdxName = Input.Keys.toString(keycode);
            if (gdxName != null && !gdxName.isEmpty() && !"Unknown".equalsIgnoreCase(gdxName)) {
                return gdxName.toUpperCase(Locale.ROOT).replace(' ', '_');
            }
        } catch (Throwable ignored) {}
        return null;
    }

    public static int escapeKeycode() {
        return ESCAPE_CODE;
    }

    public static int[] capturableKeycodes() {
        return CAPTURABLE_CODES;
    }

    public static String displayLabel(String token, boolean zh) {
        return displayLabel(token, zh ? I18n.ZH : I18n.EN);
    }

    public static String displayLabel(String token, String lang) {
        String norm = normalizeToken(token);
        if (NONE_KEY.equals(norm)) {
            return I18n.pick(lang, "無効 (NONE)", "Disabled (NONE)", "已禁用 (NONE)");
        }
        return norm;
    }

    public static String conflictHint(String token, boolean zh) {
        return conflictHint(token, zh ? I18n.ZH : I18n.EN);
    }

    public static String conflictHint(String token, String lang) {
        String norm = normalizeToken(token);
        switch (norm) {
            case "F1":
                return I18n.pick(lang,
                    "注意: F1 は beatoraja の FPS 表示キーです",
                    "Note: F1 toggles Beatoraja FPS",
                    "提示: F1 是 Beatoraja 显示 FPS 快捷键");
            case "F2":
                return I18n.pick(lang,
                    "注意: F2 は beatoraja のフォルダ更新キーです",
                    "Note: F2 updates folder in Beatoraja",
                    "提示: F2 是 Beatoraja 刷新曲库文件夹快捷键");
            case "F3":
                return I18n.pick(lang,
                    "注意: F3 は beatoraja のフォルダ表示 / ハッシュコピーキーです",
                    "Note: F3 opens explorer / copies hash",
                    "提示: F3 是 Beatoraja 打开目录/复制哈希快捷键");
            case "F4":
                return I18n.pick(lang,
                    "注意: F4 は beatoraja のフルスクリーン切替キーです",
                    "Note: F4 toggles Fullscreen/Windowed",
                    "提示: F4 是 Beatoraja 切换全屏/窗口快捷键");
            case "F5":
            case "INSERT":
                return I18n.pick(lang,
                    "注意: F5 / INSERT は Endless Dream の Mod メニューキーです",
                    "Note: F5 / INSERT toggles Endless Dream Mod Menu",
                    "提示: F5 / INSERT 是 Endless Dream 内置 Mod 菜单快捷键");
            case "F6":
                return I18n.pick(lang,
                    "注意: F6 は beatoraja のスクリーンショットキーです",
                    "Note: F6 saves screenshot",
                    "提示: F6 是 Beatoraja 截图快捷键");
            case "F7":
                return I18n.pick(lang,
                    "注意: F7 は beatoraja のスクリーンショット投稿キーです",
                    "Note: F7 posts screenshot",
                    "提示: F7 是 Beatoraja 分享截图快捷键");
            case "F8":
                return I18n.pick(lang,
                    "注意: F8 は beatoraja のお気に入り楽曲登録キーです",
                    "Note: F8 adds favorite song",
                    "提示: F8 是 Beatoraja 收藏曲目快捷键");
            case "F9":
                return I18n.pick(lang,
                    "注意: F9 は beatoraja のお気に入り譜面登録キーです",
                    "Note: F9 adds favorite chart",
                    "提示: F9 是 Beatoraja 收藏谱面快捷键");
            case "F10":
                return I18n.pick(lang,
                    "注意: F10 は beatoraja のフォルダオートプレイキーです",
                    "Note: F10 triggers autoplay folder",
                    "提示: F10 是 Beatoraja 自动播放文件夹快捷键");
            case "F11":
                return I18n.pick(lang,
                    "注意: F11 は beatoraja の IR ページを開くキーです",
                    "Note: F11 opens IR page",
                    "提示: F11 是 Beatoraja 打开 IR 页面快捷键");
            case "F12":
                return I18n.pick(lang,
                    "注意: F12 は beatoraja のスキン設定を開くキーです",
                    "Note: F12 opens skin configuration",
                    "提示: F12 是 Beatoraja 打开皮肤设置快捷键");
            default:
                return null;
        }
    }

    public static Map<String, Integer> debugKeyMap() {
        return Collections.unmodifiableMap(NAME_TO_CODE);
    }
}
