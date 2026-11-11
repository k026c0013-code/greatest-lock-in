package io.github.k026c0013code.gli.domain.usecase

import io.github.k026c0013code.gli.domain.model.LockEvent
import io.github.k026c0013code.gli.domain.model.LockEventType
import io.github.k026c0013code.gli.domain.model.LockSchedule
import io.github.k026c0013code.gli.domain.port.TimeSource
import io.github.k026c0013code.gli.domain.repository.EventLogRepository
import io.github.k026c0013code.gli.domain.repository.ScheduleRepository
import io.github.k026c0013code.gli.domain.schedule.ScheduleValidationError
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeScheduleRepository : ScheduleRepository {
    val rows = MutableStateFlow<Map<Long, LockSchedule>>(emptyMap())
    private var nextId = 1L
    override fun observeSchedules(): Flow<List<LockSchedule>> = rows.map { it.values.toList() }
    override suspend fun getSchedules() = rows.value.values.toList()
    override suspend fun getSchedule(id: Long) = rows.value[id]
    override suspend fun save(schedule: LockSchedule): Long {
        val id = if (schedule.id == 0L) nextId++ else schedule.id
        rows.value = rows.value + (id to schedule.copy(id = id))
        return id
    }
    override suspend fun delete(id: Long) {
        rows.value = rows.value - id
    }
    override suspend fun deleteAll() {
        rows.value = emptyMap()
    }
}

class FakeEventLog : EventLogRepository {
    val events = mutableListOf<LockEvent>()
    override suspend fun record(event: LockEvent) {
        events += event
    }
    override fun observeRecent(limit: Int): Flow<List<LockEvent>> = MutableStateFlow(events.toList())
    override suspend fun prune(olderThan: Instant, maxRows: Int) = Unit
    override suspend fun clear() = events.clear()
}

class MutableTimeSource(var current: Instant, private val z: ZoneId) : TimeSource {
    override fun now(): Instant = current
    override fun zone(): ZoneId = z
}

class ScheduleEditorTest {
    private val zone = ZoneId.of("Asia/Tokyo")
    // 2026-11-11 is a Wednesday.
    private fun time(h: Int, m: Int = 0) = LocalDateTime.of(2026, 11, 11, h, m).atZone(zone).toInstant()

    private val repo = FakeScheduleRepository()
    private val log = FakeEventLog()
    private val clock = MutableTimeSource(time(12), zone)
    private var changes = 0
    private val editor = ScheduleEditor(repo, log, clock) { changes++ }

    private val night = ScheduleDraft(name = "夜", startMinuteOfDay = 23 * 60, endMinuteOfDay = 7 * 60, isEnabled = true)

    @Test fun `saves a valid new schedule and records events`() = runTest {
        val r = editor.save(night)
        assertTrue(r is EditResult.Saved)
        assertEquals(1, repo.rows.value.size)
        assertEquals(
            listOf(LockEventType.SCHEDULE_CREATED, LockEventType.SCHEDULE_ENABLED),
            log.events.map { it.type },
        )
        assertEquals(1, changes)
    }

    @Test fun `rejects invalid input without writing`() = runTest {
        val r = editor.save(night.copy(endMinuteOfDay = 23 * 60, daysOfWeek = emptySet()))
        assertEquals(
            EditResult.Invalid(setOf(ScheduleValidationError.START_EQUALS_END, ScheduleValidationError.NO_DAYS_SELECTED)),
            r,
        )
        assertTrue(repo.rows.value.isEmpty())
        assertEquals(0, changes)
    }

    @Test fun `blank name falls back to default`() = runTest {
        editor.save(night.copy(name = "   "))
        assertEquals(LockSchedule.DEFAULT_NAME, repo.rows.value.values.single().name)
    }

    @Test fun `refuses edit, disable and delete while locked`() = runTest {
        val id = (editor.save(night) as EditResult.Saved).id
        clock.current = time(23, 30)
        val r1 = editor.save(night.copy(id = id, isEnabled = false))
        assertTrue(r1 is EditResult.LockedNow)
        assertEquals(LocalDateTime.of(2026, 11, 12, 7, 0).atZone(zone).toInstant(), (r1 as EditResult.LockedNow).until)
        assertTrue(editor.delete(id) is EditResult.LockedNow)
        assertTrue(editor.save(ScheduleDraft(name = "new", startMinuteOfDay = 60, endMinuteOfDay = 120)) is EditResult.LockedNow)
        assertTrue(repo.rows.value.getValue(id).isEnabled)
        assertEquals(1, repo.rows.value.size)
    }

    @Test fun `edits are allowed again after the lock ends`() = runTest {
        val id = (editor.save(night) as EditResult.Saved).id
        clock.current = LocalDateTime.of(2026, 11, 12, 7, 0).atZone(zone).toInstant()
        assertTrue(editor.save(night.copy(id = id, isEnabled = false)) is EditResult.Saved)
        assertEquals(LockEventType.SCHEDULE_DISABLED, log.events.last().type)
    }

    @Test fun `editing preserves createdAt and updates updatedAt`() = runTest {
        val id = (editor.save(night) as EditResult.Saved).id
        val created = repo.rows.value.getValue(id).createdAt
        clock.current = time(13)
        editor.save(night.copy(id = id, name = "renamed"))
        val row = repo.rows.value.getValue(id)
        assertEquals(created, row.createdAt)
        assertEquals(time(13), row.updatedAt)
        assertEquals("renamed", row.name)
    }

    @Test fun `delete of unknown id is NotFound`() = runTest {
        assertEquals(EditResult.NotFound, editor.delete(42))
    }

    @Test fun `disabled schedule never blocks edits`() = runTest {
        val id = (editor.save(night.copy(isEnabled = false)) as EditResult.Saved).id
        clock.current = time(23, 30)
        assertTrue(editor.save(night.copy(id = id, name = "x", isEnabled = false)) is EditResult.Saved)
    }

    @Test fun `concurrent saves are serialised`() = runTest {
        val results = (1..10).map { i ->
            async { editor.save(night.copy(name = "s$i", isEnabled = false, daysOfWeek = setOf(DayOfWeek.MONDAY))) }
        }.awaitAll()
        assertTrue(results.all { it is EditResult.Saved })
        assertEquals(10, repo.rows.value.size)
    }
}
