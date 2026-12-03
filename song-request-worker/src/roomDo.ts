import {
  edgeError,
  EdgeErrorCode,
  Lang,
  normalizeLang,
  resolveRequestLang,
} from "./viewerHtml";

interface PendingRpc {
  resolve: (data: unknown) => void;
  reject: (err: Error) => void;
  timer: ReturnType<typeof setTimeout>;
}

interface HostIncomingMsg {
  type: string;
  reqId?: string;
  state?: unknown;
  payload?: unknown;
}

class RpcError extends Error {
  readonly code: EdgeErrorCode;
  constructor(code: EdgeErrorCode) {
    super(code);
    this.code = code;
  }
}

const MAX_HTTP_BODY_CHARS = 16384;
const MAX_WS_FRAME_CHARS = 4096;
const WRITE_RATE_WINDOW_MS = 10_000;
const WRITE_RATE_LIMIT = 20;

export class SongRequestRoom {
  private readonly ctx: DurableObjectState;
  private hostWs: WebSocket | null = null;
  private hostSecret: string | null = null;
  private publicState: unknown | null = null;
  private closed = false;
  private cacheEpoch: string | number = 0;
  private readonly viewers = new Set<WebSocket>();
  private readonly viewerLangs = new Map<WebSocket, Lang>();
  private readonly pendingRpcs = new Map<string, PendingRpc>();
  private readonly rpcCache = new Map<string, string>();
  private readonly writeHits = new Map<string, number[]>();
  private rpcSeq = 0;

  constructor(state: DurableObjectState) {
    this.ctx = state;
  }

  async fetch(request: Request): Promise<Response> {
    const url = new URL(request.url);
    const path = url.pathname;

    if (path === "/internal/status") {
      const includeState = url.searchParams.get("includeState") === "1";
      return jsonResp({
        active: !this.closed && this.hostWs !== null,
        closed: this.closed,
        hasState: this.publicState !== null,
        viewerCount: this.viewers.size,
        state: includeState ? this.publicState : undefined,
      });
    }

    if (path === "/internal/ws-host") {
      return this.handleHostUpgrade(request, url);
    }

    if (path === "/internal/ws-viewer") {
      return this.handleViewerUpgrade(request);
    }

    if (path.startsWith("/internal/rpc/") && request.method === "POST") {
      const action = path.slice("/internal/rpc/".length);
      return this.handleRpcHttp(action, request);
    }

    return new Response("Not Found", { status: 404 });
  }

  private handleHostUpgrade(request: Request, url: URL): Response {
    if (request.headers.get("Upgrade")?.toLowerCase() !== "websocket") {
      return new Response("Expected WebSocket", { status: 426 });
    }
    const secret = (url.searchParams.get("secret") ?? "").trim();
    if (!secret) {
      return new Response("Missing host secret", { status: 401 });
    }
    if (this.closed) {
      return new Response("Room already closed", { status: 410 });
    }
    if (this.hostSecret !== null && this.hostSecret !== secret) {
      return new Response("Forbidden: room secret mismatch", { status: 403 });
    }
    this.hostSecret = secret;

    const pair = new WebSocketPair();
    const client = pair[0];
    const server = pair[1];
    server.accept();

    if (this.hostWs && this.hostWs !== server) {
      try {
        this.hostWs.close(1000, "Replaced by host reconnect");
      } catch {
        // Ignore already closed socket
      }
    }
    this.hostWs = server;

    const handleHostDisconnect = () => {
      if (this.hostWs === server) {
        this.hostWs = null;
        this.rejectAllPending("host_disconnected");
        this.broadcastViewers({ type: "host_offline" });
      }
    };

    server.addEventListener("message", (evt) => {
      this.onHostMessage(server, String(evt.data ?? ""));
    });
    server.addEventListener("close", handleHostDisconnect);
    server.addEventListener("error", handleHostDisconnect);

    return new Response(null, { status: 101, webSocket: client });
  }

  private handleViewerUpgrade(request: Request): Response {
    if (request.headers.get("Upgrade")?.toLowerCase() !== "websocket") {
      return new Response("Expected WebSocket", { status: 426 });
    }
    if (this.closed || (this.hostSecret === null && this.publicState === null)) {
      return new Response("Room inactive or closed", { status: 410 });
    }

    const pair = new WebSocketPair();
    const client = pair[0];
    const server = pair[1];
    server.accept();

    this.viewers.add(server);
    this.viewerLangs.set(server, resolveRequestLang(request));

    if (this.publicState !== null) {
      this.safeSend(server, { type: "state", state: this.publicState });
    }
    const cleanupViewer = () => {
      this.viewers.delete(server);
      this.viewerLangs.delete(server);
    };
    server.addEventListener("message", (evt) => {
      const text = String(evt.data ?? "");
      if (text === "ping") {
        this.safeSend(server, { type: "pong" });
        return;
      }
      this.onViewerWsMessage(server, text);
    });
    server.addEventListener("close", cleanupViewer);
    server.addEventListener("error", cleanupViewer);

    return new Response(null, { status: 101, webSocket: client });
  }

  private async handleRpcHttp(action: string, request: Request): Promise<Response> {
    let lang = resolveRequestLang(request);
    const msgType = this.mapActionType(action);
    if (!msgType) {
      return jsonResp({ ok: false, error: edgeError("unknown_action", lang) }, 404);
    }

    let rawText = "";
    try {
      rawText = await request.text();
    } catch {
      return jsonResp({ ok: false, error: edgeError("invalid_payload", lang) }, 400);
    }
    if (rawText.length > MAX_HTTP_BODY_CHARS) {
      return jsonResp({ ok: false, error: edgeError("invalid_payload", lang) }, 400);
    }

    let parsed: unknown;
    try {
      parsed = JSON.parse(rawText);
    } catch {
      if (this.closed) {
        return jsonResp({ ok: false, error: edgeError("room_closed", lang) }, 410);
      }
      return jsonResp({ ok: false, error: edgeError("invalid_payload", lang) }, 400);
    }
    if (!isPlainObject(parsed)) {
      if (this.closed) {
        return jsonResp({ ok: false, error: edgeError("room_closed", lang) }, 410);
      }
      return jsonResp({ ok: false, error: edgeError("invalid_payload", lang) }, 400);
    }
    const body = parsed;
    lang = resolveRequestLang(request, body.lang);

    if (this.closed) {
      return jsonResp({ ok: false, error: edgeError("room_closed", lang) }, 410);
    }

    const ipHash = request.headers.get("X-Edge-Ip-Hash") ?? "";
    if ((action === "request" || action === "withdraw") && this.isRateLimited(ipHash)) {
      return jsonResp({ ok: false, error: edgeError("rate_limited", lang) }, 429);
    }

    if (!this.hostWs) {
      return jsonResp({ ok: false, error: edgeError("host_offline", lang) }, 503);
    }

    const sanitized = this.sanitizeRpcPayload(action, body, ipHash, lang);
    const cacheKey =
      action === "browse" || action === "search"
        ? `${action}:${JSON.stringify(sanitized)}`
        : null;
    if (cacheKey) {
      const cached = this.rpcCache.get(cacheKey);
      if (cached) {
        return new Response(cached, {
          status: 200,
          headers: {
            "Content-Type": "application/json; charset=utf-8",
            "Cache-Control": "no-store",
            "X-Cache": "HIT",
          },
        });
      }
    }

    try {
      const payload = await this.callHost(msgType, sanitized, 8500);
      const serialized = JSON.stringify(payload);
      if (cacheKey && this.isCacheableResult(payload)) {
        this.putCache(cacheKey, serialized);
      }
      return new Response(serialized, {
        status: 200,
        headers: {
          "Content-Type": "application/json; charset=utf-8",
          "Cache-Control": "no-store",
        },
      });
    } catch (err) {
      const code: EdgeErrorCode = err instanceof RpcError ? err.code : "host_timeout";
      const status = code === "room_closed_game" ? 410 : code === "host_offline" || code === "host_disconnected" ? 503 : 504;
      return jsonResp({ ok: false, error: edgeError(code, lang) }, status);
    }
  }

  private async onViewerWsMessage(ws: WebSocket, raw: string): Promise<void> {
    if (raw.length > MAX_WS_FRAME_CHARS) return;
    let parsed: unknown;
    try {
      parsed = JSON.parse(raw);
    } catch {
      return;
    }
    if (!isPlainObject(parsed)) return;

    const action = typeof parsed.type === "string" ? parsed.type : "";
    if (action === "set_lang") {
      const next = normalizeLang(parsed.lang);
      if (next) this.viewerLangs.set(ws, next);
      return;
    }

    const id = typeof parsed.id === "string" ? parsed.id : "";
    if (!id || (action !== "browse" && action !== "search")) return;

    const body = isPlainObject(parsed.body) ? parsed.body : {};
    const lang =
      normalizeLang(parsed.lang) ??
      normalizeLang(body.lang) ??
      this.viewerLangs.get(ws) ??
      "en";
    this.viewerLangs.set(ws, lang);

    if (this.closed) {
      this.safeSend(ws, {
        type: "rpc_res",
        id,
        data: { ok: false, error: edgeError("room_closed_short", lang) },
      });
      return;
    }

    const sanitized = this.sanitizeRpcPayload(action, body, "", lang);
    const cacheKey = `${action}:${JSON.stringify(sanitized)}`;
    const cached = this.rpcCache.get(cacheKey);
    if (cached) {
      try {
        ws.send(`{"type":"rpc_res","id":${JSON.stringify(id)},"data":${cached}}`);
      } catch {
        this.viewers.delete(ws);
        this.viewerLangs.delete(ws);
      }
      return;
    }
    if (!this.hostWs) {
      this.safeSend(ws, {
        type: "rpc_res",
        id,
        data: { ok: false, error: edgeError("host_reconnecting", lang) },
      });
      return;
    }
    const msgType = action === "browse" ? "viewer_browse" : "viewer_search";
    try {
      const payload = await this.callHost(msgType, sanitized, 8500);
      const serialized = JSON.stringify(payload);
      if (this.isCacheableResult(payload)) {
        this.putCache(cacheKey, serialized);
      }
      try {
        ws.send(`{"type":"rpc_res","id":${JSON.stringify(id)},"data":${serialized}}`);
      } catch {
        this.viewers.delete(ws);
        this.viewerLangs.delete(ws);
      }
    } catch (err) {
      const code: EdgeErrorCode = err instanceof RpcError ? err.code : "host_timeout";
      this.safeSend(ws, {
        type: "rpc_res",
        id,
        data: { ok: false, error: edgeError(code, lang) },
      });
    }
  }

  private sanitizeRpcPayload(
    action: string,
    body: Record<string, unknown>,
    ipHash: string,
    lang: Lang,
  ): Record<string, unknown> {
    if (action === "browse") {
      return {
        tableKey: clampStr(body.tableKey, 128),
        folderOrder: clampInt(body.folderOrder, -1, 10000, -1),
        offset: clampInt(body.offset, 0, 100000, 0),
        limit: clampInt(body.limit, 1, 100, 60),
      };
    }
    if (action === "search") {
      return {
        query: clampStr(body.query, 128),
        tableKey: clampStr(body.tableKey, 128),
        limit: clampInt(body.limit, 1, 100, 50),
      };
    }
    if (action === "request") {
      return {
        hash: clampStr(body.hash, 128),
        sha256: clampStr(body.sha256, 128),
        md5: clampStr(body.md5, 128),
        tableKey: clampStr(body.tableKey, 128),
        nickname: clampStr(body.nickname, 40),
        note: clampStr(body.note, 120),
        fingerprintHash: clampStr(body.fingerprintHash, 128),
        ipHash,
        lang,
      };
    }
    if (action === "withdraw") {
      return {
        id: clampStr(body.id, 128),
        fingerprintHash: clampStr(body.fingerprintHash, 128),
        ipHash,
        lang,
      };
    }
    return {};
  }

  private isRateLimited(ipHash: string): boolean {
    const key = ipHash || "anon";
    const now = Date.now();
    const cutoff = now - WRITE_RATE_WINDOW_MS;
    if (this.writeHits.size > 500) {
      for (const [k, list] of this.writeHits) {
        const fresh = list.filter((ts) => ts > cutoff);
        if (fresh.length === 0) this.writeHits.delete(k);
        else this.writeHits.set(k, fresh);
      }
    }
    const prev = this.writeHits.get(key);
    const fresh = prev ? prev.filter((ts) => ts > cutoff) : [];
    if (fresh.length >= WRITE_RATE_LIMIT) {
      this.writeHits.set(key, fresh);
      return true;
    }
    fresh.push(now);
    this.writeHits.set(key, fresh);
    return false;
  }

  private isCacheableResult(payload: unknown): boolean {
    if (!payload || typeof payload !== "object") return false;
    const p = payload as { r?: unknown[]; items?: unknown[] };
    return Array.isArray(p.r) || Array.isArray(p.items);
  }

  private putCache(key: string, serialized: string): void {
    if (this.rpcCache.size >= 300) {
      const oldest = this.rpcCache.keys().next().value;
      if (oldest) this.rpcCache.delete(oldest);
    }
    this.rpcCache.set(key, serialized);
  }

  private mapActionType(action: string): string | null {
    switch (action) {
      case "browse":
        return "viewer_browse";
      case "search":
        return "viewer_search";
      case "request":
        return "viewer_request";
      case "withdraw":
        return "viewer_withdraw";
      default:
        return null;
    }
  }

  private onHostMessage(server: WebSocket, raw: string): void {
    let msg: HostIncomingMsg;
    try {
      msg = JSON.parse(raw) as HostIncomingMsg;
    } catch {
      return;
    }

    switch (msg.type) {
      case "ping":
        this.safeSend(server, { type: "pong" });
        break;
      case "host_state":
        if (msg.state !== undefined) {
          this.publicState = msg.state;
          const epoch = (msg.state as { cacheEpoch?: string | number })?.cacheEpoch;
          if (epoch !== undefined && epoch !== this.cacheEpoch) {
            this.cacheEpoch = epoch;
            this.rpcCache.clear();
          }
          this.broadcastViewers({ type: "state", state: this.publicState });
        }
        break;
      case "rpc_reply":
        if (msg.reqId) {
          const pending = this.pendingRpcs.get(msg.reqId);
          if (pending) {
            this.pendingRpcs.delete(msg.reqId);
            clearTimeout(pending.timer);
            pending.resolve(msg.payload ?? {});
          }
        }
        break;
      case "close_room":
        this.destroyRoom();
        break;
      default:
        break;
    }
  }

  private callHost(type: string, body: Record<string, unknown>, timeoutMs: number): Promise<unknown> {
    if (!this.hostWs) {
      return Promise.reject(new RpcError("host_offline"));
    }
    const reqId = `r_${++this.rpcSeq}_${Date.now().toString(36)}`;
    return new Promise((resolve, reject) => {
      const timer = setTimeout(() => {
        this.pendingRpcs.delete(reqId);
        reject(new RpcError("host_timeout"));
      }, timeoutMs);

      this.pendingRpcs.set(reqId, { resolve, reject, timer });
      try {
        this.hostWs!.send(JSON.stringify({ ...body, type, reqId }));
      } catch {
        clearTimeout(timer);
        this.pendingRpcs.delete(reqId);
        reject(new RpcError("host_send_failed"));
      }
    });
  }

  private destroyRoom(): void {
    this.closed = true;
    this.publicState = null;
    this.hostSecret = null;
    this.rpcCache.clear();
    this.writeHits.clear();
    this.rejectAllPending("room_closed_game");
    this.broadcastViewers({ type: "room_closed" });
    for (const v of this.viewers) {
      try {
        v.close(1000, "Room closed by host");
      } catch {
        // Ignore
      }
    }
    this.viewers.clear();
    this.viewerLangs.clear();
    if (this.hostWs) {
      try {
        this.hostWs.close(1000, "Room destroyed");
      } catch {
        // Ignore
      }
      this.hostWs = null;
    }
  }

  private rejectAllPending(code: EdgeErrorCode): void {
    for (const [id, p] of this.pendingRpcs.entries()) {
      clearTimeout(p.timer);
      p.reject(new RpcError(code));
      this.pendingRpcs.delete(id);
    }
  }

  private broadcastViewers(payload: unknown): void {
    const encoded = JSON.stringify(payload);
    for (const v of this.viewers) {
      try {
        v.send(encoded);
      } catch {
        this.viewers.delete(v);
        this.viewerLangs.delete(v);
      }
    }
  }

  private safeSend(ws: WebSocket, payload: unknown): void {
    try {
      ws.send(JSON.stringify(payload));
    } catch {
      // Ignore
    }
  }
}

function isPlainObject(val: unknown): val is Record<string, unknown> {
  return typeof val === "object" && val !== null && !Array.isArray(val);
}

function clampStr(val: unknown, maxLen: number): string {
  if (typeof val !== "string") return "";
  return val.length > maxLen ? val.slice(0, maxLen) : val;
}

function clampInt(val: unknown, min: number, max: number, fallback: number): number {
  const n = typeof val === "number" ? val : typeof val === "string" ? Number(val) : Number.NaN;
  if (!Number.isFinite(n)) return fallback;
  const t = Math.trunc(n);
  return Math.max(min, Math.min(max, t));
}

function jsonResp(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: {
      "Content-Type": "application/json; charset=utf-8",
      "Cache-Control": "no-store",
    },
  });
}
