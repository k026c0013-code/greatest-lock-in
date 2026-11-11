package io.github.k026c0013code.gli.presentation.common

import io.github.k026c0013code.gli.domain.model.LockSchedule
import io.github.k026c0013code.gli.domain.schedule.ScheduleValidationError
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Display helpers. Always 24-hour clock (FR-001). */
object Formatters {
    private val dayLocale = Locale.JAPANESE
    private val dateTime = DateTimeFormatter.ofPattern("M/d(E) HH:mm", Locale.JAPANESE)

    fun minuteOfDay(m: Int): String = "%02d:%02d".format(m / 60, m % 60)

    fun timeRange(startMinute: Int, endMinute: Int): String {
        val nextDay = if (startMinute > endMinute) "翌" else ""
        return "${minuteOfDay(startMinute)} 〜 $nextDay${minuteOfDay(endMinute)}"
    }

    fun dayName(d: DayOfWeek): String = d.getDisplayName(TextStyle.SHORT, dayLocale)

    fun days(days: Set<DayOfWeek>): String = when {
        days.size == 7 -> "毎日"
        days == setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY) -> "土日"
        days == DayOfWeek.entries.take(5).toSet() -> "平日（月〜金）"
        else -> DayOfWeek.entries.filter { it in days }.joinToString(" ") { dayName(it) }
    }

    fun dateTime(t: ZonedDateTime): String = dateTime.format(t)

    fun dateTime(t: Instant, zone: ZoneId): String = dateTime.format(t.atZone(zone))

    fun scheduleSummary(s: LockSchedule): String = "${days(s.daysOfWeek)}  ${timeRange(s.startMinuteOfDay, s.endMinuteOfDay)}"

    fun validationError(e: ScheduleValidationError): String = when (e) {
        ScheduleValidationError.START_OUT_OF_RANGE -> "開始時刻が正しくありません。"
        ScheduleValidationError.END_OUT_OF_RANGE -> "終了時刻が正しくありません。"
        ScheduleValidationError.START_EQUALS_END -> "開始と終了が同じ時刻です。0分または24時間のスケジュールは作れません。"
        ScheduleValidationError.NO_DAYS_SELECTED -> "曜日を1つ以上選んでください。止めたいときは「有効」をオフにします。"
        ScheduleValidationError.NAME_TOO_LONG -> "名前は${LockSchedule.MAX_NAME_LENGTH}文字以内にしてください。"
    }
}
