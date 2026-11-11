# Phase 5 報告（途中経過）— AccessibilityService 技術検証・標準制限PoC

## 1. 状態
- 判定：**PARTIAL（作業中断）**。ユーザーの指示で一区切りとして停止。PoCの主要項目はエミュレータで合格。
- 採用可否（暫定）：**採用**。前面アプリ検知＋アクセシビリティオーバーレイは Android 16 エミュレータで期待どおり機能した。HyperOS実機での確認が残る。

## 2. 実装したもの
- `GliAccessibilityService`（typeWindowStateChanged のみ、canRetrieveWindowContent=false、isAccessibilityTool=false。dumpsysで capabilities=0 を確認）
- `LockOverlayController`（TYPE_ACCESSIBILITY_OVERLAY、0枚か1枚、ステータスバーは覆わない、電話・時計ボタン）
- `ExemptPackageResolver`（既定電話＝TelecomManager、時計＝SHOW_ALARMS解決、設定、AOSPのsystemui/phone/telecom＝システムアプリのみ、IMEは中立）
- `StandardRestrictionController`（望ましい状態を保持し、接続中のサービスに適用）
- Keyguard中・画面OFFではオーバーレイを出さない／画面点灯・ロック解除・前面化時に遅延境界チェック
- 診断カードにユーザー補助の状態と設定画面への導線

## 3. エミュレータ（Android 16 / API 36）での結果
| ID | 内容 | 結果 |
|---|---|---|
| S1 | Chrome・YouTube（の権限ダイアログ）・ランチャー → 制限画面 | PASS |
| S2 | 制限画面の下のアプリにタップが届かない（ChromeのURL欄でIMEが出ない） | PASS |
| S3 | GLI自身でループしない（GLI前面で0枚） | PASS |
| S4 | 時計・電話（ボタン経由）・設定は遮らない | PASS |
| S5 | ロック画面・PIN画面・緊急ダイヤラー（com.google.android.apps.safetyhub、例外リスト外）を覆わない＝Keyguard規則で保護 | PASS |
| S8 | 電源キーはフィルタしない（設計上） | PASS（設計） |
| S9 | ユーザー補助OFF → オーバーレイ消滅、ホームに「準備不足」 | PASS |
| S10 | 再ON → 制限復帰 | PASS |
| S11 | 12回の連続切替後もオーバーレイ1枚 | PASS |
| S12 | 通知シェード・クイック設定を開くと一時的に非表示、閉じると復帰 | PASS（分割画面・フローティング・PiPは未検証） |
| S13 | ロック開始時刻に一般アプリ使用中 → 即遮断／終了時刻に自動解除 | PASS |
| S6/S7 | 着信・アラーム鳴動 | NOT TESTED |
| S16 | セーフモードでの復旧（Q-3判断用） | NOT TESTED（エミュレータがセーフモード再起動中にクラッシュ） |

## 4. 残作業（再開時）
- エミュレータ再起動（`persist.sys.safemode` を 0 に戻すこと）、セーフモード確認、着信（`adb emu gsm call`）・アラーム鳴動テスト
- ADR-006/007 を Accepted に更新、観測したパッケージを記録
- ユニットテスト追加（例外判定ロジックの切り出し）
