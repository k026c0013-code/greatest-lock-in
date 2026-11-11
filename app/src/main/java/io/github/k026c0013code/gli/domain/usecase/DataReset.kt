package io.github.k026c0013code.gli.domain.usecase

import io.github.k026c0013code.gli.domain.port.TimeSource
import io.github.k026c0013code.gli.domain.repository.EventLogRepository
import io.github.k026c0013code.gli.domain.repository.ScheduleRepository
import io.github.k026c0013code.gli.domain.repository.SettingsRepository
import io.github.k026c0013code.gli.domain.schedule.ScheduleEvaluator

sealed interface ResetResult {
    data object Done : ResetResult
    /** Refused: deleting data during a lock would be a one-tap unlock (FR-007). */
    data object LockedNow : ResetResult
}

/** User-initiated data deletion (I-3). Refused while a lock is in effect; re-evaluates afterwards. */
class DataReset(
    private val schedules: ScheduleRepository,
    private val events: EventLogRepository,
    private val settings: SettingsRepository,
    private val time: TimeSource,
    private val afterReset: suspend () -> Unit,
) {
    suspend fun clearHistory(): ResetResult {
        if (locked()) return ResetResult.LockedNow
        events.clear()
        return ResetResult.Done
    }

    suspend fun clearAll(): ResetResult {
        if (locked()) return ResetResult.LockedNow
        schedules.deleteAll()
        events.clear()
        settings.clear()
        afterReset()
        return ResetResult.Done
    }

    private suspend fun locked() = ScheduleEvaluator.evaluate(time.zonedNow(), schedules.getSchedules()).isLockRequired
}
