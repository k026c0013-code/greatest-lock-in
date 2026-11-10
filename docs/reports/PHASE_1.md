# Phase 1 報告 — Androidプロジェクト基盤

## 1. フェーズ結果
- 判定：**PARTIAL**（PC側の条件はすべてPASS。実機インストール・起動は実機未接続のため NOT TESTED）
- 実施：Android Studio 2026.2.2 / SDK（Platform 36・37、platform-tools、emulator）導入、Gitリポジトリ作成、Kotlin+Compose単一モジュールプロジェクト作成、依存バージョン固定、最小画面遷移、制限方式インターフェースとDevice Ownerプレースホルダ。

## 2. 変更ファイル
- `settings.gradle.kts`, `build.gradle.kts`, `gradle.properties`, `gradle/libs.versions.toml`, `gradle/wrapper/*`, `gradlew(.bat)` — ビルド基盤（Gradle 9.9.0、配布物のSHA-256固定）
- `app/build.gradle.kts` — applicationId `io.github.k026c0013code.gli`、minSdk 34 / targetSdk 36 / compileSdk 37
- `app/src/main/AndroidManifest.xml` — 権限なし、`allowBackup=false`、DeviceAdminReceiverなし
- `GliApplication.kt`, `AppContainer.kt` — 手動DI
- `domain/state/ProtectionState.kt` — 3軸の状態enum
- `enforcement/api/RestrictionController.kt`, `enforcement/deviceowner/DeviceOwnerRestrictionController.kt`
- `presentation/` — テーマ、NavHost、ホーム、このアプリについて
- `res/` — テーマ、色、アダプティブアイコン、バックアップ除外ルール
- `.gitignore`, `.gitattributes`, `README.md`（ビルド手順）, `docs/DECISIONS.md`（ADR-002追記）, `docs/DEVICE_CHECKLIST.md`

## 3. 検証結果
- `gradlew.bat assembleDebug testDebugUnitTest` → BUILD SUCCESSFUL
- ユニットテスト：2件中2件成功
- `apkanalyzer manifest permissions`：`<applicationId>.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION` のみ（androidx.coreが自動追加する、自アプリ署名でのみ使える内部権限。ユーザー向け権限なし）
- min-sdk 34 / target-sdk 36 を確認
- 実機確認：なし（`adb devices` で端末なし）

## 4. 受け入れ条件
| 条件 | 判定 | 根拠 |
|---|---|---|
| クリーンビルド成功 | PASS | 上記ビルド |
| Xiaomi 14Tにインストール・起動成功 | NOT TESTED | 実機未接続 → DEVICE_CHECKLIST P1-1〜P1-6 |
| 不要権限なし | PASS | apkanalyzer |
| Gitと.gitignore | PASS | keystore・local.properties・buildを除外 |
| READMEにビルド・APK出力手順 | PASS | README「ビルド・導入」 |
| Device Owner拡張点（登録はしない） | PASS | プレースホルダは常に利用不可を返す（テスト済み） |

## 5. リスク・残課題
- compileSdk 37（ADR-002追記）。targetSdk 36は不変。
- エミュレータ用システムイメージが回線不安定でダウンロード失敗（再試行中）。
- 初回ビルド時にメモリ逼迫でビルドが停止された → Gradle 2GB / Kotlin 1GB に制限。

## 6. 次フェーズ
推奨順序どおり Phase 3（スケジュール判定エンジン）へ進む。実機項目はDEVICE_CHECKLISTで後追い確認。
