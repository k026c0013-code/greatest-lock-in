package io.github.k026c0013code.gli.presentation.schedule

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.k026c0013code.gli.domain.model.LockSchedule
import io.github.k026c0013code.gli.domain.port.TimeSource
import io.github.k026c0013code.gli.domain.repository.ScheduleRepository
import io.github.k026c0013code.gli.domain.schedule.LockInterval
import io.github.k026c0013code.gli.domain.schedule.ScheduleEvaluator
import io.github.k026c0013code.gli.domain.schedule.ScheduleValidationError
import io.github.k026c0013code.gli.domain.schedule.ScheduleValidator
import io.github.k026c0013code.gli.domain.usecase.EditResult
import io.github.k026c0013code.gli.domain.usecase.ScheduleDraft
import io.github.k026c0013code.gli.domain.usecase.ScheduleEditor
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class ScheduleEditUiState(
    val loading: Boolean = true,
    val isNew: Boolean = true,
    val draft: ScheduleDraft = ScheduleDraft(),
    val errors: Set<ScheduleValidationError> = emptySet(),
    /** Next occurrences of this schedule alone, as if enabled. */
    val preview: List<LockInterval> = emptyList(),
    /** True when saving this (enabled) draft would start a lock immediately. */
    val startsLockNow: Boolean = false,
    /** Non-null when a lock is in effect and edits are refused (FR-007). */
    val lockedUntil: Instant? = null,
    val lockedNow: Boolean = false,
    val busy: Boolean = false,
    val finished: Boolean = false,
    val message: String? = null,
)

class ScheduleEditViewModel(
    private val scheduleId: Long?,
    private val repository: ScheduleRepository,
    private val editor: ScheduleEditor,
    private val time: TimeSource,
) : ViewModel() {

    private val _state = MutableStateFlow(ScheduleEditUiState())
    val state: StateFlow<ScheduleEditUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val existing = scheduleId?.let { repository.getSchedule(it) }
            val draft = existing?.let {
                ScheduleDraft(it.id, it.name, it.startMinuteOfDay, it.endMinuteOfDay, it.daysOfWeek, it.isEnabled)
            } ?: ScheduleDraft()
            val locked = editor.lockedUntil()
            _state.value = recompute(
                ScheduleEditUiState(
                    loading = false,
                    isNew = existing == null,
                    draft = draft,
                    lockedNow = locked != null,
                    lockedUntil = locked?.until,
                    message = if (scheduleId != null && existing == null) "スケジュールが見つかりません。" else null,
                ),
            )
        }
    }

    fun setName(name: String) = edit { it.copy(name = name) }
    fun setStart(minute: Int) = edit { it.copy(startMinuteOfDay = minute) }
    fun setEnd(minute: Int) = edit { it.copy(endMinuteOfDay = minute) }
    fun setEnabled(enabled: Boolean) = edit { it.copy(isEnabled = enabled) }
    fun toggleDay(day: DayOfWeek) = edit {
        it.copy(daysOfWeek = if (day in it.daysOfWeek) it.daysOfWeek - day else it.daysOfWeek + day)
    }

    fun save() = submit { editor.save(_state.value.draft) }

    fun delete() {
        val id = _state.value.draft.id
        if (id != 0L) submit { editor.delete(id) }
    }

    fun consumeMessage() = _state.update { it.copy(message = null) }

    private fun edit(transform: (ScheduleDraft) -> ScheduleDraft) =
        _state.update { recompute(it.copy(draft = transform(it.draft))) }

    private fun submit(action: suspend () -> EditResult) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true) }
        viewModelScope.launch {
            val result = action()
            _state.update { s ->
                when (result) {
                    is EditResult.Saved, EditResult.Deleted -> s.copy(busy = false, finished = true)
                    is EditResult.Invalid -> s.copy(busy = false, errors = result.errors)
                    is EditResult.LockedNow -> s.copy(
                        busy = false,
                        lockedNow = true,
                        lockedUntil = result.until,
                        message = "ロック時間中のため変更できません。",
                    )
                    EditResult.NotFound -> s.copy(busy = false, message = "スケジュールが見つかりません。")
                }
            }
        }
    }

    private fun recompute(s: ScheduleEditUiState): ScheduleEditUiState {
        val d = s.draft
        val errors = ScheduleValidator.validate(d.name, d.startMinuteOfDay, d.endMinuteOfDay, d.daysOfWeek)
        val now = time.zonedNow()
        val preview = if (errors.isEmpty()) previewIntervals(now, d) else emptyList()
        val startsNow = errors.isEmpty() && d.isEnabled && preview.firstOrNull()?.let { now in it } == true
        return s.copy(errors = errors, preview = preview, startsLockNow = startsNow)
    }

    private fun previewIntervals(now: ZonedDateTime, d: ScheduleDraft): List<LockInterval> {
        val asEnabled = LockSchedule(
            name = d.name,
            startMinuteOfDay = d.startMinuteOfDay,
            endMinuteOfDay = d.endMinuteOfDay,
            daysOfWeek = d.daysOfWeek,
            isEnabled = true,
            createdAt = Instant.EPOCH,
            updatedAt = Instant.EPOCH,
        )
        return ScheduleEvaluator.mergedIntervals(now, listOf(asEnabled)).filter { it.end.isAfter(now) }.take(3)
    }
}
