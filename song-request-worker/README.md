# song-request-worker (Cloudflare Edge Relay)

[日本語](#日本語) | [English](#english)

---

## 日本語

`Beatoraja-Song-Request` 用のサーバーレス WebSocket リレーおよび視聴者向け Web アプリです。Cloudflare Workers + Durable Objects（SQLite ストレージ構成 `new_sqlite_classes`）で動作するため、VPS や固定 IP なしで **Cloudflare 無料プラン（Workers Free）** 上にセルフホストできます。

> 公開リレー（`https://req.otogame-lab.com`）をそのまま利用する場合、このディレクトリでのデプロイ作業は不要です。独自ドメインや自分の Cloudflare アカウントで運用したい場合のみ以下の手順を行ってください。

### 前提条件

- Node.js 18 以上（20 以上推奨）および npm
- Cloudflare アカウント（無料プランで動作します）

### セルフホスト手順

1. **依存パッケージをインストールします:**
   ```bash
   cd song-request-worker
   npm install
   ```

2. **Cloudflare にログインします:**
   ```bash
   npx wrangler login
   ```

3. **（任意）`wrangler.toml` を自分の環境向けに調整します:**

   リポジトリの `wrangler.toml` は、そのまま無料でデプロイできるよう `workers_dev = true` がデフォルト設定になっています。

   - **方法 A: 無料の `*.workers.dev` サブドメインを使う（最短・編集不要）**
     そのまま次のステップへ進めます（必要であれば `name` を任意の名前に変更してください）。
   - **方法 B: Cloudflare 管理下の独自ドメインを使う**
     `wrangler.toml`（または gitignore 対象の `wrangler.custom.toml` を作成し `npx wrangler deploy --config wrangler.custom.toml`）で `workers_dev = false` に変更し、`routes` のコメントアウトを外して自分のドメインを指定します。
     ```toml
     workers_dev = false

     routes = [
       { pattern = "req.example.com", custom_domain = true }
     ]
     ```

4. **Worker と Durable Object をデプロイします:**
   ```bash
   npx wrangler deploy
   ```
   デプロイ完了時に公開 URL（例: `https://raja-song-request.<your-subdomain>.workers.dev` または `https://req.example.com`）が表示されます。

5. **JavaAgent 側の接続先を変更します:**

   beatoraja ルートの `mod/songreq/songreq-config.json` を編集するか、起動中の Web 管理コンソール（`http://127.0.0.1:2626/admin`）から `workerPublicUrl` に自分の Worker URL を設定します（`workerWsUrl` は省略または更新してください。省略時は `workerPublicUrl` から自動生成されます）。
   ```json
   {
     "workerPublicUrl": "https://raja-song-request.<your-subdomain>.workers.dev",
     "workerWsUrl": "wss://raja-song-request.<your-subdomain>.workers.dev"
   }
   ```
   ※ デプロイ直後の疎通確認は `https://<your-worker-url>/health` にアクセスして `ok` が返ることを確認してください。

### ローカル開発・テスト

```bash
npm run typecheck   # TypeScript 型チェック
npm test            # Node テストスイート実行
npm run dev         # Wrangler ローカル開発サーバー起動
```

### エンドポイント一覧

| パス | 用途 |
| --- | --- |
| `GET /` | ランディングページ（ルームコード入力） |
| `GET /health` | ヘルスチェック（`200 ok`） |
| `GET /r/<slug>` | 視聴者向けモバイル Web アプリ（ルーム閉鎖時は `410`） |
| `GET /ws/host?room=<slug>&secret=<secret>` | ホスト JavaAgent 向け WebSocket ブリッジ |
| `GET /ws/viewer?room=<slug>` | 視聴者向けリアルタイム状態配信 WebSocket |
| `POST /api/r/<slug>/(browse\|search\|request\|withdraw)` | 視聴者操作用 RPC（エッジ側で IP ハッシュを付与しホストへ中継） |

---

## English

Zero-VPS serverless WebSocket relay and mobile-first Viewer Web App for `Beatoraja-Song-Request`. Powered by Cloudflare Workers + Durable Objects with SQLite storage (`new_sqlite_classes`), which runs on the **Cloudflare Workers Free plan** with no VPS or port forwarding required.

> You do **not** need to deploy this Worker if you use the default public relay (`https://req.otogame-lab.com`). Follow the steps below only if you want to self-host on your own Cloudflare account or custom domain.

### Prerequisites

- Node.js 18+ (20+ recommended) and npm
- A Cloudflare account (Free tier is supported)

### Self-Hosting Deployment

1. **Install dependencies:**
   ```bash
   cd song-request-worker
   npm install
   ```

2. **Authenticate with Cloudflare:**
   ```bash
   npx wrangler login
   ```

3. **(Optional) Customize `wrangler.toml`:**

   The repository ships with `workers_dev = true` so free `*.workers.dev` deployment works out of the box:

   - **Option A: Free `*.workers.dev` subdomain (zero edits required)**
     Proceed directly to step 4 (optionally change `name` in `wrangler.toml`).
   - **Option B: Your own Cloudflare custom domain**
     In `wrangler.toml` (or in a separate gitignored `wrangler.custom.toml` passed via `npx wrangler deploy --config wrangler.custom.toml`), set `workers_dev = false` and uncomment `routes` with your domain:
     ```toml
     workers_dev = false

     routes = [
       { pattern = "req.example.com", custom_domain = true }
     ]
     ```

4. **Deploy globally:**
   ```bash
   npx wrangler deploy
   ```
   Wrangler prints your deployed URL (e.g., `https://raja-song-request.<your-subdomain>.workers.dev` or `https://req.example.com`). You can verify it by opening `/health` (`200 ok`).

5. **Point the JavaAgent to your Worker:**

   Update `workerPublicUrl` in `mod/songreq/songreq-config.json` inside your beatoraja root directory, or change it directly from the local Web Host Console (`http://127.0.0.1:2626/admin`). `workerWsUrl` is auto-derived if omitted:
   ```json
   {
     "workerPublicUrl": "https://raja-song-request.<your-subdomain>.workers.dev",
     "workerWsUrl": "wss://raja-song-request.<your-subdomain>.workers.dev"
   }
   ```

### Local Development & Testing

```bash
npm run typecheck   # TypeScript typecheck
npm test            # Run Node test suite
npm run dev         # Start local Wrangler dev server
```

### Routes Overview

| Route | Purpose |
| --- | --- |
| `GET /` | Landing page (manual room code entry) |
| `GET /health` | Health check (`200 ok`) |
| `GET /r/<slug>` | Mobile-first Viewer Web App (`410` after room closure) |
| `GET /ws/host?room=<slug>&secret=<secret>` | Host JavaAgent WebSocket bridge |
| `GET /ws/viewer?room=<slug>` | Live state push WebSocket for viewers |
| `POST /api/r/<slug>/(browse\|search\|request\|withdraw)` | Viewer RPC endpoints (edge-hashed IP forwarded to host) |
