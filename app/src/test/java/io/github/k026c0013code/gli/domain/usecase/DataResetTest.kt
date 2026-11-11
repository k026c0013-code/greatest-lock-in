package io.github.k026c0013code.gli.domain.usecase

import io.github.k026c0013code.gli.domain.model.LockEvent
import io.github.k026c0013code.gli.domain.model.LockEventType
import io.github.k026c0013code.gli.domain.model.LockSchedule
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DataResetTest {
    private val zone = ZoneId.of("Asia/Tokyo")
    private fun at(h: Int) = LocalDateTime.of(2026, 11, 11, h, 0).atZone(zone).toInstant()
    private val repo = FakeScheduleRepository()
    private val log = FakeEventLog()
    private val settings = FakeSettings()
    private val clock = MutableTimeSource(at(12), zone)
    private var resets = 0
    private val reset = DataReset(repo, log, settings, clock) { resets++ }

    private suspend fun seed() {
        repo.save(LockSchedule(name = "夜", startMinuteOfDay = 23 * 60, endMinuteOfDay = 7 * 60, daysOfWeek = DayOfWeek.entries.toSet(), isEnabled = true, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH))
        log.record(LockEvent(type = LockEventType.LOCK_STARTED, occurredAt = Instant.EPOCH))
    }

    @Test fun `clear all outside a lock removes everything and re-evaluates`() = runTest {
        seed()
        assertEquals(ResetResult.Done, reset.clearAll())
        assertTrue(repo.rows.value.isEmpty())
        assertTrue(log.events.isEmpty())
        assertFalse(settings.state.value.onboardingCompleted)
        assertEquals(1, resets)
    }

    @Test fun `both operations are refused during a lock`() = runTest {
        seed()
        clock.current = at(23)
        assertEquals(ResetResult.LockedNow, reset.clearAll())
        assertEquals(ResetResult.LockedNow, reset.clearHistory())
        assertEquals(1, repo.rows.value.size)
        assertEquals(1, log.events.size)
        assertEquals(0, resets)
    }
}
