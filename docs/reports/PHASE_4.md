# Phase 4 報告 — AlarmManager・OSイベント復旧

## 1. フェーズ結果
- 判定：**PASS**（エミュレータ Android 16 / API 36 で全項目確認。HyperOS固有の挙動は DEVICE_CHECKLIST P4）
- 実施：`ScheduleCoordinator.reconcile()`（単一の再評価経路、Mutexで直列化、冪等）、`AndroidAlarmScheduler`（固定PendingIntentで常に1件、権限なしは非正確アラームにフォールバックしDEGRADED表示）、`BoundaryAlarmReceiver`／`SystemEventReceiver`（BOOT_COMPLETED、MY_PACKAGE_REPLACED、TIME_SET、TIMEZONE_CHANGED、正確アラーム権限変更）、`AndroidCapabilityPort`、状態遷移の一度きり記録（DataStoreに直前状態を保存）、イベント保持（90日／5000件）、ホームの診断カード、履歴画面。

## 2. 変更ファイル
- `domain/port/Ports.kt`, `domain/usecase/ScheduleCoordinator.kt`, `domain/model/AppSettings.kt`（LastKnownState）, `LockEvent.kt`（RECONCILE_FAILED）, `ProtectionState.kt`（ALARM_FAILED）
- `system/alarm/AndroidAlarmScheduler.kt`, `system/Receivers.kt`, `system/permission/AndroidCapabilityPort.kt`
- `data/datastore/DataStoreSettingsRepository.kt`, `domain/repository/Repositories.kt`
- `presentation/home/*`, `presentation/history/HistoryScreen.kt`, `presentation/common/StatusTexts.kt`, `GliNavHost.kt`, `AppContainer.kt`
- `AndroidManifest.xml`：`RECEIVE_BOOT_COMPLETED`, `SCHEDULE_EXACT_ALARM`, 非公開Receiver×2
- テスト：`ScheduleCoordinatorTest`（12）

## 3. 検証結果
- ユニットテスト 63件／失敗0（Coordinator 12件：冪等性、重複受信、並行20回、遷移イベント1回、権限喪失/回復、アラーム失敗、例外→FAILED、遅延アラームの補正 など）
- エミュレータ実測（`dumpsys alarm` と履歴画面で確認）：

| TEST_PLAN | 内容 | 結果 |
|---|---|---|
| A1 | アプリを裏にして時刻を06:59:30へ → 07:00に境界アラーム発火 → 「ロック時間終了・予定時刻」記録、次回 11/17 23:00 を正確アラームで再登録 | PASS |
| A2 | 新規インストール直後は権限なし → 非正確アラーム（window=+1h）、ホームに「準備不足」と理由、許可ボタン | PASS |
| A3 | 設定画面で許可 → 権限変更ブロードキャストで即再登録（window=0, exactAllowReason=permission）、「権限が許可された」記録 | PASS |
| A4 | uid単位で取り消し → システムがアラームを消去、アプリを開くとDEGRADED表示・非正確で再登録 | PASS |
| A5 | 強制ディープDoze中に07:00の境界 → 発火・次回再登録 | PASS |
| A6 | 再起動 → BOOT_COMPLETED で再登録（エミュレータでは起動完了から約170秒後。システムのブロードキャスト配送待ち） | PASS |
| A7 | 時刻変更（TIME_SET）・タイムゾーン変更（UTC→JST）→ 新しいローカル時刻で再登録 | PASS |
| A8 | アプリ更新（上書きインストール）→ MY_PACKAGE_REPLACED で「復旧」記録・再登録 | PASS |
| A9 | 同じブロードキャストを5回連続 → 待機アラームは1件のまま | PASS |
| A10 | HyperOS 自動起動OFFでの再起動 | NOT TESTED（実機のみ、P4-5） |

## 4. 受け入れ条件
| 条件 | 判定 | 根拠 |
|---|---|---|
| 権限あり／なし双方の挙動が正しい | PASS | A2〜A4 |
| 境界アラームが二重登録されない | PASS | A9、固定PendingIntent、Coordinator並行テスト |
| 再起動後に次回予定が再構築される | PASS（エミュレータ） | A6。HyperOSは P4-4/P4-5 |
| 時刻・TZ・更新・権限変更後に再評価 | PASS | A3, A7, A8 |
| 例外を握りつぶさない | PASS | RECONCILE_FAILED / ALARM_FAILED を記録しFAILED/DEGRADED表示 |

## 5. リスク・残課題
- テスト手順の注意：`appops set <pkg>` はパッケージ単位で、設定画面のトグル（uid単位）が優先される。取り消しの再現には `appops set --uid` を使う。
- 再起動直後は BOOT_COMPLETED の配送に時間がかかる（エミュレータで約3分）。その間に境界があっても、配送後の再評価で状態は正される。
- 境界アラームが遅延・欠落した場合の補完（前面化イベント・画面点灯時のチェック）は Phase 5/6 で Accessibility Service に接続する。
- 「初回セットアップ未完了」は Phase 6 のセットアップで解消する。

## 6. 次フェーズ
Phase 5（AccessibilityService の技術検証・制限PoC）。
