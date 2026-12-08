package io.github.k026c0013code.gli.domain.preset

import io.github.k026c0013code.gli.domain.model.LockEvent
import io.github.k026c0013code.gli.domain.model.LockEventType
import io.github.k026c0013code.gli.domain.model.LockSchedule
import io.github.k026c0013code.gli.domain.port.TimeSource
import io.github.k026c0013code.gli.domain.repository.EventLogRepository
import io.github.k026c0013code.gli.domain.repository.ScheduleRepository
import io.github.k026c0013code.gli.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.first

sealed interface SeedResult {
    data class Seeded(val count: Int) : SeedResult
    /** Not a fresh install (or the preset is empty / absent): nothing was touched. */
    data object Skipped : SeedResult
    data class Invalid(val lineNumber: Int, val line: String) : SeedResult
}

/**
 * Restores the user's schedules after a reinstall (ADR-017). Applies only on a fresh install — no schedules AND
 * onboarding not completed — so it can never overwrite or re-add anything the user changed or deleted later.
 */
class PresetSeeder(
    private val schedules: ScheduleRepository,
    private val settings: SettingsRepository,
    private val events: EventLogRepository,
    private val time: TimeSource,
    private val readPreset: () -> String?,
    private val afterSeed: suspend () -> Unit,
) {
    suspend fun seedIfFreshInstall(): SeedResult {
        if (settings.settings.first().onboardingCompleted) return SeedResult.Skipped
        if (schedules.getSchedules().isNotEmpty()) return SeedResult.Skipped
        val text = readPreset() ?: return SeedResult.Skipped
        val drafts = when (val r = PresetParser.parse(text)) {
            is PresetParser.Result.Invalid -> return SeedResult.Invalid(r.lineNumber, r.line)
            is PresetParser.Result.Ok -> r.drafts
        }
        if (drafts.isEmpty()) return SeedResult.Skipped

        val now = time.now()
        drafts.forEach { d ->
            schedules.save(
                LockSchedule(
                    name = d.name,
                    startMinuteOfDay = d.startMinuteOfDay,
                    endMinuteOfDay = d.endMinuteOfDay,
                    daysOfWeek = d.daysOfWeek,
                    isEnabled = d.isEnabled,
                    createdAt = now,
                    updatedAt = now,
                ),
            )
            events.record(LockEvent(type = LockEventType.SCHEDULE_CREATED, occurredAt = now, trigger = "PRESET"))
        }
        // Setup permissions are granted from the PC (scripts/restore-phone.ps1); anything missing still shows as
        // 「準備不足」 on the home screen, so skipping the walkthrough hides nothing.
        settings.setOnboardingCompleted(true)
        afterSeed()
        return SeedResult.Seeded(drafts.size)
    }
}
