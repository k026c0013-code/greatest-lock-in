package io.github.k026c0013code.gli.domain.repository

import io.github.k026c0013code.gli.domain.model.AppSettings
import io.github.k026c0013code.gli.domain.model.LastKnownState
import io.github.k026c0013code.gli.domain.model.LockEvent
import io.github.k026c0013code.gli.domain.model.LockSchedule
import java.time.Instant
import kotlinx.coroutines.flow.Flow

interface ScheduleRepository {
    fun observeSchedules(): Flow<List<LockSchedule>>
    suspend fun getSchedules(): List<LockSchedule>
    suspend fun getSchedule(id: Long): LockSchedule?

    /** Inserts when `id == 0`, otherwise updates. Returns the row id. */
    suspend fun save(schedule: LockSchedule): Long
    suspend fun delete(id: Long)
    suspend fun deleteAll()
}

interface EventLogRepository {
    suspend fun record(event: LockEvent)
    fun observeRecent(limit: Int): Flow<List<LockEvent>>

    /** Drops events older than [olderThan] and keeps at most [maxRows] newest rows. */
    suspend fun prune(olderThan: Instant, maxRows: Int)
    suspend fun clear()
}

interface SettingsRepository {
    val settings: Flow<AppSettings>
    suspend fun setOnboardingCompleted(completed: Boolean)
    suspend fun setLastReconcileAt(at: Instant)
    suspend fun setLastKnown(state: LastKnownState)
    suspend fun clear()
}
