package io.github.k026c0013code.gli.domain.port

import io.github.k026c0013code.gli.domain.state.CapabilitySnapshot
import java.time.Instant

/** Outcome of registering the single boundary alarm. */
sealed interface AlarmResult {
    /** Exact alarm registered (SCHEDULE_EXACT_ALARM granted). */
    data class Exact(val at: Instant) : AlarmResult

    /** Permission missing: an inexact fallback was registered; timing may drift (FR-003). */
    data class Inexact(val at: Instant) : AlarmResult

    /** Nothing to schedule (no enabled schedule) — any previous alarm was cancelled. */
    data object Cancelled : AlarmResult

    data class Failed(val errorCode: String) : AlarmResult
}

/** One-shot boundary alarm. Exactly one alarm exists at a time (fixed PendingIntent identity). */
interface AlarmPort {
    fun scheduleAt(at: Instant): AlarmResult
    fun cancel(): AlarmResult
}

/** Reads what the platform currently allows. */
interface CapabilityPort {
    suspend fun snapshot(): CapabilitySnapshot
}
