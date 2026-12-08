package io.github.k026c0013code.gli.presentation.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.k026c0013code.gli.domain.usecase.DataReset
import io.github.k026c0013code.gli.domain.usecase.ResetResult
import io.github.k026c0013code.gli.domain.usecase.ScheduleEditor
import io.github.k026c0013code.gli.system.admin.GliDeviceAdminReceiver
import androidx.lifecycle.compose.LifecycleResumeEffect
import io.github.k026c0013code.gli.presentation.common.SystemIntents
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class SettingsViewModel(private val reset: DataReset, private val editor: ScheduleEditor) : ViewModel() {
    private val _message = MutableStateFlow<String?>(null)
    val message = _message.asStateFlow()

    fun clearHistory() = run(reset::clearHistory, "履歴を削除しました。")
    fun clearAll(onDone: () -> Unit) = run(reset::clearAll, "すべてのデータを削除しました。", onDone)
    /** Switching the guard off is refused during a lock, like every other way out (FR-007). */
    fun disableUninstallGuard(onAllowed: () -> Unit) {
        viewModelScope.launch {
            if (editor.lockedUntil() != null) {
                _message.value = "ロック時間中は解除できません。"
            } else {
                onAllowed()
                _message.value = "アンインストール防止を解除しました。"
            }
        }
    }

    fun consume() {
        _message.value = null
    }

    private fun run(op: suspend () -> ResetResult, ok: String, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _message.value = when (op()) {
                ResetResult.Done -> ok.also { onDone() }
                ResetResult.LockedNow -> "ロック時間中は削除できません。"
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    allowedApps: List<String>,
    autoRecoveryEnabled: Boolean,
    onBack: () -> Unit,
    onRedoSetup: () -> Unit,
    onAllDataCleared: () -> Unit,
) {
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var confirm by remember { mutableStateOf<String?>(null) }
    val ctx = LocalContext.current
    val version = remember { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }
    var guardActive by remember { mutableStateOf(GliDeviceAdminReceiver.isActive(ctx)) }
    LifecycleResumeEffect(Unit) {
        guardActive = GliDeviceAdminReceiver.isActive(ctx) // may have changed in the system dialog
        onPauseOrDispose { }
    }
    LaunchedEffect(message) {
        message?.let {
            snackbar.showSnackbar(it)
            viewModel.consume()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("設定") },
                navigationIcon = { TextButton(onClick = onBack) { Text("戻る") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Section("保護方式：通常保護（ベストエフォート）") {
                Text("ユーザー補助の仕組みで、ロック時間中に通常のアプリの前へ制限画面を出します。")
                Text("次の方法では解除できてしまいます：ユーザー補助をオフにする、アプリを強制停止・削除する（アンインストール防止が有効なら、ロック時間外に設定から解除した後のみ）、セーフモードで起動する（オフになったままになります）、端末の時刻を変える。解除された場合、ホーム画面は「準備不足」と表示します。")
                Text("管理対象モード（Device Owner）は現在使っていません。", style = MaterialTheme.typography.bodySmall)
            }
            Section("止まったときの自動復旧") {
                Text("HyperOS などは、ユーザー補助がオンのままでも裏でアプリ制限機能を止めてしまうことがあります。自動復旧が有効なら、GLI が定期的に確認して自動でオン・オフし直します（ロック中は5分ごと）。")
                if (autoRecoveryEnabled) {
                    Text("✓ 自動復旧：有効", style = MaterialTheme.typography.bodyMedium)
                } else {
                    Text("✕ 自動復旧：無効（パソコンから一度だけ許可が必要）", style = MaterialTheme.typography.bodyMedium)
                    Text("USBデバッグを有効にしてパソコンにつなぎ、次を実行してください：", style = MaterialTheme.typography.bodySmall)
                    Text("adb shell pm grant ${ctx.packageName} android.permission.WRITE_SECURE_SETTINGS", style = MaterialTheme.typography.bodySmall)
                    Text("Xiaomi の場合は開発者オプションの「USBデバッグ（セキュリティ設定）」もオンにする必要があります。", style = MaterialTheme.typography.bodySmall)
                }
                Text("あわせて推奨（Xiaomi / HyperOS）：アプリ情報で「自動起動」をオン、「バッテリーセーバー」を「制限なし」にする。最近使ったアプリ画面で GLI を長押しして鍵をかける。", style = MaterialTheme.typography.bodySmall)
            }
            Section("アンインストール防止") {
                Text("有効にすると、設定の「デバイス管理アプリ」でオフにしない限り GLI を削除できません。ロック中は設定アプリが使えないので、ロック中に削除することはできなくなります。削除するとスケジュールがリセットされるので、うっかり削除を防ぎます。")
                Text("端末を操作・消去する権限は使いません。", style = MaterialTheme.typography.bodySmall)
                if (guardActive) {
                    Text("✓ アンインストール防止：有効", style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(
                        onClick = {
                            viewModel.disableUninstallGuard {
                                GliDeviceAdminReceiver.deactivate(ctx)
                                guardActive = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("解除する（ロック時間外のみ）") }
                } else {
                    Text("✕ アンインストール防止：無効", style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(
                        onClick = { SystemIntents.open(ctx, GliDeviceAdminReceiver.requestIntent(ctx)) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("有効にする") }
                }
            }
            Section("常に使える機能") {
                allowedApps.forEach { Text("・$it") }
            }
            Section("困ったときの解除方法") {
                Text("1. 終了時刻を待つ（自動で解除されます）。")
                Text("2. 制限画面の「緊急通報」「電話」はいつでも使えます。")
                Text("3. 不具合で解除されないとき：端末を再起動。直らなければセーフモードで起動してください（ロック中は設定アプリも使えないため、これが唯一の手段です）。セーフモードでは制限が止まるので、設定からアプリを削除するかユーザー補助をオフにできます。")
                Text("4. パソコンがある場合：adb でアプリを削除できます（USBデバッグが有効な場合）。アンインストール防止が有効なときは、先に設定 → デバイス管理アプリで GLI をオフにしてください。")
            }
            Section("プライバシー") {
                Text("インターネットに接続しません（権限もありません）。")
                Text("取得するのは前面に出たアプリの識別子だけで、保存も送信もしません。")
                Text("履歴には時刻・出来事の種類・結果だけを保存し、アプリ名や画面の内容は保存しません。履歴は90日で自動削除されます。")
            }
            Section("データ") {
                OutlinedButton(onClick = { confirm = "history" }, modifier = Modifier.fillMaxWidth()) { Text("履歴を削除") }
                OutlinedButton(onClick = { confirm = "all" }, modifier = Modifier.fillMaxWidth()) { Text("すべてのデータを削除") }
                OutlinedButton(onClick = onRedoSetup, modifier = Modifier.fillMaxWidth()) { Text("初回セットアップをもう一度見る") }
                Text("ロック時間中は削除できません。", style = MaterialTheme.typography.bodySmall)
            }
            Section("このアプリについて") {
                Text("Greatest Lock-in  バージョン $version")
                Text("個人利用のためのアプリです。", style = MaterialTheme.typography.bodySmall)
            }
        }
    }

    confirm?.let { kind ->
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text(if (kind == "all") "すべてのデータを削除しますか？" else "履歴を削除しますか？") },
            text = {
                Text(
                    if (kind == "all") "スケジュール・履歴・設定をすべて削除します。元に戻せません。" else "これまでの履歴を削除します。元に戻せません。",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirm = null
                    if (kind == "all") viewModel.clearAll(onAllDataCleared) else viewModel.clearHistory()
                }) { Text("削除") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("キャンセル") } },
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
            content()
        }
    }
}
