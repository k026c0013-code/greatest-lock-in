# Phase 7 報告 — 標準モード統合テスト・MVP リリース準備

## 1. フェーズ結果
- 判定：**PARTIAL**
- PC とエミュレータでできることはすべて完了。**Xiaomi 14T 実機での確認（M-5 の実機項目、7日間の実使用、電池消費）は未実施**のため、MVP の最終合格はまだ出せない。
- 実施：署名付き Release APK（鍵はリポジトリ外）、Release 版（R8 縮小）の動作確認、導入・更新・復旧手順（docs/INSTALL.md）、既知の制約（docs/KNOWN_LIMITATIONS.md）、実機チェックリスト（docs/DEVICE_CHECKLIST.md）。

## 2. 成果物
- `app\build\outputs\apk\release\app-release.apk`（約2.7MB、署名済み。権限：SCHEDULE_EXACT_ALARM、RECEIVE_BOOT_COMPLETED のみ）
- 署名鍵：`C:\Users\yamat\.gli-signing\gli-release.jks`（RSA 4096、有効期限100年、パスワードは同フォルダの keystore.properties）
- docs/INSTALL.md、docs/KNOWN_LIMITATIONS.md、docs/DEVICE_CHECKLIST.md、各フェーズ報告

## 3. Release 版で見つけて直した問題
- GLI が前面にある状態でユーザー補助サービスが（再）接続すると、GLI 自身に制限画面が出た → MainActivity の resumed 状態をフラグで保持し、接続時に参照（Phase 6 の onResume 通知と合わせて両方の順序に対応）。GLI 表示中にサービスをオフ→オンして 0 枚を確認。

## 4. M-5 受け入れ基準
| 基準 | 判定 | 根拠 |
|---|---|---|
| スケジュール判定ユニットテストがすべて成功 | PASS | 70件／失敗0（判定エンジン26＋オラクル照合、ミューテーション確認済み） |
| APK がクリーンビルドできる | PASS | assembleDebug / assembleRelease |
| Xiaomi 14T へインストールして初回セットアップできる | NOT TESTED | 実機未接続 → P1, P6-1 |
| スケジュール保存・再起動後の保持 | PASS（エミュレータ） | Phase 2。実機は P2-3 |
| 正確なアラーム権限の不足を検出・表示 | PASS（エミュレータ） | Phase 4 A2/A4 |
| 実機で開始・終了の自動遷移を複数回確認 | NOT TESTED（エミュレータでは複数回 PASS） | 実機は P4-2/3/6 |
| 通常アプリへの切替を検知し遮断（代表的な複数アプリ） | PASS（エミュレータ：Chrome、YouTube、ランチャー等） | Phase 5。実機は P5-2 |
| 電話・緊急通報・アラームを妨げない | PASS（エミュレータ：着信応答/拒否、PIN画面の緊急通報、アラーム停止） | Phase 5 S5〜S7。実機は P5-4/5/7 |
| ユーザー補助停止・権限喪失時に保護不完全を表示 | PASS（エミュレータ） | Phase 4 A4、Phase 5 S9 |
| 再起動・時刻変更・HyperOS バックグラウンド制御の結果を記録 | PARTIAL | 再起動・時刻変更はエミュレータで記録。HyperOS は P4-5, P5 |
| 既知の制約・失敗ケース・復旧手順の文書化 | PASS | INSTALL.md、KNOWN_LIMITATIONS.md、RISKS.md |
| （追加）最低7日の実使用 | NOT TESTED | 実機が必要 |

## 5. 次の一歩（ユーザー作業）
1. `app-release.apk` を Xiaomi 14T に入れて docs/DEVICE_CHECKLIST.md を上から確認し、結果を教えてください（OK/NG と気付いたことだけで十分）。
2. 署名鍵フォルダ `C:\Users\yamat\.gli-signing\` を2か所以上にバックアップ。
3. 実機で問題が出たら修正し、7日間の実使用を経て Phase 7 を PASS にする。

## 6. Phase 8 について
Phase 8（Device Owner の調査）は Phase 7 の合格後に開始する（原典の順序）。文書のみの調査で端末には触れないため、希望があれば先行して進めることも可能。

## 追記（ユーザー要望：緊急通報を必ずできるように）
- 穴：画面ロック解除中に電源メニュー／緊急SOSから開く緊急ダイヤラーは電話アプリとは別パッケージで、例外に入っていなかった。
- 対応：制限画面の一番上に赤い「緊急通報」ボタン（緊急ダイヤラーを直接開く。無い端末では通常の電話）。緊急ダイヤラー（`com.android.phone.EmergencyDialer.DIAL`）と緊急SOS（`android.telephony.action.EMERGENCY_ASSISTANCE`）を実行時に解決して常に許可。
- エミュレータ確認：ボタン → `com.android.phone/.EmergencyDialer` 表示・制限画面0枚。解除状態での緊急SOS画面・緊急ダイヤラー直接起動も0枚。
- 実機確認：DEVICE_CHECKLIST P5-7（発信はしない）。
