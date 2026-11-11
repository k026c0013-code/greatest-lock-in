# Greatest Lock-in（GLI）

自分で決めた時間帯（例：休息時間）に、スマートフォンの通常アプリ利用を自動で制限する個人用のAndroidアプリ。
「意志力ではなく環境を設計する」ための自己管理インフラ。

> **現在のステータス：Phase 7（MVPリリース準備）PARTIAL。エミュレータ（Android 16）で全機能を確認済み、Xiaomi 14T 実機での確認待ち。** 導入は [docs/INSTALL.md](docs/INSTALL.md)、制約は [docs/KNOWN_LIMITATIONS.md](docs/KNOWN_LIMITATIONS.md)、実機確認は [docs/DEVICE_CHECKLIST.md](docs/DEVICE_CHECKLIST.md)、各フェーズの報告は docs/reports/。
> 基準仕様は「GLI MASTER SPECIFICATION v2.0」（ユーザー提示）。整理版は [docs/REQUIREMENTS.md](docs/REQUIREMENTS.md)。

## 何をするアプリか

- ユーザーが曜日・開始・終了時刻を設定する（例：毎日 23:00〜翌07:00）。値はアプリに埋め込まない。
- 区間に入ると、電話・アラーム・緊急通話・システムUIを除く通常アプリの前面化を検知し、制限画面で操作を遮る。
- 終了時刻に自動で通常状態へ戻る。再起動・時刻変更・権限変更の後は状態を再計算する。
- 制限が効いていないときは「保護中」と表示しない。

## 保護の強さ（重要）

| モード | 方式 | 強制力 | 時期 |
|---|---|---|---|
| 通常保護（MVP） | AccessibilityService + アクセシビリティオーバーレイ | **ベストエフォート**。Android設定からサービスを無効化・アプリを強制停止／削除・セーフモード等で回避できる | Phase 5〜7 |
| 管理対象保護 | Device Owner + Lock Task Mode | 強いが「絶対に解除不能」ではない。登録に端末初期化が必要になる可能性が高い | Phase 8〜10（別判断） |

## ドキュメント

| ファイル | 内容 |
|---|---|
| [docs/REQUIREMENTS.md](docs/REQUIREMENTS.md) | 要件の正式版（FR/NFR、境界仕様） |
| [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md) | レイヤー、コンポーネント、データフロー、データモデル |
| [docs/STATE_MODEL.md](docs/STATE_MODEL.md) | 3軸の状態モデル、遷移、スケジュール判定アルゴリズム |
| [docs/SECURITY_AND_PRIVACY.md](docs/SECURITY_AND_PRIVACY.md) | 権限、プライバシー、脅威モデル、安全要件、復旧 |
| [docs/ROADMAP.md](docs/ROADMAP.md) | Phase 0〜12、依存関係、受け入れ条件 |
| [docs/DECISIONS.md](docs/DECISIONS.md) | ADR（技術選定と設計判断） |
| [docs/RISKS.md](docs/RISKS.md) | リスク・未検証事項 |
| [docs/TEST_PLAN.md](docs/TEST_PLAN.md) | ユニット・結合・実機テスト計画 |

## 開発環境（想定）

- Windows 11 + Android Studio（安定版）+ 同梱JBR（JDK 17以上）
- Android SDK Platform 36 / Build-Tools / Platform-Tools（adb）
- Kotlin + Jetpack Compose（Material 3）、Gradle Kotlin DSL、単一モジュール

## ビルド・導入

前提：Android Studio（2026.2.2で確認）と Android SDK Platform 36。`local.properties` に `sdk.dir` を書く（Android Studioで開けば自動生成）。

```powershell
# JDKはAndroid Studio同梱のJBRを使う
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat assembleDebug          # → app\build\outputs\apk\debug\app-debug.apk
.\gradlew.bat testDebugUnitTest      # JVMユニットテスト
```

| 項目 | 値 |
|---|---|
| applicationId | `io.github.k026c0013code.gli` |
| minSdk / targetSdk / compileSdk | 34 / 36 / 36 |
| 主要バージョン | AGP 9.5.1、Gradle 9.9.0、Kotlin 2.4.21、Compose BOM 2026.09.00（`gradle/libs.versions.toml`で固定） |

導入：

1. `app-debug.apk` をGoogle Drive等でXiaomi 14Tへ転送し、ファイルアプリから開いてインストール（「不明なアプリのインストール」の許可が必要）。
2. USB接続できる場合は `adb install -r app\build\outputs\apk\debug\app-debug.apk` でも可（Xiaomiでは開発者オプションの「USB経由でインストール」が必要な場合がある）。
3. デバッグ版とリリース版は署名が異なるため、切り替えるときは一度アンインストールが必要。

## ソースと鍵の管理

- ソースはGitで管理する（Phase 1で `git init` と `.gitignore` 整備）。Google DriveはAPK受け渡し専用で、ソースの唯一のバックアップにしない。
- Release署名鍵（keystore）とパスワードはリポジトリに入れない。**鍵を紛失すると同じアプリとして更新インストールできなくなり、一度アンインストール（＝設定・履歴消去）が必要になる。** Device Owner化後に鍵を失うと更新不能になり影響が大きい。鍵はリポジトリ外の2か所以上（例：暗号化した外部メディア＋パスワードマネージャ）に保管する。
- MVPはインターネット権限を要求しない。
