# Beatoraja-Song-Request

[日本語](./README.md) | **English**

Standalone remote song request MOD (JavaAgent `songrequest.jar`) and serverless Cloudflare Worker relay (`song-request-worker`) for **beatoraja / LR2oraja / Endless Dream**.

Add a single `-javaagent:mod/songreq/songrequest.jar` flag to your launch command to enable a dynamic `[REQUEST]` in-game folder, a fullscreen-compatible in-game host menu, a PC/mobile Web Host Console, a transparent OBS overlay, and a mobile-first viewer web app.

By default, the MOD connects to the public relay (`https://req.otogame-lab.com`) with zero VPS or port forwarding required. You can also self-host the relay for free on your own Cloudflare account.

Full **日本語 / English / 简体中文** multilingual support is built in across the In-Game Menu, Web Host Console, OBS Overlay, Public Viewer Web App, and rule rejection messages.

---

## Key Features

### Dynamic `[REQUEST]` In-Game Folder
- Injects a live `[REQUEST]` folder directly into the beatoraja song select screen (customizable via `folderName`).
- Backed by a custom unsortable `CommandBar` subclass (`isSortable = false`) so requested charts **always remain strictly in request order**, regardless of your active in-game sort mode (title, level, clear lamp, last played, etc.).
- Automatically removes finished charts from the queue (or keep them until cleared via `removeOnlyOnClear: true`).
- Captures all **11 beatoraja Clear Lamps** (`NO PLAY`, `FAILED`, `ASSIST EASY`, `L-ASSIST`, `EASY CLEAR`, `NORMAL CLEAR`, `HARD CLEAR`, `EX-HARD`, `FULL COMBO`, `PERFECT`, `MAX`) along with BP / EXSCORE updates and pushes them live to OBS and viewers.

### Fullscreen In-Game Host Menu (`HOME` Key)
- Press `HOME` anytime in-game to toggle the host console (chosen to avoid conflicts with Stock beatoraja `F1`–`F12` and Endless Dream `F5` / `INSERT`).
- Automatically unlocks the OS mouse cursor in fullscreen and suppresses click/key leakage into the game while open.
- **Endless Dream**: Native **Dear ImGui** window integrated directly inside `ImGuiRenderer`, with automatic CJK system font discovery (`YuGothM`, `Meiryo`, `MS Gothic`, `BIZ UDGothic`, `Microsoft YaHei`, `PingFang`, `Noto Sans CJK`).
- **Stock beatoraja / LR2oraja**: Interactive **LibGDX** fallback overlay (`ESC` or toggle hotkey to close).
- Live hotkey rebinding inside the menu (with built-in conflict hints for `F1`–`F12` / `INSERT`), or edit `inGameMenuKey` offline in `mod/songreq/songreq-config.json` (set `"NONE"` to disable).
- Instant `JA / EN / 中` language switcher in the header.

### RajaLauncher Plugin UI Integration (`META-INF/rajalauncher-plugin.json`)
- `songrequest.jar` embeds its own self-contained Fluent management UI (`META-INF/launcher-ui/*`) declared via `META-INF/rajalauncher-plugin.json`.
- When you place and enable `songrequest.jar` inside [**RajaLauncher**](https://github.com/brkDOTstl/RajaLauncher) (`v1.1.0+`), the launcher dynamically mounts the Song Request tab (QR codes, OBS overlay tuning, queue/history, difficulty table filters, and rules/blacklist) in the sidebar with both offline editing and live in-game control—requiring zero hardcoded MOD UI in the launcher itself.

### Web Host Console (`/admin` & LAN Mobile Access)
- Passwordless local access at `http://127.0.0.1:2626/admin`.
- Protected LAN access from any smartphone or tablet on the same network at `http://<LAN-IP>:2626/admin` using an auto-generated 4-digit `lanPin` (viewable in the in-game menu `HOME`, local `/admin`, or `mod/songreq/songreq-config.json`).
- Full stream control:
  - **Queue management**: Pin to top, remove, clear all, ban/unban requesters, and rotate the active room link on demand.
  - **Automatic intake closing**: Timed countdown timer (extend/stop anytime) and per-session song cap (`sessionRequestLimit`) that closes intake automatically once reached.
  - **Difficulty table filtering**: Reads local `.bmt` difficulty tables (both plain JSON and GZIP-compressed) with per-table enable toggles, level range bounds, and `allowOutsideTables`.
  - **Chart & anti-spam rules**: Key modes (`5K` / `7K` / `9K` / `10K` / `14K` / `24K` / `48K`), level bounds, note count bounds, max BPM, max song length, LN / Mine / Soflan policies (`allow` / `only` / `ban`), song keyword blacklist, queue cap, per-user cap, cooldowns, duplicate cooldowns, and a built-in rule tester.
  - **Live OBS HUD tuning**: Adjust theme, layout mode, resolution preset, QR size, scale, opacity, and visible queue length in real time.

### OBS Transparent Broadcast Overlay (`/overlay`)
- Add a Browser Source pointing to `http://127.0.0.1:2626/overlay` (transparent background out of the box, zero external CDN requests, live SSE updates).
- Tight-border high-scannability QR code (`quietZone=1`) maximizing pixel area for reliable phone scanning even in small screen regions.
- **3 Visual Themes**: `v1` (Obsidian Glass), `v2` (Broadcast Stroke — borderless floating cards), `v3` (Gallery Light).
- **3 Layout Modes**: `all` (QR + Queue + Last Result), `queue` (Queue only), `qr` (QR card only).
- **3 Resolution Presets**: `compact` (340px), `720p` (480px), `1080p` (660px).
- Live countdown / remaining cap pills and Clear Lamp animations (flashing gold EX-HARD, prism animation for FULL COMBO / PERFECT / MAX).
- Supports per-source URL query overrides so you can place separate QR and Queue Browser Sources in OBS.

### Public Viewer Web App
- Generates a fresh ephemeral room link (`https://req.otogame-lab.com/r/<slug>`) on every launch and automatically destroys it when the game exits.
- Mobile-first responsive UI tailored for QR phone scans: horizontal difficulty table carousel, instant search, chart metadata (BPM, notes, duration, LN / Mine / Soflan tags) with host Clear Lamp & BP, viewer notes, live queue updates over WebSocket, and self-withdraw for a viewer's own requests.
- Auto-detects viewer language via `Accept-Language` / `navigator.language` / `?lang=ja|en|zh` and localizes both UI and rule rejection messages per viewer.

---

## Requirements

- **beatoraja** (Stock beatoraja / LR2oraja) or **Endless Dream**
- **Java 11 or later** (uses the same JRE / JDK that runs beatoraja; zero external runtime JAR dependencies)
- Outbound HTTPS / WSS connectivity to the default relay (`https://req.otogame-lab.com`) or your self-hosted Cloudflare Worker (automatically respects HTTP proxy environment variables and Windows system proxy settings)

---

## Quick Start

### 1. Place `songrequest.jar`

Download `songrequest.jar` from [GitHub Releases](../../releases) (or [build from source](#building-from-source)) and place it inside your beatoraja root directory at `mod/songreq/songrequest.jar`:

```text
<beatoraja-root>/
├── beatoraja.jar          (or your Endless Dream core JAR)
├── config_sys.json
├── songdata.db
├── table/
└── mod/
    └── songreq/
        └── songrequest.jar
```

### 2. Add `-javaagent` to Your Launch Command

Add `-javaagent:mod/songreq/songrequest.jar` to your launch script **before** `-jar` or `-cp` (in the JVM options section).

#### Windows (`.bat` Examples)

**Stock beatoraja / LR2oraja** (launching `MainLoader` via `-cp`):

```bat
@echo off
cd /d "%~dp0"
jre\bin\java.exe -Xms1g -Xmx4g "-javaagent:mod/songreq/songrequest.jar" -cp "beatoraja.jar;ir/*" bms.player.beatoraja.MainLoader -s
```

**Endless Dream** (adjust the core JAR filename to match your build):

```bat
@echo off
cd /d "%~dp0"
jre\bin\java.exe -Xms1g -Xmx4g "-javaagent:mod/songreq/songrequest.jar" -cp "endlessdream.jar;ir/*" bms.player.beatoraja.MainLoader -s
```

> If your existing `.bat` uses `-jar beatoraja.jar`, simply insert `"-javaagent:mod/songreq/songrequest.jar"` right after `java` / `javaw` and before `-jar` (for example: `java -Xms1g -Xmx4g "-javaagent:mod/songreq/songrequest.jar" -jar beatoraja.jar -s`). Always keep quotes around the `-javaagent:...` flag when using absolute paths or paths containing spaces.

#### macOS / Linux (`.sh` Example)

```bash
#!/usr/bin/env bash
cd "$(dirname "$0")"
java -Xms1g -Xmx4g \
  "-javaagent:mod/songreq/songrequest.jar" \
  -cp "beatoraja.jar:ir/*" \
  bms.player.beatoraja.MainLoader -s
```

- **macOS (Endless Dream / LWJGL 3)**: Keep `-XstartOnFirstThread` in your launch command as usual.
- **Launching from a different working directory**: Pass `gameDir` explicitly as an agent argument:
  ```bash
  "-javaagent:/path/to/beatoraja/mod/songreq/songrequest.jar=gameDir=/path/to/beatoraja"
  ```

### 3. Launch and Set Up OBS

1. Start beatoraja / Endless Dream. The console prints the local Admin URL and OBS Overlay URL on startup.
2. Press **`HOME`** in-game to open the Host Menu, or open `http://127.0.0.1:2626/admin` in a browser.
3. In OBS Studio, add a **Browser** source pointing to `http://127.0.0.1:2626/overlay`.
   - Recommended source dimensions: `380 × 560` (`compact`), `520 × 720` (`720p` default), or `700 × 960` (`1080p`). Background transparency is automatic.
4. Share the QR code or `https://req.otogame-lab.com/r/<slug>` link with viewers. Submitted requests appear immediately inside the `[REQUEST]` folder in song select.

---

## Configuration (`mod/songreq/songreq-config.json`)

On first launch, the agent creates the following files under `mod/songreq/`:

- `mod/songreq/songreq-config.json` — Main configuration (editable offline before launch, or live from the In-Game Menu / `/admin`)
- `mod/songreq/songreq-blacklist.json` — Persistent banned viewer fingerprints
- `mod/songreq/runtime-state.json` — Ephemeral runtime status snapshot

### Key Fields

| Key | Default | Description |
| --- | --- | --- |
| `language` | `"auto"` | Display language (`"auto"` / `"ja"` / `"en"` / `"zh"`). `"auto"` detects OS locale |
| `inGameMenuKey` | `"HOME"` | In-game menu toggle hotkey (e.g. `"HOME"`, `"END"`, `"PAGE_UP"`, `"PAGE_DOWN"`, `"BACKSLASH"`, `"F1"`–`"F12"`, or `"NONE"` to disable) |
| `folderName` | `"[REQUEST]"` | Folder title displayed in song select (up to 32 characters) |
| `port` | `2626` | Local HTTP / SSE server port (`1024`–`65535`) |
| `lanPin` | *(auto-generated)* | 4-digit PIN for LAN `/admin` access (stored in `mod/songreq/songreq-config.json` and shown in the `HOME` in-game menu & local `/admin`; not required from `127.0.0.1`) |
| `workerPublicUrl` | `"https://req.otogame-lab.com"` | Public Cloudflare Worker base URL (point to your own Worker when self-hosting) |
| `workerWsUrl` | `"wss://req.otogame-lab.com"` | WebSocket endpoint URL (auto-derived from `workerPublicUrl` if omitted) |
| `roomOpen` | `true` | Initial request intake state on startup |
| `roomName` | `""` | Custom room title (empty defaults to `<player>'s Requests`) |
| `allowOutsideTables` | `true` | Allow requesting charts outside enabled `.bmt` difficulty tables |
| `maxQueueSize` | `20` | Maximum queued charts (`1`–`200`) |
| `maxPerUser` | `3` | Maximum simultaneous queued charts per viewer (`1`–`50`) |
| `cooldownSec` | `90` | Per-viewer request cooldown in seconds (`0`–`3600`) |
| `sessionRequestLimit` | `0` | Total requests allowed per session (`0` = unlimited; auto-closes intake when reached) |
| `keyModes` | `[7]` | Allowed key modes (`5`, `7`, `9`, `10`, `14`, `24`, `48`) |
| `lnPolicy` / `minePolicy` / `soflanPolicy` | `"allow"` | Chart feature policies (`lnPolicy`: `"allow"` / `"only"` / `"ban"`; `minePolicy` & `soflanPolicy`: `"allow"` / `"ban"`) |
| `autoRemoveOnFinish` | `true` | Automatically remove a chart from the queue after playing |
| `removeOnlyOnClear` | `false` | When `true`, only remove the chart if cleared (`EASY` or higher) |
| `defaultOverlayStyle` | `"v1"` | OBS overlay theme (`"v1"` / `"v2"` / `"v3"`) |
| `obsOverlayMode` | `"all"` | OBS overlay layout mode (`"all"` / `"queue"` / `"qr"`) |
| `obsResolution` | `"720p"` | OBS overlay resolution preset (`"compact"` / `"720p"` / `"1080p"`) |

Minimal example (you only need to include fields you want to override):

```json
{
  "language": "en",
  "inGameMenuKey": "HOME",
  "folderName": "[REQUEST]",
  "port": 2626,
  "workerPublicUrl": "https://req.otogame-lab.com",
  "obsResolution": "720p"
}
```

### OBS Overlay URL Query Parameters

Append query parameters to `http://127.0.0.1:2626/overlay` to override appearance per OBS Browser Source without changing global defaults:

| Parameter | Values | Example |
| --- | --- | --- |
| `style` | `v1` / `v2` / `v3` | `?style=v2` |
| `mode` | `all` / `queue` / `qr` | `?mode=queue` / `?mode=qr` |
| `res` | `compact` / `720p` / `1080p` | `?res=1080p` |
| `lang` | `ja` / `en` / `zh` | `?lang=en` |

Example splitting QR and Queue into two independent OBS Browser Sources:
- QR only: `http://127.0.0.1:2626/overlay?mode=qr&style=v1&res=720p&lang=en`
- Queue only: `http://127.0.0.1:2626/overlay?mode=queue&style=v2&res=1080p&lang=en`

---

## Networking & Privacy

- **Song library stays local**: `songdata.db`, `score.db`, and `.bmt` tables are read locally and never uploaded in bulk. Only the requested browse/search page is returned on demand via WebSocket RPC.
- **Ephemeral rooms**: Both the room slug (`/r/<slug>`) and host WebSocket secret are randomly generated per launch, and the Durable Object room is closed and invalidated when the game exits.
- **Hashed viewer IPs**: Viewer IP addresses are hashed with a per-room salt (`SHA-256`) at the Cloudflare edge before reaching the host agent. Raw IPs are never persisted.
- **Free self-hosting**: See [`song-request-worker/README.md`](./song-request-worker/README.md) to deploy your own relay on Cloudflare Workers Free tier.

---

## Building from Source

### Repository Layout

```text
Beatoraja-Song-Request/
├── song-request-agent/          # JavaAgent MOD (Java 11+, zero external runtime deps)
│   ├── src/raja/songreq/        # Bytecode hooks, DB reader, HTTP/SSE, Relay client, In-Game Menu
│   ├── resources/
│   │   ├── META-INF/            # RajaLauncher Plugin UI manifest & bundle (rajalauncher-plugin.json / launcher-ui)
│   │   └── raja/songreq/        # Self-contained Web Host Console (admin.html) & OBS Overlay (overlay.html)
│   ├── test/raja/songreq/       # Verification test suite
│   └── build-agent.ps1          # Build script (outputs build/songrequest.jar)
└── song-request-worker/         # Cloudflare Worker + Durable Object relay
    ├── src/                     # Router, Durable Object room, mobile-first Viewer Web App
    ├── test/                    # Node test suite
    ├── wrangler.toml            # Wrangler configuration
    └── README.md                # Self-hosting deployment guide (JA / EN)
```

### Build JavaAgent (`song-request-agent`)

Requires **JDK 11+** (`javac`, `jar`) and a local `beatoraja.jar` (Stock beatoraja or Endless Dream JAR) for the compile classpath.

**Windows (PowerShell)**:

```powershell
cd song-request-agent
.\build-agent.ps1 -BeatorajaJar "C:\path\to\beatoraja.jar"
```

Or via the `BEATORAJA_JAR` environment variable:

```powershell
$env:BEATORAJA_JAR = "C:\path\to\beatoraja.jar"
.\build-agent.ps1
```

The built agent JAR is written to `song-request-agent/build/songrequest.jar`.

**macOS / Linux (Bash)**:

```bash
cd song-request-agent
rm -rf build/classes && mkdir -p build/classes
cat <<'EOF' > build/MANIFEST.MF
Manifest-Version: 1.0
Premain-Class: raja.songreq.AgentMain
Can-Redefine-Classes: false
Can-Retransform-Classes: false
EOF

javac --release 11 -encoding UTF-8 -cp "/path/to/beatoraja.jar" -d build/classes $(find src -name '*.java')
cp -R resources/* build/classes/
jar cfm build/songrequest.jar build/MANIFEST.MF -C build/classes .
```

### Test & Deploy Cloudflare Worker (`song-request-worker`)

Requires **Node.js 18+**. See [`song-request-worker/README.md`](./song-request-worker/README.md) for full self-hosting instructions.

```bash
cd song-request-worker
npm install
npm run typecheck
npm test
npx wrangler deploy
```

---

## License

[MIT License](./LICENSE)
