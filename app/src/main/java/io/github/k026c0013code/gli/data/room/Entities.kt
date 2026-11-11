package io.github.k026c0013code.gli.data.room

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "schedules")
data class ScheduleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    @ColumnInfo(name = "start_minute") val startMinute: Int,
    @ColumnInfo(name = "end_minute") val endMinute: Int,
    /** bit0 = Monday ... bit6 = Sunday (ISO order). Never 0 for a saved schedule. */
    @ColumnInfo(name = "days_mask") val daysMask: Int,
    val enabled: Boolean,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(tableName = "lock_events", indices = [Index("occurred_at")])
data class LockEventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    @ColumnInfo(name = "occurred_at") val occurredAt: Long,
    val result: String,
    @ColumnInfo(name = "error_code") val errorCode: String?,
    val trigger: String?,
)
