package io.github.k026c0013code.gli.presentation.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.k026c0013code.gli.domain.repository.ScheduleRepository
import io.github.k026c0013code.gli.domain.repository.SettingsRepository
import io.github.k026c0013code.gli.domain.state.DegradationReason
import io.github.k026c0013code.gli.domain.state.ProtectionStatus
import io.github.k026c0013code.gli.domain.usecase.ReconcileTrigger
import io.github.k026c0013code.gli.domain.usecase.ScheduleCoordinator
import io.github.k026c0013code.gli.presentation.common.SystemIntents
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class OnboardingState(val status: ProtectionStatus? = null, val scheduleCount: Int = 0) {
    val exactAlarmOk get() = status != null && DegradationReason.EXACT_ALARM_DENIED !in status.reasons
    val accessibilityOk get() = status != null &&
        DegradationReason.ACCESSIBILITY_DISABLED !in status.reasons &&
        DegradationReason.ACCESSIBILITY_NOT_CONNECTED !in status.reasons
    val overlayOk get() = status != null && DegradationReason.OVERLAY_PERMISSION_DENIED !in status.reasons
}

class OnboardingViewModel(
    schedules: ScheduleRepository,
    private val settings: SettingsRepository,
    private val coordinator: ScheduleCoordinator,
) : ViewModel() {
    val state: StateFlow<OnboardingState> =
        combine(coordinator.status, schedules.observeSchedules()) { s, list -> OnboardingState(s, list.size) }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OnboardingState())

    fun refresh() {
        viewModelScope.launch { coordinator.reconcile(ReconcileTrigger.APP_OPEN) }
    }

    fun complete(onDone: () -> Unit) {
        viewModelScope.launch {
            settings.setOnboardingCompleted(true)
            coordinator.reconcile(ReconcileTrigger.APP_OPEN)
            onDone()
        }
    }
}

/**
 * First-run setup (D-1). Never starts a lock by itself: schedules stay disabled until the user enables one.
 * Steps 1, 3, 4, 5 and 6 are required; creating a schedule (2) can be done here or later.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OnboardingScreen(viewModel: OnboardingViewModel, allowedApps: List<String>, onAddSchedule: () -> Unit, onFinished: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    LifecycleResumeEffect(Unit) {
        viewModel.refresh() // permissions may have changed in Settings
        onPauseOrDispose { }
    }
    var understood by rememberSaveable { mutableStateOf(false) }
    var batteryChecked by rememberSaveable { mutableStateOf(false) }
    var exemptChecked by rememberSaveable { mutableStateOf(false) }
    val canFinish = understood && state.exactAlarmOk && state.accessibilityOk && state.overlayOk &&
        batteryChecked && exemptChecked

    Scaffold(topBar = { TopAppBar(title = { Text("はじめに") }) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Step("1. Greatest Lock-in について", done = understood) {
                Text("あなたが決めた時間帯（例：休息時間）に、通常のアプリを自動で制限します。開始と終了は時刻どおりに自動で切り替わります。")
                Text("これは「通常保護（ベストエフォート）」です。端末の設定からこの機能をオフにしたり、アプリを削除したりすれば解除できます。完全に解除できない仕組みではありません。")
                Text("ロック中に使えるのは電話と緊急通報だけです。時計・設定・メッセージ等は使えません（鳴っているアラームは止められます）。アラームはロック開始前に設定してください。")
                CheckRow("理解しました", understood) { understood = it }
            }
            Step("2. スケジュール（あとからでも可）", done = state.scheduleCount > 0) {
                Text(if (state.scheduleCount > 0) "${state.scheduleCount}件のスケジュールがあります。" else "まだありません。")
                Text("作成しても「有効」をオンにするまでロックは始まりません。")
                OutlinedButton(onClick = onAddSchedule) { Text("スケジュールを作成") }
            }
            Step("3. アラームとリマインダー", done = state.exactAlarmOk) {
                Text("ロックの開始・終了を時刻どおりに切り替えるために必要です。許可がないと数分〜1時間遅れることがあります。")
                if (!state.exactAlarmOk) {
                    Button(onClick = { SystemIntents.open(ctx, SystemIntents.exactAlarm(ctx)) }) { Text("設定を開いて許可する") }
                }
            }
            Step("4. アプリ制限機能（ユーザー補助）", done = state.accessibilityOk) {
                Text("ロック時間中、通常のアプリの前に制限画面を出すために使います。")
                Text("取得するのは「いま前面に出たアプリの識別子」だけです。画面の文字・入力した文字・通知の内容・パスワードは取得せず、端末の外にも送りません。")
                Text("設定 → ユーザー補助（またはアクセシビリティ）→ ダウンロードしたアプリ →「Greatest Lock-in アプリ制限」をオンにしてください。")
                Text(
                    "「制限付き設定」と表示されてオンにできない場合：設定 → アプリ → Greatest Lock-in → 右上の︙ →「制限付き設定を許可」を押してから、もう一度オンにしてください。",
                    style = MaterialTheme.typography.bodySmall,
                )
                if (!state.accessibilityOk) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { SystemIntents.open(ctx, SystemIntents.accessibility()) }) { Text("ユーザー補助を開く") }
                        OutlinedButton(onClick = { SystemIntents.open(ctx, SystemIntents.appDetails(ctx)) }) { Text("アプリ情報") }
                    }
                }
            }
            Step("4b. 他のアプリの上に重ねて表示", done = state.overlayOk) {
                Text("制限画面を表示するために使います。この方式だと、電源メニュー・通知・着信の表示が必ず制限画面より上に出るため、緊急時や電源操作を妨げません。")
                if (!state.overlayOk) {
                    Button(onClick = { SystemIntents.open(ctx, SystemIntents.overlay(ctx)) }) { Text("設定を開いて許可する") }
                }
            }
            Step("5. 電池と自動起動（Xiaomi / HyperOS）", done = batteryChecked) {
                Text("HyperOS などでは、電池の節約のためにアプリが止められ、時刻どおりに切り替わらないことがあります。")
                Text("・アプリ情報 →「自動起動」をオン")
                Text("・アプリ情報 → バッテリーセーバー（省電力）→「制限なし」")
                Text("画面の名前は端末やOSのバージョンによって異なります。", style = MaterialTheme.typography.bodySmall)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { SystemIntents.open(ctx, SystemIntents.appDetails(ctx)) }) { Text("アプリ情報") }
                    OutlinedButton(onClick = { SystemIntents.open(ctx, SystemIntents.batteryOptimization()) }) { Text("電池の最適化") }
                }
                CheckRow("設定を確認しました", batteryChecked) { batteryChecked = it }
            }
            Step("6. 常に使える機能の確認", done = exemptChecked) {
                allowedApps.forEach { Text("・$it") }
                Text("下のボタンで電話が開けることを確かめてください。")
                OutlinedButton(onClick = { SystemIntents.open(ctx, SystemIntents.dial()) }) { Text("電話を開く") }
                CheckRow("電話が開けることを確認しました", exemptChecked) { exemptChecked = it }
            }
            Button(onClick = { viewModel.complete(onFinished) }, enabled = canFinish, modifier = Modifier.fillMaxWidth()) {
                Text("セットアップを完了")
            }
            if (!canFinish) {
                Text("1・3・4・4b・5・6 が完了すると押せるようになります。", style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun Step(title: String, done: Boolean, content: @Composable () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                (if (done) "✓ " else "○ ") + title,
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.semantics { heading() },
            )
            content()
        }
    }
}

@Composable
private fun CheckRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    // The whole row is the touch target (and one accessibility node), not just the small box.
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onChange),
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Text(label)
    }
}
