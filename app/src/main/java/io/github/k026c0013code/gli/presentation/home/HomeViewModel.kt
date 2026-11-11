package io.github.k026c0013code.gli.presentation.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.k026c0013code.gli.domain.model.AppSettings
import io.github.k026c0013code.gli.domain.model.LockSchedule
import io.github.k026c0013code.gli.domain.port.TimeSource
import io.github.k026c0013code.gli.domain.repository.ScheduleRepository
import io.github.k026c0013code.gli.domain.repository.SettingsRepository
import io.github.k026c0013code.gli.domain.schedule.Evaluation
import io.github.k026c0013code.gli.domain.schedule.ScheduleEvaluator
import io.github.k026c0013code.gli.domain.state.ProtectionStatus
import io.github.k026c0013code.gli.domain.usecase.ReconcileTrigger
import io.github.k026c0013code.gli.domain.usecase.ScheduleCoordinator
import io.github.k026c0013code.gli.presentation.common.minuteTicker
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class HomeUiState(
    val loading: Boolean = true,
    val now: ZonedDateTime? = null,
    val schedules: List<LockSchedule> = emptyList(),
    val evaluation: Evaluation? = null,
    val status: ProtectionStatus? = null,
    val settings: AppSettings = AppSettings(),
) {
    val isLocked: Boolean get() = evaluation?.isLockRequired == true
    val hasEnabledSchedule: Boolean get() = schedules.any { it.isEnabled }
}

class HomeViewModel(
    schedules: ScheduleRepository,
    settings: SettingsRepository,
    private val coordinator: ScheduleCoordinator,
    time: TimeSource,
) : ViewModel() {

    val state: StateFlow<HomeUiState> =
        combine(schedules.observeSchedules(), minuteTicker(time), coordinator.status, settings.settings) { list, now, status, s ->
            HomeUiState(
                loading = false,
                now = now,
                schedules = list,
                evaluation = ScheduleEvaluator.evaluate(now, list),
                status = status,
                settings = s,
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())

    /** Called when the home screen becomes visible (FR-004: re-evaluate on app open / home display). */
    fun refresh() {
        viewModelScope.launch { coordinator.reconcile(ReconcileTrigger.APP_OPEN) }
    }
}
