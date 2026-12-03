package raja.songreq;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import raja.songreq.SongReqModels.Config;

/**
 * Outbound WebSocket client bridging the local Beatoraja instance to the
 * Cloudflare Worker Durable Object room relay. Reconnects automatically with
 * the active per-launch ephemeral room token, serializes all outbound frames
 * to avoid Java WebSocket "Send pending" races, and destroys the room on shutdown.
 */
public final class RelayClient {
    private final AgentRuntime runtime;
    private final HttpClient http;
    private final ScheduledExecutorService scheduler;
    private final AtomicBoolean stopped = new AtomicBoolean(false);
    private final AtomicBoolean statePushQueued = new AtomicBoolean(false);
    private volatile SerialWsSender activeSender;
    private volatile long generation = 0;
    private volatile int retryAttempt = 0;
    private volatile ScheduledFuture<?> pendingReconnect;

    public RelayClient(AgentRuntime runtime) {
        this.runtime = runtime;
        this.http = HttpClient.newBuilder()
            .proxy(buildSmartProxySelector())
            .connectTimeout(Duration.ofSeconds(10))
            .build();
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "RajaSongReq-Relay");
            t.setDaemon(true);
            return t;
        });
        this.runtime.addListener(rt -> schedulePushPublicState());
    }

    public void start() {
        stopped.set(false);
        scheduler.scheduleAtFixedRate(this::sendPing, 20, 20, TimeUnit.SECONDS);
        scheduleConnectNow();
    }

    public void reconnectWithNewRoom() {
        generation++;
        closeSocketQuietly("reconnect");
        retryAttempt = 0;
        scheduleConnectNow();
    }

    public void closeAndDestroyRoom() {
        stopped.set(true);
        SerialWsSender sender = activeSender;
        activeSender = null;
        if (sender != null) {
            sender.closeAndSendFinal(
                MiniJson.stringify(MiniJson.obj("type", "close_room")),
                "Game closed"
            );
        }
        scheduler.shutdownNow();
    }

    private static ProxySelector buildSmartProxySelector() {
        final Proxy envProxy = resolveEnvHttpProxy();
        final Proxy winProxy = resolveWindowsRegistryProxy();
        final ProxySelector sysSelector = ProxySelector.getDefault();
        return new ProxySelector() {
            @Override
            public List<Proxy> select(URI uri) {
                if (uri != null && ("localhost".equalsIgnoreCase(uri.getHost()) || "127.0.0.1".equals(uri.getHost()))) {
                    return Collections.singletonList(Proxy.NO_PROXY);
                }
                if (envProxy != null) {
                    return Collections.singletonList(envProxy);
                }
                if (winProxy != null) {
                    return Collections.singletonList(winProxy);
                }
                if (sysSelector != null) {
                    try {
                        List<Proxy> sys = sysSelector.select(uri);
                        for (Proxy p : sys) {
                            if (p.type() == Proxy.Type.HTTP) {
                                return Collections.singletonList(p);
                            }
                        }
                    } catch (Throwable ignored) {}
                }
                return Collections.singletonList(Proxy.NO_PROXY);
            }

            @Override
            public void connectFailed(URI uri, SocketAddress sa, IOException ioe) {
                if (sysSelector != null) {
                    try { sysSelector.connectFailed(uri, sa, ioe); } catch (Throwable ignored) {}
                }
            }
        };
    }

    private static Proxy resolveWindowsRegistryProxy() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (!os.contains("win")) return null;
        Process p = null;
        try {
            p = new ProcessBuilder(
                "reg", "query",
                "HKCU\\Software\\Microsoft\\Windows\\CurrentVersion\\Internet Settings"
            ).redirectErrorStream(true).start();
            final Process proc = p;
            final StringBuilder buf = new StringBuilder();
            Thread reader = new Thread(() -> {
                try {
                    buf.append(new String(proc.getInputStream().readAllBytes(), StandardCharsets.UTF_8));
                } catch (Throwable ignored) {}
            }, "RajaSongReq-RegProxy");
            reader.setDaemon(true);
            reader.start();
            boolean finished = p.waitFor(1500, TimeUnit.MILLISECONDS);
            if (!finished) {
                p.destroyForcibly();
                return null;
            }
            reader.join(300);
            String out = buf.toString();
            boolean enabled = false;
            String server = "";
            for (String line : out.split("\\r?\\n")) {
                String t = line.trim();
                if (t.startsWith("ProxyEnable") && (t.endsWith("0x1") || t.endsWith(" 1"))) {
                    enabled = true;
                } else if (t.startsWith("ProxyServer")) {
                    String[] parts = t.split("\\s+");
                    if (parts.length >= 3) server = parts[parts.length - 1].trim();
                }
            }
            if (!enabled || server.isEmpty()) return null;
            String chosen = server;
            if (server.contains("=")) {
                for (String seg : server.split(";")) {
                    String s = seg.trim();
                    if (s.toLowerCase(Locale.ROOT).startsWith("https=")) {
                        chosen = s.substring(6).trim();
                        break;
                    }
                    if (s.toLowerCase(Locale.ROOT).startsWith("http=")) {
                        chosen = s.substring(5).trim();
                    }
                }
            }
            if (!chosen.contains("://")) chosen = "http://" + chosen;
            URI u = URI.create(chosen);
            int port = u.getPort() > 0 ? u.getPort() : 80;
            if (u.getHost() != null && !u.getHost().isEmpty()) {
                return new Proxy(Proxy.Type.HTTP, new InetSocketAddress(u.getHost(), port));
            }
        } catch (Throwable ignored) {
            if (p != null && p.isAlive()) {
                try { p.destroyForcibly(); } catch (Throwable ignored2) {}
            }
        }
        return null;
    }

    private static Proxy resolveEnvHttpProxy() {
        String[] keys = {"HTTPS_PROXY", "https_proxy", "HTTP_PROXY", "http_proxy"};
        for (String k : keys) {
            String v = System.getenv(k);
            if (v == null || v.trim().isEmpty()) continue;
            try {
                String raw = v.trim();
                if (!raw.contains("://")) raw = "http://" + raw;
                URI u = URI.create(raw);
                String scheme = u.getScheme() != null ? u.getScheme().toLowerCase(Locale.ROOT) : "http";
                if (!"http".equals(scheme) && !"https".equals(scheme)) continue;
                int port = u.getPort() > 0 ? u.getPort() : ("https".equals(scheme) ? 443 : 80);
                if (u.getHost() != null && !u.getHost().isEmpty()) {
                    return new Proxy(Proxy.Type.HTTP, new InetSocketAddress(u.getHost(), port));
                }
            } catch (Throwable ignored) {}
        }
        return null;
    }

    private void scheduleConnectNow() {
        if (stopped.get()) return;
        if (pendingReconnect != null) {
            pendingReconnect.cancel(false);
        }
        pendingReconnect = scheduler.schedule(this::connect, 50, TimeUnit.MILLISECONDS);
    }

    private void scheduleReconnectBackoff() {
        if (stopped.get()) return;
        long[] delays = {2, 5, 10, 15, 30};
        long sec = delays[Math.min(retryAttempt, delays.length - 1)];
        retryAttempt++;
        if (pendingReconnect != null) {
            pendingReconnect.cancel(false);
        }
        pendingReconnect = scheduler.schedule(this::connect, sec, TimeUnit.SECONDS);
    }

    private void connect() {
        if (stopped.get()) return;
        Config cfg = runtime.getConfig();
        String wsBase = cfg.workerWsUrl != null ? cfg.workerWsUrl : "";
        if (wsBase.isEmpty() && cfg.workerPublicUrl != null && !cfg.workerPublicUrl.isEmpty()) {
            wsBase = Config.deriveWsUrl(cfg.workerPublicUrl);
        }
        if (wsBase.isEmpty()) {
            runtime.setWorkerConnectionState(false, "no_url", "");
            return;
        }
        String url = wsBase + "/ws/host?room=" + runtime.getRoomSlug() + "&secret=" + runtime.getHostSecret();
        final long myGen = generation;
        runtime.setWorkerConnectionState(false, "connecting", "");
        closeSocketQuietly("reconnect");
        try {
            Listener listener = new Listener(myGen);
            http.newWebSocketBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .buildAsync(URI.create(url), listener)
                .whenComplete((ws, err) -> {
                    if (stopped.get() || myGen != generation) {
                        if (ws != null) {
                            try { ws.sendClose(WebSocket.NORMAL_CLOSURE, "stale"); } catch (Throwable ignored) {}
                        }
                        return;
                    }
                    if (err != null) {
                        String msg = err.getCause() != null ? err.getCause().getMessage() : err.getMessage();
                        runtime.setWorkerConnectionState(false, "connect_failed", msg != null ? msg : "");
                        scheduleReconnectBackoff();
                        return;
                    }
                    SerialWsSender sender = new SerialWsSender(ws, scheduler);
                    listener.attachSender(sender);
                    activeSender = sender;
                    retryAttempt = 0;
                    runtime.setWorkerConnectionState(true, "connected", "");
                    schedulePushPublicState();
                });
        } catch (Throwable err) {
            runtime.setWorkerConnectionState(false, "invalid_url", err.getMessage() != null ? err.getMessage() : "");
            scheduleReconnectBackoff();
        }
    }

    private void schedulePushPublicState() {
        if (stopped.get() || activeSender == null) return;
        if (statePushQueued.compareAndSet(false, true)) {
            try {
                scheduler.execute(this::pushPublicStateNow);
            } catch (Throwable ignored) {
                statePushQueued.set(false);
            }
        }
    }

    private void pushPublicStateNow() {
        statePushQueued.set(false);
        SerialWsSender sender = activeSender;
        if (sender == null || stopped.get()) return;
        try {
            Map<String, Object> msg = MiniJson.obj(
                "type", "host_state",
                "state", runtime.buildPublicStateSnapshot()
            );
            sender.send(MiniJson.stringify(msg));
        } catch (Throwable ignored) {}
    }

    private void sendPing() {
        SerialWsSender sender = activeSender;
        if (sender == null || stopped.get()) return;
        sender.send("{\"type\":\"ping\"}");
    }

    private void closeSocketQuietly(String reason) {
        SerialWsSender sender = activeSender;
        activeSender = null;
        if (sender != null) {
            sender.closeQuietly(reason);
        }
    }

    private void handleIncomingMessage(SerialWsSender sender, String json) {
        try {
            Map<String, Object> msg = MiniJson.parseObject(json);
            String type = MiniJson.str(msg, "type", "");
            String reqId = MiniJson.str(msg, "reqId", "");

            switch (type) {
                case "pong":
                    break;
                case "sync_request":
                    schedulePushPublicState();
                    break;
                case "viewer_browse": {
                    String tableKey = MiniJson.str(msg, "tableKey", "");
                    int folderOrder = MiniJson.num(msg, "folderOrder", -1);
                    int offset = MiniJson.num(msg, "offset", 0);
                    int limit = MiniJson.num(msg, "limit", 60);
                    Map<String, Object> data = runtime.getDb().browseTable(
                        runtime.getConfig(), tableKey, folderOrder, offset, limit
                    );
                    sendRpcReply(sender, reqId, data);
                    break;
                }
                case "viewer_search": {
                    String query = MiniJson.str(msg, "query", "");
                    String tableKey = MiniJson.str(msg, "tableKey", "");
                    int limit = MiniJson.num(msg, "limit", 50);
                    Map<String, Object> data = runtime.getDb().searchCharts(
                        runtime.getConfig(), query, tableKey, limit
                    );
                    sendRpcReply(sender, reqId, data);
                    break;
                }
                case "viewer_request": {
                    String hash = MiniJson.str(msg, "hash", "");
                    String sha256 = MiniJson.str(msg, "sha256", "");
                    String md5 = MiniJson.str(msg, "md5", "");
                    if (sha256.isEmpty()) sha256 = hash;
                    if (md5.isEmpty()) md5 = hash;
                    String tableKey = MiniJson.str(msg, "tableKey", "");
                    String nickname = MiniJson.str(msg, "nickname", "");
                    String note = MiniJson.str(msg, "note", "");
                    String fp = MiniJson.str(msg, "fingerprintHash", "");
                    String ip = MiniJson.str(msg, "ipHash", "");
                    String viewerLang = MiniJson.str(msg, "lang", "");
                    Map<String, Object> result = runtime.submitViewerRequest(
                        sha256, md5, tableKey, nickname, note, fp, ip, viewerLang
                    );
                    sendRpcReply(sender, reqId, result);
                    break;
                }
                case "viewer_withdraw": {
                    String id = MiniJson.str(msg, "id", "");
                    String fp = MiniJson.str(msg, "fingerprintHash", "");
                    String viewerLang = MiniJson.str(msg, "lang", "");
                    Map<String, Object> result = runtime.withdrawViewerRequest(id, fp, viewerLang);
                    sendRpcReply(sender, reqId, result);
                    break;
                }
                default:
                    break;
            }
        } catch (Throwable ignored) {}
    }

    private void sendRpcReply(SerialWsSender sender, String reqId, Map<String, Object> payload) {
        if (sender == null) return;
        try {
            Map<String, Object> msg = MiniJson.obj(
                "type", "rpc_reply",
                "reqId", reqId,
                "payload", payload
            );
            sender.send(MiniJson.stringify(msg));
        } catch (Throwable ignored) {}
    }

    /**
     * Strictly serializes outbound WebSocket.sendText() calls on one socket so Java 11's
     * HttpClient WebSocket never throws IllegalStateException("Send pending").
     */
    private static final class SerialWsSender {
        private final WebSocket ws;
        private final ScheduledExecutorService exec;
        private final ArrayDeque<String> queue = new ArrayDeque<>();
        private boolean inFlight = false;
        private boolean closed = false;
        private CompletableFuture<WebSocket> currentSend;

        SerialWsSender(WebSocket ws, ScheduledExecutorService exec) {
            this.ws = ws;
            this.exec = exec;
        }

        void send(String text) {
            if (text == null) return;
            boolean startPump = false;
            synchronized (this) {
                if (closed) return;
                if (queue.size() >= 128) {
                    queue.pollFirst();
                }
                queue.addLast(text);
                if (!inFlight) {
                    inFlight = true;
                    startPump = true;
                }
            }
            if (startPump) {
                pumpNext();
            }
        }

        private void pumpNext() {
            String next;
            synchronized (this) {
                if (closed || queue.isEmpty()) {
                    inFlight = false;
                    currentSend = null;
                    return;
                }
                next = queue.pollFirst();
            }
            try {
                CompletableFuture<WebSocket> fut = ws.sendText(next, true);
                synchronized (this) {
                    currentSend = fut;
                }
                fut.whenComplete((w, err) -> {
                    if (err != null) {
                        synchronized (this) {
                            closed = true;
                            queue.clear();
                            inFlight = false;
                            currentSend = null;
                        }
                        return;
                    }
                    try {
                        exec.execute(this::pumpNext);
                    } catch (Throwable ignored) {
                        synchronized (this) {
                            inFlight = false;
                            currentSend = null;
                        }
                    }
                });
            } catch (Throwable err) {
                synchronized (this) {
                    closed = true;
                    queue.clear();
                    inFlight = false;
                    currentSend = null;
                }
            }
        }

        void closeQuietly(String reason) {
            CompletableFuture<WebSocket> pending;
            synchronized (this) {
                closed = true;
                queue.clear();
                pending = currentSend;
            }
            if (pending != null) {
                try { pending.orTimeout(250, TimeUnit.MILLISECONDS).join(); } catch (Throwable ignored) {}
            }
            try { ws.sendClose(WebSocket.NORMAL_CLOSURE, reason); } catch (Throwable ignored) {}
        }

        void closeAndSendFinal(String finalPayload, String closeReason) {
            CompletableFuture<WebSocket> pending;
            synchronized (this) {
                closed = true;
                queue.clear();
                pending = currentSend;
            }
            if (pending != null) {
                try { pending.orTimeout(350, TimeUnit.MILLISECONDS).join(); } catch (Throwable ignored) {}
            }
            try {
                if (finalPayload != null) {
                    ws.sendText(finalPayload, true)
                        .orTimeout(800, TimeUnit.MILLISECONDS)
                        .join();
                }
                ws.sendClose(WebSocket.NORMAL_CLOSURE, closeReason)
                    .orTimeout(400, TimeUnit.MILLISECONDS)
                    .join();
            } catch (Throwable ignored) {}
        }
    }

    private final class Listener implements WebSocket.Listener {
        private final long myGen;
        private final StringBuilder rxBuffer = new StringBuilder();
        private volatile SerialWsSender sender;

        Listener(long myGen) {
            this.myGen = myGen;
        }

        void attachSender(SerialWsSender s) {
            this.sender = s;
        }

        @Override
        public void onOpen(WebSocket webSocket) {
            webSocket.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket webSocket, CharSequence data, boolean last) {
            synchronized (rxBuffer) {
                rxBuffer.append(data);
                if (last) {
                    String full = rxBuffer.toString();
                    rxBuffer.setLength(0);
                    final SerialWsSender s = this.sender != null ? this.sender : activeSender;
                    scheduler.execute(() -> handleIncomingMessage(s, full));
                }
            }
            webSocket.request(1);
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public CompletionStage<?> onClose(WebSocket webSocket, int statusCode, String reason) {
            if (!stopped.get() && myGen == generation) {
                activeSender = null;
                runtime.setWorkerConnectionState(false, "disconnected", "");
                scheduleReconnectBackoff();
            }
            return CompletableFuture.completedFuture(null);
        }

        @Override
        public void onError(WebSocket webSocket, Throwable error) {
            if (!stopped.get() && myGen == generation) {
                activeSender = null;
                runtime.setWorkerConnectionState(false, "error", "");
                scheduleReconnectBackoff();
            }
        }
    }
}
