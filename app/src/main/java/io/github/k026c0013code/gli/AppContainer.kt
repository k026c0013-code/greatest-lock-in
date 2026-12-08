package io.github.k026c0013code.gli

import android.content.Context
import io.github.k026c0013code.gli.data.datastore.DataStoreSettingsRepository
import io.github.k026c0013code.gli.data.repository.RoomEventLogRepository
import io.github.k026c0013code.gli.data.repository.RoomScheduleRepository
import io.github.k026c0013code.gli.data.room.GliDatabase
import io.github.k026c0013code.gli.domain.port.SystemTimeSource
import io.github.k026c0013code.gli.domain.preset.PresetSeeder
import io.github.k026c0013code.gli.domain.port.TimeSource
import io.github.k026c0013code.gli.domain.repository.EventLogRepository
import io.github.k026c0013code.gli.domain.repository.ScheduleRepository
import io.github.k026c0013code.gli.domain.repository.SettingsRepository
import io.github.k026c0013code.gli.domain.usecase.DataReset
import io.github.k026c0013code.gli.domain.usecase.ReconcileTrigger
import io.github.k026c0013code.gli.domain.usecase.ScheduleCoordinator
import io.github.k026c0013code.gli.domain.usecase.ScheduleEditor
import io.github.k026c0013code.gli.enforcement.api.RestrictionController
import io.github.k026c0013code.gli.enforcement.deviceowner.DeviceOwnerRestrictionController
import io.github.k026c0013code.gli.enforcement.standard.StandardRestrictionController
import io.github.k026c0013code.gli.enforcement.standard.exempt.ExemptPackageResolver
import io.github.k026c0013code.gli.system.alarm.AndroidAlarmScheduler
import io.github.k026c0013code.gli.system.permission.AndroidCapabilityPort
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Manual dependency container (ADR-004). Created once in [GliApplication]; holds only the application context.
 */
class AppContainer(context: Context) {

    private val appContext: Context = context.applicationContext

    /** Process-wide scope for short work started from receivers/services (goAsync). */
    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    val timeSource: TimeSource = SystemTimeSource

    private val database: GliDatabase by lazy { GliDatabase.build(appContext) }

    val scheduleRepository: ScheduleRepository by lazy { RoomScheduleRepository(database.scheduleDao()) }
    val eventLogRepository: EventLogRepository by lazy { RoomEventLogRepository(database.lockEventDao()) }
    val settingsRepository: SettingsRepository by lazy { DataStoreSettingsRepository(appContext) }

    val alarmScheduler: AndroidAlarmScheduler by lazy { AndroidAlarmScheduler(appContext) }
    val exemptResolver: ExemptPackageResolver by lazy { ExemptPackageResolver(appContext) }
    val standardRestriction: StandardRestrictionController by lazy { StandardRestrictionController(appContext) }

    val capabilityPort: AndroidCapabilityPort by lazy {
        AndroidCapabilityPort(
            context = appContext,
            settings = settingsRepository,
            accessibilityEnabled = { standardRestriction.isEnabledInSettings() },
            accessibilityConnected = { standardRestriction.isConnected },
        )
    }

    /** Single entry point for re-evaluation (ARCHITECTURE §4). MVP uses the standard (accessibility) mode only. */
    val coordinator: ScheduleCoordinator by lazy {
        ScheduleCoordinator(
            schedules = scheduleRepository,
            settings = settingsRepository,
            events = eventLogRepository,
            alarm = alarmScheduler,
            capabilities = capabilityPort,
            time = timeSource,
            restriction = { standardRestriction },
            watchdog = WATCHDOG_INTERVAL,
        )
    }

    val scheduleEditor: ScheduleEditor by lazy {
        ScheduleEditor(scheduleRepository, eventLogRepository, timeSource) {
            coordinator.reconcile(ReconcileTrigger.SCHEDULE_CHANGED)
        }
    }

    val dataReset: DataReset by lazy {
        DataReset(scheduleRepository, eventLogRepository, settingsRepository, timeSource) {
            coordinator.reconcile(ReconcileTrigger.SCHEDULE_CHANGED)
        }
    }

    /** Restores the schedules baked into the APK after a reinstall (ADR-017). */
    val presetSeeder: PresetSeeder by lazy {
        PresetSeeder(
            schedules = scheduleRepository,
            settings = settingsRepository,
            events = eventLogRepository,
            time = timeSource,
            readPreset = {
                try {
                    appContext.assets.open(PRESET_ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
                } catch (_: java.io.IOException) {
                    null
                }
            },
            afterSeed = { coordinator.reconcile(ReconcileTrigger.SCHEDULE_CHANGED) },
        )
    }

    /** Placeholder until Phase 9; always reports itself unavailable. */
    val deviceOwnerController: RestrictionController = DeviceOwnerRestrictionController()

    private companion object {
        /** Personal, git-ignored: copied from <repo>/preset/preset.txt at build time (app/build.gradle.kts). */
        const val PRESET_ASSET = "preset.txt"

        /** During a lock, check at least this often that the restriction is still running (ADR-016). */
        val WATCHDOG_INTERVAL: java.time.Duration = java.time.Duration.ofMinutes(5)
    }
}
