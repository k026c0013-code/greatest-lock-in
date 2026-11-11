package io.github.k026c0013code.gli.presentation.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import io.github.k026c0013code.gli.domain.model.EventResult
import io.github.k026c0013code.gli.domain.model.LockEvent
import io.github.k026c0013code.gli.domain.repository.EventLogRepository
import io.github.k026c0013code.gli.presentation.common.Formatters
import io.github.k026c0013code.gli.presentation.common.StatusTexts
import java.time.ZoneId
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn

class HistoryViewModel(events: EventLogRepository) : ViewModel() {
    val events: StateFlow<List<LockEvent>> =
        events.observeRecent(200).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
}

/** Minimal local history (FR-011): time, type, outcome. No app names or content are ever stored. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(viewModel: HistoryViewModel, onBack: () -> Unit) {
    val events by viewModel.events.collectAsStateWithLifecycle()
    val zone = ZoneId.systemDefault()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("履歴") },
                navigationIcon = { TextButton(onClick = onBack) { Text("戻る") } },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
        ) {
            if (events.isEmpty()) item { Text("まだ記録はありません。") }
            items(events, key = { it.id }) { e ->
                Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    val failed = e.result != EventResult.SUCCESS
                    Text(
                        (if (failed) "⚠ " else "") + StatusTexts.event(e.type),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                    )
                    val detail = listOfNotNull(
                        Formatters.dateTime(e.occurredAt, zone),
                        StatusTexts.trigger(e.trigger).ifEmpty { null },
                        e.errorCode,
                    ).joinToString("・")
                    Text(detail, style = MaterialTheme.typography.bodySmall)
                }
                HorizontalDivider()
            }
        }
    }
}
