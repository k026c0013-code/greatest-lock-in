package io.github.k026c0013code.gli.domain.schedule

import io.github.k026c0013code.gli.domain.model.LockSchedule
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** One concrete lock interval `[start, end)`. Comparisons are always by instant. */
data class LockInterval(val start: ZonedDateTime, val end: ZonedDateTime) {
    operator fun contains(t: ZonedDateTime): Boolean = !t.isBefore(start) && t.isBefore(end)
}

data class Evaluation(
    /** True if at least one enabled schedule covers `now`. */
    val isLockRequired: Boolean,
    /** When locked: the end of the (merged) interval containing `now`. */
    val currentIntervalEnd: ZonedDateTime?,
    /** The next instant at which [isLockRequired] may change; `null` = never (no enabled schedule). */
    val nextBoundary: ZonedDateTime?,
    /**
     * True when the lock continues up to the edge of the search horizon, i.e. [nextBoundary] is only a
     * re-evaluation point and the real unlock time is further away. UI must not present it as "unlock at".
     */
    val boundaryIsHorizonLimited: Boolean = false,
)

/**
 * Pure schedule evaluation (FR-002, docs/STATE_MODEL.md §4). No Android dependencies.
 *
 * - Intervals are half-open: the start minute is locked, the end minute is not.
 * - A midnight-crossing schedule belongs to the weekday it starts on; the previous day is always examined.
 * - Multiple schedules form a union; touching or overlapping intervals are merged so they create no boundary.
 * - Local times are resolved with java.time defaults: a time inside a DST gap moves later by the gap length,
 *   a time inside a DST overlap uses the earlier offset (ADR-009). An interval that becomes empty after
 *   resolution is dropped.
 */
object ScheduleEvaluator {

    /** Days ahead to generate intervals for. Weekly schedules always recur within 7 days. */
    const val HORIZON_DAYS = 9

    fun evaluate(now: ZonedDateTime, schedules: List<LockSchedule>): Evaluation {
        val merged = mergedIntervals(now, schedules)
        val current = merged.firstOrNull { now in it }
        if (current != null) {
            val horizonDate = now.toLocalDate().plusDays(HORIZON_DAYS.toLong())
            return Evaluation(
                isLockRequired = true,
                currentIntervalEnd = current.end,
                nextBoundary = current.end,
                boundaryIsHorizonLimited = !current.end.toLocalDate().isBefore(horizonDate),
            )
        }
        val next = merged.firstOrNull { it.start.isAfter(now) }
        return Evaluation(isLockRequired = false, currentIntervalEnd = null, nextBoundary = next?.start)
    }

    /** Merged, start-sorted intervals touching the window [yesterday, today + HORIZON_DAYS]. */
    fun mergedIntervals(now: ZonedDateTime, schedules: List<LockSchedule>): List<LockInterval> {
        val zone = now.zone
        val today = now.toLocalDate()
        val raw = buildList {
            for (s in schedules) {
                if (!s.isEnabled || s.daysOfWeek.isEmpty() || s.startMinuteOfDay == s.endMinuteOfDay) continue
                for (offset in -1L..HORIZON_DAYS.toLong()) {
                    val day = today.plusDays(offset)
                    if (day.dayOfWeek !in s.daysOfWeek) continue
                    val start = resolve(day, s.startMinuteOfDay, zone)
                    val endDay = if (s.crossesMidnight) day.plusDays(1) else day
                    val end = resolve(endDay, s.endMinuteOfDay, zone)
                    if (end.isAfter(start)) add(LockInterval(start, end))
                }
            }
        }
        return merge(raw)
    }

    internal fun merge(intervals: List<LockInterval>): List<LockInterval> {
        if (intervals.isEmpty()) return emptyList()
        val sorted = intervals.sortedBy { it.start.toInstant() }
        val out = ArrayList<LockInterval>(sorted.size)
        var cur = sorted.first()
        for (next in sorted.drop(1)) {
            cur = if (!next.start.isAfter(cur.end)) {
                // Overlapping or touching (next.start <= cur.end): extend.
                if (next.end.isAfter(cur.end)) cur.copy(end = next.end) else cur
            } else {
                out += cur
                next
            }
        }
        out += cur
        return out
    }

    internal fun resolve(date: LocalDate, minuteOfDay: Int, zone: ZoneId): ZonedDateTime =
        ZonedDateTime.of(date, LocalTime.of(minuteOfDay / 60, minuteOfDay % 60), zone)
}
