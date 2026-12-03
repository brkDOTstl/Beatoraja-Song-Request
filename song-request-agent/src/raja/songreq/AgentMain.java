package raja.songreq;

import java.lang.instrument.ClassFileTransformer;
import java.lang.instrument.Instrumentation;
import java.nio.file.Path;
import java.security.ProtectionDomain;

/**
 * JavaAgent entry point attached via -javaagent:mod/songreq/songrequest.jar.
 * Hooks MusicSelector, MusicResult, MainController, and Endless Dream's ImGuiRenderer
 * cleanly on both Stock Beatoraja and Endless Dream, starts headless HTTP/SSE (port 2626)
 * + Cloudflare Worker relay, provides an in-game Host Console overlay, and cleans up on exit.
 */
public final class AgentMain {
    private static volatile boolean initialized = false;

    private AgentMain() {}

    public static void premain(String agentArgs, Instrumentation inst) {
        if (initialized) return;
        initialized = true;
        // Never mutate global java.net.useSystemProxies so Beatoraja & IR plugins keep their native network behavior.
        Path gameDir = resolveGameDir(agentArgs);
        AgentRuntime runtime = AgentRuntime.init(gameDir);
        runtime.startServices();

        Runtime.getRuntime().addShutdownHook(new Thread(runtime::shutdownServices, "RajaSongReq-Shutdown"));

        inst.addTransformer(new BeatorajaTransformer(), false);
        System.out.println("[RajaSongReq] Agent initialized. gameDir=" + gameDir
            + " room=" + runtime.getRoomSlug()
            + " menuKey=" + runtime.getInGameMenuKey()
            + " admin=" + runtime.getLanAdminUrl());
    }

    private static Path resolveGameDir(String agentArgs) {
        if (agentArgs != null && !agentArgs.trim().isEmpty()) {
            for (String part : agentArgs.split("[;,]")) {
                String trimmed = part.trim();
                if (trimmed.startsWith("gameDir=")) {
                    return Path.of(trimmed.substring("gameDir=".length()).trim());
                }
            }
        }
        return Path.of(System.getProperty("user.dir", ".")).toAbsolutePath().normalize();
    }

    private static final class BeatorajaTransformer implements ClassFileTransformer {
        @Override
        public byte[] transform(
            ClassLoader loader,
            String className,
            Class<?> classBeingRedefined,
            ProtectionDomain protectionDomain,
            byte[] classfileBuffer
        ) {
            try {
                if ("bms/player/beatoraja/select/MusicSelector".equals(className)) {
                    ClassPatcher.PatchResult res = ClassPatcher.patchClass(
                        classfileBuffer, ClassPatcher.MUSIC_SELECTOR_HOOKS
                    );
                    System.out.println("[RajaSongReq] Patched MusicSelector (" + res.patchCount + " sites)");
                    return res.bytes;
                }
                if ("bms/player/beatoraja/result/MusicResult".equals(className)) {
                    ClassPatcher.PatchResult res = ClassPatcher.patchClass(
                        classfileBuffer, ClassPatcher.MUSIC_RESULT_HOOKS
                    );
                    System.out.println("[RajaSongReq] Patched MusicResult (" + res.patchCount + " sites)");
                    return res.bytes;
                }
                if ("bms/player/beatoraja/MainController".equals(className)) {
                    ClassPatcher.PatchResult res = ClassPatcher.patchClass(
                        classfileBuffer, ClassPatcher.MAIN_CONTROLLER_HOOKS
                    );
                    System.out.println("[RajaSongReq] Patched MainController (" + res.patchCount + " sites)");
                    return res.bytes;
                }
                if ("bms/player/beatoraja/modmenu/ImGuiRenderer".equals(className)) {
                    ClassPatcher.PatchResult res = ClassPatcher.patchClass(
                        classfileBuffer, ClassPatcher.IMGUI_RENDERER_HOOKS
                    );
                    System.out.println("[RajaSongReq] Patched ImGuiRenderer (" + res.patchCount + " sites)");
                    return res.bytes;
                }
            } catch (Throwable t) {
                System.err.println("[RajaSongReq] Failed patching " + className + ": " + t);
            }
            return null;
        }
    }
}
