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
import io.github.k026c0013code.gli.presentation.common.Formatters

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: HomeViewModel,
    onAddSchedule: () -> Unit,
    onEditSchedule: (Long) -> Unit,
    onOpenAbout: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Greatest Lock-in") },
                actions = { TextButton(onClick = onOpenAbout) { Text("このアプリについて") } },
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
            item { StatusCard(state) }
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
            // Honest enforcement status (B-3 / FR-010): the restriction mechanism does not exist yet.
            Text(
                "保護状態：未構成（アプリの制限機能は今後のバージョンで追加されます。現在は制限していません）",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
