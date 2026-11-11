package io.github.k026c0013code.gli

import android.content.Context
import io.github.k026c0013code.gli.data.datastore.DataStoreSettingsRepository
import io.github.k026c0013code.gli.data.repository.RoomEventLogRepository
import io.github.k026c0013code.gli.data.repository.RoomScheduleRepository
import io.github.k026c0013code.gli.data.room.GliDatabase
import io.github.k026c0013code.gli.domain.port.SystemTimeSource
import io.github.k026c0013code.gli.domain.port.TimeSource
import io.github.k026c0013code.gli.domain.repository.EventLogRepository
import io.github.k026c0013code.gli.domain.repository.ScheduleRepository
import io.github.k026c0013code.gli.domain.repository.SettingsRepository
import io.github.k026c0013code.gli.domain.usecase.ScheduleEditor
import io.github.k026c0013code.gli.enforcement.api.RestrictionController
import io.github.k026c0013code.gli.enforcement.deviceowner.DeviceOwnerRestrictionController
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

    val scheduleEditor: ScheduleEditor by lazy {
        ScheduleEditor(scheduleRepository, eventLogRepository, timeSource)
    }

    /** Placeholder until Phase 9; always reports itself unavailable. */
    val deviceOwnerController: RestrictionController = DeviceOwnerRestrictionController()
}
