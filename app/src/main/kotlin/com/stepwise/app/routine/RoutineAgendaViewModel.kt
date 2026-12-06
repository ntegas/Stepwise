package com.stepwise.app.routine

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.HabitId
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.ActivityRepository
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.repository.HabitRepository
import com.stepwise.domain.repository.TaskRepository
import com.stepwise.domain.usecase.CompleteCompositionDayUseCase
import com.stepwise.domain.usecase.CompletionTarget
import com.stepwise.domain.usecase.GetRoutineDaysUseCase
import com.stepwise.domain.usecase.MarkRoutineChildCommand
import com.stepwise.domain.usecase.MarkRoutineChildUseCase
import com.stepwise.domain.usecase.RoutineDay
import com.stepwise.domain.usecase.RoutineShiftPreview
import com.stepwise.domain.usecase.ShiftRoutineScheduleUseCase
import com.stepwise.domain.usecase.UndoCompositionCompletionUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import javax.inject.Inject

internal data class RoutineAgendaState(
    val owner: UserId? = null,
    val days: Map<LocalDate, List<RoutineDay>> = emptyMap(),
    val titles: Map<CompletionTarget, String> = emptyMap(),
    val busy: Boolean = false,
    val failed: Boolean = false,
    val readFailed: Boolean = false,
    val undo: Pair<String, String>? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
@Suppress("LongParameterList") // Hilt supplies the canonical reads and commands used on both screens.
internal class RoutineAgendaViewModel
    @Inject
    constructor(
        auth: AuthRepository,
        events: DomainEventBus,
        private val clock: Clock,
        private val routines: GetRoutineDaysUseCase,
        private val markChild: MarkRoutineChildUseCase,
        private val bulk: CompleteCompositionDayUseCase,
        private val undo: UndoCompositionCompletionUseCase,
        private val shift: ShiftRoutineScheduleUseCase,
        private val activities: ActivityRepository,
        private val habits: HabitRepository,
        private val tasks: TaskRepository,
    ) : ViewModel() {
        private val zone = TimeZone.currentSystemDefault()
        private val selected = MutableStateFlow<Set<LocalDate>>(emptySet())
        private val mutable = MutableStateFlow(RoutineAgendaState())
        val state = mutable.asStateFlow()

        init {
            val changes = events.events.onStart { emit(DomainEvent.DataChanged(entityKind = "Composition")) }
            combine(auth.observeUserId(), selected, changes) { owner, dates, _ ->
                owner to dates
            }.mapLatest { (owner, dates) -> refresh(owner, dates) }.launchIn(viewModelScope)
        }

        fun dates(dates: Set<LocalDate>) {
            selected.value = dates
        }

        fun today(): LocalDate = clock.todayIn(zone)

        private suspend fun refresh(
            owner: UserId?,
            dates: Set<LocalDate>,
        ) {
            if (owner == null || mutable.value.owner != owner) mutable.value = RoutineAgendaState(owner = owner)
            if (owner == null) return
            val days = mutableMapOf<LocalDate, List<RoutineDay>>()
            val titles = mutableMapOf<CompletionTarget, String>()
            var failed = false
            for (date in dates) {
                when (val result = routines.execute(owner, date, zone)) {
                    is AppResult.Failure -> failed = true
                    is AppResult.Success -> {
                        days[date] = result.value
                        titles.putAll(readTitles(owner, result.value))
                    }
                }
            }
            mutable.update { it.copy(days = days, titles = titles, readFailed = failed) }
        }

        private suspend fun readTitles(
            owner: UserId,
            rows: List<RoutineDay>,
        ): Map<CompletionTarget, String> {
            val targets = rows.flatMap { row -> row.children.map { it.child.target } }.distinct()
            val titles = mutableMapOf<CompletionTarget, String>()
            for (target in targets) {
                title(owner, target)?.let { titles[target] = it }
            }
            return titles
        }

        private suspend fun title(
            owner: UserId,
            target: CompletionTarget,
        ): String? =
            when (target.sourceType) {
                ExecutableKind.ACTIVITY ->
                    (activities.getById(ActivityId(target.sourceId)) as? AppResult.Success)
                        ?.value
                        ?.takeIf { it.userId == owner && !it.sync.isDeleted }
                        ?.title
                ExecutableKind.HABIT ->
                    (habits.getById(HabitId(target.sourceId)) as? AppResult.Success)
                        ?.value
                        ?.takeIf { it.userId == owner && !it.sync.isDeleted }
                        ?.title
                ExecutableKind.TASK ->
                    (tasks.getById(TaskId(target.sourceId)) as? AppResult.Success)
                        ?.value
                        ?.takeIf { it.userId == owner && !it.sync.isDeleted }
                        ?.title
            }

        fun mark(
            id: String,
            date: LocalDate,
            target: CompletionTarget,
            status: ExecutionStatus,
        ) = submit { owner ->
            if (date != today()) return@submit AppResult.Success(state.value.undo)
            markChild.execute(MarkRoutineChildCommand(owner, id, date, target, status)).map { state.value.undo }
        }

        fun completeAll(
            id: String,
            date: LocalDate,
        ) = submit { owner ->
            val result =
                if (date == today()) {
                    bulk.execute(owner, id, zone)
                } else {
                    return@submit AppResult.Success(state.value.undo)
                }
            result.map { saved -> saved.undoBatchId?.let { id to it } ?: state.value.undo }
        }

        fun undoAll(id: String) {
            val receipt =
                state.value.undo
                    ?.takeIf { it.first == id }
                    ?.second ?: return
            submit { owner -> undo.execute(owner, receipt).map { null } }
        }

        fun shiftRemaining(
            id: String,
            preview: RoutineShiftPreview,
        ) = submit { owner -> shift.execute(owner, id, zone, preview).map { state.value.undo } }

        private fun submit(write: suspend (UserId) -> AppResult<Pair<String, String>?>) {
            val owner = state.value.owner ?: return
            if (state.value.busy) return
            mutable.update { it.copy(busy = true, failed = false) }
            viewModelScope.launch {
                val result = write(owner)
                mutable.update {
                    if (it.owner != owner) {
                        it
                    } else {
                        when (result) {
                            is AppResult.Failure -> it.copy(busy = false, failed = true)
                            is AppResult.Success -> it.copy(busy = false, undo = result.value)
                        }
                    }
                }
            }
        }
    }
