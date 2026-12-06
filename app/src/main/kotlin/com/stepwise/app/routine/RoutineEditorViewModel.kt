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
import com.stepwise.domain.repository.CompositionRepository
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
import kotlinx.datetime.TimeZone
import javax.inject.Inject

internal data class RoutineEditorState(
    val owner: UserId? = null,
    val title: String = "",
    val activities: List<Activity> = emptyList(),
    val ordered: List<ActivityId> = emptyList(),
    val schedules: Map<ActivityId, RoutineInterval> = emptyMap(),
    val saving: Boolean = false,
    val saved: Boolean = false,
    val failed: Boolean = false,
) {
    val canSave: Boolean
        get() {
            val hasDraft = title.isNotBlank() && ordered.isNotEmpty()
            val available = ordered.all { id -> activities.any { it.id == id } }
            val ready = !saving && !saved
            return hasDraft && available && ready
        }
}

private const val THREE_DAYS = 3

internal enum class RoutineInterval(
    val days: Int,
) {
    DAILY(1),
    ALTERNATE(2),
    EVERY_THIRD(THREE_DAYS),
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
internal class RoutineEditorViewModel
    @Inject
    constructor(
        auth: AuthRepository,
        activities: ActivityRepository,
        private val compositions: CompositionRepository,
        private val saveRoutine: SaveRoutineUseCase,
        private val clock: Clock,
        handle: SavedStateHandle,
    ) : ViewModel() {
        private val mutable = MutableStateFlow(RoutineEditorState())
        val state = mutable.asStateFlow()
        private val routineId = handle.get<String>("routineId")
        private var original = emptyMap<ActivityId, CompositionPlacement>()

        init {
            viewModelScope.launch {
                auth
                    .observeUserId()
                    .flatMapLatest { owner ->
                        if (owner == null) {
                            flowOf(null to emptyList())
                        } else {
                            activities.observeAll(owner).map { owner to it.filterNot(Activity::archived) }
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
            val draft = RoutineEditorState(owner = owner)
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
            val intervals = original.mapValues { (_, placement) -> placement.interval() }
            mutable.value = draft.copy(title = revision.title, ordered = original.keys.toList(), schedules = intervals)
        }

        fun title(value: String) {
            mutable.update { it.copy(title = value, failed = false) }
        }

        fun toggle(id: ActivityId) {
            mutable.update { current ->
                val ordered = if (id in current.ordered) current.ordered - id else current.ordered + id
                current.copy(ordered = ordered, failed = false)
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
            interval: RoutineInterval,
        ) {
            mutable.update { it.copy(schedules = it.schedules + (id to interval)) }
        }

        fun save() {
            val draft = mutable.value
            val owner = draft.owner ?: return
            if (!draft.canSave) return
            val zone = TimeZone.currentSystemDefault()
            val firstDay = clock.todayIn(zone).plusDays(1)
            val children =
                draft.ordered.map { id ->
                    val interval = draft.schedules[id] ?: RoutineInterval.DAILY
                    val previous = original[id]
                    if (previous != null && previous.interval() == interval) {
                        previous
                    } else {
                        val pattern =
                            if (interval == RoutineInterval.DAILY) {
                                RecurrencePattern.Daily
                            } else {
                                RecurrencePattern.EveryNDays(interval.days)
                            }
                        CompositionPlacement(
                            id.value,
                            ExecutableKind.ACTIVITY,
                            id.value,
                            null,
                            pattern,
                            firstDay,
                            null,
                            null,
                        )
                    }
                }
            val command = SaveRoutineCommand(owner, routineId, draft.title, children, zone)
            mutable.value = draft.copy(saving = true, failed = false)
            viewModelScope.launch {
                val result = saveRoutine.execute(command)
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

        private fun CompositionPlacement.interval(): RoutineInterval =
            when ((pattern as? RecurrencePattern.EveryNDays)?.intervalDays) {
                RoutineInterval.ALTERNATE.days -> RoutineInterval.ALTERNATE
                RoutineInterval.EVERY_THIRD.days -> RoutineInterval.EVERY_THIRD
                else -> RoutineInterval.DAILY
            }
    }
