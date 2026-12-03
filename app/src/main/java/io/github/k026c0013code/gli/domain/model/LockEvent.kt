package io.github.k026c0013code.gli.domain.model

import java.time.Instant

/**
 * Minimal local history entry (FR-011). Deliberately contains no app names, screen content or free text:
 * only a type, a time, an outcome, an optional error code and the trigger that caused it.
 */
data class LockEvent(
    val id: Long = 0,
    val type: LockEventType,
    val occurredAt: Instant,
    val result: EventResult = EventResult.SUCCESS,
    val errorCode: String? = null,
    val trigger: String? = null,
)

enum class LockEventType {
    SCHEDULE_CREATED,
    SCHEDULE_UPDATED,
    SCHEDULE_DELETED,
    SCHEDULE_ENABLED,
    SCHEDULE_DISABLED,
    LOCK_STARTED,
    LOCK_ENDED,
    ALARM_SCHEDULED,
    ALARM_FAILED,
    PERMISSION_LOST,
    PERMISSION_RESTORED,
    A11Y_CONNECTED,
    A11Y_DISCONNECTED,
    A11Y_RECOVERED,
    A11Y_RECOVERY_FAILED,
    RECOVERY,
    RECONCILE_FAILED,
}

enum class EventResult { SUCCESS, FAILURE, PARTIAL }
