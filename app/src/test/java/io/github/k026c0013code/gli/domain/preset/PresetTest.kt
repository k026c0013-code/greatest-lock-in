package io.github.k026c0013code.gli.domain.preset

import io.github.k026c0013code.gli.domain.model.LockSchedule
import io.github.k026c0013code.gli.domain.usecase.FakeEventLog
import io.github.k026c0013code.gli.domain.usecase.FakeScheduleRepository
import io.github.k026c0013code.gli.domain.usecase.FakeSettings
import io.github.k026c0013code.gli.domain.usecase.MutableTimeSource
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PresetParserTest {
    @Test fun `parses lines, comments, every-day and default name`() {
        val r = PresetParser.parse(
            "﻿# comment\n\n23:00-07:00 毎日 休息時間\n9:30 - 12:00 月水金\r\n",
        ) as PresetParser.Result.Ok
        assertEquals(2, r.drafts.size)
        val night = r.drafts[0]
        assertEquals(23 * 60, night.startMinuteOfDay)
        assertEquals(7 * 60, night.endMinuteOfDay)
        assertEquals(DayOfWeek.entries.toSet(), night.daysOfWeek)
        assertEquals("休息時間", night.name)
        assertTrue(night.isEnabled)
        val day = r.drafts[1]
        assertEquals(9 * 60 + 30, day.startMinuteOfDay)
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY), day.daysOfWeek)
        assertEquals(LockSchedule.DEFAULT_NAME, day.name)
    }

    @Test fun `any bad line rejects the whole preset`() {
        listOf("25:00-07:00 毎日", "23:00-23:00 毎日", "23:00-07:00 月X", "23:00 毎日", "23:60-07:00 毎日").forEach { bad ->
            val r = PresetParser.parse("23:00-07:00 毎日\n$bad")
            assertEquals(bad, PresetParser.Result.Invalid(2, bad), r)
        }
    }
}

class PresetSeederTest {
    private val repo = FakeScheduleRepository()
    private val settings = FakeSettings().also { it.state.update { s -> s.copy(onboardingCompleted = false) } }
    private val log = FakeEventLog()
    private var preset: String? = "23:00-07:00 毎日 夜"
    private var afterSeed = 0
    private val seeder = PresetSeeder(
        repo, settings, log, MutableTimeSource(Instant.EPOCH, ZoneId.of("Asia/Tokyo")), { preset }, { afterSeed++ },
    )

    @Test fun `fresh install gets the preset, onboarding done, re-evaluated`() = runTest {
        assertEquals(SeedResult.Seeded(1), seeder.seedIfFreshInstall())
        assertEquals(1, repo.rows.value.size)
        assertTrue(repo.rows.value.values.single().isEnabled)
        assertTrue(settings.state.value.onboardingCompleted)
        assertEquals(1, afterSeed)
        // Second launch: nothing more is added.
        assertEquals(SeedResult.Skipped, seeder.seedIfFreshInstall())
        assertEquals(1, repo.rows.value.size)
    }

    @Test fun `never touches an installed app that the user already set up`() = runTest {
        settings.state.update { it.copy(onboardingCompleted = true) }
        assertEquals(SeedResult.Skipped, seeder.seedIfFreshInstall())
        assertTrue(repo.rows.value.isEmpty())
    }

    @Test fun `no preset or invalid preset changes nothing`() = runTest {
        preset = null
        assertEquals(SeedResult.Skipped, seeder.seedIfFreshInstall())
        preset = "oops"
        assertEquals(SeedResult.Invalid(1, "oops"), seeder.seedIfFreshInstall())
        assertTrue(repo.rows.value.isEmpty())
        assertFalse(settings.state.value.onboardingCompleted)
        assertEquals(0, afterSeed)
    }
}
