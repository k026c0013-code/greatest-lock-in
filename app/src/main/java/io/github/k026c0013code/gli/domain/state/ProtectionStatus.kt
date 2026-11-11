package io.github.k026c0013code.gli.domain.state

import java.time.Instant

/** Everything the UI needs to show the protection state honestly (FR-010, docs/STATE_MODEL.md). */
data class ProtectionStatus(
    val schedule: ScheduleState,
    val mode: EnforcementMode,
    val enforcement: EnforcementState,
    val reasons: Set<DegradationReason>,
    /** Unlock time while inside a schedule. */
    val currentIntervalEnd: Instant?,
    /** Next time the schedule state may change. */
    val nextBoundary: Instant?,
    /** See Evaluation.boundaryIsHorizonLimited. */
    val boundaryIsHorizonLimited: Boolean,
    val evaluatedAt: Instant,
)

/** Snapshot of what the platform currently allows. Produced by the system layer, consumed here. */
data class CapabilitySnapshot(
    val exactAlarmGranted: Boolean,
    val accessibilityEnabled: Boolean,
    val accessibilityConnected: Boolean,
    val onboardingCompleted: Boolean,
    val overlayPermitted: Boolean = true,
)

/** Result of the most recent attempt to apply the desired lock state. */
enum class ApplyOutcome {
    /** Nothing has been requested yet in this process (e.g. evaluation still running). */
    PENDING,
    /** The controller accepted the request. */
    ACCEPTED,
    /** The controller could not apply it (missing capability) — reasons are in the capability snapshot. */
    NOT_APPLIED,
    /** Overlay could not be attached. */
    OVERLAY_FAILED,
    /** Unexpected internal error. */
    ERROR,
}

/**
 * Derives [EnforcementState] and reasons from the schedule axis and the capability axis.
 * Pure function; mirrors the table in docs/STATE_MODEL.md §2. Never reports ACTIVE without confirmation.
 */
object ProtectionStatusDeriver {

    fun derive(
        scheduleState: ScheduleState,
        hasEnabledSchedule: Boolean,
        caps: CapabilitySnapshot,
        outcome: ApplyOutcome,
        currentIntervalEnd: Instant?,
        nextBoundary: Instant?,
        boundaryIsHorizonLimited: Boolean,
        evaluatedAt: Instant,
    ): ProtectionStatus {
        val reasons = buildSet {
            if (!caps.onboardingCompleted) add(DegradationReason.ONBOARDING_INCOMPLETE)
            if (!caps.exactAlarmGranted) add(DegradationReason.EXACT_ALARM_DENIED)
            if (!caps.accessibilityEnabled) {
                add(DegradationReason.ACCESSIBILITY_DISABLED)
            } else if (!caps.accessibilityConnected) {
                add(DegradationReason.ACCESSIBILITY_NOT_CONNECTED)
            }
            if (outcome == ApplyOutcome.OVERLAY_FAILED) add(DegradationReason.OVERLAY_FAILED)
            if (!caps.overlayPermitted) add(DegradationReason.OVERLAY_PERMISSION_DENIED)
            if (!hasEnabledSchedule) add(DegradationReason.NO_ENABLED_SCHEDULE)
        }
        val mode = if (caps.accessibilityEnabled) EnforcementMode.STANDARD else EnforcementMode.UNAVAILABLE

        val blocking = reasons - DegradationReason.NO_ENABLED_SCHEDULE
        val enforcement = when {
            outcome == ApplyOutcome.ERROR -> EnforcementState.FAILED
            // Inside a schedule with no enabled schedule is an internal inconsistency, never "protected".
            !hasEnabledSchedule && scheduleState == ScheduleState.INSIDE_SCHEDULE -> EnforcementState.FAILED
            !hasEnabledSchedule && scheduleState == ScheduleState.OUTSIDE_SCHEDULE -> EnforcementState.NOT_APPLICABLE
            blocking.isNotEmpty() -> EnforcementState.DEGRADED
            scheduleState == ScheduleState.OUTSIDE_SCHEDULE -> EnforcementState.READY
            outcome == ApplyOutcome.ACCEPTED -> EnforcementState.ACTIVE
            outcome == ApplyOutcome.NOT_APPLIED -> EnforcementState.DEGRADED
            else -> EnforcementState.APPLYING
        }
        return ProtectionStatus(
            schedule = scheduleState,
            mode = mode,
            enforcement = enforcement,
            reasons = reasons,
            currentIntervalEnd = currentIntervalEnd,
            nextBoundary = nextBoundary,
            boundaryIsHorizonLimited = boundaryIsHorizonLimited,
            evaluatedAt = evaluatedAt,
        )
    }
}
