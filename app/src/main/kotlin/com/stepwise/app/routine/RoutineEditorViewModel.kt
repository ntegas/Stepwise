package com.stepwise.app.routine

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.plusDays
import com.stepwise.core.model.Activity
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.RecurrencePattern
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.ActivityRepository
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.repository.CompositionBatchTransaction
import com.stepwise.domain.repository.CompositionRepository
import com.stepwise.domain.usecase.CreateActivityUseCase
import com.stepwise.domain.usecase.SaveRoutineCommand
import com.stepwise.domain.usecase.SaveRoutineUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import javax.inject.Inject

internal data class RoutineEditorState(
    val owner: UserId? = null,
    val title: String = "",
    val activities: List<Activity> = emptyList(),
    val ordered: List<ActivityId> = emptyList(),
    val newSteps: Map<ActivityId, String> = emptyMap(),
    val schedules: Map<ActivityId, RecurrencePattern> = emptyMap(),
    val saving: Boolean = false,
    val saved: Boolean = false,
    val failed: Boolean = false,
) {
    val canSave: Boolean
        get() {
            val hasDraft = title.isNotBlank() && ordered.isNotEmpty()
            val available = ordered.all { id -> id in newSteps || activities.any { it.id == id } }
            val ready = !saving && !saved
            val hasWeekdays =
                ordered.none {
                    (schedules[it] as? RecurrencePattern.Weekly)?.daysOfWeek?.isEmpty() == true
                }
            return hasDraft && available && ready && hasWeekdays
        }
}

private const val THREE_DAYS = 3

internal enum class RoutineInterval(
    val days: Int,
) {
    DAILY(1),
    ALTERNATE(2),
    EVERY_THIRD(THREE_DAYS),
    ;

    fun pattern(): RecurrencePattern =
        if (this == DAILY) RecurrencePattern.Daily else RecurrencePattern.EveryNDays(days)
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
internal class RoutineEditorViewModel
    @Inject
    @Suppress("LongParameterList")
    constructor(
        auth: AuthRepository,
        activities: ActivityRepository,
        private val compositions: CompositionRepository,
        private val saveRoutine: SaveRoutineUseCase,
        private val clock: Clock,
        private val createActivity: CreateActivityUseCase,
        private val transaction: CompositionBatchTransaction,
        handle: SavedStateHandle,
    ) : ViewModel() {
        private val mutable = MutableStateFlow(RoutineEditorState())
        val state = mutable.asStateFlow()
        private val routineId = handle.get<String>("routineId")
        val isNewRoutine: Boolean get() = routineId == null
        private val initialTitle = handle.get<String>("actionTitle").orEmpty()
        private var nextDraftId = 0
        private var original = emptyMap<ActivityId, CompositionPlacement>()

        init {
            viewModelScope.launch {
                auth
                    .observeUserId()
                    .flatMapLatest { owner ->
                        if (owner == null) {
                            flowOf(null to emptyList())
                        } else {
                            activities.observeAll(owner).map { owner to it }
                        }
                    }.collect { (owner, available) ->
                        if (mutable.value.owner != owner) {
                            original = emptyMap()
                            loadDraft(owner)
                        }
                        mutable.update { current ->
                            current.copy(activities = available)
                        }
                    }
            }
        }

        private suspend fun loadDraft(owner: UserId?) {
            val draft = RoutineEditorState(owner = owner, title = initialTitle)
            val id = routineId
            if (owner == null || id == null) {
                mutable.value = draft
                return
            }
            val date = clock.todayIn(TimeZone.currentSystemDefault()).plusDays(1)
            val result = compositions.getRevisionAtDate(owner, id, date)
            val revision = (result as? AppResult.Success)?.value?.revision
            val placements = revision?.placements.orEmpty()
            val editable = placements.all { it.sourceType == ExecutableKind.ACTIVITY }
            val unique = placements.distinctBy { it.sourceId }.size == placements.size
            if (revision == null || !editable || !unique) {
                mutable.value = draft.copy(failed = true)
                return
            }
            original = placements.associateBy { ActivityId(it.sourceId) }
            val patterns = original.mapNotNull { (id, placement) -> placement.pattern?.let { id to it } }.toMap()
            mutable.value = draft.copy(title = revision.title, ordered = original.keys.toList(), schedules = patterns)
        }

        fun title(value: String) {
            mutable.update { it.copy(title = value, failed = false) }
        }

        fun toggle(id: ActivityId) {
            mutable.update { current ->
                val ordered = if (id in current.ordered) current.ordered - id else current.ordered + id
                current.copy(ordered = ordered, newSteps = current.newSteps - id, failed = false)
            }
        }

        fun addDraftStep(title: String) {
            val name = title.trim()
            if (name.isBlank()) return
            val id = ActivityId("draft-step-${nextDraftId++}")
            mutable.update { current ->
                current.copy(ordered = current.ordered + id, newSteps = current.newSteps + (id to name), failed = false)
            }
        }

        fun moveUp(id: ActivityId) {
            mutable.update { current ->
                val position = current.ordered.indexOf(id)
                if (position <= 0) return@update current
                val ordered = current.ordered.toMutableList()
                ordered.removeAt(position)
                ordered.add(position - 1, id)
                current.copy(ordered = ordered)
            }
        }

        fun schedule(
            id: ActivityId,
            pattern: RecurrencePattern,
        ) {
            mutable.update { it.copy(schedules = it.schedules + (id to pattern)) }
        }

        fun save() {
            val draft = mutable.value
            val owner = draft.owner ?: return
            if (!draft.canSave) return
            val zone = TimeZone.currentSystemDefault()
            // A brand-new routine (no `routineId`) has no history to protect, so it starts today -
            // only an edit to an already-active routine defers to tomorrow (the same cutover
            // `SaveTaskWeekdaysUseCase` uses for a schedule change), so today's already-resolved
            // occurrences aren't silently rewritten. Creating today and never seeing it until
            // tomorrow was a confirmed bug (PROJECT_STATE.md), not the intended behavior.
            val firstDay = if (routineId == null) clock.todayIn(zone) else clock.todayIn(zone).plusDays(1)
            val children = draft.ordered.map { id -> placement(id, draft.schedules[id], firstDay) }
            val command = SaveRoutineCommand(owner, routineId, draft.title, children, zone)
            mutable.value = draft.copy(saving = true, failed = false)
            viewModelScope.launch {
                val result =
                    if (draft.newSteps.isEmpty()) {
                        saveRoutine.execute(command)
                    } else {
                        saveRoutine.executeWithNewSteps(command, draft.newSteps, createActivity, transaction)
                    }
                mutable.update { current ->
                    if (current.owner != owner) {
                        current
                    } else {
                        current.copy(
                            saving = false,
                            saved = result is AppResult.Success,
                            failed = result is AppResult.Failure,
                        )
                    }
                }
            }
        }

        private fun placement(
            id: ActivityId,
            selected: RecurrencePattern?,
            firstDay: LocalDate,
        ): CompositionPlacement {
            val previous = original[id]
            if (previous != null && (selected == null || selected == previous.pattern)) return previous
            val pattern = selected ?: RecurrencePattern.Daily
            return if (previous == null) {
                CompositionPlacement(id.value, ExecutableKind.ACTIVITY, id.value, null, pattern, firstDay, null, null)
            } else {
                previous.copy(ruleId = null, pattern = pattern, startsOn = firstDay)
            }
        }
    }
