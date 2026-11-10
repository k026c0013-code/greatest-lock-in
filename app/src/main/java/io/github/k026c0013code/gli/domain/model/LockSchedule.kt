package io.github.k026c0013code.gli.domain.model

import java.time.DayOfWeek
import java.time.Instant

/**
 * A repeating lock window in device-local time (docs/REQUIREMENTS.md §2.1–2.2).
 *
 * The interval is half-open `[start, end)`. If [startMinuteOfDay] > [endMinuteOfDay] the window crosses midnight
 * and belongs to the day it *starts* on: a Monday 23:00–07:00 schedule also covers Tuesday 00:00–06:59.
 */
data class LockSchedule(
    val id: Long = 0,
    val name: String,
    val startMinuteOfDay: Int,
    val endMinuteOfDay: Int,
    val daysOfWeek: Set<DayOfWeek>,
    val isEnabled: Boolean = false,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    val crossesMidnight: Boolean get() = startMinuteOfDay > endMinuteOfDay

    companion object {
        const val MINUTES_PER_DAY = 24 * 60
        const val DEFAULT_NAME = "休息時間"
        const val MAX_NAME_LENGTH = 40
    }
}
