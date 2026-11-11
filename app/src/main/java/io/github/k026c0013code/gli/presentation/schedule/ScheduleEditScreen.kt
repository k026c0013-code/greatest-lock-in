package io.github.k026c0013code.gli.presentation.schedule

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.k026c0013code.gli.presentation.common.Formatters
import java.time.DayOfWeek

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScheduleEditScreen(viewModel: ScheduleEditViewModel, onDone: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    var pickingStart by remember { mutableStateOf<Boolean?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }

    LaunchedEffect(state.finished) { if (state.finished) onDone() }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            viewModel.consumeMessage()
        }
    }

    val editable = !state.loading && !state.lockedNow && !state.busy
    val d = state.draft

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (state.isNew) "スケジュールを追加" else "スケジュールを編集") },
                navigationIcon = { TextButton(onClick = onDone) { Text("戻る") } },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (state.lockedNow) {
                Card {
                    Column(Modifier.padding(16.dp)) {
                        Text("ロック時間中のため変更できません。", style = MaterialTheme.typography.titleSmall)
                        state.lockedUntil?.let {
                            Text("解除予定：${Formatters.dateTime(it, java.time.ZoneId.systemDefault())}")
                        }
                    }
                }
            }

            OutlinedTextField(
                value = d.name,
                onValueChange = viewModel::setName,
                label = { Text("名前") },
                singleLine = true,
                enabled = editable,
                modifier = Modifier.fillMaxWidth(),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedButton(onClick = { pickingStart = true }, enabled = editable, modifier = Modifier.weight(1f)) {
                    Text("開始 ${Formatters.minuteOfDay(d.startMinuteOfDay)}")
                }
                OutlinedButton(onClick = { pickingStart = false }, enabled = editable, modifier = Modifier.weight(1f)) {
                    Text("終了 ${Formatters.minuteOfDay(d.endMinuteOfDay)}")
                }
            }
            if (d.startMinuteOfDay > d.endMinuteOfDay) {
                Text(
                    "日付をまたぎます：開始した曜日の翌日 ${Formatters.minuteOfDay(d.endMinuteOfDay)} に終わります。",
                    style = MaterialTheme.typography.bodySmall,
                )
            }

            Text("曜日（開始する曜日）", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DayOfWeek.entries.forEach { day ->
                    val selected = day in d.daysOfWeek
                    FilterChip(
                        selected = selected,
                        onClick = { viewModel.toggleDay(day) },
                        enabled = editable,
                        label = { Text(Formatters.dayName(day)) },
                        modifier = Modifier.semantics {
                            contentDescription = "${Formatters.dayName(day)}曜日 ${if (selected) "選択中" else "未選択"}"
                        },
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("有効", style = MaterialTheme.typography.titleSmall)
                    Text("オフの間はロックしません。", style = MaterialTheme.typography.bodySmall)
                }
                Switch(checked = d.isEnabled, onCheckedChange = viewModel::setEnabled, enabled = editable)
            }

            state.errors.forEach { e ->
                Text("⚠ ${Formatters.validationError(e)}", color = MaterialTheme.colorScheme.error)
            }

            if (state.preview.isNotEmpty()) {
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("今後の予定（プレビュー）", style = MaterialTheme.typography.titleSmall)
                        state.preview.forEach { i ->
                            Text("${Formatters.dateTime(i.start)} 〜 ${Formatters.dateTime(i.end)}")
                        }
                        if (!d.isEnabled) {
                            Text("※「有効」をオンにして保存するまでロックしません。", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
            if (state.startsLockNow) {
                Text(
                    "⚠ 今はこのスケジュールの時間内です。保存するとすぐにロック時間が始まり、終了までこの設定は変更できなくなります。",
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Button(onClick = viewModel::save, enabled = editable && state.errors.isEmpty(), modifier = Modifier.fillMaxWidth()) {
                Text("保存")
            }
            if (!state.isNew) {
                TextButton(onClick = { confirmDelete = true }, enabled = editable, modifier = Modifier.fillMaxWidth()) {
                    Text("このスケジュールを削除")
                }
            }
        }
    }

    pickingStart?.let { isStart ->
        val initial = if (isStart) d.startMinuteOfDay else d.endMinuteOfDay
        val picker = rememberTimePickerState(initialHour = initial / 60, initialMinute = initial % 60, is24Hour = true)
        AlertDialog(
            onDismissRequest = { pickingStart = null },
            title = { Text(if (isStart) "開始時刻" else "終了時刻") },
            text = { TimePicker(state = picker) },
            confirmButton = {
                TextButton(onClick = {
                    val m = picker.hour * 60 + picker.minute
                    if (isStart) viewModel.setStart(m) else viewModel.setEnd(m)
                    pickingStart = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickingStart = null }) { Text("キャンセル") } },
        )
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("削除しますか？") },
            text = { Text("「${d.name}」を削除します。元に戻せません。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    viewModel.delete()
                }) { Text("削除") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("キャンセル") } },
        )
    }
}
