package io.github.k026c0013code.gli.domain.usecase

import io.github.k026c0013code.gli.domain.model.AppSettings
import io.github.k026c0013code.gli.domain.model.LastKnownState
import io.github.k026c0013code.gli.domain.model.LockEventType
import io.github.k026c0013code.gli.domain.model.LockSchedule
import io.github.k026c0013code.gli.domain.port.AlarmPort
import io.github.k026c0013code.gli.domain.port.AlarmResult
import io.github.k026c0013code.gli.domain.port.CapabilityPort
import io.github.k026c0013code.gli.domain.repository.SettingsRepository
import io.github.k026c0013code.gli.domain.state.CapabilitySnapshot
import io.github.k026c0013code.gli.domain.state.DegradationReason
import io.github.k026c0013code.gli.domain.state.EnforcementState
import io.github.k026c0013code.gli.domain.state.ScheduleState
import io.github.k026c0013code.gli.enforcement.api.ApplyResult
import io.github.k026c0013code.gli.enforcement.api.ReadyCheck
import io.github.k026c0013code.gli.enforcement.api.RestrictionCapabilities
import io.github.k026c0013code.gli.enforcement.api.RestrictionController
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeSettings : SettingsRepository {
    val state = MutableStateFlow(AppSettings(onboardingCompleted = true))
    override val settings: Flow<AppSettings> = state
    override suspend fun setOnboardingCompleted(completed: Boolean) = state.update { it.copy(onboardingCompleted = completed) }
    override suspend fun setLastReconcileAt(at: Instant) = state.update { it.copy(lastReconcileAt = at) }
    override suspend fun setLastKnown(state: LastKnownState) = this.state.update { it.copy(lastKnown = state) }
    override suspend fun clear() = state.update { AppSettings() }
}

class FakeAlarm : AlarmPort {
    var exact = true
    var fail = false
    val calls = mutableListOf<Instant?>()
    /** The single registered alarm, mirroring AlarmManager's replace semantics. */
    var registered: Instant? = null
    override fun scheduleAt(at: Instant): AlarmResult {
        calls += at
        if (fail) return AlarmResult.Failed("SECURITY_EXCEPTION")
        registered = at
        return if (exact) AlarmResult.Exact(at) else AlarmResult.Inexact(at)
    }
    override fun cancel(): AlarmResult {
        calls += null
        registered = null
        return AlarmResult.Cancelled
    }
}

class FakeCaps : CapabilityPort {
    var caps = CapabilitySnapshot(true, true, true, true)
    override suspend fun snapshot() = caps
}

class FakeRestriction : RestrictionController {
    override val mode = io.github.k026c0013code.gli.domain.state.EnforcementMode.STANDARD
    val requests = mutableListOf<Boolean>()
    var result: ApplyResult = ApplyResult.Applied
    var ready = ReadyCheck.NOT_NEEDED
    var readyCalls = 0
    override suspend fun ensureReady(): ReadyCheck {
        readyCalls++
        return ready
    }
    override fun capabilities() = RestrictionCapabilities(mode, true, emptySet())
    override suspend fun setLockRequired(required: Boolean, until: Instant?): ApplyResult {
        requests += required
        return result
    }
    override fun observeHealth(): StateFlow<EnforcementState> = MutableStateFlow(EnforcementState.READY)
}

class ScheduleCoordinatorTest {
    private val zone = ZoneId.of("Asia/Tokyo")
    private fun at(day: Int, h: Int, m: Int = 0) = LocalDateTime.of(2026, 11, day, h, m).atZone(zone).toInstant() // 11 = Wed

    private val repo = FakeScheduleRepository()
    private val settings = FakeSettings()
    private val log = FakeEventLog()
    private val alarm = FakeAlarm()
    private val caps = FakeCaps()
    private val clock = MutableTimeSource(at(11, 12), zone)
    private val restriction = FakeRestriction()
    private val coordinator = ScheduleCoordinator(repo, settings, log, alarm, caps, clock) { restriction }

    private suspend fun addNightly(enabled: Boolean = true) = repo.save(
        LockSchedule(
            name = "夜",
            startMinuteOfDay = 23 * 60,
            endMinuteOfDay = 7 * 60,
            daysOfWeek = DayOfWeek.entries.toSet(),
            isEnabled = enabled,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        ),
    )

    @Test fun `no schedules cancels the alarm and is NOT_APPLICABLE`() = runTest {
        val s = coordinator.reconcile(ReconcileTrigger.APP_OPEN)
        assertNull(alarm.registered)
        assertEquals(EnforcementState.NOT_APPLICABLE, s.enforcement)
        assertEquals(listOf(false), restriction.requests)
    }

    @Test fun `outside schedule registers the next start`() = runTest {
        addNightly()
        val s = coordinator.reconcile(ReconcileTrigger.APP_OPEN)
        assertEquals(at(11, 23), alarm.registered)
        assertEquals(ScheduleState.OUTSIDE_SCHEDULE, s.schedule)
        assertEquals(EnforcementState.READY, s.enforcement)
        assertEquals(at(11, 23), settings.state.value.lastKnown.alarmAt)
    }

    @Test fun `boundary alarm starts the lock, registers the end and records LOCK_STARTED once`() = runTest {
        addNightly()
        coordinator.reconcile(ReconcileTrigger.APP_OPEN)
        clock.current = at(11, 23)
        val s = coordinator.reconcile(ReconcileTrigger.ALARM)
        assertEquals(ScheduleState.INSIDE_SCHEDULE, s.schedule)
        assertEquals(EnforcementState.ACTIVE, s.enforcement)
        assertEquals(at(12, 7), alarm.registered)
        assertEquals(listOf(false, true), restriction.requests)
        // Duplicate delivery of the same alarm: no new events, same alarm.
        coordinator.reconcile(ReconcileTrigger.ALARM)
        coordinator.reconcile(ReconcileTrigger.APP_OPEN)
        assertEquals(1, log.events.count { it.type == LockEventType.LOCK_STARTED })
        assertEquals(at(12, 7), alarm.registered)
    }

    @Test fun `end boundary records LOCK_ENDED and schedules the next night`() = runTest {
        addNightly()
        clock.current = at(11, 23, 30)
        coordinator.reconcile(ReconcileTrigger.ALARM)
        clock.current = at(12, 7)
        val s = coordinator.reconcile(ReconcileTrigger.ALARM)
        assertEquals(ScheduleState.OUTSIDE_SCHEDULE, s.schedule)
        assertEquals(LockEventType.LOCK_ENDED, log.events.last { it.type.name.startsWith("LOCK") }.type)
        assertEquals(at(12, 23), alarm.registered)
    }

    @Test fun `late or missed alarm is corrected on the next reconcile`() = runTest {
        addNightly()
        coordinator.reconcile(ReconcileTrigger.APP_OPEN) // alarm for 23:00
        clock.current = at(12, 3) // alarm never fired; device woke at 03:00
        val s = coordinator.reconcile(ReconcileTrigger.APP_OPEN)
        assertEquals(ScheduleState.INSIDE_SCHEDULE, s.schedule)
        assertEquals(at(12, 7), alarm.registered)
    }

    @Test fun `missing exact alarm permission is DEGRADED and recorded as lost once`() = runTest {
        addNightly()
        coordinator.reconcile(ReconcileTrigger.APP_OPEN)
        caps.caps = caps.caps.copy(exactAlarmGranted = false)
        alarm.exact = false
        val s = coordinator.reconcile(ReconcileTrigger.APP_OPEN)
        coordinator.reconcile(ReconcileTrigger.APP_OPEN)
        assertEquals(EnforcementState.DEGRADED, s.enforcement)
        assertTrue(DegradationReason.EXACT_ALARM_DENIED in s.reasons)
        assertEquals(1, log.events.count { it.type == LockEventType.PERMISSION_LOST })
        assertEquals(false, settings.state.value.lastKnown.alarmExact)
        caps.caps = caps.caps.copy(exactAlarmGranted = true)
        alarm.exact = true
        coordinator.reconcile(ReconcileTrigger.PERMISSION_CHANGE)
        assertEquals(1, log.events.count { it.type == LockEventType.PERMISSION_RESTORED })
    }

    @Test fun `alarm registration failure is recorded and never reported as protected`() = runTest {
        addNightly()
        clock.current = at(11, 23, 30)
        alarm.fail = true
        val s = coordinator.reconcile(ReconcileTrigger.APP_OPEN)
        assertEquals(EnforcementState.DEGRADED, s.enforcement)
        assertTrue(DegradationReason.ALARM_FAILED in s.reasons)
        assertEquals(1, log.events.count { it.type == LockEventType.ALARM_FAILED })
    }

    @Test fun `no restriction controller means inside is DEGRADED not ACTIVE`() = runTest {
        val c = ScheduleCoordinator(repo, settings, log, alarm, caps, clock) { null }
        addNightly()
        clock.current = at(11, 23, 30)
        assertEquals(EnforcementState.DEGRADED, c.reconcile(ReconcileTrigger.APP_OPEN).enforcement)
    }

    @Test fun `boot and package replaced record a recovery event`() = runTest {
        addNightly()
        coordinator.reconcile(ReconcileTrigger.BOOT)
        coordinator.reconcile(ReconcileTrigger.PACKAGE_REPLACED)
        assertEquals(2, log.events.count { it.type == LockEventType.RECOVERY })
    }

    @Test fun `concurrent reconciles converge to one alarm and one event`() = runTest {
        addNightly()
        clock.current = at(11, 23, 30)
        (1..20).map { async { coordinator.reconcile(ReconcileTrigger.ALARM) } }.awaitAll()
        assertEquals(at(12, 7), alarm.registered)
        assertEquals(1, log.events.count { it.type == LockEventType.LOCK_STARTED })
    }

    @Test fun `repository exception becomes FAILED and is recorded`() = runTest {
        val broken = object : io.github.k026c0013code.gli.domain.repository.ScheduleRepository by repo {
            override suspend fun getSchedules(): List<LockSchedule> = throw IllegalStateException("db")
        }
        val c = ScheduleCoordinator(broken, settings, log, alarm, caps, clock) { restriction }
        val s = c.reconcile(ReconcileTrigger.BOOT)
        assertEquals(EnforcementState.FAILED, s.enforcement)
        assertEquals(LockEventType.RECONCILE_FAILED, log.events.single().type)
        assertEquals("IllegalStateException", log.events.single().errorCode)
    }

    @Test fun `schedule disabled while outside cancels alarm`() = runTest {
        val id = addNightly()
        coordinator.reconcile(ReconcileTrigger.APP_OPEN)
        repo.save(repo.getSchedule(id)!!.copy(isEnabled = false))
        coordinator.reconcile(ReconcileTrigger.SCHEDULE_CHANGED)
        assertNull(alarm.registered)
    }

    // --- ADR-016: dropped accessibility service + watchdog ---

    @Test fun `every reconcile asks the restriction to recover before evaluating`() = runTest {
        addNightly()
        coordinator.reconcile(ReconcileTrigger.APP_OPEN)
        coordinator.reconcile(ReconcileTrigger.ALARM)
        assertEquals(2, restriction.readyCalls)
    }

    @Test fun `recovery is recorded, a failed recovery is recorded as failure, others record nothing`() = runTest {
        addNightly()
        restriction.ready = ReadyCheck.RECOVERED
        coordinator.reconcile(ReconcileTrigger.ALARM)
        restriction.ready = ReadyCheck.FAILED
        coordinator.reconcile(ReconcileTrigger.ALARM)
        restriction.ready = ReadyCheck.NO_PERMISSION
        coordinator.reconcile(ReconcileTrigger.ALARM)
        restriction.ready = ReadyCheck.BACKED_OFF
        coordinator.reconcile(ReconcileTrigger.ALARM)
        assertEquals(1, log.events.count { it.type == LockEventType.A11Y_RECOVERED })
        val failed = log.events.single { it.type == LockEventType.A11Y_RECOVERY_FAILED }
        assertEquals(io.github.k026c0013code.gli.domain.model.EventResult.FAILURE, failed.result)
    }

    @Test fun `during a lock the watchdog wakes every interval but the shown next switch stays the boundary`() = runTest {
        val c = ScheduleCoordinator(repo, settings, log, alarm, caps, clock, java.time.Duration.ofMinutes(5)) { restriction }
        addNightly()
        clock.current = at(11, 23)
        c.reconcile(ReconcileTrigger.ALARM)
        assertEquals(at(11, 23, 5), alarm.registered)
        assertEquals(at(12, 7), settings.state.value.lastKnown.alarmAt)
        assertEquals(at(12, 7), c.status.value?.nextBoundary)
        // Watchdog fires repeatedly: no duplicate LOCK_STARTED.
        clock.current = at(11, 23, 5)
        c.reconcile(ReconcileTrigger.ALARM)
        assertEquals(at(11, 23, 10), alarm.registered)
        assertEquals(1, log.events.count { it.type == LockEventType.LOCK_STARTED })
    }

    @Test fun `watchdog never overshoots the end boundary`() = runTest {
        val c = ScheduleCoordinator(repo, settings, log, alarm, caps, clock, java.time.Duration.ofMinutes(5)) { restriction }
        addNightly()
        clock.current = at(12, 6, 58)
        c.reconcile(ReconcileTrigger.ALARM)
        assertEquals(at(12, 7), alarm.registered)
    }

    @Test fun `outside a lock the watchdog does not add wake-ups`() = runTest {
        val c = ScheduleCoordinator(repo, settings, log, alarm, caps, clock, java.time.Duration.ofMinutes(5)) { restriction }
        addNightly()
        c.reconcile(ReconcileTrigger.APP_OPEN)
        assertEquals(at(11, 23), alarm.registered)
    }
}
