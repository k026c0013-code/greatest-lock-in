package io.github.k026c0013code.gli.domain.usecase

import io.github.k026c0013code.gli.domain.model.EventResult
import io.github.k026c0013code.gli.domain.model.LastKnownState
import io.github.k026c0013code.gli.domain.model.LockEvent
import io.github.k026c0013code.gli.domain.model.LockEventType
import io.github.k026c0013code.gli.domain.port.AlarmPort
import io.github.k026c0013code.gli.domain.port.AlarmResult
import io.github.k026c0013code.gli.domain.port.CapabilityPort
import io.github.k026c0013code.gli.domain.port.TimeSource
import io.github.k026c0013code.gli.domain.repository.EventLogRepository
import io.github.k026c0013code.gli.domain.repository.ScheduleRepository
import io.github.k026c0013code.gli.domain.repository.SettingsRepository
import io.github.k026c0013code.gli.domain.schedule.ScheduleEvaluator
import io.github.k026c0013code.gli.domain.state.ApplyOutcome
import io.github.k026c0013code.gli.domain.state.DegradationReason
import io.github.k026c0013code.gli.domain.state.EnforcementMode
import io.github.k026c0013code.gli.domain.state.EnforcementState
import io.github.k026c0013code.gli.domain.state.ProtectionStatus
import io.github.k026c0013code.gli.domain.state.ProtectionStatusDeriver
import io.github.k026c0013code.gli.domain.state.ScheduleState
import io.github.k026c0013code.gli.enforcement.api.ApplyResult
import io.github.k026c0013code.gli.enforcement.api.ReadyCheck
import io.github.k026c0013code.gli.enforcement.api.RestrictionController
import java.time.Duration
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Why a reconcile happened. Stored on events as a short code (no personal data). */
enum class ReconcileTrigger { APP_OPEN, BOOT, ALARM, TIME_CHANGE, TIMEZONE_CHANGE, PACKAGE_REPLACED, PERMISSION_CHANGE, SCHEDULE_CHANGED, A11Y_CONNECTED, A11Y_DISCONNECTED, LATE_BOUNDARY }

/**
 * The single place that turns "stored schedules + now + platform capabilities" into actions (ARCHITECTURE §4).
 *
 * Every entry point (receivers, app start, schedule edits, accessibility callbacks) just calls [reconcile].
 * It is idempotent and serialised: running it twice with the same inputs registers the same single alarm,
 * requests the same lock state and records no new events.
 */
class ScheduleCoordinator(
    private val schedules: ScheduleRepository,
    private val settings: SettingsRepository,
    private val events: EventLogRepository,
    private val alarm: AlarmPort,
    private val capabilities: CapabilityPort,
    private val time: TimeSource,
    /**
     * While a lock is required, wake up at least this often (even if the next boundary is later) so that a
     * restriction mechanism the OS dropped mid-lock is noticed and recovered (ADR-016). Null = boundary only.
     */
    private val watchdog: Duration? = null,
    private val restriction: () -> RestrictionController?,
) {
    private val mutex = Mutex()
    private val _status = MutableStateFlow<ProtectionStatus?>(null)

    /** Latest computed status; null until the first reconcile in this process. */
    val status: StateFlow<ProtectionStatus?> = _status.asStateFlow()

    suspend fun reconcile(trigger: ReconcileTrigger): ProtectionStatus = mutex.withLock {
        val now = time.zonedNow()
        try {
            val all = schedules.getSchedules()
            val evaluation = ScheduleEvaluator.evaluate(now, all)
            // 0. Bring back a mechanism the OS dropped (enabled but not running) before reading capabilities.
            val ready = restriction()?.ensureReady() ?: ReadyCheck.NOT_NEEDED
            val caps = capabilities.snapshot()
            val last = settings.settings.first().lastKnown

            // 1. Boundary alarm: always exactly one (or none). During a lock it doubles as the watchdog.
            val boundary = evaluation.nextBoundary?.toInstant()
            val wakeAt = boundary?.let { b ->
                if (watchdog != null && evaluation.isLockRequired) minOf(b, now.toInstant().plus(watchdog)) else b
            }
            val alarmResult = wakeAt?.let { alarm.scheduleAt(it) } ?: alarm.cancel()

            // 2. Ask the restriction mechanism for the desired state.
            val outcome = when (val r = restriction()?.setLockRequired(evaluation.isLockRequired, evaluation.currentIntervalEnd?.toInstant())) {
                null -> ApplyOutcome.NOT_APPLIED
                ApplyResult.Applied -> ApplyOutcome.ACCEPTED
                is ApplyResult.NotApplied -> ApplyOutcome.NOT_APPLIED
                is ApplyResult.Failed -> if (r.errorCode == OVERLAY_FAILED) ApplyOutcome.OVERLAY_FAILED else ApplyOutcome.ERROR
            }

            // 3. Record transitions exactly once.
            val nowInstant = now.toInstant()
            val trig = trigger.name
            if (last.lockRequired != null && last.lockRequired != evaluation.isLockRequired) {
                events.record(LockEvent(type = if (evaluation.isLockRequired) LockEventType.LOCK_STARTED else LockEventType.LOCK_ENDED, occurredAt = nowInstant, trigger = trig))
            } else if (last.lockRequired == null && evaluation.isLockRequired) {
                events.record(LockEvent(type = LockEventType.LOCK_STARTED, occurredAt = nowInstant, trigger = trig))
            }
            if (last.exactAlarmGranted != null && last.exactAlarmGranted != caps.exactAlarmGranted) {
                events.record(LockEvent(type = if (caps.exactAlarmGranted) LockEventType.PERMISSION_RESTORED else LockEventType.PERMISSION_LOST, occurredAt = nowInstant, errorCode = "EXACT_ALARM", trigger = trig))
            }
            if (last.accessibilityConnected != null && last.accessibilityConnected != caps.accessibilityConnected) {
                events.record(LockEvent(type = if (caps.accessibilityConnected) LockEventType.A11Y_CONNECTED else LockEventType.A11Y_DISCONNECTED, occurredAt = nowInstant, trigger = trig))
            }
            when (ready) {
                ReadyCheck.RECOVERED -> events.record(LockEvent(type = LockEventType.A11Y_RECOVERED, occurredAt = nowInstant, trigger = trig))
                ReadyCheck.FAILED -> events.record(LockEvent(type = LockEventType.A11Y_RECOVERY_FAILED, occurredAt = nowInstant, result = EventResult.FAILURE, trigger = trig))
                else -> Unit
            }
            if (alarmResult is AlarmResult.Failed) {
                events.record(LockEvent(type = LockEventType.ALARM_FAILED, occurredAt = nowInstant, result = EventResult.FAILURE, errorCode = alarmResult.errorCode, trigger = trig))
            }
            if (trigger == ReconcileTrigger.BOOT || trigger == ReconcileTrigger.PACKAGE_REPLACED) {
                events.record(LockEvent(type = LockEventType.RECOVERY, occurredAt = nowInstant, trigger = trig))
            }

            // "Next switch" shown to the user is the real boundary, not the watchdog wake-up.
            val (alarmAt, alarmExact) = when (alarmResult) {
                is AlarmResult.Exact -> boundary to true
                is AlarmResult.Inexact -> boundary to false
                else -> null to null
            }
            settings.setLastKnown(
                LastKnownState(
                    lockRequired = evaluation.isLockRequired,
                    exactAlarmGranted = caps.exactAlarmGranted,
                    accessibilityConnected = caps.accessibilityConnected,
                    alarmAt = alarmAt,
                    alarmExact = alarmExact,
                ),
            )
            settings.setLastReconcileAt(nowInstant)
            events.prune(olderThan = nowInstant.minus(EVENT_RETENTION), maxRows = MAX_EVENTS)

            val status = ProtectionStatusDeriver.derive(
                scheduleState = if (evaluation.isLockRequired) ScheduleState.INSIDE_SCHEDULE else ScheduleState.OUTSIDE_SCHEDULE,
                hasEnabledSchedule = all.any { it.isEnabled },
                caps = caps,
                outcome = outcome,
                currentIntervalEnd = evaluation.currentIntervalEnd?.toInstant(),
                nextBoundary = evaluation.nextBoundary?.toInstant(),
                boundaryIsHorizonLimited = evaluation.boundaryIsHorizonLimited,
                evaluatedAt = nowInstant,
            ).let { s ->
                // A failed alarm registration means the next transition will not happen on time.
                if (alarmResult is AlarmResult.Failed && s.enforcement != EnforcementState.FAILED) {
                    s.copy(enforcement = EnforcementState.DEGRADED, reasons = s.reasons + DegradationReason.ALARM_FAILED)
                } else {
                    s
                }
            }
            _status.value = status
            status
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Never swallow silently: record it and surface FAILED. Not rethrown so a receiver can still finish().
            runCatching {
                events.record(
                    LockEvent(
                        type = LockEventType.RECONCILE_FAILED,
                        occurredAt = now.toInstant(),
                        result = EventResult.FAILURE,
                        errorCode = e.javaClass.simpleName.take(40),
                        trigger = trigger.name,
                    ),
                )
            }
            val failed = ProtectionStatus(
                schedule = ScheduleState.OUTSIDE_SCHEDULE,
                mode = EnforcementMode.UNAVAILABLE,
                enforcement = EnforcementState.FAILED,
                reasons = emptySet(),
                currentIntervalEnd = null,
                nextBoundary = null,
                boundaryIsHorizonLimited = false,
                evaluatedAt = now.toInstant(),
            )
            _status.value = failed
            failed
        }
    }

    companion object {
        const val OVERLAY_FAILED = "OVERLAY_FAILED"
        val EVENT_RETENTION: Duration = Duration.ofDays(90)
        const val MAX_EVENTS = 5000
    }
}
