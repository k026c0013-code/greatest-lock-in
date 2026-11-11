package io.github.k026c0013code.gli.domain.usecase

import io.github.k026c0013code.gli.domain.model.LockEvent
import io.github.k026c0013code.gli.domain.model.LockEventType
import io.github.k026c0013code.gli.domain.model.LockSchedule
import io.github.k026c0013code.gli.domain.port.TimeSource
import io.github.k026c0013code.gli.domain.repository.EventLogRepository
import io.github.k026c0013code.gli.domain.repository.ScheduleRepository
import io.github.k026c0013code.gli.domain.schedule.ScheduleEvaluator
import io.github.k026c0013code.gli.domain.schedule.ScheduleValidationError
import io.github.k026c0013code.gli.domain.schedule.ScheduleValidator
import java.time.DayOfWeek
import java.time.Instant
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** User input for a schedule; `id == 0` means "new". */
data class ScheduleDraft(
    val id: Long = 0,
    val name: String = LockSchedule.DEFAULT_NAME,
    val startMinuteOfDay: Int = 23 * 60,
    val endMinuteOfDay: Int = 7 * 60,
    val daysOfWeek: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
    val isEnabled: Boolean = false,
)

sealed interface EditResult {
    data class Saved(val id: Long) : EditResult
    data object Deleted : EditResult
    data class Invalid(val errors: Set<ScheduleValidationError>) : EditResult

    /** Rejected because a lock is in effect right now (FR-007). */
    data class LockedNow(val until: Instant?) : EditResult
    data object NotFound : EditResult
}

/**
 * The only path through which schedules are changed (FR-001, FR-007).
 *
 * The "no edits while locked" rule is enforced here, not only by hiding UI. Check-and-write is serialised with a
 * mutex so two quick taps cannot race past the check. [onChanged] lets the coordinator (Phase 4) re-evaluate.
 */
class ScheduleEditor(
    private val schedules: ScheduleRepository,
    private val events: EventLogRepository,
    private val time: TimeSource,
    private val onChanged: suspend () -> Unit = {},
) {
    private val mutex = Mutex()

    suspend fun save(draft: ScheduleDraft): EditResult = mutex.withLock {
        val errors = ScheduleValidator.validate(draft.name, draft.startMinuteOfDay, draft.endMinuteOfDay, draft.daysOfWeek)
        if (errors.isNotEmpty()) return EditResult.Invalid(errors)
        lockedUntil()?.let { return it }

        val now = time.now()
        val existing = if (draft.id != 0L) schedules.getSchedule(draft.id) ?: return EditResult.NotFound else null
        val schedule = LockSchedule(
            id = draft.id,
            name = ScheduleValidator.normalizedName(draft.name),
            startMinuteOfDay = draft.startMinuteOfDay,
            endMinuteOfDay = draft.endMinuteOfDay,
            daysOfWeek = draft.daysOfWeek,
            isEnabled = draft.isEnabled,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
        )
        val id = schedules.save(schedule)

        events.record(LockEvent(type = if (existing == null) LockEventType.SCHEDULE_CREATED else LockEventType.SCHEDULE_UPDATED, occurredAt = now))
        val wasEnabled = existing?.isEnabled ?: false
        if (wasEnabled != schedule.isEnabled) {
            events.record(
                LockEvent(
                    type = if (schedule.isEnabled) LockEventType.SCHEDULE_ENABLED else LockEventType.SCHEDULE_DISABLED,
                    occurredAt = now,
                ),
            )
        }
        onChanged()
        EditResult.Saved(id)
    }

    suspend fun delete(id: Long): EditResult = mutex.withLock {
        lockedUntil()?.let { return it }
        schedules.getSchedule(id) ?: return EditResult.NotFound
        schedules.delete(id)
        events.record(LockEvent(type = LockEventType.SCHEDULE_DELETED, occurredAt = time.now()))
        onChanged()
        EditResult.Deleted
    }

    /** Non-null when editing must be refused because a lock is in effect now. */
    suspend fun lockedUntil(): EditResult.LockedNow? {
        val evaluation = ScheduleEvaluator.evaluate(time.zonedNow(), schedules.getSchedules())
        return if (evaluation.isLockRequired) {
            EditResult.LockedNow(evaluation.currentIntervalEnd?.toInstant())
        } else {
            null
        }
    }
}
