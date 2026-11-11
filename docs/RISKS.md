# RISKS — リスクと未検証事項

凡例：影響 H/M/L、確度 H/M/L。根拠 [公式]／[一般知識＝未検証]／[実機]。

## 1. 原典のリスク（R-001〜R-008）

| ID | リスク | 影響 | 確度 | 対策 |
|---|---|---|---|---|
| R-001 | 通常モードは設定変更・強制停止・アンインストール・セーフモードで回避可能 | M | H | 保証範囲を明記、「通常保護（ベストエフォート）」表示。Device Ownerは別判断 |
| R-002 | HyperOSのバックグラウンド制御でServiceやReceiverが止まる | H | M | 自動起動・電池「制限なし」ガイド、診断画面、遅延境界チェック、長時間実機テスト |
| R-003 | exact alarm権限の不足・取り消し（取り消し時はアプリ停止＋exact alarm全キャンセル [公式]） | H | M | `canScheduleExactAlarms()` 診断、付与Broadcastで再登録、未許可は `DEGRADED` |
| R-004 | Accessibility Overlayが一部画面で出ない/遮れない | H | M | Phase 5でPoC先行。不採用条件を事前に定義（ROADMAP Phase 5） |
| R-005 | Device Owner登録に端末初期化が必要 | H | H | Phase 8まで実機登録しない。Emulator/予備端末で先行 |
| R-006 | 過剰なロックで電話・復旧ができない | H | L | 例外の実行時解決、Keyguard中は非表示、安全テストを合格条件に |
| R-007 | スケジュール境界のバグ | H | M | 純粋関数＋網羅ユニットテスト（M-1の18ケース＋α） |
| R-008 | 機能追加でMVPが遅れる | M | M | Phase 0〜7を優先、統計等は後回し |

## 2. Phase 0で追加したリスク

| ID | リスク | 影響 | 確度 | 根拠 | 対策 |
|---|---|---|---|---|---|
| R-009 | **サイドロードアプリの「制限付き設定」**：Android 13以降、ストア以外から入れたアプリはユーザー補助の有効化が既定でブロックされ、アプリ情報 →︙→「制限付き設定を許可」が必要。Android 15以降で対象が広がった可能性 | H | H | 一般知識（未検証） | セットアップに手順を明記。Phase 5の実機で文言・手順を確認して記録 |
| R-010 | **Android 16「高度な保護機能（Advanced Protection）」**を有効にすると、`isAccessibilityTool=false` のサービスが無効化される可能性 | M | M | 一般知識（未検証。Android 16 behavior changesページには記載なし） | 診断で「Accessibilityが有効にできない」場合の原因として案内。`isAccessibilityTool` を偽らない |
| R-011 | HyperOSのフローティングウィンドウ・分割画面・PiPで制限をすり抜ける | M | M | 一般知識 | Phase 5で検証。`typeWindowStateChanged` だけで検知できなければ `typeWindowsChanged` 追加の要否を評価（ただし内容取得は不要な範囲で） |
| R-012 | 端末時刻・タイムゾーンを変更してロックを終わらせられる | L | H | 仕様上必然 | 既知の制約として明記。`TIME_SET` を履歴に記録 |
| R-013 | **開発環境が未導入**（Android Studio / JDK / SDK / ADB なし） | H | H | 実測 | Phase 1前にユーザーがインストール（ROADMAP「前提作業」） |
| R-014 | XiaomiでADB経由のインストールに「USB経由でインストール」許可（Miアカウント・SIM等の条件）が必要な場合がある | L | M | 一般知識 | 原典どおりGoogle Drive経由のAPK手動インストールを基本経路にする |
| R-015 | Doze中はアラームが遅延し得る（`AllowWhileIdle`でも頻度制限あり） | M | M | 公式（Dozeで遅延）／詳細は一般知識 | 境界は数時間間隔なので頻度制限に当たりにくい。画面消灯中の遅延は「画面点灯時チェック」で補完。Phase 4で実測 |
| R-016 | HyperOSで `BOOT_COMPLETED` が「自動起動」未許可だと届かない可能性 | H | M | 一般知識 | 自動起動許可をセットアップ必須項目に。届かなかった場合もアプリ起動時・A11y接続時の `reconcile` で回復 |
| R-017 | 着信・アラーム鳴動画面が想定外のパッケージ（Xiaomi独自）で表示され、オーバーレイが覆う | H | M | 一般知識 | Keyguard中は非表示、例外を実機観測で追加、Phase 5で着信・アラームを必須テスト |
| R-018 | Android「設定」アプリを遮断した状態でGLIに不具合が出ると、復旧がセーフモード頼みになる | H | L | 設計上 | Q-3：セーフモードでA11y無効化できることをPhase 5で実機確認できた場合のみ遮断 |
| R-019 | targetSdk 36の edge-to-edge 強制・predictive back既定有効 [公式] によるUI崩れ | L | H | 公式 | Composeで最初からinsets対応 |
| R-020 | 署名鍵の紛失で更新不能 | M | L | 一般知識 | README記載の保管手順、Phase 7で鍵バックアップを受け入れ条件に |
| R-021 | Xiaomi「セカンドスペース」等の別ユーザー環境ではGLIが動いていない | L | M | 一般知識 | 既知の制約 |

## 3. 未検証事項（Phase別の検証タスク）

| 事項 | 検証Phase | 方法 |
|---|---|---|
| 実機のHyperOS/Androidバージョン・API Level | Phase 1 | 端末の「デバイス情報」またはadb `getprop`（読み取りのみ） |
| exact alarm権限の設定画面遷移とHyperOS上の表記 | Phase 4 | 実機 |
| 画面消灯・Doze中の境界アラーム遅延の実測 | Phase 4 | 実機で複数夜 |
| 制限付き設定（R-009）の手順 | Phase 5 | 実機 |
| `typeWindowStateChanged` の配送：ホーム、最近のアプリ、通知タップ、分割、フローティング、PiP | Phase 5 | 実機 |
| オーバーレイがステータスバー・ナビゲーションを覆うか、タッチを完全に遮るか | Phase 5 | 実機 |
| Keyguard、緊急通報、着信、アラーム鳴動画面のパッケージ名 | Phase 5 | 実機観測（パッケージ名はメモリ上で確認し、ADRに記録） |
| HyperOSのセーフモード起動手順とA11yの状態 | Phase 5 | 実機 |
| 自動起動OFF時の `BOOT_COMPLETED` 配送 | Phase 4 | 実機 |
| スワイプ終了・メモリ解放後のA11y再接続 | Phase 5〜7 | 実機 |
| Device Ownerの登録可否（アカウント有無・Xiaomi固有制約） | Phase 8 | Emulator→予備端末 |
| Lock Task Modeでの着信・緊急通話の挙動（公式ページに記載なし） | Phase 8〜10 | Emulator→予備端末 |

## 4. Device Owner / Lock Task Mode の要点（Phase 8向けメモ）

- 許可パッケージは `DevicePolicyManager.setLockTaskPackages()` で設定 [公式]。
- `setLockTaskFeatures()` は渡さなかった機能を暗黙に無効化。未呼び出し時は `GLOBAL_ACTIONS`（電源メニュー）のみ有効。`HOME` は既定ランチャーが許可リストにないと何もしない。`OVERVIEW`/`NOTIFICATIONS` は `HOME` が必要 [公式]。
- 開始は Android 9+ で `ActivityOptions.setLockTaskEnabled(true)`、端末ロック中に開始しない。終了は許可リストからの削除、または開始したActivityの `stopLockTask()` [公式]。
- 公式ページは**着信・緊急通話・電話アプリの扱いに触れていない** → 既定電話アプリを許可リストに入れた場合の挙動を必ず検証する。
- `adb shell dpm set-device-owner` はアカウントが1つでもあると失敗するのが一般的 [一般知識] → 日常端末では初期化がほぼ必須。

## 5. Phase 5 で追加したリスク（エミュレータで観測）

| ID | リスク | 影響 | 確度 | 根拠 | 対策 |
|---|---|---|---|---|---|
| R-022 | System UI（通知ポップアップ・シェード）が出た直後の約8秒は制限画面が退く。その間は下のアプリが見える | L | H | 実測 | 安全（着信・アラームを隠さない）を優先した仕様。既知の制約 |
| R-023 | セーフモードで起動すると、GLI のユーザー補助の有効化設定が消え、通常起動後もオフのまま | M | H | 実測（エミュレータ） | 復旧手段として文書化。GLI は DEGRADED を表示。HyperOS は実機で確認（P5-6） |
| R-024 | 通話中・着信中・アラーム鳴動中は制限しない（その間ホームから他アプリも使える） | L | H | 設計＋実測 | 安全優先。既知の制約 |
| R-025 | アクセシビリティオーバーレイは System UI のポップアップより上に描画され得る（着信・アラームを隠す危険） | H | H | 実測 | SafetyAudioMonitor で通話・アラーム中は表示しない（修正済み、S6/S7 合格） |
