# Phase 6 報告 — 標準モード本実装・初回セットアップ

## 1. フェーズ結果
- 判定：**PASS**（エミュレータ Android 16 / API 36。HyperOS 実機は DEVICE_CHECKLIST P6）
- 実施：初回セットアップ（D-1）、設定画面（保護方式と限界・常に使える機能・解除方法・プライバシー・データ削除・セットアップ再表示・バージョン）、ロック中は拒否するデータ削除（`DataReset`）、HyperOS の電池・自動起動ガイド（標準の設定画面のみを開き、ベンダー固有のパスは文章で案内）、GLI 前面時の通知（`onResume` → サービス）、画面点灯時の例外アプリ再解決。

## 2. 変更ファイル
- `presentation/onboarding/OnboardingScreen.kt`（新規）、`presentation/settings/SettingsScreen.kt`（新規、旧 About を統合）、`presentation/common/SystemIntents.kt`（新規）
- `domain/usecase/DataReset.kt`（新規）、`ScheduleRepository.deleteAll`
- `GliNavHost.kt`（保存済みフラグで開始画面を決定、ちらつきなし）、`HomeScreen.kt`（セットアップ未完了の案内、設定へ）
- `MainActivity.kt`、`StandardRestrictionController.kt`、`GliAccessibilityService.kt`
- テスト：`DataResetTest`（2）。合計 70 件

## 3. 検証結果（エミュレータ）
| 内容 | 結果 |
|---|---|
| 新規インストール → 初回セットアップが表示され、アラーム登録もロック開始もしない | PASS |
| 必須項目（説明の理解・正確なアラーム・ユーザー補助・電池設定の確認・例外アプリの確認）が揃うまで「完了」は押せない | PASS |
| 完了 → ホーム（スケジュールなし＝「スケジュール未設定」、診断はすべて✓） | PASS |
| ロック区間内で有効なスケジュールを保存 → 警告どおり即時ロック、Chrome 遮断 | PASS |
| ロック中の「すべてのデータを削除」→ 拒否、データとアラームは残る | PASS（UI＋ユニットテスト） |
| GLI ⇔ Chrome を3往復 → GLI では制限画面0枚、Chrome では1枚 | PASS（修正後） |
| 07:00 に自動解除、次回 23:00 を登録 | PASS |

## 4. テストで見つけて直した問題
1. セットアップのチェック項目が小さな四角だけ反応し、文字をタップしても入らなかった → 行全体をタップ対象・1つのアクセシビリティ要素に変更。
2. ユーザー補助サービスの接続時にすでに GLI が前面にあると、GLI 自身に制限画面が出た → MainActivity.onResume からサービスへ直接知らせる。

## 5. 受け入れ条件
| 条件 | 判定 | 根拠 |
|---|---|---|
| 通常アプリを遮断する | PASS | Phase 5 S1/S13＋本フェーズの通し確認 |
| 例外機能を妨げない | PASS | Phase 5 S4〜S7（電話・時計・着信・アラーム・緊急通報） |
| 権限不足時に正しく DEGRADED | PASS | Phase 4 A2/A4、Phase 5 S9 |
| セットアップと権限診断 | PASS | 上表 |
| Xiaomi 向けガイド | PASS（実機での文言確認は P6-2） | 標準画面への導線＋文章 |

## 6. 残課題
- HyperOS 実機での確認（DEVICE_CHECKLIST P1〜P6）
- Phase 7：署名付き Release APK、7日間の実使用、全テストの一覧化
