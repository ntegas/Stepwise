package com.stepwise.feature.plan

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.model.PlanAgenda
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.TodayItem
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.CompleteOccurrenceUseCase
import com.stepwise.domain.usecase.CompletionTarget
import com.stepwise.domain.usecase.CycleAgendaMarkUseCase
import com.stepwise.domain.usecase.EditTaskUseCase
import com.stepwise.domain.usecase.GetPlanRangeUseCase
import com.stepwise.domain.usecase.SetTaskStepCheckedUseCase
import com.stepwise.domain.usecase.ShiftFutureOccurrencesUseCase
import com.stepwise.domain.usecase.canCheckInline
import com.stepwise.domain.usecase.rescheduleAgendaItem
import com.stepwise.domain.usecase.stableKey
import com.stepwise.domain.usecase.toCompletionTarget
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChangedBy
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import javax.inject.Inject

private const val SELECTED_DATE = "plan.selectedDate"
private const val SELECTED_PERIOD = "plan.selectedPeriod"

/**
 * [GetPlanRangeUseCase] observes the calendar interval selected in [PlanWindow].
 * Reschedule uses [EditTaskUseCase] to move a checklist's schedule while preserving its execution.
 * Other rows keep using [CompleteOccurrenceUseCase]. [toCompletionTarget] is the exact same mapping
 * `:feature:today`'s Quick Done already uses, shared from `:domain` rather than re-derived here,
 * so the two screens can never disagree about which occurrence a [TodayItem] row actually
 * represents.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
@Suppress("TooManyFunctions") // One handler per screen action (navigation/reschedule/undo), plus load/update plumbing.
class PlanViewModel
    @Inject
    @Suppress("LongParameterList") // One Use Case per reschedule scope, Hilt-injected individually.
    constructor(
        private val authRepository: AuthRepository,
        private val getPlanRangeUseCase: GetPlanRangeUseCase,
        private val completeOccurrenceUseCase: CompleteOccurrenceUseCase,
        private val clock: Clock,
        private val editTaskUseCase: EditTaskUseCase,
        private val shiftFutureOccurrencesUseCase: ShiftFutureOccurrencesUseCase,
        private val cycleAgendaMarkUseCase: CycleAgendaMarkUseCase,
        private val setTaskStepCheckedUseCase: SetTaskStepCheckedUseCase,
        private val savedStateHandle: SavedStateHandle,
    ) : ViewModel() {
        private val window = MutableStateFlow(savedStateHandle.restoredWindow() ?: PlanWindow(today))
        private var currentUserId: UserId? = null

        private val _state = MutableStateFlow<PlanUiState>(PlanUiState.Loading)
        val state: StateFlow<PlanUiState> = _state.asStateFlow()

        private val _events = MutableSharedFlow<PlanEvent>(extraBufferCapacity = 1)
        val events: SharedFlow<PlanEvent> = _events.asSharedFlow()

        private val _pendingItemKeys = MutableStateFlow<Set<String>>(emptySet())
        val pendingItemKeys: StateFlow<Set<String>> = _pendingItemKeys.asStateFlow()

        private val today: LocalDate get() = clock.todayIn(TimeZone.currentSystemDefault())

        init {
            viewModelScope.launch {
                authRepository
                    .observeUserId()
                    .flatMapLatest { userId ->
                        currentUserId = userId
                        window.distinctUntilChangedBy { it.range }.flatMapLatest { selection ->
                            if (userId == null) {
                                flowOf<AppResult<PlanAgenda>?>(null)
                            } else {
                                getPlanRangeUseCase.execute(userId, selection.range)
                            }
                        }
                    }.collect { result -> applyLoaded(result) }
            }
        }

        private fun applyLoaded(result: AppResult<PlanAgenda>?) {
            val selection = window.value
            if (result is AppResult.Success && result.value.range != selection.range) return
            _state.value =
                when (result) {
                    null -> PlanUiState.SignedOut
                    is AppResult.Failure -> PlanUiState.Error
                    is AppResult.Success -> {
                        val current = _state.value
                        if (current is PlanUiState.Content) {
                            current.copy(agenda = result.value, today = today, window = selection)
                        } else {
                            PlanUiState.Content(agenda = result.value, today = today, window = selection)
                        }
                    }
                }
        }

        fun selectWindow(selection: PlanWindow) {
            savedStateHandle[SELECTED_DATE] = selection.date.toString()
            savedStateHandle[SELECTED_PERIOD] = selection.period.name
            window.value = selection
            updateContent { current ->
                if (current.agenda.range == selection.range) current.copy(window = selection) else current
            }
        }

        fun onPreviousWeek() {
            selectWindow(window.value.shift(-1))
        }

        fun onNextWeek(onlyIfFresh: Boolean = false) {
            // Weekly Review can re-enter composition after editing a task or process restoration.
            if (onlyIfFresh && savedStateHandle.contains(SELECTED_DATE)) return
            selectWindow(window.value.shift(1))
        }

        fun onJumpToToday() {
            selectWindow(window.value.copy(date = today))
        }

        /**
         * Plan §3's own widget deep link ("open this day in the app") - the same one-liner shape
         * as [onJumpToToday], just for an arbitrary [date] instead of always today's.
         */
        fun onJumpToDate(date: LocalDate) {
            selectWindow(window.value.copy(date = date))
        }

        fun onRescheduleClicked(item: TodayItem) {
            if (item.hasChecklist && item.recurrenceRuleId != null) return
            updateContent {
                it.copy(
                    rescheduleTarget =
                        PlanRescheduleTarget(
                            title = item.title,
                            completionTarget = item.toCompletionTarget(),
                            isRecurring = item.recurrenceRuleId != null,
                            checklistTaskId = if (item.hasChecklist) TaskId(item.sourceId) else null,
                        ),
                )
            }
        }

        fun onRescheduleDialogDismissed() {
            updateContent { it.copy(rescheduleTarget = null) }
        }

        fun onRescheduleDateSelected(
            newDate: LocalDate,
            scope: RescheduleScope,
        ) {
            val content = _state.value as? PlanUiState.Content ?: return
            val target = content.rescheduleTarget ?: return
            updateContent { it.copy(rescheduleTarget = null) }
            viewModelScope.launch {
                val userId = currentUserId
                if (userId == null) {
                    _events.emit(PlanEvent.RescheduleFailed)
                    return@launch
                }
                val result: AppResult<Unit> =
                    when (scope) {
                        RescheduleScope.ONLY_THIS ->
                            completeOccurrenceUseCase.rescheduleAgendaItem(
                                editTaskUseCase,
                                userId,
                                target.completionTarget,
                                target.checklistTaskId,
                                newDate,
                            )
                        RescheduleScope.THIS_AND_FUTURE -> {
                            val ruleId = (target.completionTarget as? CompletionTarget.Recurring)?.recurrenceRuleId
                            if (ruleId == null) {
                                _events.emit(PlanEvent.RescheduleFailed)
                                return@launch
                            }
                            shiftFutureOccurrencesUseCase.execute(
                                userId,
                                ruleId,
                                target.completionTarget.date,
                                newDate,
                            )
                        }
                    }
                if (result is AppResult.Failure) {
                    _events.emit(PlanEvent.RescheduleFailed)
                }
            }
        }

        fun onChecklistMark(
            item: TodayItem,
            stepId: String,
            checked: Boolean,
        ) {
            if (!item.canCheckInline(today)) return
            submit(item, PlanEvent.CompletionFailed) { userId ->
                setTaskStepCheckedUseCase.execute(
                    userId,
                    TaskId(item.sourceId),
                    stepId,
                    checked,
                    TimeZone.currentSystemDefault(),
                    item.occurrenceDate,
                )
            }
        }

        fun onCycleMark(item: TodayItem) {
            submit(item, PlanEvent.CompletionFailed) { userId ->
                cycleAgendaMarkUseCase.execute(userId, item)
            }
        }

        private fun submit(
            item: TodayItem,
            failure: PlanEvent,
            run: suspend (UserId) -> AppResult<*>,
        ) {
            val userId = currentUserId ?: return
            val key = item.stableKey()
            if (key in _pendingItemKeys.value) return
            _pendingItemKeys.value = _pendingItemKeys.value + key
            viewModelScope.launch {
                try {
                    if (run(userId) is AppResult.Failure) {
                        _events.emit(failure)
                    }
                } finally {
                    _pendingItemKeys.value = _pendingItemKeys.value - key
                }
            }
        }

        private fun updateContent(transform: (PlanUiState.Content) -> PlanUiState.Content) {
            val current = _state.value
            if (current is PlanUiState.Content) {
                _state.value = transform(current)
            }
        }
    }

private fun SavedStateHandle.restoredWindow(): PlanWindow? {
    val date = get<String>(SELECTED_DATE)
    val period = get<String>(SELECTED_PERIOD)
    if (date == null || period == null) return null
    return PlanWindow(LocalDate.parse(date), PlanPeriod.valueOf(period))
}
