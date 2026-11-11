package io.github.k026c0013code.gli.data

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.k026c0013code.gli.data.repository.RoomEventLogRepository
import io.github.k026c0013code.gli.data.repository.RoomScheduleRepository
import io.github.k026c0013code.gli.data.room.GliDatabase
import io.github.k026c0013code.gli.domain.model.LockEvent
import io.github.k026c0013code.gli.domain.model.LockEventType
import io.github.k026c0013code.gli.domain.model.LockSchedule
import java.time.DayOfWeek
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomRepositoryTest {
    private lateinit var db: GliDatabase

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            GliDatabase::class.java,
        ).build()
    }

    @After fun tearDown() = db.close()

    @Test fun scheduleRoundTripUpdateDelete() = runTest {
        val repo = RoomScheduleRepository(db.scheduleDao())
        val s = LockSchedule(
            name = "夜",
            startMinuteOfDay = 1380,
            endMinuteOfDay = 420,
            daysOfWeek = setOf(DayOfWeek.MONDAY, DayOfWeek.SUNDAY),
            isEnabled = true,
            createdAt = Instant.ofEpochMilli(1000),
            updatedAt = Instant.ofEpochMilli(2000),
        )
        val id = repo.save(s)
        assertEquals(s.copy(id = id), repo.getSchedule(id))
        repo.save(s.copy(id = id, isEnabled = false))
        assertEquals(false, repo.observeSchedules().first().single().isEnabled)
        repo.delete(id)
        assertNull(repo.getSchedule(id))
    }

    @Test fun eventsPruneByAgeAndCount() = runTest {
        val repo = RoomEventLogRepository(db.lockEventDao())
        for (i in 1..10) repo.record(LockEvent(type = LockEventType.LOCK_STARTED, occurredAt = Instant.ofEpochMilli(i * 1000L)))
        repo.prune(olderThan = Instant.ofEpochMilli(3000), maxRows = 5)
        val left = repo.observeRecent(100).first()
        assertEquals(5, left.size)
        assertEquals(10_000L, left.first().occurredAt.toEpochMilli())
    }
}
