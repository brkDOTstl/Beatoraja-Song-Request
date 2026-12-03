package raja.songreq;

import java.io.InputStream;
import java.lang.reflect.Method;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Self-contained, portable verification suite for the JavaAgent:
 * 1. Validates MiniJson, QrSvg, KeyNameMapper, I18n (ja/en/zh), and Config serialization/normalization.
 * 2. Validates SongDbService multi-keyword NFKC Japanese search, table range consistency,
 *    duplicate folder deduplication, localized viewer rejections, and LocalHttpServer CSRF protection
 *    using a self-contained synthetic SQLite + .bmt fixture (works on ANY machine with zero local game files).
 * 3. When BEATORAJA_JAR / ENDLESS_DREAM_JAR / BEATORAJA_GAME_DIR env vars (or -Dbeatoraja.jar /
 *    -Dendless.dream.jar / -Dbeatoraja.gameDir) are provided, also validates ClassPatcher bytecode
 *    rewriting + JVM -Xverify:all class verification, real game SQLite/.bmt loading, and LIVE native
 *    Dear ImGui JNI font atlas + frame rendering in ja, en, and zh!
 */
public final class AgentVerificationTest {
    public static void main(String[] args) throws Exception {
        testMiniJson();
        testQrSvg();
        testKeyNameMapper();
        testI18nAndConfig();
        testSyntheticDbRulesRuntimeAndHttp();

        Path agentJar = resolveAgentJar();
        String stockJar = resolveOpt("beatoraja.jar", "BEATORAJA_JAR");
        if (stockJar != null && Files.isRegularFile(Path.of(stockJar))) {
            testClassPatcherOnJar(stockJar, agentJar, "Stock Beatoraja", false);
        } else {
            System.out.println("[SKIP] Stock Beatoraja ClassPatcher test (set BEATORAJA_JAR or -Dbeatoraja.jar)");
        }

        String edJar = resolveOpt("endless.dream.jar", "ENDLESS_DREAM_JAR");
        if (edJar != null && Files.isRegularFile(Path.of(edJar))) {
            testClassPatcherOnJar(edJar, agentJar, "Endless Dream", true);
            testLiveNativeImGuiMultilingual(edJar, agentJar);
        } else {
            System.out.println("[SKIP] Endless Dream ClassPatcher + Native ImGui test (set ENDLESS_DREAM_JAR or -Dendless.dream.jar)");
        }

        String gameDir = resolveOpt("beatoraja.gameDir", "BEATORAJA_GAME_DIR");
        if (gameDir != null && Files.isRegularFile(Path.of(gameDir).resolve("songdata.db"))) {
            testRealGameDatabase(Path.of(gameDir));
        } else {
            System.out.println("[SKIP] Real Beatoraja DB check (set BEATORAJA_GAME_DIR or -Dbeatoraja.gameDir)");
        }

        System.out.println("ALL AGENT TESTS PASSED SUCCESSFULLY!");
    }

    private static String resolveOpt(String sysProp, String envVar) {
        String p = System.getProperty(sysProp);
        if (p != null && !p.trim().isEmpty()) return p.trim();
        String e = System.getenv(envVar);
        if (e != null && !e.trim().isEmpty()) return e.trim();
        return null;
    }

    private static Path resolveAgentJar() {
        String explicit = resolveOpt("agent.jar", "AGENT_JAR");
        if (explicit != null) return Path.of(explicit).toAbsolutePath();
        Path p1 = Path.of("build", "songrequest.jar").toAbsolutePath();
        if (Files.isRegularFile(p1)) return p1;
        Path p2 = Path.of("song-request-agent", "build", "songrequest.jar").toAbsolutePath();
        if (Files.isRegularFile(p2)) return p2;
        return p1;
    }

    private static void testMiniJson() {
        Map<String, Object> sample = MiniJson.obj(
            "title", "3.14 @`・ω・´@",
            "bpm", 200,
            "ok", true,
            "nested", MiniJson.arr(1, "two", null)
        );
        String json = MiniJson.stringify(sample);
        Map<String, Object> parsed = MiniJson.parseObject(json);
        assertTrue("3.14 @`・ω・´@".equals(MiniJson.str(parsed, "title", "")), "MiniJson title mismatch");
        assertTrue(MiniJson.num(parsed, "bpm", 0) == 200, "MiniJson num mismatch");
        assertTrue(MiniJson.bool(parsed, "ok", false), "MiniJson bool mismatch");
        System.out.println("[PASS] MiniJson");
    }

    private static void testQrSvg() {
        String url = "https://req.example.com/r/k8m3x9p2qn";
        boolean[][] m = QrSvg.encode(url);
        assertTrue(m.length >= 25 && m.length == m[0].length, "QR dimensions invalid");
        for (int i = 0; i < 7; i++) {
            assertTrue(m[0][i] && m[6][i] && m[i][0] && m[i][6], "QR top-left finder outer ring failed");
        }
        assertTrue(m[3][3] && m[2][2] && m[4][4], "QR top-left finder core failed");
        String svg = QrSvg.generateSvg(url, 1, "#000000", "#ffffff");
        int tightTotal = m.length + 2;
        String expectedViewBox = "viewBox=\"0 0 " + tightTotal + " " + tightTotal + "\"";
        assertTrue(svg.startsWith("<svg ") && svg.contains("<path d=\"M"), "QrSvg markup invalid");
        assertTrue(svg.contains(expectedViewBox), "QrSvg quietZone=1 viewBox mismatch: expected " + expectedViewBox);
        assertTrue("".equals(AgentRuntime.safeQrSvg("https://example.com/" + "a".repeat(300))),
            "safeQrSvg should safely return empty string on oversized URL");
        System.out.println("[PASS] QrSvg (matrix " + m.length + "x" + m.length + ", quietZone=1 viewBox=" + tightTotal + ")");
    }

    private static void testKeyNameMapper() {
        int homeCode = KeyNameMapper.resolveKeycode("HOME");
        assertTrue(homeCode >= 0, "HOME keycode should resolve >= 0");
        assertTrue("HOME".equals(KeyNameMapper.canonicalName(homeCode)),
            "HOME keycode should round-trip to HOME, got " + KeyNameMapper.canonicalName(homeCode));
        assertTrue(KeyNameMapper.resolveKeycode("NONE") == -1, "NONE should resolve to -1");
        assertTrue("NONE".equals(KeyNameMapper.normalizeToken("off")), "off should normalize to NONE");
        assertTrue("INSERT".equals(KeyNameMapper.normalizeToken("ins")), "ins should normalize to INSERT");
        assertTrue("PAGE_UP".equals(KeyNameMapper.normalizeToken("pgup")), "pgup should normalize to PAGE_UP");
        assertTrue("PAGE_DOWN".equals(KeyNameMapper.normalizeToken("pgdn")), "pgdn should normalize to PAGE_DOWN");
        assertTrue("GRAVE".equals(KeyNameMapper.normalizeToken("tilde")), "tilde should normalize to GRAVE");
        assertTrue("GRAVE".equals(SongReqModels.Config.normalizeMenuKey("`")), "` should normalize to GRAVE");
        assertTrue("BACKSLASH".equals(SongReqModels.Config.normalizeMenuKey("\\")), "\\ should normalize to BACKSLASH");
        assertTrue(KeyNameMapper.conflictHint("HOME", I18n.JA) == null, "HOME should have no conflict hint");
        assertTrue(KeyNameMapper.conflictHint("F9", I18n.JA).contains("お気に入り"), "F9 JA conflict hint invalid");
        assertTrue(KeyNameMapper.conflictHint("INSERT", I18n.EN).contains("Endless Dream"), "INSERT EN conflict hint invalid");
        assertTrue(KeyNameMapper.displayLabel("NONE", I18n.JA).contains("無効"), "NONE JA label invalid");
        assertTrue(KeyNameMapper.escapeKeycode() >= 0 && KeyNameMapper.capturableKeycodes().length >= 20,
            "KeyNameMapper capturable codes / escape keycode invalid");
        System.out.println("[PASS] KeyNameMapper (HOME=" + homeCode + ", ESC=" + KeyNameMapper.escapeKeycode()
            + ", capturable=" + KeyNameMapper.capturableKeycodes().length + ")");
    }

    private static void testI18nAndConfig() {
        assertTrue("auto".equals(I18n.normalizeConfigLang(null)), "null should normalize to auto");
        assertTrue("ja".equals(I18n.normalizeConfigLang("ja-JP")), "ja-JP should normalize to ja");
        assertTrue("zh".equals(I18n.normalizeConfigLang("zh-CN")), "zh-CN should normalize to zh");
        assertTrue("en".equals(I18n.normalizeConfigLang("en-US")), "en-US should normalize to en");
        assertTrue("auto".equals(I18n.normalizeConfigLang("fr")), "unknown should normalize to auto");
        assertTrue("ja".equals(I18n.parseAcceptLanguage("en-US;q=0.7, ja-JP;q=0.9, zh-CN;q=0.5")),
            "Accept-Language q-value priority failed");
        assertTrue("TestPlayerのリクエスト".equals(I18n.defaultRoomName(I18n.JA, "TestPlayer")), "JA roomName mismatch");
        assertTrue("TestPlayer's Requests".equals(I18n.defaultRoomName(I18n.EN, "TestPlayer")), "EN roomName mismatch");
        assertTrue("TestPlayer 的点歌台".equals(I18n.defaultRoomName(I18n.ZH, "TestPlayer")), "ZH roomName mismatch");
        assertTrue("ゲスト".equals(I18n.defaultRequester(I18n.JA)), "JA default requester mismatch");
        assertTrue("Guest".equals(I18n.defaultRequester(I18n.EN)), "EN default requester mismatch");
        assertTrue("匿名观众".equals(I18n.defaultRequester(I18n.ZH)), "ZH default requester mismatch");
        assertTrue("ホスト選曲".equals(I18n.hostPick(I18n.JA)), "JA hostPick mismatch");
        assertTrue("Host Pick".equals(I18n.hostPick(I18n.EN)), "EN hostPick mismatch");
        assertTrue("主播自选".equals(I18n.hostPick(I18n.ZH)), "ZH hostPick mismatch");

        // Verify self-hosted workers.dev URL with default name "raja-song-request" is NOT overwritten!
        Map<String, Object> selfHostMap = MiniJson.obj(
            "workerPublicUrl", "https://raja-song-request.my-account.workers.dev",
            "language", "ja",
            "keyModes", List.of(7, 24, 48)
        );
        SongReqModels.Config cfg = SongReqModels.Config.fromMap(selfHostMap);
        assertTrue("https://raja-song-request.my-account.workers.dev".equals(cfg.workerPublicUrl),
            "Self-hosted workers.dev URL must NOT be overwritten, got " + cfg.workerPublicUrl);
        assertTrue("wss://raja-song-request.my-account.workers.dev".equals(cfg.workerWsUrl),
            "Derived WS URL mismatch: " + cfg.workerWsUrl);
        assertTrue("ja".equals(cfg.language), "Config.language roundtrip failed");
        assertTrue(cfg.keyModes.contains(7) && cfg.keyModes.contains(25) && cfg.keyModes.contains(50)
            && !cfg.keyModes.contains(24) && !cfg.keyModes.contains(48),
            "Legacy 24/48 keyModes should normalize to Beatoraja Mode IDs 25/50: " + cfg.keyModes);
        assertTrue("24K".equals(SongReqModels.formatKeyMode(25)) && "48K".equals(SongReqModels.formatKeyMode(50)),
            "formatKeyMode 25/50 display failed");

        // Verify font plan helper resolves properly for ja/en/zh
        String[] jpPlan = InGameImGuiBackend.resolveFontPlan(I18n.JA);
        String[] zhPlan = InGameImGuiBackend.resolveFontPlan(I18n.ZH);
        assertTrue(jpPlan.length == 3 && zhPlan.length == 3, "resolveFontPlan length invalid");
        System.out.println("[PASS] I18n + Config + FontPlan (jaPrimary=" + jpPlan[0] + ", jaMerged=" + jpPlan[1]
            + ", zhPrimary=" + zhPlan[0] + ", zhMerged=" + zhPlan[1] + ")");
    }

    private static void testClassPatcherOnJar(String jarPath, Path agentJar, String label, boolean expectImGui) throws Exception {
        try (ZipFile zf = new ZipFile(jarPath)) {
            byte[] msBytes = readEntry(zf, "bms/player/beatoraja/select/MusicSelector.class");
            byte[] mrBytes = readEntry(zf, "bms/player/beatoraja/result/MusicResult.class");
            byte[] mcBytes = readEntry(zf, "bms/player/beatoraja/MainController.class");

            ClassPatcher.PatchResult msRes = ClassPatcher.patchClass(msBytes, ClassPatcher.MUSIC_SELECTOR_HOOKS);
            ClassPatcher.PatchResult mrRes = ClassPatcher.patchClass(mrBytes, ClassPatcher.MUSIC_RESULT_HOOKS);
            ClassPatcher.PatchResult mcRes = ClassPatcher.patchClass(mcBytes, ClassPatcher.MAIN_CONTROLLER_HOOKS);

            assertTrue(msRes.patchCount >= 2, label + " MusicSelector patchCount=" + msRes.patchCount);
            assertTrue(mrRes.patchCount >= 1, label + " MusicResult patchCount=" + mrRes.patchCount);
            int expectedMc = expectImGui ? 6 : 5;
            assertTrue(mcRes.patchCount >= expectedMc,
                label + " MainController patchCount=" + mcRes.patchCount + " (expected >=" + expectedMc + ")");

            assertTrue(ClassPatcher.patchClass(msRes.bytes, ClassPatcher.MUSIC_SELECTOR_HOOKS).patchCount == 0,
                label + " MusicSelector second pass should find 0 unpatched sites");
            assertTrue(ClassPatcher.patchClass(mrRes.bytes, ClassPatcher.MUSIC_RESULT_HOOKS).patchCount == 0,
                label + " MusicResult second pass should find 0 unpatched sites");
            assertTrue(ClassPatcher.patchClass(mcRes.bytes, ClassPatcher.MAIN_CONTROLLER_HOOKS).patchCount == 0,
                label + " MainController second pass should find 0 unpatched sites");

            ClassPatcher.PatchResult igRes = null;
            if (expectImGui) {
                byte[] igBytes = readEntry(zf, "bms/player/beatoraja/modmenu/ImGuiRenderer.class");
                igRes = ClassPatcher.patchClass(igBytes, ClassPatcher.IMGUI_RENDERER_HOOKS);
                assertTrue(igRes.patchCount >= 2, label + " ImGuiRenderer patchCount=" + igRes.patchCount);
                assertTrue(ClassPatcher.patchClass(igRes.bytes, ClassPatcher.IMGUI_RENDERER_HOOKS).patchCount == 0,
                    label + " ImGuiRenderer second pass should find 0 unpatched sites");
            }

            Map<String, byte[]> patchedMap = new java.util.LinkedHashMap<>();
            patchedMap.put("bms.player.beatoraja.select.MusicSelector", msRes.bytes);
            patchedMap.put("bms.player.beatoraja.result.MusicResult", mrRes.bytes);
            patchedMap.put("bms.player.beatoraja.MainController", mcRes.bytes);
            if (expectImGui && igRes != null) {
                patchedMap.put("bms.player.beatoraja.modmenu.ImGuiRenderer", igRes.bytes);
            }
            try (VerifyingLoader vl = new VerifyingLoader(new URL[] {
                Path.of(jarPath).toUri().toURL(),
                agentJar.toUri().toURL()
            }, patchedMap)) {
                for (String clsName : patchedMap.keySet()) {
                    Class<?> cls = vl.loadAndVerify(clsName);
                    assertTrue(cls.getDeclaredMethods().length > 0, clsName + " methods missing");
                }
            }
            System.out.println("[PASS] ClassPatcher + JVM Verify on " + label
                + " (MusicSelector=" + msRes.patchCount
                + ", MusicResult=" + mrRes.patchCount
                + ", MainController=" + mcRes.patchCount
                + (igRes != null ? ", ImGuiRenderer=" + igRes.patchCount : "") + ")");
        }
    }

    /**
     * Live native Dear ImGui JNI test against Endless Dream's bundled imgui-java:
     * creates a real native ImGui context, invokes InGameImGuiBackend.onFontAtlasBuild()
     * (verifying Japanese/Chinese dual-script font atlas rasterization), and renders
     * full console frames in ja, en, and zh with zero errors!
     */
    private static void testLiveNativeImGuiMultilingual(String edJarPath, Path agentJar) throws Exception {
        Path tmpDir = Files.createTempDirectory("raja-imgui-test-");
        try {
            Files.createDirectories(tmpDir.resolve("mod").resolve("songreq"));
            Files.writeString(
                tmpDir.resolve("mod").resolve("songreq").resolve("songreq-config.json"),
                MiniJson.stringify(MiniJson.obj("language", "ja")),
                StandardCharsets.UTF_8
            );
            try (URLClassLoader cl = new URLClassLoader(new URL[] {
                agentJar.toUri().toURL(),
                Path.of(edJarPath).toUri().toURL()
            }, ClassLoader.getPlatformClassLoader())) {
                Class<?> rtCls = cl.loadClass("raja.songreq.AgentRuntime");
                Class<?> menuCls = cl.loadClass("raja.songreq.InGameMenu");
                Class<?> backendCls = cl.loadClass("raja.songreq.InGameImGuiBackend");
                Class<?> imguiCls = cl.loadClass("imgui.ImGui");
                Class<?> ioCls = cl.loadClass("imgui.ImGuiIO");

                Object rt = rtCls.getMethod("init", Path.class).invoke(null, tmpDir);
                Method setLang = rtCls.getMethod("setLanguage", String.class);
                Method setOpen = menuCls.getMethod("setMenuOpen", boolean.class);
                Method onAtlasBuild = backendCls.getMethod("onFontAtlasBuild", Object.class);
                Method renderFrame = backendCls.getMethod("renderFrame");
                Method isCjkReady = backendCls.getMethod("isCjkReady");
                Method getPrimary = backendCls.getMethod("getLoadedPrimaryFontPath");
                Method getMerged = backendCls.getMethod("getLoadedMergedFontPath");

                Object ctx = imguiCls.getMethod("createContext").invoke(null);
                try {
                    Object io = imguiCls.getMethod("getIO").invoke(null);
                    ioCls.getMethod("setDisplaySize", float.class, float.class).invoke(io, 1280.0f, 720.0f);
                    Object fonts = ioCls.getMethod("getFonts").invoke(io);

                    boolean built = (Boolean) onAtlasBuild.invoke(null, fonts);
                    assertTrue(built, "ImFontAtlas.build() returned false!");
                    boolean cjk = (Boolean) isCjkReady.invoke(null);
                    String primary = String.valueOf(getPrimary.invoke(null));
                    String merged = String.valueOf(getMerged.invoke(null));
                    assertTrue(cjk, "Expected cjkReady=true on Windows with CJK system fonts");

                    setOpen.invoke(null, true);
                    for (String lang : new String[] { "ja", "en", "zh" }) {
                        setLang.invoke(rt, lang);
                        imguiCls.getMethod("newFrame").invoke(null);
                        renderFrame.invoke(null);
                        imguiCls.getMethod("render").invoke(null);
                        Object drawData = imguiCls.getMethod("getDrawData").invoke(null);
                        int cmdLists = (Integer) drawData.getClass().getMethod("getCmdListsCount").invoke(drawData);
                        assertTrue(cmdLists > 0, "Expected ImGui draw commands for lang=" + lang);
                    }
                    setOpen.invoke(null, false);
                    System.out.println("[PASS] Live Native Dear ImGui JNI (ja/en/zh rendered, primary="
                        + primary + ", merged=" + merged + ")");
                } finally {
                    try {
                        imguiCls.getMethod("destroyContext", ctx.getClass()).invoke(null, ctx);
                    } catch (Throwable ignored) {
                        try { imguiCls.getMethod("destroyContext").invoke(null); } catch (Throwable ignored2) {}
                    }
                }
            }
        } finally {
            deleteRec(tmpDir);
        }
    }

    private static void testRealGameDatabase(Path gameDir) {
        SongDbService db = new SongDbService(gameDir);
        db.reloadAllBlocking();
        assertTrue(db.isReady(), "Real DB failed: " + db.getLastError());
        assertTrue(db.getTotalSongs() > 0, "Expected >0 real songs");
        System.out.println("[PASS] Real Game DB check (" + db.getTotalSongs() + " charts, "
            + db.getTables().size() + " tables)");
    }

    @SuppressWarnings("unchecked")
    private static void testSyntheticDbRulesRuntimeAndHttp() throws Exception {
        Path tmpDir = Files.createTempDirectory("raja-songreq-synth-");
        try {
            // Create synthetic SQLite songdata.db & score.db + two .bmt tables
            Path songDb = tmpDir.resolve("songdata.db");
            Path playerDir = tmpDir.resolve("player").resolve("TestPlayer");
            Path tableDir = tmpDir.resolve("table");
            Files.createDirectories(playerDir);
            Files.createDirectories(tableDir);
            Path scoreDb = playerDir.resolve("score.db");

            Class.forName("org.sqlite.JDBC");
            try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + songDb.toAbsolutePath());
                 Statement st = c.createStatement()) {
                st.execute(
                    "CREATE TABLE song (sha256 TEXT, md5 TEXT, title TEXT, subtitle TEXT, artist TEXT, subartist TEXT,"
                    + " level INT, minbpm INT, maxbpm INT, length INT, mode INT, notes INT, judge INT, feature INT)"
                );
                st.execute(
                    "INSERT INTO song VALUES ('sha_fd', 'md5_fd', 'FREEDOM DiVE', '[FOUR DIMENSIONS]', 'xi', 'obj.test', 12, 222, 222, 145000, 7, 2500, 100, 0)"
                );
                st.execute(
                    "INSERT INTO song VALUES ('sha_dual', 'md5_dual', '青の約束', '(ANOTHER)', 'テスト作曲者', 'sub', 11, 180, 180, 120000, 7, 1600, 100, 0)"
                );
                st.execute(
                    "INSERT INTO song VALUES ('sha_extra', 'md5_extra', 'Extra Outside Song', '', 'SoloArtist', '', 8, 150, 150, 110000, 7, 900, 100, 0)"
                );
                st.execute(
                    "INSERT INTO song VALUES ('sha_24k', 'md5_24k', 'Keyboard 24K Chart', '', 'KeyArtist', '', 10, 160, 160, 130000, 25, 1400, 100, 1)"
                );
            }
            try (Connection c = DriverManager.getConnection("jdbc:sqlite:" + scoreDb.toAbsolutePath());
                 Statement st = c.createStatement()) {
                st.execute(
                    "CREATE TABLE score (sha256 TEXT, mode INT, clear INT, minbp INT, epg INT, lpg INT, egr INT, lgr INT, combo INT, notes INT, playcount INT)"
                );
                st.execute("INSERT INTO score VALUES ('sha_fd', 0, 5, 22, 1000, 500, 200, 100, 1200, 2500, 3)");
            }

            // Table A (includes sha_fd twice in same folder to verify dedup, plus sha_dual)
            Files.writeString(tableDir.resolve("stella.bmt"), MiniJson.stringify(MiniJson.obj(
                "name", "Stella",
                "tag", "st",
                "url", "https://example.com/stella",
                "folder", List.of(
                    MiniJson.obj("name", "st0", "songs", List.of(
                        MiniJson.obj("sha256", "sha_fd", "md5", "md5_fd"),
                        MiniJson.obj("sha256", "sha_fd", "md5", "md5_fd"),
                        MiniJson.obj("sha256", "sha_dual", "md5", "md5_dual")
                    ))
                )
            )), StandardCharsets.UTF_8);
            // Table B (also contains sha_dual)
            Files.writeString(tableDir.resolve("insane.bmt"), MiniJson.stringify(MiniJson.obj(
                "name", "Insane",
                "tag", "★",
                "url", "https://example.com/insane",
                "folder", List.of(
                    MiniJson.obj("name", "★12", "songs", List.of(
                        MiniJson.obj("sha256", "sha_dual", "md5", "md5_dual")
                    ))
                )
            )), StandardCharsets.UTF_8);

            Files.writeString(tmpDir.resolve("config_sys.json"), MiniJson.stringify(MiniJson.obj(
                "playername", "TestPlayer",
                "songpath", "songdata.db",
                "tablepath", "table",
                "playerpath", "player",
                "tableURL", List.of("https://example.com/stella", "https://example.com/insane")
            )), StandardCharsets.UTF_8);
            Files.createDirectories(tmpDir.resolve("mod").resolve("songreq"));
            Files.writeString(tmpDir.resolve("mod").resolve("songreq").resolve("songreq-config.json"), MiniJson.stringify(MiniJson.obj(
                "port", 12626,
                "cooldownSec", 0,
                "language", "zh",
                "notesMax", 999999,
                "bpmMax", 9999,
                "lengthMaxSec", 9999,
                "keyModes", List.of(5, 7, 9, 10, 14, 25, 50)
            )), StandardCharsets.UTF_8);
            // Legacy blacklist auto-migration check
            Files.createDirectories(tmpDir.resolve("songreq"));
            Files.writeString(tmpDir.resolve("songreq").resolve("songreq-blacklist.json"), MiniJson.stringify(List.of(
                MiniJson.obj("fingerprintHash", "fp_legacy_mig", "ipHash", "", "nickname", "LegacyBan", "reason", "migration-test", "bannedAt", 1000L)
            )), StandardCharsets.UTF_8);

            AgentRuntime rt = AgentRuntime.init(tmpDir);
            assertTrue(Files.isRegularFile(tmpDir.resolve("mod").resolve("songreq").resolve("songreq-blacklist.json")),
                "Legacy blacklist should auto-migrate");
            assertTrue(rt.unbanEntry("fp_legacy_mig", ""), "Should unban migrated entry");
            rt.getDb().reloadAllBlocking();
            assertTrue(rt.getDb().isReady() && rt.getDb().getTotalSongs() == 4, "Synthetic DB should have 4 charts");

            // 1. Verify folder deduplication (stella st0 had sha_fd duplicated -> should have 2 unique songs, not 3)
            SongReqModels.TableInfo stella = rt.getDb().getTables().get(0);
            assertTrue(stella.folders.get(0).songCount == 2,
                "Duplicate folder chart should be deduplicated, got " + stella.folders.get(0).songCount);

            // 2. Verify multi-keyword + NFKC fullwidth Japanese search
            Map<String, Object> multiSearch = rt.getDb().searchCharts(rt.getConfig(), "Ｆｒｅｅｄｏｍ　ｘｉ　ｓｔ０", "__all__", 20);
            assertTrue(MiniJson.num(multiSearch, "t", 0) == 1,
                "Multi-keyword NFKC search should match FREEDOM DiVE, got " + multiSearch);
            Map<String, Object> extraSearch = rt.getDb().searchCharts(rt.getConfig(), "Extra", "__extra__", 20);
            assertTrue(MiniJson.num(extraSearch, "t", 0) == 1, "__extra__ search should find outside-table song");
            Map<String, Object> extraNonMatch = rt.getDb().searchCharts(rt.getConfig(), "FREEDOM", "__extra__", 20);
            assertTrue(MiniJson.num(extraNonMatch, "t", 0) == 0, "__extra__ search must NOT leak tabled songs");

            // 3. Verify checkChartAllowed vs matchesChartAndTableRules consistency (Table A disabled, Table B unconfigured)
            SongReqModels.Config partialCfg = SongReqModels.Config.fromMap(rt.getConfig().toMap());
            SongReqModels.TableRangeConfig dis = new SongReqModels.TableRangeConfig();
            dis.enabled = false;
            partialCfg.tableRanges.put("stella", dis);
            SongReqModels.ChartEntry dualChart = rt.getDb().findChart("sha_dual", "");
            assertTrue(rt.getDb().checkChartAllowed(dualChart, partialCfg, List.of(), Map.of(), "fp", "stella", I18n.EN) == null,
                "Chart present in unconfigured enabled Table B should be allowed even when Table A is disabled");
            Map<String, Object> disTableSearch = rt.getDb().searchCharts(partialCfg, "FREEDOM", "stella", 20);
            assertTrue(MiniJson.num(disTableSearch, "t", 0) == 0, "Searching disabled table must return 0");

            // 4. Verify viewer-language localized rejections (JA and EN viewer on ZH host!)
            rt.setLanguage("zh");
            assertTrue("TestPlayer 的点歌台".equals(rt.effectiveRoomName()), "ZH effectiveRoomName mismatch");
            rt.updateConfig(MiniJson.obj("bpmMax", 100));
            Map<String, Object> jaRej = rt.submitViewerRequest("sha_fd", "", "stella", "Taro", "", "fp_ja", "ip_ja", "ja");
            assertTrue(Boolean.FALSE.equals(jaRej.get("ok")) && MiniJson.str(jaRej, "error", "").contains("超えています"),
                "Expected Japanese BPM rejection for ja viewer on zh host, got " + jaRej);
            Map<String, Object> enRej = rt.submitViewerRequest("sha_fd", "", "stella", "Alex", "", "fp_en", "ip_en", "en");
            assertTrue(Boolean.FALSE.equals(enRej.get("ok")) && MiniJson.str(enRej, "error", "").contains("exceeds max limit"),
                "Expected English BPM rejection for en viewer on zh host, got " + enRej);
            Map<String, Object> jaWithdraw = rt.withdrawViewerRequest("nonexistent", "fp_ja", "ja");
            assertTrue(MiniJson.str(jaWithdraw, "error", "").contains("キューにありません"),
                "Expected Japanese withdraw error, got " + jaWithdraw);
            rt.updateConfig(MiniJson.obj("bpmMax", 9999));

            // 5. Verify language switching & state snapshot exposure
            rt.setLanguage("ja");
            assertTrue("ja".equals(rt.getLanguage()) && "ja".equals(rt.effectiveLanguage()), "setLanguage(ja) failed");
            assertTrue("TestPlayerのリクエスト".equals(rt.effectiveRoomName()), "JA effectiveRoomName mismatch");
            Map<String, Object> pubSnap = rt.buildPublicStateSnapshot();
            assertTrue("ja".equals(MiniJson.str(pubSnap, "language", "")), "Public snapshot missing language=ja");
            assertTrue("ja".equals(MiniJson.str(MiniJson.asMap(pubSnap.get("overlay")), "language", "")),
                "Overlay settings map missing language=ja");
            rt.setLanguage("auto");
            assertTrue("auto".equals(MiniJson.str(rt.buildPublicStateSnapshot(), "language", "")),
                "Expected language=auto in public snapshot when set to auto");

            // 6. Request + play result (including null md5 safety and localized hostPick)
            Map<String, Object> req1 = rt.submitViewerRequest("sha_fd", "", "stella", "", "GL!", "fp_abc", "ip_1", "ja");
            assertTrue(Boolean.TRUE.equals(req1.get("ok")), "Expected req1 ok, got " + req1);
            assertTrue("ゲスト".equals(MiniJson.str(MiniJson.asMap(req1.get("item")), "requesterName", "")),
                "Blank nickname for JA viewer should default to ゲスト");
            rt.recordPlayResult("sha_fd", null, "FREEDOM DiVE", "xi", 7, 5, 18, 22, 1900, 2500);
            assertTrue(rt.getLastResult() != null && rt.getLastResult().clear == 7, "Expected EX-HARD (7)");
            assertTrue(rt.getQueueSnapshot().isEmpty(), "Expected auto-remove after play");

            rt.setLanguage("en");
            rt.recordPlayResult("sha_extra", null, "Extra Outside Song", "SoloArtist", 5, 0, 10, -1, 1000, 900);
            assertTrue("Host Pick".equals(rt.getLastResult().requesterName),
                "Expected EN Host Pick for self-selected play, got " + rt.getLastResult().requesterName);

            // 7. RequestFolderBar contract
            bms.player.beatoraja.song.SongData sZ = new bms.player.beatoraja.song.SongData();
            sZ.setTitle("ZZZ First");
            sZ.setSha256("sha_z");
            bms.player.beatoraja.song.SongData sA = new bms.player.beatoraja.song.SongData();
            sA.setTitle("AAA Second");
            sA.setSha256("sha_a");
            BeatorajaBridge.RequestFolderBar rfb = new BeatorajaBridge.RequestFolderBar(
                null, "[REQUEST]", new bms.player.beatoraja.song.SongData[] { sZ, sA }
            );
            assertTrue(rfb instanceof bms.player.beatoraja.select.bar.CommandBar && !rfb.isSortable(),
                "RequestFolderBar must be unsortable CommandBar");
            assertTrue("ZZZ First".equals(rfb.getChildren()[0].getTitle()), "RequestFolderBar order mismatch");

            // 8. LocalHttpServer endpoints + CSRF protection + localized PIN/search
            LocalHttpServer srv = new LocalHttpServer(rt);
            srv.start();
            try {
                HttpClient client = HttpClient.newHttpClient();

                // External Origin CSRF attack MUST be blocked with 403 and ZERO wildcard CORS!
                HttpResponse<String> csrfPost = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:12626/api/admin/config"))
                        .header("Origin", "https://evil.example")
                        .header("Content-Type", "text/plain")
                        .POST(HttpRequest.BodyPublishers.ofString("{\"roomOpen\":false}"))
                        .build(),
                    HttpResponse.BodyHandlers.ofString()
                );
                assertTrue(csrfPost.statusCode() == 403, "External Origin POST must be blocked with 403, got " + csrfPost.statusCode());
                assertTrue(csrfPost.headers().firstValue("Access-Control-Allow-Origin").isEmpty(),
                    "Disallowed Origin must NOT receive Access-Control-Allow-Origin");

                HttpResponse<String> csrfState = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:12626/api/state"))
                        .header("Origin", "https://evil.example")
                        .GET()
                        .build(),
                    HttpResponse.BodyHandlers.ofString()
                );
                assertTrue(csrfState.statusCode() == 403, "External Origin /api/state must be blocked with 403");

                // Same-origin /api/state succeeds and echoes exact Origin
                HttpResponse<String> stResp = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:12626/api/state"))
                        .header("Origin", "http://127.0.0.1:12626")
                        .GET()
                        .build(),
                    HttpResponse.BodyHandlers.ofString()
                );
                assertTrue(stResp.statusCode() == 200, "/api/state failed: " + stResp.statusCode());
                assertTrue("http://127.0.0.1:12626".equals(stResp.headers().firstValue("Access-Control-Allow-Origin").orElse("")),
                    "Same-origin CORS echo mismatch");
                Map<String, Object> stJson = MiniJson.parseObject(stResp.body());
                assertTrue("en".equals(MiniJson.str(stJson, "language", "")), "Admin /api/state missing language=en");
                assertTrue("HOME".equals(MiniJson.str(MiniJson.asMap(stJson.get("config")), "inGameMenuKey", "")),
                    "Expected inGameMenuKey=HOME");

                // Localized /api/admin/search rule tester (ja & en) — use unplayed sha_dual (BPM 180 > 100)
                rt.updateConfig(MiniJson.obj("bpmMax", 100));
                HttpResponse<String> searchJa = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:12626/api/admin/search"))
                        .header("Content-Type", "application/json; charset=utf-8")
                        .POST(HttpRequest.BodyPublishers.ofString("{\"query\":\"青の約束\",\"limit\":5,\"lang\":\"ja\"}", StandardCharsets.UTF_8))
                        .build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
                );
                assertTrue(searchJa.statusCode() == 200 && searchJa.body().contains("超えています"),
                    "Expected Japanese rejection reason from /api/admin/search, got " + searchJa.body());
                HttpResponse<String> searchEn = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:12626/api/admin/search"))
                        .header("Content-Type", "application/json; charset=utf-8")
                        .POST(HttpRequest.BodyPublishers.ofString("{\"query\":\"青の約束\",\"limit\":5,\"lang\":\"en\"}", StandardCharsets.UTF_8))
                        .build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
                );
                assertTrue(searchEn.statusCode() == 200 && searchEn.body().contains("exceeds max limit"),
                    "Expected English rejection reason from /api/admin/search, got " + searchEn.body());
                rt.updateConfig(MiniJson.obj("bpmMax", 9999));

                // Overlay & Admin HTML served cleanly with multilingual ja/en/zh support
                HttpResponse<String> ovResp = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:12626/overlay?style=v2")).GET().build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
                );
                assertTrue(ovResp.statusCode() == 200
                    && ovResp.body().contains("FULL COMBO")
                    && ovResp.body().contains("res-1080p")
                    && ovResp.body().contains("QRでリクエスト"),
                    "Overlay HTML missing expected markers or ja i18n");

                HttpResponse<String> adResp = client.send(
                    HttpRequest.newBuilder(URI.create("http://127.0.0.1:12626/admin")).GET().build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8)
                );
                assertTrue(adResp.statusCode() == 200
                    && adResp.body().contains("inGameMenuKey")
                    && adResp.body().contains("HOST DECK")
                    && adResp.body().contains("難易度表"),
                    "Admin HTML missing expected markers or ja i18n");
            } finally {
                srv.stop();
            }
            System.out.println("[PASS] Synthetic DB + Rules + Multilingual Runtime + LocalHttpServer CSRF");
        } finally {
            deleteRec(tmpDir);
        }
    }

    private static byte[] readEntry(ZipFile zf, String name) throws Exception {
        ZipEntry e = zf.getEntry(name);
        assertTrue(e != null, "Missing JAR entry " + name);
        try (InputStream is = zf.getInputStream(e)) {
            return is.readAllBytes();
        }
    }

    private static void deleteRec(Path p) {
        try {
            if (Files.isDirectory(p)) {
                try (var s = Files.list(p)) {
                    for (Path child : s.toArray(Path[]::new)) deleteRec(child);
                }
            }
            Files.deleteIfExists(p);
        } catch (Throwable ignored) {}
    }

    private static void assertTrue(boolean cond, String msg) {
        if (!cond) throw new AssertionError(msg);
    }

    private static final class VerifyingLoader extends URLClassLoader {
        private final Map<String, byte[]> patched;

        VerifyingLoader(URL[] urls, Map<String, byte[]> patched) {
            super(urls, null);
            this.patched = patched;
        }

        @Override
        protected Class<?> findClass(String name) throws ClassNotFoundException {
            byte[] bytes = patched.get(name);
            if (bytes != null) {
                return defineClass(name, bytes, 0, bytes.length);
            }
            return super.findClass(name);
        }

        Class<?> loadAndVerify(String binaryName) throws ClassNotFoundException {
            Class<?> cls = loadClass(binaryName, true);
            resolveClass(cls);
            return cls;
        }
    }
}
