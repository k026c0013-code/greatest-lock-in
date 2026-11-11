# Phase 5 報告 — AccessibilityService 技術検証・標準制限PoC

## 1. フェーズ結果
- 判定：**PASS**（エミュレータ Android 16 / API 36。HyperOS 実機の確認は DEVICE_CHECKLIST P5）
- 採用可否：**採用**。前面アプリ検知（パッケージ名のみ）＋ TYPE_ACCESSIBILITY_OVERLAY で、一般アプリの遮断と安全機能の両立を確認。本実装（Phase 6）へ進む。

## 2. 実装
- `GliAccessibilityService`：typeWindowStateChanged のみ、canRetrieveWindowContent=false、isAccessibilityTool=false（dumpsys で capabilities=0 を確認）
- `LockOverlayController`：オーバーレイは0枚か1枚、ステータスバーは覆わない、「電話」「時計・アラーム」ボタン
- `ExemptPackageResolver`：既定電話（TelecomManager）、時計（SHOW_ALARMS）、設定、AOSP の phone/telecom（システムアプリのみ）、IME＝中立、System UI＝一時的（transient）
- `SafetyAudioMonitor`：権限なしで「着信中・通話中・アラーム鳴動中」を検出（AudioManager のモードと再生用途のみ）
- `CoverPolicy`：表示判定を純粋関数化。安全条件（Keyguard／通話・アラーム／System UI 直後）が常に優先
- `StandardRestrictionController`：Coordinator からの望ましい状態をサービスへ適用
- 遅延境界チェック（前面化・画面点灯・ロック解除時）

## 3. エミュレータでの結果
| ID | 内容 | 結果 |
|---|---|---|
| S1 | Chrome・YouTube（の権限ダイアログ）・ランチャー → 制限画面 | PASS |
| S2 | 下のアプリにタップが届かない | PASS |
| S3 | GLI 自身でループしない | PASS |
| S4 | 時計・電話（ボタン経由）・設定は遮らない | PASS |
| S5 | ロック画面・PIN画面・緊急ダイヤラーを覆わない（緊急ダイヤラーは例外リスト外の別パッケージ → Keyguard 規則で保護） | PASS |
| S6 | 着信：鳴動中は制限画面なしでポップアップから応答・拒否可。拒否後4秒で復帰。通話中は出さない。終話で復帰 | PASS（修正後） |
| S7 | 画面ON中のアラーム：ポップアップの Snooze/Stop が操作可。停止後5秒以内に復帰 | PASS（修正後） |
| S8 | 電源キーはフィルタしない | PASS（設計） |
| S9 | ユーザー補助OFF → 消える・「準備不足」表示 | PASS |
| S10 | 再ON → 復帰 | PASS |
| S11 | 連続切替12回後も1枚 | PASS |
| S12 | 通知シェード・クイック設定：開くと退避、閉じて約8秒で復帰 | PASS（分割画面・フローティング・PiP は未検証） |
| S13 | ロック開始時に一般アプリ使用中 → 即遮断／終了時刻に自動解除 | PASS |
| S16 | セーフモード：GLI のサービスはバインドされず、有効化もできない | PASS |
| — | ユニットテスト（CoverPolicy 5件を追加、合計68件） | PASS |

## 4. テストで見つけて直した問題
1. **着信ポップアップを「拒否」すると制限画面が戻らない抜け道**：System UI を前面アプリ扱いしていたため。→ System UI は「一時的」扱いにして前面判定を変えず、約8秒後に再判定。
2. **System UI を単純に無視すると、着信ポップアップが制限画面の下に隠れて応答できない（危険）**：この方式は不採用。→ 通話・アラーム中は制限画面を絶対に出さない安全ルール（SafetyAudioMonitor）を追加。

## 5. 新たに分かった制約（docs/RISKS.md に追記）
- **セーフモードで起動すると、GLI のユーザー補助の有効化設定そのものが消え、通常起動に戻ってもオフのまま**（R-023）。復旧手段としては確実だが回避手段にもなる。その場合も GLI は「準備不足」と表示する。
- 通話中は制限しない（安全優先。R-024）。
- System UI が出た直後の約8秒間は制限画面が退く（R-022）。
- 緊急ダイヤラーのパッケージは端末ごとに異なる（エミュレータでは `com.google.android.apps.safetyhub`）。パッケージ名ではなく「Keyguard 中は出さない」規則で守る。

## 6. Q-2 / Q-3 の判断
- Q-2（ランチャー遮断）：**遮断で確定**。制限画面の「電話」「時計・アラーム」ボタンから例外アプリへ移動できることを確認。
- Q-3（設定アプリ遮断）：エミュレータではセーフモードでの解除を確認できた。ただし HyperOS のセーフモード手順と挙動は実機で未確認のため、**当面は設定アプリを遮断しない**。実機で P5-6 を確認後に再判断する。

## 7. 次フェーズ
Phase 6（標準モード本実装・初回セットアップ・HyperOS ガイド）。
