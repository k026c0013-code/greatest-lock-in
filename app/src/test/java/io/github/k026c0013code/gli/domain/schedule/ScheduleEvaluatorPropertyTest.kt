package io.github.k026c0013code.gli.domain.schedule

import io.github.k026c0013code.gli.domain.model.LockSchedule
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

/**
 * Randomised cross-check against an independent, deliberately naive oracle.
 * Deterministic seed so failures are reproducible.
 */
class ScheduleEvaluatorPropertyTest {

    private val zone = ZoneId.of("Asia/Tokyo") // no DST: the oracle can use plain minute arithmetic

    /** Naive definition straight from the spec: today's or yesterday's window covers t. */
    private fun oracle(t: ZonedDateTime, schedules: List<LockSchedule>): Boolean {
        // Boundaries sit on whole minutes, so "t in [start, end)" is "minuteOf(t) in [start, end)".
        val minute = t.hour * 60 + t.minute
        val today = t.dayOfWeek
        val yesterday = t.dayOfWeek.minus(1)
        return schedules.filter { it.isEnabled && it.startMinuteOfDay != it.endMinuteOfDay }.any { s ->
            if (!s.crossesMidnight) {
                today in s.daysOfWeek && minute >= s.startMinuteOfDay && minute < s.endMinuteOfDay
            } else {
                (today in s.daysOfWeek && minute >= s.startMinuteOfDay) ||
                    (yesterday in s.daysOfWeek && minute < s.endMinuteOfDay)
            }
        }
    }

    private fun randomSchedule(rnd: Random): LockSchedule {
        val start = rnd.nextInt(0, 1440)
        var end = rnd.nextInt(0, 1440)
        if (end == start) end = (start + 1 + rnd.nextInt(0, 1438)) % 1440
        val days = DayOfWeek.entries.filter { rnd.nextInt(3) != 0 }.toSet().ifEmpty { setOf(DayOfWeek.MONDAY) }
        return LockSchedule(
            name = "r",
            startMinuteOfDay = start,
            endMinuteOfDay = end,
            daysOfWeek = days,
            isEnabled = rnd.nextInt(6) != 0,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        )
    }

    @Test
    fun `evaluator agrees with oracle and boundaries flip the state`() {
        val rnd = Random(20261111)
        val base = ZonedDateTime.of(LocalDate.of(2026, 1, 1).atStartOfDay(), zone)
        repeat(400) { case ->
            val schedules = List(rnd.nextInt(1, 4)) { randomSchedule(rnd) }
            val now = base.plusMinutes(rnd.nextLong(0, 60L * 24 * 400)).withSecond(rnd.nextInt(60))
            val e = ScheduleEvaluator.evaluate(now, schedules)
            val msg = "case $case now=$now schedules=$schedules"

            assertEquals(msg, oracle(now, schedules), e.isLockRequired)

            val boundary = e.nextBoundary ?: run {
                // No boundary: nothing is enabled, so the oracle must say unlocked for the next week.
                for (h in 0 until 24 * 8) assertEquals(msg, false, oracle(now.plusHours(h.toLong()), schedules))
                return@repeat
            }
            if (e.boundaryIsHorizonLimited) return@repeat

            // State is constant on [now, boundary) ...
            val span = Duration.between(now, boundary).toMinutes()
            for (i in 0 until 30) {
                val t = now.plusMinutes(if (span <= 0) 0 else rnd.nextLong(0, span))
                assertEquals("$msg t=$t", e.isLockRequired, oracle(t, schedules))
            }
            assertEquals("$msg just before boundary", e.isLockRequired, oracle(boundary.minusSeconds(1), schedules))
            // ... and flips exactly at the boundary.
            assertNotEquals("$msg at boundary $boundary", e.isLockRequired, oracle(boundary, schedules))
        }
    }
}
