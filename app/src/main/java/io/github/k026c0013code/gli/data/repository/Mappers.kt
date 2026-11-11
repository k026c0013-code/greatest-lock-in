package io.github.k026c0013code.gli.data.repository

import io.github.k026c0013code.gli.data.room.LockEventEntity
import io.github.k026c0013code.gli.data.room.ScheduleEntity
import io.github.k026c0013code.gli.domain.model.EventResult
import io.github.k026c0013code.gli.domain.model.LockEvent
import io.github.k026c0013code.gli.domain.model.LockEventType
import io.github.k026c0013code.gli.domain.model.LockSchedule
import java.time.DayOfWeek
import java.time.Instant

internal object DaysMask {
    fun encode(days: Set<DayOfWeek>): Int = days.fold(0) { acc, d -> acc or (1 shl (d.value - 1)) }

    fun decode(mask: Int): Set<DayOfWeek> =
        DayOfWeek.entries.filterTo(mutableSetOf()) { mask and (1 shl (it.value - 1)) != 0 }
}

internal fun ScheduleEntity.toDomain() = LockSchedule(
    id = id,
    name = name,
    startMinuteOfDay = startMinute,
    endMinuteOfDay = endMinute,
    daysOfWeek = DaysMask.decode(daysMask),
    isEnabled = enabled,
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
)

internal fun LockSchedule.toEntity() = ScheduleEntity(
    id = id,
    name = name,
    startMinute = startMinuteOfDay,
    endMinute = endMinuteOfDay,
    daysMask = DaysMask.encode(daysOfWeek),
    enabled = isEnabled,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
)

/** Unknown type names (for example after a downgrade) are skipped instead of crashing the history screen. */
internal fun LockEventEntity.toDomain(): LockEvent? {
    val t = LockEventType.entries.firstOrNull { it.name == type } ?: return null
    val r = EventResult.entries.firstOrNull { it.name == result } ?: EventResult.FAILURE
    return LockEvent(id, t, Instant.ofEpochMilli(occurredAt), r, errorCode, trigger)
}

internal fun LockEvent.toEntity() = LockEventEntity(
    id = id,
    type = type.name,
    occurredAt = occurredAt.toEpochMilli(),
    result = result.name,
    errorCode = errorCode,
    trigger = trigger,
)
