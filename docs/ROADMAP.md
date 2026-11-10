# ROADMAP — Phase 0〜12

各Phaseは前Phaseの完了条件を満たし、**ユーザーが開始を指示してから**着手する。報告形式は原典 PART Q。

## 依存関係

```text
P0 設計 ─► [前提作業：開発環境導入] ─► P1 基盤 ─┬─► P3 判定エンジン ─┬─► P4 Alarm/OSイベント ─┐
                                                 └─► P2 データ/UI ────┘                        │
                                                 └─► P5 Accessibility PoC（P1後に着手可）──────┤
                                                                                                ▼
                                                                     P6 標準モード本実装 ─► P7 統合テスト/MVP
                                                                                                │
                      P8 Device Owner調査（P7後。Emulator/予備端末）─► P9 DPC基盤 ─► P10 Lock Task
                                                                                                │
                                                                      P11 統計・運用 ─► P12 拡張（別要件）
```

推奨順序：P1 → P3（純粋ロジックを先に固める）→ P2 → P4 → P5 → P6 → P7。
最大の実現可能性リスク（P5）を早く潰したい場合は、P1直後にP5を前倒ししてもよい。

## 前提作業（Phase 1の前・ユーザー操作／承認が必要）

Phase 0時点の環境（実測）：Windows 11 Pro 26300 / Core Ultra 5 135H / RAM 15.5GB / C: 空き約278GB / Git 2.56 / Hyper-V有効 / Smart App Control OFF。
**Android Studio・JDK・Android SDK・ADB・Gradleは未導入。**

1. Android Studio 安定版をインストール（winget または公式サイト）。同梱JBRを使う。
2. SDK Managerで Android SDK Platform 36、Build-Tools、Platform-Tools（adb）、Android Emulator を導入。
3. （任意）API 36のエミュレータイメージを作成。結合テストとPhase 8の検証で使う。
4. 実機：Xiaomi 14Tで、APKを開くアプリ（ファイル/Drive）に「不明なアプリのインストール」を許可。USBデバッグは任意（読み取り確認・ログ取得に便利）。

## Phase一覧

| Phase | 名称 | 主な成果物 | 完了条件（要約） |
|---|---|---|---|
| 0 | 環境調査・基本設計 | docs一式 | 実装可能/不可能/未検証の区別、モード別の責務と限界、SDK・構成案、リスク対策。実装なし |
| 1 | Androidプロジェクト基盤 | 起動する最小APK、`libs.versions.toml`、`.gitignore`、README手順、`RestrictionController`雛形 | クリーンビルド成功、Xiaomi 14Tにインストール・起動、不要権限なし、実機のOS/APIを記録 |
| 2 | データ層・スケジュール編集UI | Room/DataStore、編集画面、バリデーション、プレビュー | 再起動後も保持、不正入力（start==end、曜日空）を保存できない |
| 3 | スケジュール判定エンジン | `ScheduleEvaluator`、状態モデル、ユニットテスト | M-1全ケース＋追加ケース合格、Android非依存でJVMテスト実行 |
| 4 | AlarmManager・OSイベント復旧 | `AlarmScheduler`、Receiver群、診断の基礎 | 権限あり/なしの双方で正しい状態、二重登録なし、再起動・時刻変更・TZ変更・更新後に再構築（実機） |
| 5 | Accessibility技術検証・PoC | PoC、実機テスト結果、採用可否レポート | 代表的アプリの検知・遮断を実機確認、制約一覧、例外パッケージの実測。**不採用条件**：着信・緊急通報・アラームを妨げる回避不能な問題、または主要アプリの前面化を安定検知できない場合は本実装へ進まず代替方式を調査 |
| 6 | 標準モード本実装・セットアップ | `StandardRestrictionController`、ロック画面、セットアップ、診断、HyperOSガイド | 通常アプリを遮断、例外を妨げない、権限不足で正しく `DEGRADED` |
| 7 | 統合テスト・MVPリリース | 署名付きAPK、テストレポート、既知制限、導入・復旧手順 | 原典 M-5 全項目合格、最低7日の実使用、署名鍵のバックアップ確認 |
| 8 | Device Owner調査・検証計画 | 実現可能性レポート、検証・復旧手順 | リスク・初期化の可能性・代替案を理解できる報告。実機の初期化・登録はしない |
| 9 | DPC基盤 | `DeviceAdminReceiver`、DPMラッパー、登録診断 | 検証環境でのみ登録確認、通常モードへの悪影響なし |
| 10 | Lock Task強化ロック | 強化モード、端末別許可リスト、復旧手順 | 検証環境で制限が機能し、電話・緊急通報・アラーム・電源・復旧が維持される。満たさない限り実機適用しない |
| 11 | 統計・運用性 | 統計、履歴、エクスポート、保持期間 | 実記録に基づき、推定値を事実として表示しない |
| 12 | 自己管理プラットフォーム化 | 別途要件定義 | ロック信頼性を損なわない場合のみ |

## Phase 0で追加・明確化した点

詳細タスクは原典 PART N に従う。追加点：

- **Phase 1**：applicationId（Q-8）と minSdk（Q-1）の確定、依存バージョン固定とADR-002追記、`android:allowBackup="false"`、`<queries>` の最小宣言。DeviceAdminReceiverはmanifestに入れない（ADR-010）。
- **Phase 3**：`TimeSource` 注入。DST/TZテストは固定ゾーン（例 `America/New_York`）で行う。
- **Phase 4**：`ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED`、`TIME_SET`、`TIMEZONE_CHANGED`、`MY_PACKAGE_REPLACED`、`BOOT_COMPLETED` を受信。`adb shell dumpsys alarm` で登録が1件であることを確認。
- **Phase 5**：Q-2（ランチャー遮断）、Q-3（設定アプリ遮断）、R-009/R-011/R-017 の検証、`performGlobalAction(HOME)` 併用の比較。
