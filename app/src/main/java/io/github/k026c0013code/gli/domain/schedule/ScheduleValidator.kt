package io.github.k026c0013code.gli.domain.schedule

import io.github.k026c0013code.gli.domain.model.LockSchedule
import java.time.DayOfWeek

enum class ScheduleValidationError {
    START_OUT_OF_RANGE,
    END_OUT_OF_RANGE,
    START_EQUALS_END,
    NO_DAYS_SELECTED,
    NAME_TOO_LONG,
}

/** FR-001 validation. Returns an empty set when the input can be saved. */
object ScheduleValidator {

    fun validate(
        name: String,
        startMinuteOfDay: Int,
        endMinuteOfDay: Int,
        daysOfWeek: Set<DayOfWeek>,
    ): Set<ScheduleValidationError> = buildSet {
        val range = 0 until LockSchedule.MINUTES_PER_DAY
        if (startMinuteOfDay !in range) add(ScheduleValidationError.START_OUT_OF_RANGE)
        if (endMinuteOfDay !in range) add(ScheduleValidationError.END_OUT_OF_RANGE)
        if (startMinuteOfDay == endMinuteOfDay) add(ScheduleValidationError.START_EQUALS_END)
        if (daysOfWeek.isEmpty()) add(ScheduleValidationError.NO_DAYS_SELECTED)
        if (name.trim().length > LockSchedule.MAX_NAME_LENGTH) add(ScheduleValidationError.NAME_TOO_LONG)
    }

    /** Blank names fall back to the default name. */
    fun normalizedName(name: String): String = name.trim().ifEmpty { LockSchedule.DEFAULT_NAME }
}
