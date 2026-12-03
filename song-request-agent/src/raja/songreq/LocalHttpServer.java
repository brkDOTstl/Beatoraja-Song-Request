package raja.songreq;

import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import raja.songreq.SongReqModels.Config;

/**
 * Embedded headless HTTP & SSE server bound to 0.0.0.0:<port> (default 2626).
 * Serves:
 * - /overlay?style=v1|v2|v3&mode=all|queue|qr (OBS / live tool browser source)
 * - /admin (LAN responsive Mobile/PC Host Console protected by PIN off-localhost)
 * - /api/events (SSE real-time state updates) & /api/admin/* REST endpoints
 */
public final class LocalHttpServer {
    private static final int MAX_BODY_BYTES = 1024 * 1024; // 1 MiB cap for admin JSON bodies

    private final AgentRuntime runtime;
    private HttpServer server;
    private ExecutorService httpExec;
    private ExecutorService sseBroadcastExec;
    private ScheduledExecutorService ssePingExec;
    private final List<SseClient> sseClients = new CopyOnWriteArrayList<>();
    private final AtomicBoolean broadcastPending = new AtomicBoolean(false);

    public LocalHttpServer(AgentRuntime runtime) {
        this.runtime = runtime;
        this.runtime.addListener(rt -> scheduleBroadcastState());
    }

    public void start() {
        Config cfg = runtime.getConfig();
        int port = cfg.port;
        try {
            server = HttpServer.create(new InetSocketAddress("0.0.0.0", port), 32);
        } catch (IOException e) {
            System.err.println("[RajaSongReq] Failed binding port " + port + ": " + e.getMessage());
            return;
        }
        httpExec = Executors.newCachedThreadPool(r -> {
            Thread t = new Thread(r, "RajaSongReq-Http");
            t.setDaemon(true);
            return t;
        });
        server.setExecutor(httpExec);

        sseBroadcastExec = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "RajaSongReq-SseBroadcast");
            t.setDaemon(true);
            return t;
        });

        server.createContext("/overlay", this::handleOverlay);
        server.createContext("/admin", this::handleAdminPage);
        server.createContext("/api/events", this::handleSse);
        server.createContext("/api/state", this::handleState);
        server.createContext("/api/admin/", this::handleAdminApi);
        server.createContext("/", ex -> {
            if ("/".equals(ex.getRequestURI().getPath())) {
                Headers h = ex.getResponseHeaders();
                h.set("Location", "/admin");
                ex.sendResponseHeaders(302, -1);
                ex.close();
            } else {
                sendText(ex, 404, "text/plain; charset=utf-8", "Not Found");
            }
        });

        // Start HttpServer from a daemon thread so JDK's internal HTTP-Dispatcher
        // inherits daemon status and never blocks JVM shutdown when Beatoraja exits.
        Thread startThread = new Thread(server::start, "RajaSongReq-HttpStarter");
        startThread.setDaemon(true);
        startThread.start();
        try {
            startThread.join(2000L);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        ssePingExec = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "RajaSongReq-SsePing");
            t.setDaemon(true);
            return t;
        });
        ssePingExec.scheduleAtFixedRate(this::pingSseClients, 15, 15, TimeUnit.SECONDS);
        System.out.println("[RajaSongReq] Local Admin: http://127.0.0.1:" + port + "/admin"
            + " | LAN Admin: " + runtime.getLanAdminUrl()
            + " | OBS Overlay: " + runtime.getObsOverlayUrl());
    }

    public void stop() {
        for (SseClient c : sseClients) c.close();
        sseClients.clear();
        if (ssePingExec != null) ssePingExec.shutdownNow();
        if (sseBroadcastExec != null) sseBroadcastExec.shutdownNow();
        if (server != null) server.stop(0);
        if (httpExec != null) httpExec.shutdownNow();
    }

    private void handleOverlay(HttpExchange ex) throws IOException {
        sendText(ex, 200, "text/html; charset=utf-8", buildOverlayHtml());
    }

    private void handleAdminPage(HttpExchange ex) throws IOException {
        sendText(ex, 200, "text/html; charset=utf-8", buildAdminHtml());
    }

    private void handleState(HttpExchange ex) throws IOException {
        if (!applyLocalOriginPolicy(ex)) {
            sendJson(ex, 403, MiniJson.obj("ok", false, "error", "Forbidden origin"));
            return;
        }
        if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) {
            ex.sendResponseHeaders(204, -1);
            ex.close();
            return;
        }
        if (isAuthorizedAdmin(ex)) {
            sendJson(ex, 200, runtime.buildAdminStateSnapshot());
        } else {
            Map<String, Object> pub = runtime.buildPublicStateSnapshot();
            pub.put("authRequired", true);
            pub.put("qrSvgPublic", AgentRuntime.safeQrSvg(runtime.getPublicViewerUrl()));
            sendJson(ex, 200, pub);
        }
    }

    private void handleSse(HttpExchange ex) throws IOException {
        if (!applyLocalOriginPolicy(ex)) {
            sendText(ex, 403, "text/plain; charset=utf-8", "Forbidden origin");
            return;
        }
        Headers h = ex.getResponseHeaders();
        h.set("Content-Type", "text/event-stream; charset=utf-8");
        h.set("Cache-Control", "no-cache");
        h.set("Connection", "keep-alive");
        ex.sendResponseHeaders(200, 0);
        SseClient client = new SseClient(ex, ex.getResponseBody());
        sseClients.add(client);
        String payload = buildSsePayload();
        if (!client.sendEvent("state", payload)) {
            sseClients.remove(client);
            client.close();
        }
    }

    private void handleAdminApi(HttpExchange ex) throws IOException {
        if (!applyLocalOriginPolicy(ex)) {
            sendJson(ex, 403, MiniJson.obj("ok", false, "error", "Forbidden origin"));
            return;
        }
        if ("OPTIONS".equalsIgnoreCase(ex.getRequestMethod())) {
            ex.sendResponseHeaders(204, -1);
            ex.close();
            return;
        }
        String reqLang = resolveRequestLang(ex);
        if (!isAuthorizedAdmin(ex)) {
            sendJson(ex, 401, MiniJson.obj("ok", false, "error", I18n.pinAuthFailed(reqLang)));
            return;
        }

        String path = ex.getRequestURI().getPath();
        String sub = path.substring("/api/admin".length());
        if (!"POST".equalsIgnoreCase(ex.getRequestMethod()) && !"/tables".equals(sub) && !"/state".equals(sub)) {
            sendJson(ex, 405, MiniJson.obj("ok", false, "error", "Method Not Allowed"));
            return;
        }

        try {
            String bodyText = readBoundedBody(ex.getRequestBody(), MAX_BODY_BYTES);
            if (bodyText == null) {
                sendJson(ex, 413, MiniJson.obj("ok", false, "error", "Payload Too Large"));
                return;
            }
            Map<String, Object> body = bodyText.trim().isEmpty()
                ? MiniJson.obj()
                : MiniJson.parseObject(bodyText);

            switch (sub) {
                case "/state":
                    sendJson(ex, 200, runtime.buildAdminStateSnapshot());
                    break;
                case "/tables": {
                    List<Object> tList = new java.util.ArrayList<>();
                    for (SongReqModels.TableInfo t : runtime.getDb().getTables()) {
                        tList.add(t.toMap());
                    }
                    sendJson(ex, 200, MiniJson.obj("ok", true, "tables", tList));
                    break;
                }
                case "/queue/pin": {
                    boolean ok = runtime.pinQueueItem(MiniJson.str(body, "id", ""));
                    sendJson(ex, 200, MiniJson.obj("ok", ok));
                    break;
                }
                case "/queue/remove": {
                    boolean ok = runtime.removeQueueItem(MiniJson.str(body, "id", ""));
                    sendJson(ex, 200, MiniJson.obj("ok", ok));
                    break;
                }
                case "/queue/clear": {
                    runtime.clearQueue();
                    sendJson(ex, 200, MiniJson.obj("ok", true));
                    break;
                }
                case "/queue/ban": {
                    String id = MiniJson.str(body, "id", "");
                    String reason = MiniJson.str(body, "reason", "").trim();
                    if (reason.isEmpty()) reason = I18n.manualBanReason(reqLang);
                    boolean ok = runtime.banQueueRequester(id, reason);
                    sendJson(ex, 200, MiniJson.obj("ok", ok));
                    break;
                }
                case "/blacklist/unban": {
                    String fp = MiniJson.str(body, "fingerprintHash", "");
                    String ip = MiniJson.str(body, "ipHash", "");
                    boolean ok = runtime.unbanEntry(fp, ip);
                    sendJson(ex, 200, MiniJson.obj("ok", ok));
                    break;
                }
                case "/blacklist/add": {
                    String fp = MiniJson.str(body, "fingerprintHash", "");
                    String ip = MiniJson.str(body, "ipHash", "");
                    String nick = MiniJson.str(body, "nickname", "").trim();
                    if (nick.isEmpty()) nick = I18n.manualBanNickname(reqLang);
                    String reason = MiniJson.str(body, "reason", "").trim();
                    if (reason.isEmpty()) reason = I18n.manualBanReason(reqLang);
                    runtime.addBanEntry(fp, ip, nick, reason);
                    sendJson(ex, 200, MiniJson.obj("ok", true));
                    break;
                }
                case "/search": {
                    String q = MiniJson.str(body, "query", "");
                    int limit = MiniJson.num(body, "limit", 30);
                    String bodyLang = MiniJson.str(body, "lang", "");
                    String effLang = I18n.resolveOrFallback(bodyLang, reqLang);
                    sendJson(ex, 200, runtime.testRulesSearch(q, limit, effLang));
                    break;
                }
                case "/intake/timer": {
                    int minutes = MiniJson.num(body, "minutes", 0);
                    int addMinutes = MiniJson.num(body, "addMinutes", 0);
                    boolean clear = MiniJson.bool(body, "clear", false);
                    runtime.setIntakeTimer(minutes, addMinutes, clear);
                    sendJson(ex, 200, MiniJson.obj("ok", true, "state", runtime.buildAdminStateSnapshot()));
                    break;
                }
                case "/intake/limit": {
                    int limit = MiniJson.num(body, "limit", 0);
                    boolean resetCount = MiniJson.bool(body, "resetCount", false);
                    boolean openRoom = MiniJson.bool(body, "openRoom", false);
                    runtime.setSessionRequestLimit(limit, resetCount, openRoom);
                    sendJson(ex, 200, MiniJson.obj("ok", true, "state", runtime.buildAdminStateSnapshot()));
                    break;
                }
                case "/config": {
                    runtime.updateConfig(body);
                    sendJson(ex, 200, MiniJson.obj("ok", true, "state", runtime.buildAdminStateSnapshot()));
                    break;
                }
                case "/session/rotate": {
                    runtime.rotateSession();
                    sendJson(ex, 200, MiniJson.obj("ok", true, "state", runtime.buildAdminStateSnapshot()));
                    break;
                }
                default:
                    sendJson(ex, 404, MiniJson.obj("ok", false, "error", "Unknown endpoint"));
            }
        } catch (Throwable err) {
            sendJson(ex, 400, MiniJson.obj("ok", false, "error", err.getMessage()));
        }
    }

    private String resolveRequestLang(HttpExchange ex) {
        String hLang = ex.getRequestHeaders().getFirst("X-Lang");
        String norm = I18n.normalizeExplicitLang(hLang);
        if (norm != null) return norm;

        String query = ex.getRequestURI().getRawQuery();
        if (query != null) {
            for (String part : query.split("&")) {
                if (part.startsWith("lang=")) {
                    try {
                        String qLang = java.net.URLDecoder.decode(part.substring(5), StandardCharsets.UTF_8);
                        norm = I18n.normalizeExplicitLang(qLang);
                        if (norm != null) return norm;
                    } catch (IllegalArgumentException ignored) {}
                }
            }
        }

        String acceptLang = I18n.parseAcceptLanguage(ex.getRequestHeaders().getFirst("Accept-Language"));
        if (acceptLang != null) return acceptLang;

        return runtime.effectiveLanguage();
    }

    private boolean isAuthorizedAdmin(HttpExchange ex) {
        InetAddress addr = ex.getRemoteAddress() != null ? ex.getRemoteAddress().getAddress() : null;
        if (addr != null && addr.isLoopbackAddress()) {
            return true;
        }
        String pin = runtime.getConfig().lanPin;
        if (pin == null || pin.isEmpty()) return true;
        String headerPin = ex.getRequestHeaders().getFirst("X-Admin-Pin");
        if (pin.equals(headerPin != null ? headerPin.trim() : "")) {
            return true;
        }
        String query = ex.getRequestURI().getRawQuery();
        if (query != null) {
            for (String part : query.split("&")) {
                if (part.startsWith("pin=")) {
                    try {
                        String qPin = java.net.URLDecoder.decode(part.substring(4), StandardCharsets.UTF_8);
                        if (pin.equals(qPin.trim())) return true;
                    } catch (IllegalArgumentException ignored) {}
                }
            }
        }
        return false;
    }

    /**
     * Prevents cross-site localhost CSRF: never emits wildcard CORS, rejects requests carrying
     * an external Origin header, and only echoes CORS for matching local/LAN server origins.
     */
    private boolean applyLocalOriginPolicy(HttpExchange ex) {
        String origin = ex.getRequestHeaders().getFirst("Origin");
        if (origin == null || origin.trim().isEmpty()) {
            return true;
        }
        String trimmed = origin.trim();
        if (!isAllowedLocalOrigin(trimmed)) {
            return false;
        }
        Headers h = ex.getResponseHeaders();
        h.set("Access-Control-Allow-Origin", trimmed);
        h.set("Vary", "Origin");
        h.set("Access-Control-Allow-Headers", "Content-Type, X-Admin-Pin, X-Lang");
        h.set("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
        return true;
    }

    private boolean isAllowedLocalOrigin(String origin) {
        try {
            URI uri = URI.create(origin);
            String scheme = uri.getScheme();
            String host = uri.getHost();
            if (scheme == null || host == null) return false;
            if (!"http".equalsIgnoreCase(scheme) && !"https".equalsIgnoreCase(scheme)) return false;
            int port = uri.getPort();
            int expectedPort = runtime.getConfig().port;
            if (port != expectedPort) return false;
            if ("localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host)
                || "::1".equals(host) || "[::1]".equals(host)) {
                return true;
            }
            String lan = runtime.getLanIp();
            if (lan != null && !lan.isEmpty() && lan.equalsIgnoreCase(host)) {
                return true;
            }
            return isPrivateIpv4Literal(host);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isPrivateIpv4Literal(String host) {
        String[] parts = host.split("\\.");
        if (parts.length != 4) return false;
        int[] oct = new int[4];
        for (int i = 0; i < 4; i++) {
            if (parts[i].isEmpty() || parts[i].length() > 3) return false;
            try {
                int v = Integer.parseInt(parts[i]);
                if (v < 0 || v > 255) return false;
                oct[i] = v;
            } catch (NumberFormatException e) {
                return false;
            }
        }
        if (oct[0] == 127 || oct[0] == 10) return true;
        if (oct[0] == 192 && oct[1] == 168) return true;
        if (oct[0] == 172 && oct[1] >= 16 && oct[1] <= 31) return true;
        return oct[0] == 169 && oct[1] == 254;
    }

    private static String readBoundedBody(InputStream is, int maxBytes) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream(256);
        byte[] buf = new byte[4096];
        int total = 0;
        int n;
        while ((n = is.read(buf)) != -1) {
            total += n;
            if (total > maxBytes) return null;
            out.write(buf, 0, n);
        }
        return out.toString(StandardCharsets.UTF_8);
    }

    private void scheduleBroadcastState() {
        if (sseClients.isEmpty()) return;
        ExecutorService exec = sseBroadcastExec;
        if (exec == null || exec.isShutdown()) return;
        if (broadcastPending.compareAndSet(false, true)) {
            try {
                exec.execute(this::broadcastStateNow);
            } catch (Throwable ignored) {
                broadcastPending.set(false);
            }
        }
    }

    private void broadcastStateNow() {
        broadcastPending.set(false);
        if (sseClients.isEmpty()) return;
        String payload = buildSsePayload();
        for (SseClient c : sseClients) {
            if (!c.sendEvent("state", payload)) {
                sseClients.remove(c);
                c.close();
            }
        }
    }

    private void pingSseClients() {
        for (SseClient c : sseClients) {
            if (!c.sendComment("ping")) {
                sseClients.remove(c);
                c.close();
            }
        }
    }

    private String buildSsePayload() {
        Map<String, Object> pub = runtime.buildPublicStateSnapshot();
        pub.put("qrSvg", AgentRuntime.safeQrSvg(runtime.getPublicViewerUrl()));
        return MiniJson.stringify(pub);
    }

    private static void sendJson(HttpExchange ex, int status, Object obj) throws IOException {
        sendText(ex, status, "application/json; charset=utf-8", MiniJson.stringify(obj));
    }

    private static void sendText(HttpExchange ex, int status, String contentType, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", contentType);
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static final class SseClient {
        private final HttpExchange ex;
        private final OutputStream os;

        SseClient(HttpExchange ex, OutputStream os) {
            this.ex = ex;
            this.os = os;
        }

        synchronized boolean sendEvent(String event, String data) {
            try {
                String msg = "event: " + event + "\ndata: " + data + "\n\n";
                os.write(msg.getBytes(StandardCharsets.UTF_8));
                os.flush();
                return true;
            } catch (IOException e) {
                return false;
            }
        }

        synchronized boolean sendComment(String comment) {
            try {
                os.write((": " + comment + "\n\n").getBytes(StandardCharsets.UTF_8));
                os.flush();
                return true;
            } catch (IOException e) {
                return false;
            }
        }

        void close() {
            try { ex.close(); } catch (Throwable ignored) {}
        }
    }

    private static String loadResourceHtml(String resourcePath) {
        try (InputStream is = LocalHttpServer.class.getResourceAsStream(resourcePath)) {
            if (is != null) {
                return new String(is.readAllBytes(), StandardCharsets.UTF_8);
            }
        } catch (IOException ignored) {}
        return "<!doctype html><html><body>Missing resource: " + resourcePath + "</body></html>";
    }

    private static String buildOverlayHtml() {
        return loadResourceHtml("/raja/songreq/overlay.html");
    }

    private static String buildAdminHtml() {
        return loadResourceHtml("/raja/songreq/admin.html");
    }
}
