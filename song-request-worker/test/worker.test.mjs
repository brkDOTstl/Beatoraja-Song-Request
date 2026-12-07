import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import vm from "node:vm";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const ts = require("typescript");

const ROOT = path.resolve(import.meta.dirname, "..");
const AGENT_RES = path.resolve(ROOT, "..", "song-request-agent", "resources", "raja", "songreq");

class MockWebSocket {
  constructor() {
    this.peer = null;
    this.accepted = false;
    this.closed = false;
    this.sent = [];
    this.listeners = new Map();
  }
  accept() {
    this.accepted = true;
  }
  addEventListener(type, fn) {
    if (!this.listeners.has(type)) this.listeners.set(type, []);
    this.listeners.get(type).push(fn);
  }
  emit(type, evt = {}) {
    const list = this.listeners.get(type) || [];
    for (const fn of list) fn(evt);
  }
  send(data) {
    if (this.closed) throw new Error("Socket closed");
    this.sent.push(String(data));
    if (this.peer && !this.peer.closed) {
      this.peer.emit("message", { data: String(data) });
    }
  }
  close(code = 1000, reason = "") {
    if (this.closed) return;
    this.closed = true;
    this.emit("close", { code, reason });
  }
}

class MockWebSocketPair {
  constructor() {
    const a = new MockWebSocket();
    const b = new MockWebSocket();
    a.peer = b;
    b.peer = a;
    this[0] = a;
    this[1] = b;
  }
}

function loadWorkerModules() {
  const cache = new Map();

  function loadTs(relPath) {
    const full = path.resolve(ROOT, "src", relPath.endsWith(".ts") ? relPath : `${relPath}.ts`);
    if (cache.has(full)) return cache.get(full).exports;
    const src = fs.readFileSync(full, "utf8");
    const { outputText } = ts.transpileModule(src, {
      compilerOptions: {
        module: ts.ModuleKind.CommonJS,
        target: ts.ScriptTarget.ES2022,
        esModuleInterop: true,
      },
      fileName: full,
    });
    const mod = { exports: {} };
    cache.set(full, mod);

    class WorkerResponse extends Response {
      constructor(body, init = {}) {
        if (init && init.status === 101 && init.webSocket) {
          super(null, { status: 200 });
          this._status101 = 101;
          this.webSocket = init.webSocket;
          return;
        }
        super(body, init);
      }
      get status() {
        return this._status101 ?? super.status;
      }
    }

    const sandbox = {
      module: mod,
      exports: mod.exports,
      require: (spec) => {
        if (spec.startsWith("./")) return loadTs(spec.slice(2));
        throw new Error(`Unexpected require in worker module: ${spec}`);
      },
      WebSocketPair: MockWebSocketPair,
      Response: WorkerResponse,
      Request,
      Headers,
      URL,
      URLSearchParams,
      TextEncoder,
      TextDecoder,
      crypto: globalThis.crypto,
      setTimeout,
      clearTimeout,
      console,
    };
    vm.runInNewContext(outputText, sandbox, { filename: full });
    return mod.exports;
  }

  const viewerHtml = loadTs("viewerHtml.ts");
  const roomDo = loadTs("roomDo.ts");
  const indexMod = loadTs("index.ts");
  return { viewerHtml, roomDo, indexMod };
}

function extractHtmlIdsAndScripts(html) {
  const ids = new Set();
  for (const m of html.matchAll(/\bid\s*=\s*"([^"]+)"/g)) {
    ids.add(m[1]);
  }
  const scripts = [...html.matchAll(/<script>([\s\S]*?)<\/script>/g)].map((m) => m[1]);
  return { ids, scripts };
}

function assertNoExternalCdns(html, label) {
  assert.ok(!/<script[^>]+src\s*=\s*["']https?:\/\//i.test(html), `${label} must not load external scripts`);
  assert.ok(!/<link[^>]+href\s*=\s*["']https?:\/\//i.test(html), `${label} must not load external stylesheets`);
}

test("Agent overlay.html & admin.html scripts parse cleanly, match DOM IDs, and support ja/en/zh", () => {
  for (const fname of ["overlay.html", "admin.html"]) {
    const html = fs.readFileSync(path.join(AGENT_RES, fname), "utf8");
    assertNoExternalCdns(html, fname);
    const { ids, scripts } = extractHtmlIdsAndScripts(html);
    assert.ok(scripts.length > 0, `${fname} missing script`);
    for (const code of scripts) {
      new vm.Script(code, { filename: fname });
      for (const m of code.matchAll(/getElementById\('([^']+)'\)/g)) {
        assert.ok(ids.has(m[1]), `${fname} references missing element #${m[1]}`);
      }
    }
    assert.ok(/\bja\s*:\s*\{/.test(html), `${fname} missing Japanese i18n dictionary`);
    assert.ok(/\ben\s*:\s*\{/.test(html), `${fname} missing English i18n dictionary`);
    assert.ok(/\bzh\s*:\s*\{/.test(html), `${fname} missing Chinese i18n dictionary`);
  }
});

test("Worker viewerHtml templates render cleanly in ja/en/zh, escape XSS, and pass JS/DOM checks", () => {
  const { viewerHtml } = loadWorkerModules();
  const { renderLandingHtml, renderClosedHtml, renderViewerHtml } = viewerHtml;

  for (const lang of ["ja", "en", "zh"]) {
    const expectedHtmlLang = lang === "zh" ? "zh-CN" : lang;

    // 1. Landing template
    const landing = renderLandingHtml(lang, true);
    assertNoExternalCdns(landing, `landing(${lang})`);
    assert.ok(landing.includes(`<html lang="${expectedHtmlLang}">`));
    assert.ok(landing.includes('id="lang-switch"'));
    assert.ok(landing.includes("raja_viewer_lang"));
    const lParsed = extractHtmlIdsAndScripts(landing);
    assert.equal(lParsed.scripts.length, 1);
    new vm.Script(lParsed.scripts[0], { filename: `landing-${lang}.js` });
    for (const m of lParsed.scripts[0].matchAll(/getElementById\('([^']+)'\)/g)) {
      assert.ok(lParsed.ids.has(m[1]), `landing(${lang}) references missing element #${m[1]}`);
    }

    // 2. Closed template (known key + XSS custom reason)
    const closed = renderClosedHtml("session_ended", lang, true);
    assertNoExternalCdns(closed, `closed(${lang})`);
    assert.ok(closed.includes(`<html lang="${expectedHtmlLang}">`));
    assert.ok(closed.includes('id="lang-switch"'));
    const cParsed = extractHtmlIdsAndScripts(closed);
    assert.equal(cParsed.scripts.length, 1);
    new vm.Script(cParsed.scripts[0], { filename: `closed-${lang}.js` });
    for (const m of cParsed.scripts[0].matchAll(/getElementById\('([^']+)'\)/g)) {
      assert.ok(cParsed.ids.has(m[1]), `closed(${lang}) references missing element #${m[1]}`);
    }

    const xssClosed = renderClosedHtml('<script>alert("xss")</script>', lang, true);
    assert.ok(!xssClosed.includes('<script>alert("xss")</script>'), "Closed HTML must escape raw <script>");
    assert.ok(xssClosed.includes("&lt;script&gt;alert(&quot;xss&quot;)&lt;/script&gt;"));

    // 3. Main Viewer App template
    const viewer = renderViewerHtml("k8m3x9p2qn", { roomName: "</script><img onerror=1>" }, lang);
    assertNoExternalCdns(viewer, `viewer(${lang})`);
    assert.ok(viewer.includes(`<html lang="${expectedHtmlLang}">`));
    assert.ok(!viewer.includes("</script><img onerror=1>"), "Viewer INIT_STATE must escape </script>");
    assert.ok(viewer.includes('id="shelf-thumb"'), "Viewer must keep pointer-draggable #shelf-thumb");
    assert.ok(viewer.includes('id="shelf-track"'), "Viewer must keep #shelf-track scrubber");
    assert.ok(viewer.includes('id="lang-switch"'), "Viewer must include JA|EN|中 language switcher");
    assert.ok(viewer.includes("raja_viewer_lang"), "Viewer must persist language in raja_viewer_lang");
    assert.ok(viewer.includes('id="nick-modal"'), "Viewer must include #nick-modal");
    assert.ok(viewer.includes('id="nick-modal-input"'), "Viewer must include #nick-modal-input");
    assert.ok(viewer.includes('id="nick-modal-save"'), "Viewer must include #nick-modal-save");
    assert.ok(viewer.includes('id="nick-modal-skip"'), "Viewer must include #nick-modal-skip");
    assert.ok(viewer.includes('id="btn-nick-topbar"'), "Viewer must include #btn-nick-topbar");
    assert.ok(viewer.includes('id="btn-nick-mob"'), "Viewer must include #btn-nick-mob");
    assert.ok(viewer.includes('id="req-modal-edit-nick"'), "Viewer must include #req-modal-edit-nick");
    assert.ok(viewer.includes("readCookie"), "Viewer must include readCookie helper");
    assert.ok(viewer.includes("writeCookie"), "Viewer must include writeCookie helper");
    assert.ok(viewer.includes("raja_viewer_nick"), "Viewer must persist nickname in raja_viewer_nick cookie");
    assert.ok(viewer.includes("raja_nick_confirmed_v1"), "Viewer must track raja_nick_confirmed_v1");
    assert.ok(viewer.includes("raja_nick_skipped"), "Viewer must track raja_nick_skipped in sessionStorage");
    const vParsed = extractHtmlIdsAndScripts(viewer);
    assert.equal(vParsed.scripts.length, 1, "Expected 1 script block in viewerHtml");
    new vm.Script(vParsed.scripts[0], { filename: `viewer-${lang}.js` });
    for (const m of vParsed.scripts[0].matchAll(/getElementById\('([^']+)'\)/g)) {
      assert.ok(vParsed.ids.has(m[1]), `viewer(${lang}) references missing element #${m[1]}`);
    }
  }

  // Verify authentic Japanese / English / Chinese BMS terminology & audit fixes
  const viewerJa = renderViewerHtml("k8m3x9p2qn", null, "ja");
  for (const term of ["未プレイ", "地雷", "ソフラン", "厳判定", "NO PLAY", "Mine", "Soflan", "Strict", "未游玩"]) {
    assert.ok(viewerJa.includes(term), `viewerHtml missing BMS term: ${term}`);
  }
  assert.ok(viewerJa.includes("lang: currentLang"), "Viewer request/withdraw must send active lang");
  assert.ok(viewerJa.includes("tableKey: ''"), "Topbar global search must pass empty tableKey");
  assert.ok(viewerJa.includes("fmtCountdown"), "Viewer must format >60min countdowns as h:mm:ss");
  assert.ok(!viewerJa.includes("item.requesterName === guestName"), "getMyQueueCount must not collide by nickname");

  // Verify 100% key & type parity across ja/en/zh I18N dictionaries + fmtCountdown behavior
  const vScript = extractHtmlIdsAndScripts(viewerJa).scripts[0];
  const i18nMatch = vScript.match(/const I18N = (\{[\s\S]*?\n\});\n\nfunction normLang/);
  assert.ok(i18nMatch, "Could not locate I18N dictionary in viewerHtml script");
  const fmtMatch = vScript.match(/function fmtCountdown\(sec\) \{[\s\S]*?\n\}/);
  assert.ok(fmtMatch, "Could not locate fmtCountdown in viewerHtml script");
  const sandbox = {};
  vm.runInNewContext(`this.I18N = ${i18nMatch[1]}; ${fmtMatch[0]}; this.fmtCountdown = fmtCountdown;`, sandbox);
  const jaKeys = Object.keys(sandbox.I18N.ja).sort();
  const enKeys = Object.keys(sandbox.I18N.en).sort();
  const zhKeys = Object.keys(sandbox.I18N.zh).sort();
  assert.deepEqual(jaKeys, enKeys, "ja and en I18N keys must match");
  assert.deepEqual(zhKeys, enKeys, "zh and en I18N keys must match");
  for (const k of enKeys) {
    assert.equal(typeof sandbox.I18N.ja[k], typeof sandbox.I18N.en[k], `I18N key ${k} type mismatch (ja vs en)`);
    assert.equal(typeof sandbox.I18N.zh[k], typeof sandbox.I18N.en[k], `I18N key ${k} type mismatch (zh vs en)`);
  }
  assert.equal(sandbox.fmtCountdown(95), "01:35");
  assert.equal(sandbox.fmtCountdown(5400), "1:30:00");

  // Verify nickname cookie + localStorage persistence helpers in isolated VM
  const nickBlockMatch = vScript.match(/const NICK_LS_KEY = [\s\S]*?function initNicknameState\(\) \{[\s\S]*?\n\}/);
  assert.ok(nickBlockMatch, "Could not locate nickname persistence helpers in viewerHtml script");
  const runNickHarness = ({ lsInit = {}, cookieInit = "", protocol = "https:" }) => {
    const store = new Map(Object.entries(lsInit));
    const cookieWrites = [];
    const jar = new Map();
    if (cookieInit) {
      for (const seg of cookieInit.split(";")) {
        const idx = seg.indexOf("=");
        if (idx > 0) jar.set(seg.slice(0, idx).trim(), seg.slice(idx + 1).trim());
      }
    }
    const doc = {
      get cookie() {
        return Array.from(jar.entries())
          .map(([k, v]) => `${k}=${v}`)
          .join("; ");
      },
      set cookie(val) {
        cookieWrites.push(val);
        const first = String(val).split(";")[0];
        const idx = first.indexOf("=");
        if (idx > 0) jar.set(first.slice(0, idx).trim(), first.slice(idx + 1).trim());
      },
    };
    const ctx = {
      document: doc,
      location: { protocol },
      localStorage: {
        getItem: (k) => (store.has(k) ? store.get(k) : null),
        setItem: (k, v) => store.set(k, String(v)),
      },
      sessionStorage: { getItem: () => null, setItem: () => {} },
      dict: () => ({ defaultNickPrefix: "Guest_" }),
      crypto: globalThis.crypto,
    };
    vm.runInNewContext(
      `${nickBlockMatch[0]}; this.readCookie = readCookie; this.writeCookie = writeCookie; this.isAutoDefaultNick = isAutoDefaultNick; this.initNicknameState = initNicknameState;`,
      ctx,
    );
    return { ctx, store, cookieWrites, doc };
  };

  // Fresh visit -> unconfirmed auto-generated guest name, no cookie written yet
  const fresh = runNickHarness({});
  const freshRes = fresh.ctx.initNicknameState();
  assert.equal(freshRes.confirmed, false);
  assert.ok(fresh.ctx.isAutoDefaultNick(freshRes.name), `Expected auto-generated name, got ${freshRes.name}`);
  assert.equal(fresh.cookieWrites.length, 0);
  assert.equal(fresh.store.get("raja_nick_confirmed_v1"), undefined);

  // Cookie write/read roundtrip (ASCII + Unicode + Secure flag on https vs http)
  fresh.ctx.writeCookie("raja_viewer_nick", "TestDJ_JP", 31536000);
  assert.ok(fresh.doc.cookie.includes("raja_viewer_nick=TestDJ_JP"));
  assert.ok(fresh.cookieWrites[0].includes("max-age=31536000"));
  assert.ok(fresh.cookieWrites[0].includes("SameSite=Lax"));
  assert.ok(fresh.cookieWrites[0].includes("; Secure"));
  assert.equal(fresh.ctx.readCookie("raja_viewer_nick"), "TestDJ_JP");

  const httpRun = runNickHarness({ protocol: "http:" });
  httpRun.ctx.writeCookie("raja_viewer_nick", "音乐玩家_01", 31536000);
  assert.ok(!httpRun.cookieWrites[0].includes("; Secure"));
  assert.equal(httpRun.ctx.readCookie("raja_viewer_nick"), "音乐玩家_01");

  // Cookie-only recovery (localStorage cleared) -> restores name & heals localStorage
  const cookieOnly = runNickHarness({ cookieInit: "raja_viewer_nick=TestDJ_JP" });
  const cookieRes = cookieOnly.ctx.initNicknameState();
  assert.equal(cookieRes.name, "TestDJ_JP");
  assert.equal(cookieRes.confirmed, true);
  assert.equal(cookieOnly.store.get("raja_nick_v1"), "TestDJ_JP");
  assert.equal(cookieOnly.store.get("raja_nick_confirmed_v1"), "1");

  // localStorage-only legacy custom nick (cookie cleared) -> restores name & heals cookie
  const lsOnly = runNickHarness({ lsInit: { raja_nick_v1: "LegacyPlayer" } });
  const lsRes = lsOnly.ctx.initNicknameState();
  assert.equal(lsRes.name, "LegacyPlayer");
  assert.equal(lsRes.confirmed, true);
  assert.equal(lsOnly.store.get("raja_nick_confirmed_v1"), "1");
  assert.ok(lsOnly.doc.cookie.includes("raja_viewer_nick=LegacyPlayer"));

  // Auto-generated default pattern check across all locales
  for (const auto of ["观众_1234", "访客_0000", "ゲスト_9999", "Guest_5678"]) {
    assert.equal(fresh.ctx.isAutoDefaultNick(auto), true, `Should match auto nick: ${auto}`);
  }
  for (const custom of ["TestDJ_JP", "Guest_12345", "DJ_A", "音乐玩家"]) {
    assert.equal(fresh.ctx.isAutoDefaultNick(custom), false, `Should not match custom nick: ${custom}`);
  }
});

test("Accept-Language parsing and request language resolution priority work accurately", () => {
  const { viewerHtml } = loadWorkerModules();
  const { parseAcceptLanguage, resolveRequestLang } = viewerHtml;

  assert.equal(parseAcceptLanguage("ja-JP,ja;q=0.9,en-US;q=0.8,en;q=0.7"), "ja");
  assert.equal(parseAcceptLanguage("en-US,en;q=0.9,ja;q=0.8"), "en");
  assert.equal(parseAcceptLanguage("zh-CN,zh;q=0.9,en;q=0.8"), "zh");
  assert.equal(parseAcceptLanguage("fr-FR,fr;q=0.9,ja;q=0.6"), "ja");
  assert.equal(parseAcceptLanguage("de-DE,fr;q=0.8"), null);
  assert.equal(parseAcceptLanguage("ja;q=0,zh-CN;q=0.5"), "zh");
  assert.equal(parseAcceptLanguage(null), null);

  const reqJaHeader = new Request("https://req.example.com/", {
    headers: { "Accept-Language": "ja-JP,ja;q=0.9" },
  });
  assert.equal(resolveRequestLang(reqJaHeader), "ja");

  const reqQueryOverridesHeader = new Request("https://req.example.com/?lang=ja", {
    headers: { "Accept-Language": "zh-CN,zh;q=0.9" },
  });
  assert.equal(resolveRequestLang(reqQueryOverridesHeader), "ja");
  assert.equal(resolveRequestLang(reqQueryOverridesHeader, "en"), "en");

  const reqFallback = new Request("https://req.example.com/", {
    headers: { "Accept-Language": "ko-KR,ko;q=0.9" },
  });
  assert.equal(resolveRequestLang(reqFallback), "en");
});

test("Edge router serves localized Landing, Closed, Viewer, and API error responses via Accept-Language & ?lang", async () => {
  const { indexMod } = loadWorkerModules();
  const worker = indexMod.default;

  let mockStatus = { active: false, closed: true, hasState: false };
  const mockEnv = {
    ROOMS: {
      idFromName: (name) => name,
      get: () => ({
        fetch: async (req) => {
          const u = new URL(typeof req === "string" ? req : req.url);
          if (u.pathname === "/internal/status") {
            return Response.json(mockStatus);
          }
          return new Response("ok");
        },
      }),
    },
  };

  // Landing SSR via Accept-Language
  const landingJa = await worker.fetch(
    new Request("https://req.example.com/", { headers: { "Accept-Language": "ja-JP,ja;q=0.9" } }),
    mockEnv,
  );
  assert.equal(landingJa.status, 200);
  assert.equal(landingJa.headers.get("Vary"), "Accept-Language");
  const landingJaHtml = await landingJa.text();
  assert.ok(landingJaHtml.includes('<html lang="ja">'));
  assert.ok(landingJaHtml.includes("Beatoraja リモートリクエスト"));

  const landingEn = await worker.fetch(
    new Request("https://req.example.com/", { headers: { "Accept-Language": "en-US,en;q=0.9" } }),
    mockEnv,
  );
  assert.ok((await landingEn.text()).includes('<html lang="en">'));

  const landingZh = await worker.fetch(
    new Request("https://req.example.com/?lang=zh", { headers: { "Accept-Language": "en-US" } }),
    mockEnv,
  );
  assert.ok((await landingZh.text()).includes('<html lang="zh-CN">'));

  // Closed room SSR via Accept-Language
  const closedJa = await worker.fetch(
    new Request("https://req.example.com/r/k8m3x9p2qn", { headers: { "Accept-Language": "ja" } }),
    mockEnv,
  );
  assert.equal(closedJa.status, 410);
  const closedJaHtml = await closedJa.text();
  assert.ok(closedJaHtml.includes('<html lang="ja">'));
  assert.ok(closedJaHtml.includes("このリクエストリンクは無効です"));

  // Invalid slug on /r/ and /api/r/
  const badRoomJa = await worker.fetch(
    new Request("https://req.example.com/r/bad_slug", { headers: { "Accept-Language": "ja" } }),
    mockEnv,
  );
  assert.equal(badRoomJa.status, 404);
  assert.ok((await badRoomJa.text()).includes("ルームIDの形式が正しくありません"));

  const badApiJa = await worker.fetch(
    new Request("https://req.example.com/api/r/bad_slug/request", {
      method: "POST",
      headers: { "Accept-Language": "ja", "Content-Type": "application/json" },
      body: "{}",
    }),
    mockEnv,
  );
  assert.equal(badApiJa.status, 400);
  const badApiJson = await badApiJa.json();
  assert.equal(badApiJson.ok, false);
  assert.ok(badApiJson.error.includes("無効なルームID"));

  // Active room serves Viewer HTML
  mockStatus = { active: true, closed: false, hasState: true, state: { roomName: "Test" } };
  const activeJa = await worker.fetch(
    new Request("https://req.example.com/r/k8m3x9p2qn", { headers: { "Accept-Language": "ja" } }),
    mockEnv,
  );
  assert.equal(activeJa.status, 200);
  assert.ok((await activeJa.text()).includes('<html lang="ja">'));
});

test("SongRequestRoom forwards lang on RPCs, blocks cache poisoning, localizes edge errors, and handles host error+close", async () => {
  const { roomDo } = loadWorkerModules();
  const { SongRequestRoom } = roomDo;

  const room = new SongRequestRoom({});

  // 1. Offline host returns localized 503 using body.lang / Accept-Language
  const offlineJa = await room.fetch(
    new Request("https://do/internal/rpc/request", {
      method: "POST",
      headers: { "Content-Type": "application/json", "Accept-Language": "en-US", "X-Edge-Ip-Hash": "ip_1" },
      body: JSON.stringify({ hash: "deadbeef", lang: "ja" }),
    }),
  );
  assert.equal(offlineJa.status, 503);
  const offlineJaJson = await offlineJa.json();
  assert.equal(offlineJaJson.ok, false);
  assert.ok(offlineJaJson.error.includes("オフライン"));

  // 2. Invalid payloads (array / malformed JSON / oversized) return localized 400
  const badArr = await room.fetch(
    new Request("https://do/internal/rpc/request", {
      method: "POST",
      headers: { "Content-Type": "application/json", "Accept-Language": "ja" },
      body: "[]",
    }),
  );
  assert.equal(badArr.status, 400);
  assert.ok((await badArr.json()).error.includes("リクエストの形式"));

  const oversized = await room.fetch(
    new Request("https://do/internal/rpc/request", {
      method: "POST",
      headers: { "Content-Type": "application/json", "Accept-Language": "en" },
      body: JSON.stringify({ note: "x".repeat(20000) }),
    }),
  );
  assert.equal(oversized.status, 400);
  assert.equal((await oversized.json()).error, "Invalid request payload");

  // 3. Connect host WS and viewer WS
  const hostUpgrade = await room.fetch(
    new Request("https://do/internal/ws-host?room=testroom&secret=sec123", {
      headers: { Upgrade: "websocket" },
    }),
  );
  assert.equal(hostUpgrade.status, 101);
  const hostClient = hostUpgrade.webSocket;

  const viewerUpgrade = await room.fetch(
    new Request("https://do/internal/ws-viewer?room=testroom&lang=ja", {
      headers: { Upgrade: "websocket" },
    }),
  );
  assert.equal(viewerUpgrade.status, 101);
  const viewerClient = viewerUpgrade.webSocket;

  const receivedHostMsgs = [];
  hostClient.addEventListener("message", (evt) => {
    const msg = JSON.parse(evt.data);
    receivedHostMsgs.push(msg);
    if (msg.type === "viewer_request" || msg.type === "viewer_withdraw") {
      hostClient.send(JSON.stringify({ type: "rpc_reply", reqId: msg.reqId, payload: { ok: true, echoLang: msg.lang } }));
    } else if (msg.type === "viewer_browse") {
      hostClient.send(JSON.stringify({ type: "rpc_reply", reqId: msg.reqId, payload: { r: [["h1", "Song"]], t: 1 } }));
    }
  });

  // 4. Forward lang & ipHash and strip unknown fields on request & withdraw
  const reqResp = await room.fetch(
    new Request("https://do/internal/rpc/request", {
      method: "POST",
      headers: { "Content-Type": "application/json", "X-Edge-Ip-Hash": "ip_abc" },
      body: JSON.stringify({ hash: "h1", nickname: "Taro", note: "go!", fingerprintHash: "fp1", lang: "ja", junk: "drop" }),
    }),
  );
  assert.equal(reqResp.status, 200);
  assert.deepEqual(await reqResp.json(), { ok: true, echoLang: "ja" });
  const lastReq = receivedHostMsgs.at(-1);
  assert.equal(lastReq.type, "viewer_request");
  assert.equal(lastReq.lang, "ja");
  assert.equal(lastReq.ipHash, "ip_abc");
  assert.equal(lastReq.junk, undefined);

  const wdResp = await room.fetch(
    new Request("https://do/internal/rpc/withdraw", {
      method: "POST",
      headers: { "Content-Type": "application/json", "X-Edge-Ip-Hash": "ip_abc" },
      body: JSON.stringify({ id: "q1", fingerprintHash: "fp1", lang: "zh" }),
    }),
  );
  assert.equal(wdResp.status, 200);
  assert.deepEqual(await wdResp.json(), { ok: true, echoLang: "zh" });

  // 5. Cache key poisoning prevented (extra random fields still hit cache)
  const b1 = await room.fetch(
    new Request("https://do/internal/rpc/browse", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ tableKey: "__all__", folderOrder: -1, offset: 0, limit: 60, rand: 1 }),
    }),
  );
  assert.equal(b1.headers.get("X-Cache"), null);
  const b2 = await room.fetch(
    new Request("https://do/internal/rpc/browse", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ tableKey: "__all__", folderOrder: -1, offset: 0, limit: 60, rand: 2, lang: "ja" }),
    }),
  );
  assert.equal(b2.headers.get("X-Cache"), "HIT");

  // 6. Rate limiting returns localized 429
  for (let i = 0; i < 18; i++) {
    const r = await room.fetch(
      new Request("https://do/internal/rpc/withdraw", {
        method: "POST",
        headers: { "Content-Type": "application/json", "X-Edge-Ip-Hash": "ip_abc" },
        body: JSON.stringify({ id: `q${i}`, fingerprintHash: "fp1", lang: "ja" }),
      }),
    );
    assert.equal(r.status, 200);
  }
  const limited = await room.fetch(
    new Request("https://do/internal/rpc/request", {
      method: "POST",
      headers: { "Content-Type": "application/json", "X-Edge-Ip-Hash": "ip_abc" },
      body: JSON.stringify({ hash: "h1", lang: "ja" }),
    }),
  );
  assert.equal(limited.status, 429);
  assert.ok((await limited.json()).error.includes("リクエストが集中"));

  // 7. Host WS error followed by close properly broadcasts host_offline & rejects in-flight pending RPC
  const viewerMsgs = [];
  viewerClient.addEventListener("message", (evt) => viewerMsgs.push(JSON.parse(evt.data)));
  hostClient.addEventListener("message", (evt) => {
    const msg = JSON.parse(evt.data);
    if (msg.type === "viewer_search") {
      // Trigger error then close while RPC is genuinely in-flight in pendingRpcs
      hostClient.peer.emit("error", {});
      hostClient.peer.close(1011, "drop");
    }
  });
  const droppedResp = await room.fetch(
    new Request("https://do/internal/rpc/search", {
      method: "POST",
      headers: { "Content-Type": "application/json", "Accept-Language": "ja" },
      body: JSON.stringify({ query: "freedom", tableKey: "", limit: 50 }),
    }),
  );
  assert.equal(droppedResp.status, 503);
  assert.ok((await droppedResp.json()).error.includes("切断"));
  assert.ok(viewerMsgs.some((m) => m.type === "host_offline"));

  // 8. Reconnect host and close_room -> localized 410
  const hostUpgrade2 = await room.fetch(
    new Request("https://do/internal/ws-host?room=testroom&secret=sec123", {
      headers: { Upgrade: "websocket" },
    }),
  );
  hostUpgrade2.webSocket.send(JSON.stringify({ type: "close_room" }));
  const afterClose = await room.fetch(
    new Request("https://do/internal/rpc/request", {
      method: "POST",
      headers: { "Content-Type": "application/json", "X-Edge-Ip-Hash": "ip_other" },
      body: JSON.stringify({ hash: "h1", lang: "en" }),
    }),
  );
  assert.equal(afterClose.status, 410);
  assert.ok((await afterClose.json()).error.includes("Stream ended"));
});

test("Edge router, DO security guards, and open-source wrangler.toml defaults remain intact", () => {
  const indexTs = fs.readFileSync(path.join(ROOT, "src", "index.ts"), "utf8");
  const roomTs = fs.readFileSync(path.join(ROOT, "src", "roomDo.ts"), "utf8");
  const wranglerToml = fs.readFileSync(path.join(ROOT, "wrangler.toml"), "utf8");

  assert.ok(indexTs.includes('"/ws/host"'));
  assert.ok(indexTs.includes('"/ws/viewer"'));
  assert.ok(indexTs.includes("X-Edge-Ip-Hash"));
  assert.ok(indexTs.includes("CF-Connecting-IP"));
  assert.ok(roomTs.includes("hostSecret !== secret"));
  assert.ok(roomTs.includes('case "close_room":'));
  assert.ok(roomTs.includes("room_closed"));
  assert.ok(/^\s*workers_dev\s*=\s*true\b/m.test(wranglerToml), "wrangler.toml must default to workers_dev = true for self-hosting");
  assert.ok(!/^\s*routes\s*=/m.test(wranglerToml), "wrangler.toml must not hardcode active custom domain routes");
});
