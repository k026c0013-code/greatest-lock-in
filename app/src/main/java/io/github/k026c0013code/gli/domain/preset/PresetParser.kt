package io.github.k026c0013code.gli.domain.preset

import io.github.k026c0013code.gli.domain.schedule.ScheduleValidator
import io.github.k026c0013code.gli.domain.usecase.ScheduleDraft
import java.time.DayOfWeek

/**
 * Parses the personal preset file baked into the APK (ADR-017). One schedule per line, human-editable:
 *
 * ```
 * # 開始-終了 曜日 名前（省略可）
 * 23:00-07:00 月火水木金土日 休息時間
 * 13:00-14:30 月水 授業
 * ```
 * Blank lines and lines starting with `#` are ignored. `毎日` means all seven days. Schedules from the preset are
 * enabled. Any bad line makes the whole preset invalid: a half-applied preset would silently lock less than intended.
 */
object PresetParser {

    sealed interface Result {
        data class Ok(val drafts: List<ScheduleDraft>) : Result
        data class Invalid(val lineNumber: Int, val line: String) : Result
    }

    private val days = mapOf(
        '月' to DayOfWeek.MONDAY, '火' to DayOfWeek.TUESDAY, '水' to DayOfWeek.WEDNESDAY, '木' to DayOfWeek.THURSDAY,
        '金' to DayOfWeek.FRIDAY, '土' to DayOfWeek.SATURDAY, '日' to DayOfWeek.SUNDAY,
    )
    private val lineRegex = Regex("""^(\d{1,2}):(\d{2})\s*-\s*(\d{1,2}):(\d{2})\s+(\S+)(?:\s+(.+))?$""")

    fun parse(text: String): Result {
        val drafts = mutableListOf<ScheduleDraft>()
        text.removePrefix("﻿").lines().forEachIndexed { i, raw ->
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) return@forEachIndexed
            val draft = parseLine(line) ?: return Result.Invalid(i + 1, line)
            drafts += draft
        }
        return Result.Ok(drafts)
    }

    private fun parseLine(line: String): ScheduleDraft? {
        val m = lineRegex.matchEntire(line) ?: return null
        val (sh, sm, eh, em, dayText) = m.destructured
        val name = m.groupValues[6]
        val start = minute(sh, sm) ?: return null
        val end = minute(eh, em) ?: return null
        val daySet = if (dayText == "毎日") {
            DayOfWeek.entries.toSet()
        } else {
            dayText.map { days[it] ?: return null }.toSet()
        }
        if (ScheduleValidator.validate(name, start, end, daySet).isNotEmpty()) return null
        return ScheduleDraft(
            name = ScheduleValidator.normalizedName(name),
            startMinuteOfDay = start,
            endMinuteOfDay = end,
            daysOfWeek = daySet,
            isEnabled = true,
        )
    }

    private fun minute(h: String, m: String): Int? {
        val hh = h.toInt()
        val mm = m.toInt()
        if (hh !in 0..23 || mm !in 0..59) return null
        return hh * 60 + mm
    }
}
