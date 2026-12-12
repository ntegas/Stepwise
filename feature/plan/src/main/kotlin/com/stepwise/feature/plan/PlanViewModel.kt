package com.stepwise.feature.plan

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.PlanAgenda
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.TodayItem
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.CompleteOccurrenceCommand
import com.stepwise.domain.usecase.CompleteOccurrenceUseCase
import com.stepwise.domain.usecase.EditTaskCommand
import com.stepwise.domain.usecase.EditTaskUseCase
import com.stepwise.domain.usecase.GetPlanRangeUseCase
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
class PlanViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
        private val getPlanRangeUseCase: GetPlanRangeUseCase,
        private val completeOccurrenceUseCase: CompleteOccurrenceUseCase,
        private val clock: Clock,
        private val editTaskUseCase: EditTaskUseCase,
    ) : ViewModel() {
        private val window = MutableStateFlow(PlanWindow(today))
        private var currentUserId: UserId? = null

        private val _state = MutableStateFlow<PlanUiState>(PlanUiState.Loading)
        val state: StateFlow<PlanUiState> = _state.asStateFlow()

        private val _events = MutableSharedFlow<PlanEvent>(extraBufferCapacity = 1)
        val events: SharedFlow<PlanEvent> = _events.asSharedFlow()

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
            window.value = selection
            updateContent { current ->
                if (current.agenda.range == selection.range) current.copy(window = selection) else current
            }
        }

        fun onPreviousWeek() {
            window.value = window.value.shift(-1)
        }

        fun onNextWeek() {
            window.value = window.value.shift(1)
        }

        fun onJumpToToday() {
            selectWindow(window.value.copy(date = today))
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

        fun onRescheduleDateSelected(newDate: LocalDate) {
            val content = _state.value as? PlanUiState.Content ?: return
            val target = content.rescheduleTarget ?: return
            updateContent { it.copy(rescheduleTarget = null) }
            viewModelScope.launch {
                val userId = currentUserId
                if (userId == null) {
                    _events.emit(PlanEvent.RescheduleFailed)
                    return@launch
                }
                val result = moveItem(userId, target, newDate)
                if (result is AppResult.Failure) {
                    _events.emit(PlanEvent.RescheduleFailed)
                }
            }
        }

        private suspend fun moveItem(
            userId: UserId,
            target: PlanRescheduleTarget,
            date: LocalDate,
        ): AppResult<Unit> {
            val taskId = target.checklistTaskId
            return if (taskId != null) {
                editTaskUseCase.execute(EditTaskCommand(userId, taskId, date = date)).map {}
            } else {
                val command =
                    CompleteOccurrenceCommand(
                        userId = userId,
                        target = target.completionTarget,
                        status = ExecutionStatus.RESCHEDULED,
                        rescheduledToDate = date,
                    )
                completeOccurrenceUseCase.execute(command).map {}
            }
        }

        private fun updateContent(transform: (PlanUiState.Content) -> PlanUiState.Content) {
            val current = _state.value
            if (current is PlanUiState.Content) {
                _state.value = transform(current)
            }
        }
    }
