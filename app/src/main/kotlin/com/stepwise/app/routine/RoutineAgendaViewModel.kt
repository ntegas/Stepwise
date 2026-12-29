package com.stepwise.app.routine

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.app.composition.ExecutableTitles
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.CompleteCompositionDayUseCase
import com.stepwise.domain.usecase.CompletionTarget
import com.stepwise.domain.usecase.GetRoutineDaysUseCase
import com.stepwise.domain.usecase.ManageRoutineScheduleUseCase
import com.stepwise.domain.usecase.MarkRoutineChildCommand
import com.stepwise.domain.usecase.MarkRoutineChildUseCase
import com.stepwise.domain.usecase.RoutineDay
import com.stepwise.domain.usecase.RoutineDayRelocation
import com.stepwise.domain.usecase.RoutineShiftPreview
import com.stepwise.domain.usecase.ShiftRoutineScheduleUseCase
import com.stepwise.domain.usecase.UndoCompositionCompletionUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import javax.inject.Inject

// Measured on RoutineCalendarLoadBenchmarkTest (data module): a month view with 5 routines x 3
// steps took ~550ms loaded one date at a time, ~300ms bounded at this width - real devices with
// more routines would be worse, not better, so refresh() below loads dates concurrently instead
// of the former `for (date in dates)` loop.
private const val MAX_CONCURRENT_DATE_LOADS = 4

internal data class RoutineAgendaState(
    val owner: UserId? = null,
    val days: Map<LocalDate, List<RoutineDay>> = emptyMap(),
    val titles: Map<CompletionTarget, String> = emptyMap(),
    val busy: Boolean = false,
    val failed: Boolean = false,
    val failedTarget: CompletionTarget? = null,
    val readFailed: Boolean = false,
    val undo: Pair<String, String>? = null,
    // FB-W08/W09 user-flow review (MEDIUM): [failed] above is shared across every action on every
    // routine for the day, and a shift only ever changes a *future* day - a user who shifts
    // Morning Routine saw no change on Today either way, success or failure, and on failure
    // couldn't tell which of possibly several routines on screen it was that failed. Scoped to the
    // one routine the shift targeted, so [RoutineShiftButton] can show its own result instead.
    val shiftResult: Pair<String, Boolean>? = null,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
@Suppress("LongParameterList", "TooManyFunctions") // Shared Today and Plan commands go through this state holder.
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
        private val schedule: ManageRoutineScheduleUseCase,
        private val executableTitles: ExecutableTitles,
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
            val results = loadDates(owner, dates)
            val days = mutableMapOf<LocalDate, List<RoutineDay>>()
            var failed = false
            for ((date, result) in results) {
                when (result) {
                    is AppResult.Failure -> failed = true
                    is AppResult.Success -> days[date] = result.value
                }
            }
            // One title lookup per target across the whole range, not one per date - the same
            // routine children recur on most dates, so the former per-date readTitles() call
            // re-read the same titles once per date instead of once per range.
            val titles = readTitles(owner, days.values.flatten())
            mutable.update { it.copy(days = days, titles = titles, readFailed = failed) }
        }

        private suspend fun loadDates(
            owner: UserId,
            dates: Set<LocalDate>,
        ): List<Pair<LocalDate, AppResult<List<RoutineDay>>>> =
            coroutineScope {
                val semaphore = Semaphore(MAX_CONCURRENT_DATE_LOADS)
                dates
                    .map { date ->
                        async { date to semaphore.withPermit { routines.execute(owner, date, zone) } }
                    }.awaitAll()
            }

        private suspend fun readTitles(
            owner: UserId,
            rows: List<RoutineDay>,
        ): Map<CompletionTarget, String> {
            val targets = rows.flatMap { row -> row.children.map { it.child.target } }.distinct()
            val titles = mutableMapOf<CompletionTarget, String>()
            for (target in targets) {
                executableTitles.title(owner, target.sourceType, target.sourceId)?.let { titles[target] = it }
            }
            return titles
        }

        fun mark(
            id: String,
            date: LocalDate,
            target: CompletionTarget,
            status: ExecutionStatus,
        ) = submit(target) { owner ->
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

        fun archive(id: String) =
            submit { owner ->
                schedule.archive(owner, id, true, zone).map { null }
            }

        suspend fun replacementOptions(date: LocalDate): List<RoutineDay> {
            val owner = state.value.owner ?: return emptyList()
            val result = routines.execute(owner, date, zone) as? AppResult.Success
            return result?.value.orEmpty().filter { it.canRelocate }
        }

        suspend fun move(relocations: List<RoutineDayRelocation>): Boolean {
            val owner = state.value.owner
            if (owner == null || state.value.busy) return false
            mutable.update { it.copy(busy = true) }
            return try {
                schedule.move(owner, relocations, zone) is AppResult.Success
            } finally {
                mutable.update { if (it.owner == owner) it.copy(busy = false) else it }
            }
        }

        fun shiftRemaining(
            id: String,
            preview: RoutineShiftPreview,
            includeToday: Boolean = false,
        ) {
            val owner = state.value.owner ?: return
            if (state.value.busy) return
            mutable.update { it.copy(busy = true, shiftResult = null) }
            viewModelScope.launch {
                val result =
                    if (includeToday) {
                        schedule.shiftFromToday(
                            owner,
                            id,
                            zone,
                            preview,
                        )
                    } else {
                        shift.execute(owner, id, zone, preview)
                    }
                val success = result is AppResult.Success
                mutable.update {
                    if (it.owner != owner) it else it.copy(busy = false, shiftResult = id to success)
                }
            }
        }

        fun dismissShiftResult() {
            mutable.update { it.copy(shiftResult = null) }
        }

        private fun submit(
            target: CompletionTarget? = null,
            write: suspend (UserId) -> AppResult<Pair<String, String>?>,
        ) {
            val owner = state.value.owner ?: return
            if (state.value.busy) return
            mutable.update { it.copy(busy = true, failed = false, failedTarget = null) }
            viewModelScope.launch {
                val result = write(owner)
                mutable.update {
                    if (it.owner != owner) {
                        it
                    } else {
                        when (result) {
                            is AppResult.Failure ->
                                it.copy(busy = false, failed = target == null, failedTarget = target)
                            is AppResult.Success -> it.copy(busy = false, undo = result.value)
                        }
                    }
                }
            }
        }
    }
