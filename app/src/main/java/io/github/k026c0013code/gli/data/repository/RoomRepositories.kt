package io.github.k026c0013code.gli.data.repository

import io.github.k026c0013code.gli.data.room.LockEventDao
import io.github.k026c0013code.gli.data.room.ScheduleDao
import io.github.k026c0013code.gli.domain.model.LockEvent
import io.github.k026c0013code.gli.domain.model.LockSchedule
import io.github.k026c0013code.gli.domain.repository.EventLogRepository
import io.github.k026c0013code.gli.domain.repository.ScheduleRepository
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomScheduleRepository(private val dao: ScheduleDao) : ScheduleRepository {
    override fun observeSchedules(): Flow<List<LockSchedule>> =
        dao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun getSchedules(): List<LockSchedule> = dao.getAll().map { it.toDomain() }

    override suspend fun getSchedule(id: Long): LockSchedule? = dao.get(id)?.toDomain()

    override suspend fun save(schedule: LockSchedule): Long =
        if (schedule.id == 0L) {
            dao.insert(schedule.toEntity())
        } else {
            check(dao.update(schedule.toEntity()) == 1) { "schedule ${schedule.id} not found" }
            schedule.id
        }

    override suspend fun delete(id: Long) {
        dao.delete(id)
    }

    override suspend fun deleteAll() = dao.deleteAll()
}

class RoomEventLogRepository(private val dao: LockEventDao) : EventLogRepository {
    override suspend fun record(event: LockEvent) {
        dao.insert(event.toEntity())
    }

    override fun observeRecent(limit: Int): Flow<List<LockEvent>> =
        dao.observeRecent(limit).map { list -> list.mapNotNull { it.toDomain() } }

    override suspend fun prune(olderThan: Instant, maxRows: Int) {
        dao.deleteOlderThan(olderThan.toEpochMilli())
        dao.trimTo(maxRows)
    }

    override suspend fun clear() = dao.deleteAll()
}
