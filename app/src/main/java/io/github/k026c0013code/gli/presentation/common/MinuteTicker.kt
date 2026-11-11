package io.github.k026c0013code.gli.presentation.common

import io.github.k026c0013code.gli.domain.port.TimeSource
import java.time.ZonedDateTime
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

/**
 * Emits "now" immediately and then at each minute boundary.
 * UI-only: collected while a screen is visible (stateIn WhileSubscribed). This is not background polling —
 * lock transitions are driven by AlarmManager (FR-003), not by this ticker.
 */
fun minuteTicker(time: TimeSource): Flow<ZonedDateTime> = flow {
    while (true) {
        val now = time.zonedNow()
        emit(now)
        val millisIntoMinute = now.second * 1000L + now.nano / 1_000_000L
        delay(60_000L - millisIntoMinute + 50L)
    }
}
