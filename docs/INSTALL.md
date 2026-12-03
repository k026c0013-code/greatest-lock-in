# 導入・更新・復旧手順

## 1. どの APK を使うか
| 用途 | ファイル | 署名 |
|---|---|---|
| 普段使い | `app\build\outputs\apk\release\app-release.apk` | `C:\Users\yamat\.gli-signing\gli-release.jks`（リポジトリ外） |
| 開発中の確認 | `app\build\outputs\apk\debug\app-debug.apk` | Android SDK のデバッグ鍵 |

デバッグ版とリリース版は署名が違うため、上書きインストールできない。切り替えるときは一度アンインストールする（スケジュールと履歴は消える）。

## 2. 初回の導入（Xiaomi 14T）
1. `app-release.apk` を Google Drive 等で端末に送る。
2. ファイルアプリ（または Drive）から開き、「不明なアプリのインストール」を求められたら、そのアプリに許可を出してインストール。
3. Greatest Lock-in を開くと「はじめに」が表示されるので、上から順に進める。
   - 3. アラームとリマインダー → 許可
   - 4. ユーザー補助 → Greatest Lock-in アプリ制限をオン。**「制限付き設定」でオンにできない場合**は、設定 → アプリ → Greatest Lock-in → 右上︙ →「制限付き設定を許可」してからオンにする。
   - 4b. 他のアプリの上に重ねて表示 → 許可（電源メニュー・着信・通知を制限画面で隠さないために必要）
   - 5. アプリ情報で「自動起動」をオン、バッテリーセーバーを「制限なし」
   - 6. **自動復旧の許可（強く推奨）**：HyperOS は、ユーザー補助をオンにしたままでも裏で制限機能を止めることがある。PC から一度だけ次を実行すると、GLI が自動で直す（ADR-016）。Xiaomi は開発者オプションの「USBデバッグ」と「USBデバッグ（セキュリティ設定）」の両方をオンにしてから実行する。
     ```
     adb shell pm grant io.github.k026c0013code.gli android.permission.WRITE_SECURE_SETTINGS
     ```
     設定画面の「止まったときの自動復旧」が「✓ 有効」になれば完了。アンインストールすると許可は消える（上書き更新では残る）。
   - 7. 最近使ったアプリ画面で GLI を長押しして鍵をかける（一括削除で止められにくくする）
4. 「セットアップを完了」→ ホーム → 「追加」でスケジュールを作り、「有効」をオンにして保存。

## 3. 更新
同じ署名の新しい `app-release.apk` を上書きインストールする。スケジュール・履歴は残る。更新後、念のためホームの診断がすべて ✓ か確認する（ユーザー補助がオフになっていたらオンにする）。

## 4. 困ったとき（復旧）
1. 終了時刻を待つ（自動で解除）。
2. 制限画面の「緊急通報」「電話」はいつでも使える。着信やアラームが鳴っている間は制限画面は出ない。ロック中は設定アプリも使えない。
3. 解除されない不具合：端末を再起動 → それでもだめならセーフモードで起動（Android 標準の挙動では、セーフモードで GLI のユーザー補助は無効になり、通常起動に戻ってもオフのまま）→ 設定から GLI をアンインストールまたはユーザー補助をオフ。
4. PC がある場合：`adb uninstall io.github.k026c0013code.gli`

## 5. 署名鍵のバックアップ（重要）
- 鍵：`C:\Users\yamat\.gli-signing\gli-release.jks`
- パスワード：同じフォルダの `keystore.properties`
- **2か所以上**（例：暗号化した USB メモリ＋パスワードマネージャ）に保管する。Google Drive に置く場合は暗号化した ZIP にする。
- 鍵をなくすと、同じアプリとして更新できなくなる（アンインストールして入れ直し＝データ消去が必要）。
- 鍵ファイルとパスワードは Git に入れない（`.gitignore` 済み、そもそもリポジトリ外にある）。

## 6. ビルド（PC）
```powershell
$env:JAVA_HOME = "C:\Program Files\Android\Android Studio\jbr"
.\gradlew.bat testDebugUnitTest assembleRelease
```
署名設定は `~/.gli-signing/keystore.properties` があれば自動で使われる。別の場所なら `-PgliSigningProps=<path>`。
