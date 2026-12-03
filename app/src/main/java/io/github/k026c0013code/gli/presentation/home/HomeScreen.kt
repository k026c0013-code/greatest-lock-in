package io.github.k026c0013code.gli.presentation.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.k026c0013code.gli.domain.model.LockSchedule
import io.github.k026c0013code.gli.domain.state.DegradationReason
import io.github.k026c0013code.gli.presentation.common.Formatters
import io.github.k026c0013code.gli.presentation.common.StatusTexts
import androidx.lifecycle.compose.LifecycleResumeEffect

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onAddSchedule: () -> Unit,
    onEditSchedule: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSetup: () -> Unit,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    // Re-evaluate every time the screen is shown (FR-004), e.g. after returning from the permission screen.
    LifecycleResumeEffect(Unit) {
        viewModel.refresh()
        onPauseOrDispose { }
    }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Greatest Lock-in") },
                actions = {
                    TextButton(onClick = onOpenHistory) { Text("履歴") }
                    TextButton(onClick = onOpenSettings) { Text("設定") }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (!state.loading && !state.settings.onboardingCompleted) {
                item {
                    Card(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("初回セットアップが完了していません", style = MaterialTheme.typography.titleSmall)
                            Button(onClick = onOpenSetup) { Text("セットアップを続ける") }
                        }
                    }
                }
            }
            item { StatusCard(state) }
            item { DiagnosticsCard(state, onOpenExactAlarmSettings, onOpenAccessibilitySettings, onOpenOverlaySettings) }
            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(
                        "スケジュール",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier
                            .semantics { heading() }
                            .padding(top = 8.dp),
                    )
                    Button(onClick = onAddSchedule, enabled = !state.loading && !state.isLocked) {
                        Text("追加")
                    }
                }
            }
            if (state.isLocked) {
                item {
                    Text(
                        "ロック時間中はスケジュールを追加・変更・削除できません。",
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (!state.loading && state.schedules.isEmpty()) {
                item {
                    Text(
                        "まだスケジュールがありません。「追加」から休息・集中したい時間を設定してください。",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            items(state.schedules, key = { it.id }) { s ->
                ScheduleRow(s, enabled = !state.isLocked, onClick = { onEditSchedule(s.id) })
            }
        }
    }
}

@Composable
private fun StatusCard(state: HomeUiState) {
    val evaluation = state.evaluation
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            when {
                state.loading || evaluation == null -> Text("読み込み中…")
                !state.hasEnabledSchedule -> {
                    Text("○ 有効なスケジュールはありません", style = MaterialTheme.typography.titleMedium)
                    Text("ロックは行われません。", style = MaterialTheme.typography.bodyMedium)
                }
                evaluation.isLockRequired -> {
                    Text("● 予定上のロック時間内です", style = MaterialTheme.typography.titleMedium)
                    val end = evaluation.currentIntervalEnd
                    if (end != null && !evaluation.boundaryIsHorizonLimited) {
                        Text("解除予定：${Formatters.dateTime(end)}")
                    } else {
                        Text("解除予定：9日以上先（スケジュールが連続しています）")
                    }
                }
                else -> {
                    Text("○ 予定上のロック時間外です", style = MaterialTheme.typography.titleMedium)
                    evaluation.nextBoundary?.let { Text("次回開始：${Formatters.dateTime(it)}") }
                }
            }
            val status = state.status
            if (status != null) {
                Text(
                    "保護状態：${StatusTexts.enforcement(status.enforcement)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                status.reasons.filter { it != DegradationReason.NO_ENABLED_SCHEDULE }.forEach {
                    Text("・${StatusTexts.reason(it)}", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
private fun DiagnosticsCard(
    state: HomeUiState,
    onOpenExactAlarmSettings: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenOverlaySettings: () -> Unit,
) {
    val status = state.status ?: return
    val exactDenied = DegradationReason.EXACT_ALARM_DENIED in status.reasons
    val zone = java.time.ZoneId.systemDefault()
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("診断", style = MaterialTheme.typography.titleSmall, modifier = Modifier.semantics { heading() })
            Text(
                if (exactDenied) "✕ アラームとリマインダー：未許可" else "✓ アラームとリマインダー：許可済み",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (exactDenied) {
                Text(
                    "許可がないと、ロックの開始・終了が数分〜1時間ほど遅れることがあります。",
                    style = MaterialTheme.typography.bodySmall,
                )
                Button(onClick = onOpenExactAlarmSettings) { Text("設定を開いて許可する") }
            }
            val lk = state.settings.lastKnown
            Text(
                when {
                    lk.alarmAt == null -> "次の切り替え予約：なし"
                    lk.alarmExact == true -> "次の切り替え予約：${Formatters.dateTime(lk.alarmAt, zone)}（正確）"
                    else -> "次の切り替え予約：${Formatters.dateTime(lk.alarmAt, zone)}（遅れる可能性あり）"
                },
                style = MaterialTheme.typography.bodySmall,
            )
            when {
                DegradationReason.ACCESSIBILITY_DISABLED in status.reasons -> {
                    Text("✕ アプリ制限機能（ユーザー補助）：オフ", style = MaterialTheme.typography.bodyMedium)
                    Text("オンにしないと、ロック時間中もアプリを制限できません。", style = MaterialTheme.typography.bodySmall)
                    Button(onClick = onOpenAccessibilitySettings) { Text("ユーザー補助の設定を開く") }
                }
                DegradationReason.ACCESSIBILITY_NOT_CONNECTED in status.reasons -> {
                    Text("△ アプリ制限機能：オンですが動作していません", style = MaterialTheme.typography.bodyMedium)
                    Text("設定画面の「止まったときの自動復旧」を有効にすると自動で直ります。今すぐ直すにはユーザー補助をオフ→オンにしてください。", style = MaterialTheme.typography.bodySmall)
                    Button(onClick = onOpenAccessibilitySettings) { Text("ユーザー補助の設定を開く") }
                }
                else -> Text("✓ アプリ制限機能：動作中", style = MaterialTheme.typography.bodyMedium)
            }
            if (DegradationReason.OVERLAY_PERMISSION_DENIED in status.reasons) {
                Text("✕ 他のアプリの上に重ねて表示：未許可", style = MaterialTheme.typography.bodyMedium)
                Text("許可がないと、電源メニューなどが制限画面に隠れることがあります。", style = MaterialTheme.typography.bodySmall)
                Button(onClick = onOpenOverlaySettings) { Text("設定を開いて許可する") }
            } else {
                Text("✓ 他のアプリの上に重ねて表示：許可済み", style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

@Composable
private fun ScheduleRow(s: LockSchedule, enabled: Boolean, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick),
        colors = CardDefaults.cardColors(),
    ) {
        Row(Modifier.padding(16.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(s.name, style = MaterialTheme.typography.titleSmall)
                Text(Formatters.scheduleSummary(s), style = MaterialTheme.typography.bodyMedium)
            }
            Spacer(Modifier.width(8.dp))
            Text(
                if (s.isEnabled) "有効" else "無効",
                style = MaterialTheme.typography.labelLarge,
                color = if (s.isEnabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
