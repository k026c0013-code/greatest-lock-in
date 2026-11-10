package io.github.k026c0013code.gli.domain.schedule

import io.github.k026c0013code.gli.domain.model.LockSchedule
import java.time.DayOfWeek
import java.time.DayOfWeek.FRIDAY
import java.time.DayOfWeek.MONDAY
import java.time.DayOfWeek.SATURDAY
import java.time.DayOfWeek.SUNDAY
import java.time.DayOfWeek.THURSDAY
import java.time.DayOfWeek.TUESDAY
import java.time.DayOfWeek.WEDNESDAY
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.TemporalAdjusters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** docs/TEST_PLAN.md §2 — cases 1–24. */
class ScheduleEvaluatorTest {

    private val tokyo = ZoneId.of("Asia/Tokyo")
    private val newYork = ZoneId.of("America/New_York")
    private val epoch = Instant.EPOCH

    // A fixed reference week: MON is a Monday.
    private val MON: LocalDate = LocalDate.of(2026, 11, 2).with(TemporalAdjusters.nextOrSame(MONDAY))
    private val TUE = MON.plusDays(1)
    private val WED = MON.plusDays(2)
    private val SAT = MON.plusDays(5)
    private val SUN = MON.plusDays(6)
    private val ALL = DayOfWeek.entries.toSet()

    private fun schedule(start: String, end: String, days: Set<DayOfWeek>, enabled: Boolean = true) = LockSchedule(
        name = "t",
        startMinuteOfDay = minutes(start),
        endMinuteOfDay = minutes(end),
        daysOfWeek = days,
        isEnabled = enabled,
        createdAt = epoch,
        updatedAt = epoch,
    )

    private fun minutes(hhmm: String): Int = hhmm.split(":").let { it[0].toInt() * 60 + it[1].toInt() }

    private fun at(date: LocalDate, time: String, zone: ZoneId = tokyo): ZonedDateTime =
        ZonedDateTime.of(date, LocalTime.parse(time), zone)

    private val s1 = schedule("23:00", "07:00", setOf(MONDAY)) // Mon 23:00 – Tue 07:00
    private val s2 = schedule("09:00", "17:00", setOf(MONDAY, TUESDAY, WEDNESDAY, THURSDAY, FRIDAY))

    private fun eval(now: ZonedDateTime, vararg s: LockSchedule) = ScheduleEvaluator.evaluate(now, s.toList())

    @Test fun `01 before start`() {
        val e = eval(at(MON, "22:59"), s1)
        assertFalse(e.isLockRequired)
        assertEquals(at(MON, "23:00"), e.nextBoundary)
    }

    @Test fun `02 exactly at start is locked`() {
        val e = eval(at(MON, "23:00"), s1)
        assertTrue(e.isLockRequired)
        assertEquals(at(TUE, "07:00"), e.currentIntervalEnd)
        assertEquals(at(TUE, "07:00"), e.nextBoundary)
    }

    @Test fun `03 just after start`() = assertTrue(eval(at(MON, "23:00:01"), s1).isLockRequired)

    @Test fun `04 middle of interval on the next calendar day`() = assertTrue(eval(at(TUE, "03:00"), s1).isLockRequired)

    @Test fun `05 just before end`() = assertTrue(eval(at(TUE, "06:59:59.999"), s1).isLockRequired)

    @Test fun `06 exactly at end is unlocked and next start is a week later`() {
        val e = eval(at(TUE, "07:00"), s1)
        assertFalse(e.isLockRequired)
        assertEquals(at(MON.plusWeeks(1), "23:00"), e.nextBoundary)
    }

    @Test fun `07 same-day schedule`() {
        val e = eval(at(WED, "12:00"), s2)
        assertTrue(e.isLockRequired)
        assertEquals(at(WED, "17:00"), e.nextBoundary)
        assertFalse(eval(at(WED, "17:00"), s2).isLockRequired)
        assertFalse(eval(at(WED, "08:59"), s2).isLockRequired)
    }

    @Test fun `08 and 09 midnight crossing belongs to start day`() {
        assertTrue(eval(at(TUE, "00:30"), s1).isLockRequired)
        assertTrue(eval(at(TUE, "00:00"), s1).isLockRequired)
        assertFalse(eval(at(MON, "00:30"), s1).isLockRequired) // Monday early morning belongs to Sunday
    }

    @Test fun `10 sunday night to monday morning wraps the week`() {
        val sunNight = schedule("23:00", "07:00", setOf(SUNDAY))
        val e = eval(at(MON.plusWeeks(1), "06:00"), sunNight)
        assertTrue(e.isLockRequired)
        assertEquals(at(MON.plusWeeks(1), "07:00"), e.nextBoundary)
        assertTrue(eval(at(SUN, "23:30"), sunNight).isLockRequired)
    }

    @Test fun `11 day not selected`() = assertFalse(eval(at(TUE, "23:30"), s1).isLockRequired)

    @Test fun `12 disabled schedule never locks and has no boundary`() {
        val e = eval(at(MON, "23:30"), s1.copy(isEnabled = false))
        assertFalse(e.isLockRequired)
        assertNull(e.nextBoundary)
    }

    @Test fun `13 overlapping schedules union`() {
        val a = schedule("22:00", "02:00", ALL)
        val b = schedule("01:00", "06:00", ALL)
        val e = eval(at(WED, "01:30"), a, b)
        assertTrue(e.isLockRequired)
        assertEquals(at(WED, "06:00"), e.nextBoundary)
    }

    @Test fun `14 lock continues after one overlapping schedule ends`() {
        val a = schedule("22:00", "02:00", ALL)
        val b = schedule("01:00", "06:00", ALL)
        assertTrue(eval(at(WED, "02:00"), a, b).isLockRequired)
        assertTrue(eval(at(WED, "05:59"), a, b).isLockRequired)
        assertFalse(eval(at(WED, "06:00"), a, b).isLockRequired)
    }

    @Test fun `15 start equals end is rejected by validator and ignored by evaluator`() {
        val errors = ScheduleValidator.validate("x", 600, 600, setOf(MONDAY))
        assertEquals(setOf(ScheduleValidationError.START_EQUALS_END), errors)
        val e = eval(at(MON, "10:00"), schedule("10:00", "10:00", ALL))
        assertFalse(e.isLockRequired)
        assertNull(e.nextBoundary)
    }

    @Test fun `16 same instant evaluated in different zones uses each local time`() {
        val daily = schedule("23:00", "07:00", ALL)
        val instant = at(WED, "01:00", tokyo).toInstant() // 01:00 JST == 16:00 UTC previous day
        assertTrue(ScheduleEvaluator.evaluate(instant.atZone(tokyo), listOf(daily)).isLockRequired)
        val utc = ScheduleEvaluator.evaluate(instant.atZone(ZoneId.of("UTC")), listOf(daily))
        assertFalse(utc.isLockRequired)
        assertEquals(ZonedDateTime.of(TUE, LocalTime.of(23, 0), ZoneId.of("UTC")), utc.nextBoundary)
    }

    @Test fun `17 leap day and year end`() {
        val daily = schedule("23:00", "07:00", ALL)
        val leap = ScheduleEvaluator.evaluate(at(LocalDate.of(2028, 2, 28), "23:30"), listOf(daily))
        assertEquals(at(LocalDate.of(2028, 2, 29), "07:00"), leap.nextBoundary)
        val leapNight = ScheduleEvaluator.evaluate(at(LocalDate.of(2028, 2, 29), "23:30"), listOf(daily))
        assertEquals(at(LocalDate.of(2028, 3, 1), "07:00"), leapNight.nextBoundary)
        val nye = ScheduleEvaluator.evaluate(at(LocalDate.of(2026, 12, 31), "23:59"), listOf(daily))
        assertTrue(nye.isLockRequired)
        assertEquals(at(LocalDate.of(2027, 1, 1), "07:00"), nye.nextBoundary)
    }

    @Test fun `18 next boundary several days ahead`() {
        val satOnly = schedule("10:00", "12:00", setOf(SATURDAY))
        val e = eval(at(MON, "09:00"), satOnly)
        assertFalse(e.isLockRequired)
        assertEquals(at(SAT, "10:00"), e.nextBoundary)
    }

    @Test fun `19 touching intervals do not create a boundary`() {
        val a = schedule("21:00", "23:00", ALL)
        val b = schedule("23:00", "01:00", ALL)
        val e = eval(at(WED, "22:00"), a, b)
        assertTrue(e.isLockRequired)
        assertEquals(at(WED.plusDays(1), "01:00"), e.nextBoundary)
        assertTrue(eval(at(WED, "23:00"), a, b).isLockRequired)
    }

    @Test fun `20 empty day set is rejected and ignored`() {
        assertEquals(
            setOf(ScheduleValidationError.NO_DAYS_SELECTED),
            ScheduleValidator.validate("x", 0, 60, emptySet()),
        )
        assertNull(eval(at(MON, "00:30"), schedule("00:00", "01:00", emptySet())).nextBoundary)
    }

    @Test fun `21 DST gap moves start later by the gap length`() {
        // US spring-forward: second Sunday of March, 02:00 -> 03:00.
        val springSunday = LocalDate.of(2026, 3, 1).with(TemporalAdjusters.dayOfWeekInMonth(2, SUNDAY))
        val s = schedule("02:30", "05:00", setOf(SUNDAY))
        val before = ScheduleEvaluator.evaluate(ZonedDateTime.of(springSunday, LocalTime.of(3, 15), newYork), listOf(s))
        assertFalse(before.isLockRequired)
        val expectedStart = ZonedDateTime.of(LocalDateTime.of(springSunday, LocalTime.of(3, 30)), newYork)
        assertEquals(expectedStart.toInstant(), before.nextBoundary!!.toInstant())
        val inside = ScheduleEvaluator.evaluate(expectedStart, listOf(s))
        assertTrue(inside.isLockRequired)
    }

    @Test fun `22 DST overlap uses the earlier offset`() {
        // US fall-back: first Sunday of November, 02:00 -> 01:00. 01:30 occurs twice.
        val fallSunday = LocalDate.of(2026, 11, 1).with(TemporalAdjusters.firstInMonth(SUNDAY))
        val s = schedule("00:00", "01:30", setOf(SUNDAY))
        val e = ScheduleEvaluator.evaluate(ZonedDateTime.of(fallSunday, LocalTime.of(0, 30), newYork), listOf(s))
        assertTrue(e.isLockRequired)
        val firstOccurrence = ZonedDateTime.ofLocal(
            LocalDateTime.of(fallSunday, LocalTime.of(1, 30)), newYork, null,
        ).withEarlierOffsetAtOverlap()
        assertEquals(firstOccurrence.toInstant(), e.nextBoundary!!.toInstant())
        // The second 01:30 (standard time) is after the end, so unlocked.
        val second = firstOccurrence.withLaterOffsetAtOverlap()
        assertFalse(ScheduleEvaluator.evaluate(second, listOf(s)).isLockRequired)
    }

    @Test fun `23 seamless coverage reports a horizon-limited boundary`() {
        val a = schedule("12:00", "11:59", ALL) // 23h59m, crosses midnight
        val b = schedule("11:59", "12:00", ALL)
        val e = eval(at(WED, "15:00"), a, b)
        assertTrue(e.isLockRequired)
        assertTrue(e.boundaryIsHorizonLimited)
        assertTrue(e.nextBoundary!!.isAfter(at(WED.plusDays(ScheduleEvaluator.HORIZON_DAYS.toLong() - 1), "00:00")))
    }

    @Test fun `24 midnight start is locked at 00 00 exactly`() {
        val s = schedule("00:00", "06:00", ALL)
        assertTrue(eval(at(WED, "00:00"), s).isLockRequired)
        assertFalse(eval(at(WED, "06:00"), s).isLockRequired)
        assertFalse(eval(at(TUE, "23:59:59"), s).isLockRequired)
    }

    @Test fun `normal schedule is not horizon limited`() {
        assertFalse(eval(at(MON, "23:30"), s1).boundaryIsHorizonLimited)
    }

    @Test fun `no schedules at all`() {
        val e = ScheduleEvaluator.evaluate(at(MON, "12:00"), emptyList())
        assertFalse(e.isLockRequired)
        assertNull(e.nextBoundary)
        assertNull(e.currentIntervalEnd)
    }
}
