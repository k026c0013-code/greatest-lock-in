# DECISIONS — ADR（技術選定と設計判断）

状態：Proposed（Phase 0の提案）／Accepted（ユーザー承認後）／Superseded。
根拠の種類：**[公式]**＝Android公式資料で確認、**[一般知識]**＝一次資料未確認、Phase内で検証が必要、**[実機]**＝実機で確認済み。

---

## ADR-001 言語・UI・ビルド構成
- 状態：Proposed
- 決定：Kotlin + Jetpack Compose（Material 3）、Gradle Kotlin DSL、Version Catalog（`libs.versions.toml`）、単一モジュール `:app`。
- 理由：原典 C-2 に一致。1端末・個人利用でマルチモジュールは過剰。パッケージ境界で責務を分ければ十分。
- 却下：マルチモジュール（ビルド複雑化）、XML View（Compose標準化の流れに反する）。

## ADR-002 SDKレベル
- 状態：Proposed（minSdkはユーザー判断 Q-1）
- 決定：`compileSdk = 36`, `targetSdk = 36`, `minSdk = 34`。
- 理由：
  - 対象はAndroid 16（API 36）のXiaomi 14Tのみ。
  - minSdk 34以上なら、exact alarm権限が「新規インストールで既定未許可」の挙動に統一され [公式]、API 31〜33の分岐とテストが不要。
  - targetSdk 36では edge-to-edge が強制（オプトアウト不可）、predictive backが既定で有効 [公式]。Compose＋`enableEdgeToEdge()` と `BackHandler`/`OnBackPressedDispatcher` 前提で設計する。
- 代替：minSdk 31（Android 12）。将来他端末にも配るなら検討。
- バージョン固定：AGP / Kotlin / Compose BOM / Room / DataStore の具体的バージョンは、Phase 1開始時にインストールしたAndroid Studio安定版が推奨する組み合わせから選び、`libs.versions.toml` に固定してこのADRに追記する（Phase 0時点では開発環境が未導入のため推測で書かない）。API 36のコンパイルには相応に新しいAGPが必要。

### 追記（Phase 1, 2026-11-11）— Accepted
- ユーザー承認：minSdk 34。
- 固定バージョン（2026-11-10時点の安定版）：AGP 9.5.1 / Gradle 9.9.0 / Kotlin 2.4.21 / Compose BOM 2026.09.00 / core-ktx 1.19.1 / activity-compose 1.13.0 / lifecycle 2.11.0 / navigation-compose 2.10.2 / coroutines 1.11.0。Phase 2用：Room 2.8.5 / KSP 2.3.13 / DataStore 1.3.0。
- **compileSdk を 36 → 37 に変更**：core-ktx 1.19.1・activity 1.13.0・lifecycle 2.11.0 が「compileSdk 37以上」を要求したため（AARメタデータ検査で実測）。compileSdkはコンパイル時に参照できるAPIを広げるだけで、実行時の挙動は targetSdk（**36のまま**）で決まる。原典 C-3「compileSdkはAPI 36を基準」とは差異があるが、targetSdk 36・Android 16端末での挙動は変わらない。代替案（ライブラリを1世代古くしてcompileSdk 36を維持）は、セキュリティ修正を取り込めないため不採用。
- JDK：Android Studio同梱JBR 25でGradleを実行し、Java/Kotlinのバイトコードは17をターゲットにする。

## ADR-003 永続化
- 状態：Proposed
- 決定：スケジュールとイベント履歴は Room、単純な設定は DataStore（Preferences）。
- 理由：複数スケジュール・履歴の検索/削除・保持期間管理・スキーマmigrationが必要（NFR-003）。DataStore単独でJSON保存すると移行とクエリが手作業になる。
- 却下：SharedPreferences（非推奨の同期I/O）、DataStore単独（履歴管理が煩雑）。
- 付記：Roomのスキーマを `schemas/` に出力しGit管理する（`exportSchema = true`）。

## ADR-004 DI
- 状態：Proposed
- 決定：手書きの `AppContainer`。Hilt/Koinは使わない。
- 理由：コンポーネント数が少ない。AccessibilityService/Receiverからは `applicationContext as GliApplication` で取得できる。依存とビルド時間を増やさない。

## ADR-005 時刻制御（境界アラーム）
- 状態：Proposed
- 決定：`AlarmManager.setExactAndAllowWhileIdle(RTC_WAKEUP, …)` ＋ `SCHEDULE_EXACT_ALARM`。単一の固定 `PendingIntent`（明示的Broadcast、`FLAG_IMMUTABLE`）で常に「次の境界1件」だけを登録する。
- 根拠：
  - Android 12+をtargetするアプリはexact alarmに「アラームとリマインダー」権限が必要で、ないと `SecurityException` [公式]。
  - 新規インストールでは既定で未許可 [公式] → セットアップで設定画面へ誘導し、`canScheduleExactAlarms()` で確認。
  - 付与時に `ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED` が届くので再登録する [公式]。
  - 取り消し時はアプリが停止され、将来のexact alarmは全てキャンセルされる [公式]。→ 次回起動時の `reconcile` で `DEGRADED(EXACT_ALARM_DENIED)` を検出。
  - 再起動でアラームは全消去 [公式] → `BOOT_COMPLETED` で再登録。
- 補完：アラームが遅延した場合に備え、Accessibilityの前面化イベントと画面点灯時に `now >= nextBoundary` をチェックして再評価する（ポーリングではない。ARCHITECTURE §4）。
- 却下：
  - `setAlarmClock()`：Dozeに強いが、ステータスバーにアラームアイコンが出て時計ウィジェットの「次のアラーム」表示を乗っ取り、ユーザーの本物の目覚ましと混同させる。Phase 4の実機結果でDoze遅延が問題になった場合のみ再検討。
  - `USE_EXACT_ALARM`：自動付与・取り消し不可だが、用途が限定されたポリシー対象 [公式]。原典方針に従い不採用（Q-5）。
  - WorkManager／定期ポーリング：時刻精度不足、原典で禁止。

## ADR-006 通常モードの制限方式
- 状態：**Accepted（Phase 5、エミュレータ API 36 で検証。HyperOS 実機は DEVICE_CHECKLIST P5）**
- 追記（Phase 5）：表示判定は `CoverPolicy` に集約。安全条件（Keyguard 中／通話・着信・アラーム鳴動中〔`SafetyAudioMonitor`：AudioManager のモードと再生用途のみ、権限不要〕／System UI 表示直後8秒）は常に制限より優先。System UI を単純に無視すると着信ポップアップが制限画面の下に隠れることを実測したため（R-025）。`performGlobalAction(HOME)` 併用は不要と判断（オーバーレイ単独で遮断できた）。
- 決定：AccessibilityService（`typeWindowStateChanged` のみ、`canRetrieveWindowContent=false`）でイベントの `packageName` を受け、例外以外なら `TYPE_ACCESSIBILITY_OVERLAY` の全画面ウィンドウを1枚表示する。
- 根拠：`TYPE_ACCESSIBILITY_OVERLAY` は「接続済みAccessibilityServiceだけが重ねられる、ユーザー操作を遮るためのウィンドウ」[公式]。`SYSTEM_ALERT_WINDOW` 不要。
- Phase 5で比較検証する補助策：`performGlobalAction(GLOBAL_ACTION_HOME)` [公式に存在] で対象アプリを背面へ送る方式との併用。ランチャー遮断（Q-2）と組み合わせると挙動が変わるため実機で決める。
- 却下：`UsageStatsManager` のポーリング（原典で禁止、遅延あり、追加権限）、`SYSTEM_ALERT_WINDOW`（不要な強い権限）。

## ADR-007 例外アプリの決定
- 状態：Proposed
- 決定：実行時に解決し、ハードコードしない。
  - 電話：`RoleManager.ROLE_DIALER` の保持者（＋`ACTION_DIAL`の解決先）
  - 時計：`AlarmClock.ACTION_SHOW_ALARMS` の解決先（鳴動画面が別パッケージなら実機確認後に追加）
  - システムUI：`com.android.systemui`（AOSPの固定パッケージ。HyperOSで同一か実機確認）
  - IME：`InputMethodManager.getEnabledInputMethodList()` のパッケージ（中立扱い：前面状態を変更しない）
  - GLI自身：中立扱い（自己ループ防止）
  - Xiaomi固有のシステムパッケージ（例：セキュリティ・電話の着信画面など）は**Phase 5の実機観測で特定し、パッケージ名・HyperOSバージョン・理由をこのADRに追記**してから許可する。
- 理由：原典 FR-006。
- 追記（Phase 5、エミュレータ観測）：既定電話 `com.google.android.dialer`、時計 `com.google.android.deskclock`、設定 `com.android.settings`、緊急ダイヤラー `com.google.android.apps.safetyhub`（例外リスト外。Keyguard 規則で保護されるため追加不要）。`com.android.systemui` は例外ではなく transient（前面判定を変えず一時退避）として扱う。Xiaomi 実機のパッケージは P5 で記録する。

## ADR-008 Direct Boot
- 状態：Proposed
- 決定：対応しない。`BOOT_COMPLETED`（初回ロック解除後）で復旧する。
- 理由：初回ロック解除前はユーザーがアプリを使えないため、制限の必要がない。Direct Boot対応はストレージ分離（device-protected storage）で複雑化する。
- 制約：再起動直後〜初回解除までの境界アラームは失われるが、初回解除後の `BOOT_COMPLETED` で再評価するため状態は正される。

## ADR-009 時刻モデル
- 状態：Proposed
- 決定：スケジュールはローカル時刻（分単位）＋曜日集合。判定は `ZonedDateTime`（`ZoneId.systemDefault()`）、記録は `Instant`。区間は半開 `[start, end)`。日付またぎは開始日の曜日に属する。DSTは `java.time` の既定解決（ギャップは後ろへずらす、重複は早いオフセット）。
- テスト容易性：`TimeSource`（`Clock`＋`ZoneId`）を注入する。

## ADR-010 Device Owner への備え
- 状態：Proposed（Q-7）
- 決定：Phase 1では `RestrictionController` インターフェースと、常に「利用不可」を返す `DeviceOwnerRestrictionController` プレースホルダのみ置く。`DeviceAdminReceiver` の manifest 宣言と `device_admin.xml` は Phase 9 で追加する。
- 理由：MVPの権限・攻撃面を最小にする。宣言しても登録しなければ無害だが、利用しないコンポーネントを出荷しない。
- 変更（2026-12-08）：アンインストール防止のため、ポリシー無しの `DeviceAdminReceiver` を先に追加した（ADR-017）。

## ADR-011 曜日が空のスケジュール
- 状態：Proposed（Q-6）
- 決定：保存を拒否する。一時停止は `isEnabled=false` で表す。
- 理由：「保存できたのに一度も動かない」状態を作らない。

## ADR-012 通知
- 状態：Proposed
- 決定：MVPでは通知を出さない（`POST_NOTIFICATIONS` 不要）。DEGRADEDはアプリ起動時と制限画面で表示する。
- 再検討条件：Phase 7の実使用で「Accessibilityが黙って切れていたのに気付かない」事象が起きた場合、ロック開始時刻に `DEGRADED` なら通知する機能を追加する。

## ADR-013 バックアップ
- 状態：Proposed
- 決定：`android:allowBackup="false"`。データの持ち出しはPhase 11のローカルエクスポートで行う。

## ADR-014 ロック中に使えるのは電話だけ（ユーザー決定 2026-11-11）
- 状態：Accepted（ユーザー指示「本当に電話だけ。メッセージもいらん」）
- 決定：ロック中に許可するアプリは既定の電話アプリ（＋電話・通信の基盤、緊急ダイヤラー／緊急SOS）のみ。時計・設定・メッセージ等は制限する。通話中も他のアプリは制限する。
- 安全のため残す例外：ロック画面、電源メニュー・通知・着信／アラームのポップアップ（システム表示）、**鳴っている**着信とアラームの間は制限画面を出さない、GLI 自身の画面（状態確認のみ）。
- 原典 FR-006（時計を例外）との差異：アラームの「鳴動中の停止・スヌーズ」は引き続き可能。アラームの設定はロック開始前に行う必要がある。
- 影響：設定アプリが使えないため、GLI の不具合時の復旧手段は「終了時刻を待つ」「セーフモード」のみ（エミュレータで確認済み、Xiaomi は未確認）。

## ADR-006 改訂（2026-11-11）制限画面のウィンドウ種別
- 状態：Accepted
- 問題（実測）：`TYPE_ACCESSIBILITY_OVERLAY` は電源メニュー・通知パネル・着信ポップアップより上に描かれ、これらを隠した。Android 16 では電源メニュー表示時に `CLOSE_SYSTEM_DIALOGS(reason=globalactions)` も届かず、一時退避では防げなかった。
- 決定：制限画面は `TYPE_APPLICATION_OVERLAY`（権限「他のアプリの上に重ねて表示」= `SYSTEM_ALERT_WINDOW`）を**アプリの Context の WindowManager から**追加する。この層はロック画面・電源メニュー・通知・ポップアップより下に置かれる（ウィンドウの重なり順で実測確認）。アクセシビリティサービスの Context から追加すると種別を変えてもサービスのトークンに紐づき上位層に置かれるため不可（実測：token type=2032）。
- 権限が無い場合は従来のアクセシビリティオーバーレイで動作し、System UI 表示後8秒退避する。ただし「準備不足」と表示する（`OVERLAY_PERMISSION_DENIED`）。
- Phase 0 の「SYSTEM_ALERT_WINDOW は不要」を覆す。理由は安全（電源・緊急・着信を隠さない）。

## ADR-015 「鳴っている」の判定
- 状態：Accepted
- 決定：着信は `AudioManager.getMode()==MODE_RINGTONE`。アラーム・着信音は再生中プレーヤーの用途で判定するが、SDK に再生状態の API が無いため `AudioPlaybackConfiguration.toString()` の `state:started` を読む。形式が不明なら「鳴っている」とみなす（安全側＝制限画面を出さない）。
- 理由：待機中（idle）のプレーヤーまで数えると、電話アプリを開くだけで以後の制限が効かなくなる抜け道があった（2026-11-11 発見・修正）。

## ADR-016 止められたユーザー補助サービスの自動復旧（2026-11-27）
- 状態：Accepted
- 問題（実機 Xiaomi 14T / HyperOS 3 でユーザーが発見）：設定のユーザー補助「Greatest Lock-in アプリ制限」はオンのままなのに、ときどき「準備不足」（`ACCESSIBILITY_NOT_CONNECTED`）になり制限が効かなかった。オフ→オンで直る。HyperOS がプロセスを止めたあと、OS がサービスを再接続しないため（AOSP では再接続される）。ロック中は設定アプリも制限されるので、ユーザーが手で直すこともできない。毎回手で直す必要があるなら、意志力に頼らないというアプリの目的が成り立たない。
- 決定：
  1. `WRITE_SECURE_SETTINGS`（UI からは許可できない。PC から `adb shell pm grant` で一度だけ許可）を宣言する。許可されていれば、毎回の reconcile の最初に「設定ではオンなのに接続されていない」状態を検出し、2 秒待っても接続されなければ `ENABLED_ACCESSIBILITY_SERVICES` から**GLI 自身の項目だけ**を外して 0.8 秒後に戻す。これで OS がサービスを接続し直す。60 秒以内に 2 回は試さない。
  2. 項目を外してから戻すまでの処理は中断不可（NonCancellable）。外す前に「途中」の印をディスクに書き（commit）、プロセスが途中で死んだ場合は次の起動時に戻す。
  3. ロック中は境界アラームを監視役も兼ねさせ、最大 5 分ごとに起きて reconcile する（ロック中に止められても 5 分以内に復旧）。ロック外は境界時刻にだけ起きる（開始時刻に復旧してから制限する）。ホームの「次の切り替え予約」は監視の時刻ではなく本当の境界時刻を表示する。
  4. オフ→オンを実行したら `A11Y_RECOVERED`、設定の書き込みが拒否されたら `A11Y_RECOVERY_FAILED` を履歴に残す。実際に接続されたことは従来の `A11Y_CONNECTED` で残る。受信側の 9 秒制限に収めるため、接続の待ち時間は 1.5 秒まで（エミュレータでは接続に 5 秒以上かかり、待っている間に処理全体が打ち切られて履歴が残らなかった）。
- しないこと：ユーザーが自分でオフにしたサービスを勝手にオンに戻すことはしない（設定でオフ＝`isEnabledInSettings()==false` の場合は何もしない）。他のサービスの設定は触らない。
- 権限が無い場合：これまで通り「準備不足」と表示し、ホームと設定に許可の方法を表示する。
- 残る制約：HyperOS がアプリを「強制停止」状態にするとアラームも消えるため、次にアプリを開くか再起動するまで復旧できない。自動起動オン・バッテリー「制限なし」・最近使ったアプリでのロックを併用する（DEVICE_CHECKLIST P7-R）。

## ADR-017 アンインストールによるリセット対策（2026-12-08）
- 状態：Accepted（ユーザー要望「リセット対策も一緒にやって」「最初から書き込んであるファイルを入れてから設定をいじる方が早い」）
- 問題：実機でアプリを削除してしまい、スケジュール・ユーザー補助・WRITE_SECURE_SETTINGS など全部が消えた。入れ直すたびに手で設定し直すのは手間で、自己管理アプリとしても抜け道になる。
- 決定：
  1. **プリセット**：個人のスケジュールを `<repo>/preset/preset.txt`（git 管理外）に書き、ビルド時に APK の asset `preset.txt` として入れる。入れ直して初めて開いたとき（スケジュール 0 件かつ初回セットアップ未完了）だけ、全行を「有効」で登録し、初回セットアップ完了扱いにする（`PresetSeeder`）。1 行でも不正なら何もしない（半端に登録すると意図より緩いロックになるため）。既に使っている状態には絶対に触れない。
  2. **PC から一括設定**：`scripts/restore-phone.ps1` がワイヤレスデバッグで APK を入れ、WRITE_SECURE_SETTINGS・重ねて表示・正確なアラーム・ユーザー補助・電池の最適化除外・アンインストール防止を adb で設定し、アプリを 1 回開いてプリセットを登録させる。HyperOS の「自動起動」だけは adb で設定できないので手で行う。
  3. **アンインストール防止**：ポリシーを 1 つも宣言しない `DeviceAdminReceiver` を追加（ADR-010 の「Phase 9 まで宣言しない」を変更）。有効な間は、設定の「デバイス管理アプリ」でオフにするまで削除できない。ロック中は設定アプリが制限されるので、ロック中の削除はできなくなる。GLI の設定画面からの解除はロック時間外のみ。Device Owner ではない。
- 不採用：SAF でバックアップファイルを選んで復元する方式（手順が増える。ユーザー判断で上記に変更）。`allowBackup`（ADR-013 のまま。Xiaomi で復元されるか不確実）。
- 影響：復旧手段の「adb でアプリ削除」は、先にデバイス管理アプリをオフにする必要がある（`dpm remove-active-admin` は testOnly でないアプリには使えない）。セーフモードでは制限が止まるので設定からオフにできる。プリセット入りの APK は個人用で、GitHub のリリースには載せない。
