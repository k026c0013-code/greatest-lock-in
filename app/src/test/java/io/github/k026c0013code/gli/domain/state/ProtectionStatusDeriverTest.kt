package io.github.k026c0013code.gli.domain.state

import io.github.k026c0013code.gli.domain.state.ScheduleState.INSIDE_SCHEDULE
import io.github.k026c0013code.gli.domain.state.ScheduleState.OUTSIDE_SCHEDULE
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** docs/STATE_MODEL.md §2 table, row by row. */
class ProtectionStatusDeriverTest {

    private val allGood = CapabilitySnapshot(
        exactAlarmGranted = true,
        accessibilityEnabled = true,
        accessibilityConnected = true,
        onboardingCompleted = true,
    )

    private fun derive(
        schedule: ScheduleState,
        caps: CapabilitySnapshot = allGood,
        outcome: ApplyOutcome = ApplyOutcome.ACCEPTED,
        hasEnabledSchedule: Boolean = true,
    ) = ProtectionStatusDeriver.derive(
        scheduleState = schedule,
        hasEnabledSchedule = hasEnabledSchedule,
        caps = caps,
        outcome = outcome,
        currentIntervalEnd = null,
        nextBoundary = null,
        boundaryIsHorizonLimited = false,
        evaluatedAt = Instant.EPOCH,
    )

    @Test fun `outside and all capabilities present is READY`() {
        val s = derive(OUTSIDE_SCHEDULE, outcome = ApplyOutcome.PENDING)
        assertEquals(EnforcementState.READY, s.enforcement)
        assertEquals(EnforcementMode.STANDARD, s.mode)
        assertTrue(s.reasons.isEmpty())
    }

    @Test fun `outside with missing exact alarm is DEGRADED`() {
        val s = derive(OUTSIDE_SCHEDULE, allGood.copy(exactAlarmGranted = false))
        assertEquals(EnforcementState.DEGRADED, s.enforcement)
        assertEquals(setOf(DegradationReason.EXACT_ALARM_DENIED), s.reasons)
    }

    @Test fun `outside with no enabled schedule is NOT_APPLICABLE`() {
        val s = derive(OUTSIDE_SCHEDULE, hasEnabledSchedule = false)
        assertEquals(EnforcementState.NOT_APPLICABLE, s.enforcement)
        assertTrue(DegradationReason.NO_ENABLED_SCHEDULE in s.reasons)
    }

    @Test fun `inside while applying is APPLYING`() =
        assertEquals(EnforcementState.APPLYING, derive(INSIDE_SCHEDULE, outcome = ApplyOutcome.PENDING).enforcement)

    @Test fun `inside and accepted is ACTIVE`() =
        assertEquals(EnforcementState.ACTIVE, derive(INSIDE_SCHEDULE).enforcement)

    @Test fun `inside with accessibility disabled is DEGRADED never ACTIVE`() {
        val s = derive(
            INSIDE_SCHEDULE,
            allGood.copy(accessibilityEnabled = false, accessibilityConnected = false),
            ApplyOutcome.NOT_APPLIED,
        )
        assertEquals(EnforcementState.DEGRADED, s.enforcement)
        assertEquals(EnforcementMode.UNAVAILABLE, s.mode)
        assertEquals(setOf(DegradationReason.ACCESSIBILITY_DISABLED), s.reasons)
    }

    @Test fun `inside with accessibility enabled but not connected is DEGRADED`() {
        val s = derive(INSIDE_SCHEDULE, allGood.copy(accessibilityConnected = false), ApplyOutcome.ACCEPTED)
        assertEquals(EnforcementState.DEGRADED, s.enforcement)
        assertEquals(setOf(DegradationReason.ACCESSIBILITY_NOT_CONNECTED), s.reasons)
    }

    @Test fun `inside with no exact alarm but working overlay is DEGRADED`() {
        val s = derive(INSIDE_SCHEDULE, allGood.copy(exactAlarmGranted = false))
        assertEquals(EnforcementState.DEGRADED, s.enforcement)
    }

    @Test fun `missing draw-over-apps permission is DEGRADED never ACTIVE`() {
        val s = derive(INSIDE_SCHEDULE, allGood.copy(overlayPermitted = false))
        assertEquals(EnforcementState.DEGRADED, s.enforcement)
        assertEquals(setOf(DegradationReason.OVERLAY_PERMISSION_DENIED), s.reasons)
    }

    @Test fun `overlay failure is DEGRADED with reason`() {
        val s = derive(INSIDE_SCHEDULE, outcome = ApplyOutcome.OVERLAY_FAILED)
        assertEquals(EnforcementState.DEGRADED, s.enforcement)
        assertTrue(DegradationReason.OVERLAY_FAILED in s.reasons)
    }

    @Test fun `internal error is FAILED regardless of schedule`() {
        assertEquals(EnforcementState.FAILED, derive(INSIDE_SCHEDULE, outcome = ApplyOutcome.ERROR).enforcement)
        assertEquals(EnforcementState.FAILED, derive(OUTSIDE_SCHEDULE, outcome = ApplyOutcome.ERROR).enforcement)
    }

    @Test fun `incomplete onboarding is never ACTIVE`() {
        val s = derive(INSIDE_SCHEDULE, allGood.copy(onboardingCompleted = false))
        assertNotEquals(EnforcementState.ACTIVE, s.enforcement)
    }

    @Test fun `exhaustive - ACTIVE only when inside, everything granted and accepted`() {
        val bools = listOf(true, false)
        for (ea in bools) for (ae in bools) for (ac in bools) for (ob in bools) for (has in bools)
            for (sch in ScheduleState.entries) for (out in ApplyOutcome.entries) {
                val caps = CapabilitySnapshot(ea, ae, ac, ob)
                val s = derive(sch, caps, out, has)
                val shouldBeActive = sch == INSIDE_SCHEDULE && ea && ae && ac && ob && has &&
                    out == ApplyOutcome.ACCEPTED
                assertEquals("caps=$caps sch=$sch out=$out has=$has", shouldBeActive, s.enforcement == EnforcementState.ACTIVE)
            }
    }
}
