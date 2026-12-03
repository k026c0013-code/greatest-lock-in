# SECURITY AND PRIVACY — 権限・プライバシー・脅威モデル・復旧

## 1. 権限一覧（MVP）

| 権限 / 設定 | 種別 | 用途 | 付与方法 |
|---|---|---|---|
| `RECEIVE_BOOT_COMPLETED` | 通常（インストール時） | 再起動後の再評価・アラーム再登録 | 自動 |
| `SCHEDULE_EXACT_ALARM` | 特別なアクセス（ユーザー許可） | 境界時刻の正確な実行 | 設定画面（`ACTION_REQUEST_SCHEDULE_EXACT_ALARM`）。Android 13+をtargetする新規インストールでは**既定で未許可**（公式） |
| AccessibilityService | ユーザーが設定で有効化 | 前面アプリのパッケージ検知・制限オーバーレイ | 設定 → ユーザー補助。サイドロードアプリは事前に「制限付き設定を許可」が必要な可能性（未検証、R-009） |

| `SYSTEM_ALERT_WINDOW`（他のアプリの上に重ねて表示） | 特別なアクセス（ユーザー許可） | 制限画面を電源メニュー・通知・着信より**下**の層に描くため（ADR-006 改訂） | 設定画面 |
| `WRITE_SECURE_SETTINGS` | 開発用（adb でのみ許可可能） | 止められた自分のユーザー補助サービスを自動でオフ→オンし直すためだけに使う（ADR-016）。自分の項目以外は変更しない | PC から `adb shell pm grant io.github.k026c0013code.gli android.permission.WRITE_SECURE_SETTINGS`（任意。無ければ自動復旧なし） |

**要求しない**：`INTERNET`, `PACKAGE_USAGE_STATS`, `QUERY_ALL_PACKAGES`, `FOREGROUND_SERVICE`, `WAKE_LOCK`, `POST_NOTIFICATIONS`（MVPでは通知を出さない。DEGRADED通知が必要ならPhase 6で再検討）, 位置・連絡先・SMS・マイク・カメラ・通話履歴・通知アクセス。

`QUERY_ALL_PACKAGES` を避けるため、既定アプリ解決は `<queries>` に必要なintent（`ACTION_DIAL`, `AlarmClock.ACTION_SHOW_ALARMS`, `ACTION_MAIN`+`CATEGORY_HOME`）だけを宣言する。

Device Owner関連（`DeviceAdminReceiver`, `BIND_DEVICE_ADMIN`）はPhase 9まで宣言しない。

## 2. AccessibilityService 設定方針

```xml
<accessibility-service
    android:accessibilityEventTypes="typeWindowStateChanged"
    android:accessibilityFeedbackType="feedbackGeneric"
    android:canRetrieveWindowContent="false"
    android:notificationTimeout="100"
    android:description="@string/a11y_description" />
```

- 受け取るのは `AccessibilityEvent.getPackageName()` のみ。`getSource()`, `getText()`, `getRootInActiveWindow()`, `getWindows()` は呼ばない（公式：ウィンドウ内容の取得はこれらのAPI経由であり、取得能力の宣言が必要）。
- キーイベントフィルタ、ジェスチャ、スクリーンショット等のフラグは付けない。
- `isAccessibilityTool` は `false`（GLIは障害支援ツールではない。偽って宣言しない）。
- パッケージ名はメモリ上で比較に使うだけで保存しない。ログにも出さない。
- 説明画面に明記する：「取得するのは前面に出たアプリの識別子のみ。画面の文字・入力内容・通知内容・パスワード・スクリーンショットは取得しません。データは端末外に送信しません。」

## 3. プライバシー

- 完全ローカル。サーバー・解析SDK・広告SDK・アカウント登録なし。`INTERNET`権限なし（技術的に送信不能）。
- `lock_events` は時刻・種別・結果・エラーコードのみ。アプリ名・画面タイトル・入力内容を保存しない。
- 設定画面から「履歴を削除」「すべてのデータを削除」を提供。
- `android:allowBackup="false"`（端末移行で古いスケジュールが黙って復活し、権限未許可のまま「設定済み」に見えるのを防ぐ）。エクスポートはPhase 11でローカルファイルとして明示的に行う。

## 4. 脅威モデル（自己管理アプリとしての「回避」）

GLIの「攻撃者」は主に**誘惑に負けた将来の自分**である。悪意ある第三者からの防御は主目的ではない。

| 回避手段 | 通常モードで防げるか | 対応 |
|---|---|---|
| ホーム・戻る・最近のアプリで別アプリへ | 防ぐ（前面化イベントで再表示） | Phase 5で検証 |
| 通知タップで別アプリを開く | 防ぐ（前面化イベント） | 検証 |
| HyperOSのフローティングウィンドウ／分割画面 | **不明** | Phase 5で検証。防げなければ既知の制約 |
| ピクチャーインピクチャーで動画継続 | 防げない可能性が高い | 既知の制約 |
| 設定からAccessibilityを無効化 | 防げない（設定アプリを遮断すればロック中は困難。Q-3） | DEGRADED表示＋履歴記録 |
| アプリの強制停止・アンインストール | 防げない | 次回起動時に `last_reconcile_at` の空白として検出 |
| 端末時刻の変更 | 防げない | `TIME_SET` を履歴に記録 |
| セーフモード起動 | 防げない（サードパーティのA11yは無効になる見込み） | **復旧手段**として残す |
| 別ユーザー／セカンドスペース（Xiaomi） | 防げない | 既知の制約 |
| ADB | 防げない | 開発用。既知の制約 |

結論：通常モードは「衝動的な利用に摩擦を与える」レベル。UIでは「通常保護（ベストエフォート）」と表示する。

## 5. 安全要件（フェイルセーフ）

| 機能 | 要件 | 通常モードでの担保 |
|---|---|---|
| 緊急通話 | どの状態でも緊急通報できる（実装：Keyguard中は制限画面を出さない／制限画面の「緊急通報」ボタン＝`com.android.phone.EmergencyDialer.DIAL`、無ければ通常の電話／緊急ダイヤラー・緊急SOSのアプリを実行時に解決して常に許可／通話中は出さない） | `com.android.systemui`を例外。Keyguard表示中はオーバーレイを出さない（`KeyguardManager.isKeyguardLocked`）。実機検証 |
| 着信 | 着信UIで応答・拒否できる | 着信UIは既定電話アプリ（InCallService）→例外。**フルスクリーン着信のパッケージを実機確認** |
| 発信 | ロック中でも電話をかけられる | 制限画面に「電話」ボタン。既定電話アプリは例外 |
| アラーム | 鳴動・停止・スヌーズできる | 時計アプリ例外。鳴動画面のパッケージを実機確認 |
| 電源操作 | 電源メニュー・再起動・電源OFFが使える | キーイベントをフィルタしないため電源キーは奪わない |
| 復旧 | GLIの不具合時に通常状態へ戻せる | ①終了時刻で自動解除 ②セーフモード ③設定でA11y無効化（設定を遮断しない場合） ④ADB ⑤APK再インストール |

GLIがクラッシュした場合、オーバーレイはServiceのプロセスと共に消える（フェイルオープン）。OSがServiceを再バインドすると再適用される。

## 6. 復旧手順（Phase 6でアプリ内とREADMEに掲載）

1. 終了時刻を待つ（通常の解除）。
2. 制限画面から電話・時計は常に利用可能。
3. 不具合で解除されない場合：端末を再起動 → 改善しなければ**セーフモード**で起動（HyperOSでの手順はPhase 5で実機確認）し、設定 → ユーザー補助 → GLIをOFF、またはアンインストール。
4. PCがある場合：`adb shell pm uninstall <applicationId>`（USBデバッグ有効時のみ）。

## 7. Device Owner（Phase 8以降の原則）

- 適用前にポリシー一覧・影響・解除方法を表示し、明示的な同意を得る。
- `LOCK_TASK_FEATURE_GLOBAL_ACTIONS`（電源メニュー）と `KEYGUARD` を無効化しない。公式：`setLockTaskFeatures()` は渡さなかった機能を暗黙に無効化し、GLOBAL_ACTIONSを外すと通常は電源OFFできなくなる。`LOCK_TASK_FEATURE_NONE` は使わない。
- 解除経路（DPCからのDevice Owner解除、出荷時リセット）を実装・検証してから実機に適用する。
- 日常利用中のXiaomi 14Tを初期化する操作は、ユーザーの明示的許可なしに行わない。
