package io.github.k026c0013code.gli.data.room

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * Version history. Add a Migration for every bump; never use destructive migration (NFR-003).
 *  1: schedules, lock_events
 */
@Database(entities = [ScheduleEntity::class, LockEventEntity::class], version = 1, exportSchema = true)
abstract class GliDatabase : RoomDatabase() {
    abstract fun scheduleDao(): ScheduleDao
    abstract fun lockEventDao(): LockEventDao

    companion object {
        const val NAME = "gli.db"

        fun build(context: Context): GliDatabase =
            Room.databaseBuilder(context.applicationContext, GliDatabase::class.java, NAME).build()
    }
}
