package io.github.k026c0013code.gli.data.room

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM schedules ORDER BY start_minute, id")
    fun observeAll(): Flow<List<ScheduleEntity>>

    @Query("SELECT * FROM schedules ORDER BY start_minute, id")
    suspend fun getAll(): List<ScheduleEntity>

    @Query("SELECT * FROM schedules WHERE id = :id")
    suspend fun get(id: Long): ScheduleEntity?

    @Insert
    suspend fun insert(entity: ScheduleEntity): Long

    @Update
    suspend fun update(entity: ScheduleEntity): Int

    @Query("DELETE FROM schedules WHERE id = :id")
    suspend fun delete(id: Long): Int

    @Query("DELETE FROM schedules")
    suspend fun deleteAll()
}

@Dao
interface LockEventDao {
    @Insert
    suspend fun insert(entity: LockEventEntity): Long

    @Query("SELECT * FROM lock_events ORDER BY occurred_at DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<LockEventEntity>>

    @Query("DELETE FROM lock_events WHERE occurred_at < :olderThan")
    suspend fun deleteOlderThan(olderThan: Long): Int

    @Query(
        "DELETE FROM lock_events WHERE id NOT IN " +
            "(SELECT id FROM lock_events ORDER BY occurred_at DESC, id DESC LIMIT :maxRows)",
    )
    suspend fun trimTo(maxRows: Int): Int

    @Query("DELETE FROM lock_events")
    suspend fun deleteAll()
}
