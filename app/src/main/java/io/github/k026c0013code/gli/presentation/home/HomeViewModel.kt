package io.github.k026c0013code.gli.presentation.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.k026c0013code.gli.domain.model.LockSchedule
import io.github.k026c0013code.gli.domain.port.TimeSource
import io.github.k026c0013code.gli.domain.repository.ScheduleRepository
import io.github.k026c0013code.gli.domain.schedule.Evaluation
import io.github.k026c0013code.gli.domain.schedule.ScheduleEvaluator
import io.github.k026c0013code.gli.presentation.common.minuteTicker
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

data class HomeUiState(
    val loading: Boolean = true,
    val now: ZonedDateTime? = null,
    val schedules: List<LockSchedule> = emptyList(),
    val evaluation: Evaluation? = null,
) {
    val isLocked: Boolean get() = evaluation?.isLockRequired == true
    val hasEnabledSchedule: Boolean get() = schedules.any { it.isEnabled }
}

class HomeViewModel(schedules: ScheduleRepository, time: TimeSource) : ViewModel() {

    val state: StateFlow<HomeUiState> =
        combine(schedules.observeSchedules(), minuteTicker(time)) { list, now ->
            HomeUiState(
                loading = false,
                now = now,
                schedules = list,
                evaluation = ScheduleEvaluator.evaluate(now, list),
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HomeUiState())
}
