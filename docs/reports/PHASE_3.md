# Phase 3 報告 — スケジュール判定エンジン

（ロードマップの推奨順序に従い、Phase 2より先に実施）

## 1. フェーズ結果
- 判定：**PASS**
- 実施：`ScheduleEvaluator`（純粋関数）、`ScheduleValidator`、`LockSchedule`モデル、`TimeSource`（時刻注入）、状態モデル `ProtectionStatus` と導出ロジック `ProtectionStatusDeriver`。

## 2. 変更ファイル
- `domain/model/LockSchedule.kt` — スケジュールモデル（半開区間、開始曜日に帰属）
- `domain/port/TimeSource.kt` — System/Fixed 実装。ゾーンは毎回 `ZoneId.systemDefault()` を読み直す（TZ変更に追従）
- `domain/schedule/ScheduleValidator.kt` — start==end、曜日空、範囲外、名前長
- `domain/schedule/ScheduleEvaluator.kt` — 前日〜9日先の区間生成、和集合マージ（接触も結合）、次境界、探索範囲限界フラグ、DST解決
- `domain/state/ProtectionStatus.kt` — 3軸状態の導出（STATE_MODEL §2の表）
- テスト3ファイル

## 3. 検証結果
- `gradlew.bat testDebugUnitTest` → BUILD SUCCESSFUL
- 40件／失敗0：ScheduleEvaluatorTest 25、PropertyTest 1（400ケース×各30点以上をオラクルと照合、境界で状態が反転することを検証）、ProtectionStatusDeriverTest 12（全組み合わせ網羅含む）、DeviceOwner 2
- ミューテーション確認：「前日を見ない」「終了時刻を含める」「接触区間を結合しない」の3種のバグをそれぞれ注入 → いずれもテストが失敗（検出力あり）。注入後に元へ戻したことをgit diffで確認。
- Android非依存：domain層はjava.time／Kotlin標準のみ。JVMユニットテストのみで実行。

## 4. 受け入れ条件
| 条件 | 判定 | 根拠 |
|---|---|---|
| M-1の18ケースすべて成功 | PASS | ScheduleEvaluatorTest 01〜18 |
| Phase 0追加ケース（19〜24） | PASS | 接触、曜日空、DSTギャップ/重複、途切れない区間、0:00 |
| UI/OSに依存せずテスト可能 | PASS | JVMテスト、TimeSource注入 |
| 状態モデルの実装 | PASS | ACTIVEは「予定内＋全能力＋受理済み」のときだけ（全組み合わせで検証） |

## 5. リスク・残課題
- 探索範囲（9日）を超えて途切れずロックが続く設定では「解除予定」は表示せず再評価時刻として扱う（`boundaryIsHorizonLimited`）。UIはPhase 6で対応。
- DSTは日本では発生しないため、実運用での確認は不要（テストで担保）。

## 6. 次フェーズ
Phase 2（データ層・スケジュール編集UI）。
