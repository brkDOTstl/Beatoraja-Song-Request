import { SongRequestRoom } from "./roomDo";
import {
  edgeError,
  Lang,
  normalizeLang,
  parseAcceptLanguage,
  renderClosedHtml,
  renderLandingHtml,
  renderViewerHtml,
  resolveRequestLang,
} from "./viewerHtml";

export { SongRequestRoom };

export interface Env {
  ROOMS: DurableObjectNamespace;
}

const VALID_SLUG = /^[a-z0-9]{4,32}$/;

export async function sha256Hex(input: string): Promise<string> {
  const data = new TextEncoder().encode(input);
  const digest = await crypto.subtle.digest("SHA-256", data);
  return Array.from(new Uint8Array(digest))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

function detectExplicitLang(request: Request, url: URL): { lang: Lang; explicit: boolean } {
  const qLang = normalizeLang(url.searchParams.get("lang"));
  if (qLang) return { lang: qLang, explicit: true };
  const hLang = parseAcceptLanguage(request.headers.get("Accept-Language"));
  if (hLang) return { lang: hLang, explicit: true };
  return { lang: "en", explicit: false };
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    const url = new URL(request.url);
    const path = url.pathname;

    if (path === "/" || path === "") {
      const { lang, explicit } = detectExplicitLang(request, url);
      return htmlResp(renderLandingHtml(lang, explicit));
    }

    if (path === "/health") {
      return new Response("ok", { status: 200 });
    }

    // Host WebSocket bridge: /ws/host?room=<slug>&secret=<secret>
    if (path === "/ws/host") {
      const slug = (url.searchParams.get("room") ?? "").trim().toLowerCase();
      if (!VALID_SLUG.test(slug)) {
        return new Response("Invalid room slug", { status: 400 });
      }
      const stub = env.ROOMS.get(env.ROOMS.idFromName(slug));
      return stub.fetch(
        new Request(`https://do/internal/ws-host?${url.searchParams.toString()}`, request),
      );
    }

    // Viewer live WebSocket: /ws/viewer?room=<slug>&lang=<lang>
    if (path === "/ws/viewer") {
      const slug = (url.searchParams.get("room") ?? "").trim().toLowerCase();
      if (!VALID_SLUG.test(slug)) {
        return new Response("Invalid room slug", { status: 400 });
      }
      const stub = env.ROOMS.get(env.ROOMS.idFromName(slug));
      return stub.fetch(
        new Request(`https://do/internal/ws-viewer?${url.searchParams.toString()}`, request),
      );
    }

    // Viewer HTTP entry: /r/<slug>
    const roomMatch = path.match(/^\/r\/([a-zA-Z0-9_-]{4,32})\/?$/);
    if (roomMatch) {
      const { lang, explicit } = detectExplicitLang(request, url);
      const slug = roomMatch[1].toLowerCase();
      if (!VALID_SLUG.test(slug)) {
        return htmlResp(renderClosedHtml("invalid_slug", lang, explicit), 404);
      }
      const stub = env.ROOMS.get(env.ROOMS.idFromName(slug));
      const statusResp = await stub.fetch("https://do/internal/status?includeState=1");
      const status = (await statusResp.json()) as {
        active: boolean;
        closed: boolean;
        hasState: boolean;
        state?: unknown;
      };
      if (status.closed || (!status.active && !status.hasState)) {
        return htmlResp(renderClosedHtml("session_ended", lang, explicit), 410);
      }
      return htmlResp(renderViewerHtml(slug, status.state ?? null, lang));
    }

    // Viewer RPC actions: /api/r/<slug>/(browse|search|request|withdraw)
    const apiMatch = path.match(/^\/api\/r\/([a-zA-Z0-9_-]{4,32})\/(browse|search|request|withdraw)$/);
    if (apiMatch && request.method === "POST") {
      const slug = apiMatch[1].toLowerCase();
      const action = apiMatch[2];
      if (!VALID_SLUG.test(slug)) {
        const lang = resolveRequestLang(request);
        return Response.json({ ok: false, error: edgeError("invalid_room", lang) }, { status: 400 });
      }
      const clientIp =
        request.headers.get("CF-Connecting-IP") ||
        request.headers.get("X-Forwarded-For")?.split(",")[0]?.trim() ||
        "0.0.0.0";
      const ipHash = "ip_" + (await sha256Hex(`${clientIp}|${slug}`)).slice(0, 24);

      const headers = new Headers(request.headers);
      headers.set("X-Edge-Ip-Hash", ipHash);
      const stub = env.ROOMS.get(env.ROOMS.idFromName(slug));
      const qs = url.search ? url.search : "";
      return stub.fetch(
        new Request(`https://do/internal/rpc/${action}${qs}`, {
          method: "POST",
          headers,
          body: request.body,
        }),
      );
    }

    return new Response("Not Found", { status: 404 });
  },
};

function htmlResp(html: string, status = 200): Response {
  return new Response(html, {
    status,
    headers: {
      "Content-Type": "text/html; charset=utf-8",
      "Cache-Control": "no-store",
      Vary: "Accept-Language",
    },
  });
}
