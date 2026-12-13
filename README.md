# Beatoraja-Song-Request

**日本語** | [English](./README.en.md)

**beatoraja / LR2oraja / Endless Dream** 向けのスタンドアロン配信リクエスト MOD（JavaAgent `songrequest.jar`）と、サーバーレス Cloudflare Worker リレー（`song-request-worker`）のリポジトリです。

起動オプションに `-javaagent:mod/songreq/songrequest.jar` を 1 行追加するだけで動作し、選曲画面の `[REQUEST]` フォルダ自動連携、フルスクリーン対応のゲーム内ホストメニュー、Web 管理コンソール、OBS 透過オーバーレイ、視聴者用モバイル Web アプリを提供します。

デフォルトで公開リレー（`https://req.otogame-lab.com`）に接続するため VPS やポート開放は不要です。自身の Cloudflare アカウントで無料セルフホストすることもできます。

ゲーム内メニュー・Web 管理画面・OBS オーバーレイ・視聴者画面・ルール拒否メッセージのすべてが **日本語 / English / 简体中文** に対応しています。

---

## 主な機能

### `[REQUEST]` 動的選曲フォルダ（ゲーム内連携）
- 選曲画面に `[REQUEST]` フォルダを動的に追加します（フォルダ名は `folderName` で変更可能）。
- カスタム非ソート `CommandBar`（`isSortable = false`）により、ゲーム内のソート設定（タイトル順・レベル順・最終プレイ順など）に関わらず、**常にリクエスト受付順**を厳密に維持します。
- プレイ完了時に該当譜面をキューから自動削除します（`removeOnlyOnClear: true` でクリア時のみ削除する設定も可能）。
- beatoraja の全 11 段階クリアランプ（`NO PLAY` / `FAILED` / `ASSIST EASY` / `L-ASSIST` / `EASY CLEAR` / `NORMAL CLEAR` / `HARD CLEAR` / `EX-HARD` / `FULL COMBO` / `PERFECT` / `MAX`）および BP / EXSCORE の結果を自動取得し、OBS・視聴者ページへリアルタイム反映します。

### フルスクリーン対応ゲーム内メニュー（`HOME` キー）
- ゲーム中に `HOME` キーを押すだけでホストメニューを開閉できます（Stock beatoraja の `F1`–`F12` および Endless Dream の `F5` / `INSERT` と競合しないデフォルト設定）。
- フルスクリーン表示時も OS マウスカーソルを自動解放し、メニュー操作中のクリックやキー入力がゲーム本体へ漏れないように制御します。
- **Endless Dream**: `ImGuiRenderer` に直接統合されたネイティブ **Dear ImGui** UI で描画します。Windows の日本語システムフォント（`YuGothM` / `Meiryo` / `MS Gothic` / `BIZ UDGothic`）や中国語 CJK フォントを自動検出し、文字化けを防ぎます。
- **Stock beatoraja / LR2oraja**: **LibGDX** フォールバック UI で描画します（`ESC` またはホットキーで閉じられます）。
- ホットキーはメニュー内からライブで再割り当て可能（`F1`–`F12` / `INSERT` 選択時の競合ヒント表示あり）で、`mod/songreq/songreq-config.json` の `inGameMenuKey` からのオフライン編集（`"NONE"` で無効化）にも対応しています。
- ヘッダーの `JA / EN / 中` スイッチャーで即座に表示言語を切り替えられます。

### RajaLauncher プラグイン UI 自動統合（`META-INF/rajalauncher-plugin.json`）
- `songrequest.jar` 自体に専用の管理 UI（`META-INF/launcher-ui/*`）とマニフェスト（`META-INF/rajalauncher-plugin.json`）を同梱しています。
- [**RajaLauncher**](https://github.com/brkDOTstl/RajaLauncher)（`v1.1.0+`）配下で `songrequest.jar` を有効化すると、ランチャー側へ追加コードを書かなくてもサイドバーに「リクエスト」管理タブ（QR・OBS 設定・キュー・難易度表フィルタ・ルール設定）が自動でマウントされ、オフライン編集と起動中のライブ操作の両方に対応します。

### Web 管理コンソール（`/admin` & LAN スマホ操作）
- ローカル PC からは `http://127.0.0.1:2626/admin` へ PIN なしでアクセスできます。
- 同一 LAN 内のスマートフォン・タブレットからは `http://<LAN-IP>:2626/admin` へアクセスでき、初回起動時に自動生成される 4 桁の `lanPin`（ゲーム内メニュー `HOME`・ローカル `/admin`・`mod/songreq/songreq-config.json` で確認可能）で保護されます。
- 主な操作：
  - **キュー管理**: 先頭固定（ピン留め）、個別削除、キュー全消去、ユーザー BAN / 解除、ルーム URL の即時再発行。
  - **受付自動締切**: 制限時間タイマー（カウントダウン延長・停止対応）および 1 枠あたりの上限曲数（`sessionRequestLimit`）到達時の自動受付終了。
  - **難易度表フィルタ**: ローカルの `.bmt` 難易度表（平文 JSON / GZIP 圧縮の両対応）を読み込み、表ごとの有効 / 無効・レベル範囲指定・表外譜面の許可設定が可能。
  - **譜面・連投ルール**: 鍵盤モード（5K / 7K / 9K / 10K / 14K / 24K / 48K）、レベル範囲、ノーツ数範囲、最大 BPM、最大曲長、LN / 地雷 / ソフランのポリシー（許可 / のみ / 禁止）、禁止キーワード、キュー上限・1 人あたり上限・クールダウン・重複制限、ルールテスト。
  - **OBS カスタマイズ**: テーマ・モード・解像度・QR サイズ・倍率・背景透過度・表示件数をライブ反映。

### OBS 透過オーバーレイ（`/overlay`）
- OBS の「ブラウザ」ソースに `http://127.0.0.1:2626/overlay` を指定するだけで背景透過表示できます（外部 CDN 依存ゼロ、SSE リアルタイム更新）。
- 極細余白（`quietZone=1`）の高視認性 QR コードを採用し、配信画面の小さい領域でもスマホから読み取りやすくなっています。
- **3 テーマ**: `v1`（Obsidian Glass）/ `v2`（Broadcast Stroke：枠なしフローティング）/ `v3`（Gallery Light）。
- **3 レイアウトモード**: `all`（QR + キュー + 直前リザルト）/ `queue`（キューのみ）/ `qr`（QR カードのみ）。
- **3 解像度プリセット**: `compact`（340px）/ `720p`（480px）/ `1080p`（660px）。
- 受付カウントダウン・残数バッジ、EX-HARD 点滅 / FULL COMBO 以上のプリズムアニメーションなどクリアランプ演出に対応します。
- URL クエリパラメータによる個別上書きに対応しているため、QR とキューを別々の OBS ソースとして配置できます。

### 視聴者用モバイル Web アプリ
- ゲーム起動ごとに使い捨てルーム URL（`https://req.otogame-lab.com/r/<slug>`）を発行し、ゲーム終了時にルームを自動破棄します。
- スマートフォンでの QR 読み取りに最適化されたレスポンシブ UI で、難易度表カルーセル、キーワード検索、譜面情報（BPM / ノーツ数 / 曲長 / LN・地雷・ソフランタグ）と配信者の現在ランプ / BP 確認、コメント付きリクエスト、自分のリクエストの取り消し（キャンセル）に対応しています。
- 視聴者のブラウザ言語（`Accept-Language` / `navigator.language`）または `?lang=ja|en|zh` を自動判別し、拒否メッセージを含め視聴者の言語で表示します。

---

## 動作要件

- **beatoraja**（Stock beatoraja / LR2oraja）または **Endless Dream**
- **Java 11 以上**（beatoraja の起動に使用している JRE / JDK をそのまま利用できます。追加の外部ランタイム JAR は不要です）
- 公開リレー（`https://req.otogame-lab.com`）またはセルフホスト Worker へのアウトバウンド HTTPS / WSS 接続（HTTP プロキシ環境変数および Windows システムプロキシを自動認識します）

---

## クイックスタート

### 1. `songrequest.jar` の配置

[GitHub Releases](../../releases) から `songrequest.jar` をダウンロードするか、[ソースからのビルド](#ソースからのビルド)で生成し、beatoraja ルートディレクトリ内の `mod/songreq/songrequest.jar` に配置します。

```text
<beatoraja-root>/
├── beatoraja.jar          (または Endless Dream のコア JAR)
├── config_sys.json
├── songdata.db
├── table/
└── mod/
    └── songreq/
        └── songrequest.jar
```

### 2. 起動コマンドに `-javaagent` を追加

既存の起動スクリプトまたはコマンドに `-javaagent:mod/songreq/songrequest.jar` を追加します。**必ず `-jar` や `-cp` より前（JVM オプション位置）に記述してください。**

#### Windows（`.bat` の例）

**Stock beatoraja / LR2oraja**（`-cp` で `MainLoader` を起動する場合）:

```bat
@echo off
cd /d "%~dp0"
jre\bin\java.exe -Xms1g -Xmx4g "-javaagent:mod/songreq/songrequest.jar" -cp "beatoraja.jar;ir/*" bms.player.beatoraja.MainLoader -s
```

**Endless Dream**（JAR 名はお使いのファイル名に合わせて変更してください）:

```bat
@echo off
cd /d "%~dp0"
jre\bin\java.exe -Xms1g -Xmx4g "-javaagent:mod/songreq/songrequest.jar" -cp "endlessdream.jar;ir/*" bms.player.beatoraja.MainLoader -s
```

> `-jar beatoraja.jar` 形式の既存 `.bat` を使っている場合は、`java` / `javaw` の直後・`-jar` の直前に `"-javaagent:mod/songreq/songrequest.jar"` を挿入するだけで動作します（例: `java -Xms1g -Xmx4g "-javaagent:mod/songreq/songrequest.jar" -jar beatoraja.jar -s`）。絶対パスや空白を含むパスを使う場合も、必ずダブルクォートで囲んでください。

#### macOS / Linux（`.sh` の例）

```bash
#!/usr/bin/env bash
cd "$(dirname "$0")"
java -Xms1g -Xmx4g \
  "-javaagent:mod/songreq/songrequest.jar" \
  -cp "beatoraja.jar:ir/*" \
  bms.player.beatoraja.MainLoader -s
```

- **macOS（Endless Dream / LWJGL 3）**: 既存の起動スクリプトと同様に `-XstartOnFirstThread` を付けて起動してください。
- **別ディレクトリから起動する場合**: エージェント引数に `gameDir` を明示できます。
  ```bash
  "-javaagent:/path/to/beatoraja/mod/songreq/songrequest.jar=gameDir=/path/to/beatoraja"
  ```

### 3. ゲーム起動と OBS 設定

1. beatoraja / Endless Dream を起動すると、コンソールに管理画面 URL と OBS オーバーレイ URL が出力されます。
2. ゲーム内で **`HOME`** キーを押してホストメニューを開くか、ブラウザで `http://127.0.0.1:2626/admin` を開きます。
3. OBS Studio で「ソース」→「ブラウザ」を追加し、URL に `http://127.0.0.1:2626/overlay` を設定します。
   - 推奨サイズ目安: `compact` = `380 × 560`、`720p`（デフォルト） = `520 × 720`、`1080p` = `700 × 960`（背景は自動透過されます）。
4. 表示された QR コードまたは `https://req.otogame-lab.com/r/<slug>` のリンクを視聴者へ共有します。視聴者がリクエストすると、選曲画面の `[REQUEST]` フォルダへリアルタイムに曲目が追加されます。

---

## 設定ファイル（`mod/songreq/songreq-config.json`）

初回起動時に `mod/songreq/` フォルダへ以下のファイルが自動生成されます。

- `mod/songreq/songreq-config.json` — MOD 設定ファイル（ゲーム起動前に手動編集可能、起動中はメニュー / Web 管理画面から即時反映）
- `mod/songreq/songreq-blacklist.json` — ユーザーブラックリスト（BAN 情報）
- `mod/songreq/runtime-state.json` — 稼働状態スナップショット

### 主な設定項目

| キー | デフォルト値 | 説明 |
| --- | --- | --- |
| `language` | `"auto"` | 表示言語（`"auto"` / `"ja"` / `"en"` / `"zh"`）。`"auto"` は OS ロケールから自動判定 |
| `inGameMenuKey` | `"HOME"` | ゲーム内メニュー開閉キー（例: `"HOME"`, `"END"`, `"PAGE_UP"`, `"PAGE_DOWN"`, `"BACKSLASH"`, `"F1"`–`"F12"`, `"NONE"` で無効化） |
| `folderName` | `"[REQUEST]"` | 選曲画面に表示されるフォルダ名（最大 32 文字） |
| `port` | `2626` | ローカル HTTP / SSE サーバーの待受ポート（`1024`–`65535`） |
| `lanPin` | *(初回自動生成)* | 同一 LAN からの `/admin` アクセス用 4 桁 PIN（`mod/songreq/songreq-config.json`・ゲーム内メニュー `HOME`・ローカル `/admin` で確認可能。`127.0.0.1` からのローカルアクセス時は不要） |
| `workerPublicUrl` | `"https://req.otogame-lab.com"` | 公開リレー Cloudflare Worker のベース URL（セルフホスト時は自身の Worker URL を指定） |
| `workerWsUrl` | `"wss://req.otogame-lab.com"` | WebSocket 接続先 URL（省略時は `workerPublicUrl` から自動生成） |
| `roomOpen` | `true` | 起動時のリクエスト受付状態 |
| `roomName` | `""` | ルーム表示タイトル（空欄時は `<プレイヤー名>のリクエスト`） |
| `allowOutsideTables` | `true` | 有効な `.bmt` 難易度表に含まれない譜面のリクエスト許可 |
| `maxQueueSize` | `20` | キュー最大待機曲数（`1`–`200`） |
| `maxPerUser` | `3` | 視聴者 1 人あたりの同時キュー上限（`1`–`50`） |
| `cooldownSec` | `90` | 同一視聴者の連続リクエスト待機秒数（`0`–`3600`） |
| `sessionRequestLimit` | `0` | 1 枠あたりの合計受付上限曲数（`0` = 無制限、到達時に自動受付終了） |
| `keyModes` | `[7]` | 許可する鍵盤モード配列（`5`, `7`, `9`, `10`, `14`, `24`, `48`） |
| `lnPolicy` / `minePolicy` / `soflanPolicy` | `"allow"` | 譜面ギミック許可設定（`lnPolicy`: `"allow"` / `"only"` / `"ban"`、`minePolicy`・`soflanPolicy`: `"allow"` / `"ban"`） |
| `autoRemoveOnFinish` | `true` | プレイ完了後にキューから自動削除する |
| `removeOnlyOnClear` | `false` | `true` の場合、クリア（EASY 以上）した時のみキューから削除する |
| `defaultOverlayStyle` | `"v1"` | OBS オーバーレイテーマ（`"v1"` / `"v2"` / `"v3"`） |
| `obsOverlayMode` | `"all"` | OBS レイアウトモード（`"all"` / `"queue"` / `"qr"`） |
| `obsResolution` | `"720p"` | OBS 解像度プリセット（`"compact"` / `"720p"` / `"1080p"`） |

設定ファイルの記述例（変更したい項目のみの最小構成でも動作します）:

```json
{
  "language": "ja",
  "inGameMenuKey": "HOME",
  "folderName": "[REQUEST]",
  "port": 2626,
  "workerPublicUrl": "https://req.otogame-lab.com",
  "obsResolution": "720p"
}
```

### OBS オーバーレイ URL クエリパラメータ

`http://127.0.0.1:2626/overlay` にクエリパラメータを付けると、管理画面のデフォルト設定を変えずにソース単位で表示を上書きできます。

| パラメータ | 値 | 例 |
| --- | --- | --- |
| `style` | `v1` / `v2` / `v3` | `?style=v2` |
| `mode` | `all` / `queue` / `qr` | `?mode=queue` / `?mode=qr` |
| `res` | `compact` / `720p` / `1080p` | `?res=1080p` |
| `lang` | `ja` / `en` / `zh` | `?lang=ja` |

例: QR コード専用ソースとキュー専用ソースを別々に配置する場合
- QR 用: `http://127.0.0.1:2626/overlay?mode=qr&style=v1&res=720p&lang=ja`
- キュー用: `http://127.0.0.1:2626/overlay?mode=queue&style=v2&res=1080p&lang=ja`

---

## ネットワークとプライバシー

- **譜面データベースはローカル保持**: `songdata.db`、`score.db`、`.bmt` 難易度表はローカルマシン内でのみ読み取られ、曲ライブラリ全体が外部サーバーへアップロードされることはありません。視聴者からの閲覧・検索リクエスト時のみ、該当ページ分が WebSocket RPC 経由で返却されます。
- **使い捨てルーム URL**: ルームスラッグ（`/r/<slug>`）とホスト認証シークレットは起動ごとにランダム生成され、ゲーム終了時に Durable Object ルームを閉鎖・無効化します。
- **視聴者 IP の匿名化**: 視聴者の IP アドレスは Cloudflare エッジ側でルーム固有ソルト付きの SHA-256 ハッシュへ変換されてからホストへ渡されます。生 IP はローカル設定やブラックリストへ保存されません。
- **無料セルフホスト対応**: 公開リレーを使わず自身の Cloudflare アカウントで運用したい場合は、[`song-request-worker/README.md`](./song-request-worker/README.md) を参照してください。

---

## ソースからのビルド

### リポジトリ構成

```text
Beatoraja-Song-Request/
├── song-request-agent/          # JavaAgent MOD (Java 11+, 外部ランタイム依存ゼロ)
│   ├── src/raja/songreq/        # バイトコードフック、DB読込、HTTP/SSE、リレー、ゲーム内UI
│   ├── resources/
│   │   ├── META-INF/            # RajaLauncher プラグイン UI マニフェスト＆管理画面 (rajalauncher-plugin.json / launcher-ui)
│   │   └── raja/songreq/        # Web管理コンソール (admin.html)・OBSオーバーレイ (overlay.html)
│   ├── test/raja/songreq/       # 検証テストスイート
│   └── build-agent.ps1          # ビルドスクリプト (build/songrequest.jar を出力)
└── song-request-worker/         # Cloudflare Worker + Durable Object リレー
    ├── src/                     # ルーター、Durable Object、視聴者 Web アプリ
    ├── test/                    # Node テストスイート
    ├── wrangler.toml            # Wrangler 設定
    └── README.md                # セルフホスト手順 (日本語 / English)
```

### JavaAgent (`song-request-agent`) のビルド

JDK 11 以上（`javac` / `jar`）と、コンパイル時クラスパス用のローカル `beatoraja.jar`（Stock beatoraja または Endless Dream の JAR）が必要です。

**Windows (PowerShell)**:

```powershell
cd song-request-agent
.\build-agent.ps1 -BeatorajaJar "C:\path\to\beatoraja.jar"
```

または環境変数 `BEATORAJA_JAR` を指定して実行できます:

```powershell
$env:BEATORAJA_JAR = "C:\path\to\beatoraja.jar"
.\build-agent.ps1
```

成果物は `song-request-agent/build/songrequest.jar` に生成されます。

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

### Cloudflare Worker (`song-request-worker`) のテストとデプロイ

Node.js 18 以上が必要です。セルフホスト設定の詳細は [`song-request-worker/README.md`](./song-request-worker/README.md) を参照してください。

```bash
cd song-request-worker
npm install
npm run typecheck
npm test
npx wrangler deploy
```

---

## ライセンス

[MIT License](./LICENSE)
