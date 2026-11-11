# Phase 2 報告 — データ層・スケジュール編集UI

## 1. フェーズ結果
- 判定：**PASS**（エミュレータ API 36 で確認。Xiaomi実機は DEVICE_CHECKLIST P2）
- 実施：Room（schedules / lock_events、スキーマv1をエクスポート）、DataStore（設定）、リポジトリ、編集ユースケース `ScheduleEditor`、ホーム画面のスケジュール一覧と予定状態、編集画面（時刻ピッカー24h、曜日チップ、有効スイッチ、バリデーション、今後3回のプレビュー、「保存するとすぐロックが始まる」警告、削除確認）。

## 2. 変更ファイル
- `data/room/*`（Entity、DAO、GliDatabase v1）、`app/schemas/.../1.json`
- `data/repository/*`（Room実装、曜日ビットマスク変換）、`data/datastore/DataStoreSettingsRepository.kt`
- `domain/model/LockEvent.kt`, `AppSettings.kt`, `domain/repository/Repositories.kt`, `domain/usecase/ScheduleEditor.kt`
- `presentation/home/*`, `presentation/schedule/*`, `presentation/common/*`, `GliNavHost.kt`, `AppContainer.kt`
- テスト：`ScheduleEditorTest`(9), `DaysMaskTest`(2), `RoomRepositoryTest`(androidTest, 2)

## 3. 検証結果
- `assembleDebug testDebugUnitTest assembleDebugAndroidTest` → BUILD SUCCESSFUL。ユニットテスト 51件／失敗0。
- `connectedDebugAndroidTest`（エミュレータ Android 16 / API 36）→ Room結合テスト 2件成功。
- 画面操作（adbでタップ、スクリーンショットで目視確認）：
  - 空の状態の説明表示 → OK
  - 曜日を全部外す → エラー文言表示、保存ボタン無効 → OK
  - 火曜のみ 23:00〜07:00、今=水曜01:54 → プレビュー1件目が「11/10(火)23:00〜11/11(水)07:00」（前日分の評価が正しい）、即時ロック警告表示 → OK
  - 保存 → 強制終了 → 再起動：「予定上のロック時間内」「解除予定 11/11(水) 07:00」、追加ボタン無効、一覧に保持 → OK
  - ロック中にスケジュールをタップ → 編集画面が開かない → OK
  - エミュレータ再起動後も保持 → OK
- 保護状態は「未構成（現在は制限していません）」と明示し、制限中と誤表示しない。

## 4. 受け入れ条件
| 条件 | 判定 | 根拠 |
|---|---|---|
| アプリ再起動・端末再起動後も設定保持 | PASS（エミュレータ） | 上記。実機は P2-3 |
| 不正な時間設定を保存できない | PASS | Validator＋UI＋ユースケース三重、テスト |
| 保存前プレビュー | PASS | 今後3回の区間（9日以内） |
| ロック中の編集禁止（FR-007） | PASS | UIだけでなく `ScheduleEditor` でも拒否（テスト済み） |
| 初期状態は無効 | PASS | 新規作成の既定は「有効オフ」 |

## 5. リスク・残課題
- エミュレータはソフトウェア描画のため System UI が頻繁に「応答なし」になる（GLIとは無関係）。
- スケジュールを保存しても、まだアラームによる自動切替はない（Phase 4）。
- `connectedDebugAndroidTest` は終了時にアプリをアンインストールする。手動確認の前には必ず再インストールする。

## 6. 次フェーズ
Phase 4（AlarmManager・OSイベント復旧）。
