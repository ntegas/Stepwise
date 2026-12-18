package com.stepwise.feature.activities

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.model.ActiveTimer
import com.stepwise.core.model.Activity
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalActivityLink
import com.stepwise.core.model.GoalActivityLinkId
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.Metric
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.ProgressSourceKind
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SessionIdentity
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.CancelTimerUseCase
import com.stepwise.domain.usecase.CompleteOccurrenceCommand
import com.stepwise.domain.usecase.CompleteOccurrenceUseCase
import com.stepwise.domain.usecase.CompletionTarget
import com.stepwise.domain.usecase.DeleteSessionUseCase
import com.stepwise.domain.usecase.EditActivityCommand
import com.stepwise.domain.usecase.EditActivityUseCase
import com.stepwise.domain.usecase.EditSessionCommand
import com.stepwise.domain.usecase.EditSessionUseCase
import com.stepwise.domain.usecase.GetActiveTimerUseCase
import com.stepwise.domain.usecase.GetGoalLinksForSourceUseCase
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetMetricsUseCase
import com.stepwise.domain.usecase.GetSessionHistoryUseCase
import com.stepwise.domain.usecase.GetSessionMetricValuesUseCase
import com.stepwise.domain.usecase.LinkActivityToGoalCommand
import com.stepwise.domain.usecase.LinkActivityToGoalUseCase
import com.stepwise.domain.usecase.ObserveActivityUseCase
import com.stepwise.domain.usecase.PauseTimerUseCase
import com.stepwise.domain.usecase.ResumeTimerUseCase
import com.stepwise.domain.usecase.StartTimerUseCase
import com.stepwise.domain.usecase.StopTimerCommand
import com.stepwise.domain.usecase.StopTimerUseCase
import com.stepwise.domain.usecase.UnlinkActivityFromGoalUseCase
import com.stepwise.domain.usecase.hasPlannedDurationOnly
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import javax.inject.Inject

private const val KEY_ACTIVITY_ID = "activityId"
private const val DURATION_METRIC_KEY = "duration_minutes"
const val ARG_TRACK_ROUTINE_TIME = "trackRoutineTime"

/**
 * Activity Detail (`/ROADMAP.md` DEV-018) - metadata, archive toggle, linked Goals
 * ([GetGoalLinksForSourceUseCase]), Session history ([GetSessionHistoryUseCase]), and the
 * dialogs: link-to-goal, unlink-confirm, manual entry, edit-session, delete-session-confirm.
 * Every write this screen makes goes through a canonical Use Case - manual entry and Session
 * correction both only ever call [CompleteOccurrenceUseCase]/[EditSessionUseCase]
 * (`/ROADMAP.md`'s "только через canonical use cases" rule) - the exact same engines Today/Plan
 * already use, so a manually-logged or later-corrected Session can never disagree with one
 * logged any other way.
 */
@Suppress("TooManyFunctions") // One handler per dialog field/lifecycle action - ActivityDetailScreen's genuine surface.
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ActivityDetailViewModel
    @Inject
    @Suppress("LongParameterList") // One repository/Use Case per thing this screen loads, acts on, or saves to.
    constructor(
        private val savedStateHandle: SavedStateHandle,
        private val authRepository: AuthRepository,
        private val observeActivityUseCase: ObserveActivityUseCase,
        private val getGoalLinksForSourceUseCase: GetGoalLinksForSourceUseCase,
        private val getGoalsUseCase: GetGoalsUseCase,
        private val getMetricsUseCase: GetMetricsUseCase,
        private val getSessionHistoryUseCase: GetSessionHistoryUseCase,
        private val getSessionMetricValuesUseCase: GetSessionMetricValuesUseCase,
        private val editActivityUseCase: EditActivityUseCase,
        private val linkActivityToGoalUseCase: LinkActivityToGoalUseCase,
        private val unlinkActivityFromGoalUseCase: UnlinkActivityFromGoalUseCase,
        private val completeOccurrenceUseCase: CompleteOccurrenceUseCase,
        private val editSessionUseCase: EditSessionUseCase,
        private val deleteSessionUseCase: DeleteSessionUseCase,
        private val getActiveTimerUseCase: GetActiveTimerUseCase,
        private val startTimerUseCase: StartTimerUseCase,
        private val pauseTimerUseCase: PauseTimerUseCase,
        private val resumeTimerUseCase: ResumeTimerUseCase,
        private val stopTimerUseCase: StopTimerUseCase,
        private val cancelTimerUseCase: CancelTimerUseCase,
        private val clock: Clock,
    ) : ViewModel() {
        private val activityId: ActivityId = ActivityId(checkNotNull(savedStateHandle.get<String>(KEY_ACTIVITY_ID)))
        private val trackRoutineTime = savedStateHandle.get<Boolean>(ARG_TRACK_ROUTINE_TIME) == true

        private val _state = MutableStateFlow<ActivityDetailUiState>(ActivityDetailUiState.Loading)
        val state: StateFlow<ActivityDetailUiState> = _state.asStateFlow()

        private val _events = MutableSharedFlow<DetailActionEvent>(extraBufferCapacity = 1)
        val events: SharedFlow<DetailActionEvent> = _events.asSharedFlow()

        private var currentUserId: UserId? = null

        init {
            viewModelScope.launch {
                authRepository
                    .observeUserId()
                    .flatMapLatest { userId ->
                        currentUserId = userId
                        if (userId == null) {
                            flowOf(null)
                        } else {
                            loadedFlow(userId)
                        }
                    }.collect { loaded -> applyLoaded(loaded) }
            }
        }

        private fun loadedFlow(userId: UserId) =
            combine(
                observeActivityUseCase.execute(userId, activityId),
                getGoalLinksForSourceUseCase.execute(userId, ProgressSourceKind.ACTIVITY, activityId.value),
                getGoalsUseCase.execute(userId),
                getMetricsUseCase.execute(),
                getSessionHistoryUseCase.execute(userId, ExecutableKind.ACTIVITY, activityId.value),
            ) { activity, links, goals, metrics, sessions ->
                ActivityDetailLoaded(activity, links, goals, metrics, sessions)
            }.combine(getActiveTimerUseCase.execute(userId, activityId)) { loaded, activeTimer ->
                loaded.copy(activeTimer = activeTimer)
            }

        private fun applyLoaded(loaded: ActivityDetailLoaded?) {
            _state.value =
                if (loaded == null) ActivityDetailUiState.NotFound else activityDetailStateFrom(_state.value, loaded)
            val content = _state.value as? ActivityDetailUiState.Content ?: return
            _state.value =
                content.copy(
                    summary = content.sessions.practiceSummary(today()),
                    trackRoutineTime = trackRoutineTime,
                    hasRoutineSessionToday =
                        trackRoutineTime && content.sessions.any { it.id == routineSessionId(today()) },
                )
            savedStateHandle.takeSessionToEdit(content.sessions, currentUserId)?.let(::onEditSessionClicked)
        }

        private fun today() = clock.todayIn(TimeZone.currentSystemDefault())

        fun toggleArchived() {
            val content = _state.value as? ActivityDetailUiState.Content ?: return
            viewModelScope.launch {
                val userId = currentUserId ?: return@launch
                val command =
                    EditActivityCommand(userId = userId, activityId = activityId, archived = !content.activity.archived)
                if (editActivityUseCase.execute(command) is AppResult.Failure) {
                    _events.emit(DetailActionEvent.ActionFailed)
                }
            }
        }

        fun onLinkGoalClicked() {
            updateContent { it.copy(linkGoalDialogVisible = true, linkGoalDialog = LinkGoalDialogState()) }
        }

        fun onLinkGoalDialogDismissed() {
            updateContent { it.copy(linkGoalDialogVisible = false) }
        }

        fun onLinkGoalSelected(goalId: GoalId) {
            updateContent {
                it.copy(linkGoalDialog = it.linkGoalDialog.copy(selectedGoalId = goalId, hasError = false))
            }
        }

        fun onLinkMetricSelected(metricId: MetricId) {
            updateContent {
                it.copy(linkGoalDialog = it.linkGoalDialog.copy(selectedMetricId = metricId, hasError = false))
            }
        }

        fun onConfirmLinkGoal() {
            val content = _state.value as? ActivityDetailUiState.Content ?: return
            val goalId = content.linkGoalDialog.selectedGoalId
            val metricId = content.linkGoalDialog.selectedMetricId
            if (goalId == null || metricId == null) return
            updateContent { it.copy(linkGoalDialog = it.linkGoalDialog.copy(isSubmitting = true, hasError = false)) }
            viewModelScope.launch {
                val userId = currentUserId ?: return@launch
                val command =
                    LinkActivityToGoalCommand(
                        userId = userId,
                        sourceType = ProgressSourceKind.ACTIVITY,
                        sourceId = activityId.value,
                        goalId = goalId,
                        metricId = metricId,
                    )
                when (linkActivityToGoalUseCase.execute(command)) {
                    is AppResult.Success -> updateContent { it.copy(linkGoalDialogVisible = false) }
                    is AppResult.Failure ->
                        updateContent {
                            it.copy(linkGoalDialog = it.linkGoalDialog.copy(isSubmitting = false, hasError = true))
                        }
                }
            }
        }

        /** Opens a confirmation, rather than unlinking immediately on tap (DEV-018 review, HIGH). */
        fun onUnlinkClicked(linkId: GoalActivityLinkId) {
            updateContent { it.copy(unlinkConfirmLinkId = linkId) }
        }

        fun onUnlinkDialogDismissed() {
            updateContent { it.copy(unlinkConfirmLinkId = null) }
        }

        fun onConfirmUnlink() {
            val content = _state.value as? ActivityDetailUiState.Content ?: return
            val linkId = content.unlinkConfirmLinkId ?: return
            updateContent { it.copy(unlinkConfirmLinkId = null) }
            viewModelScope.launch {
                val userId = currentUserId ?: return@launch
                if (unlinkActivityFromGoalUseCase.execute(userId, linkId) is AppResult.Failure) {
                    _events.emit(DetailActionEvent.ActionFailed)
                }
            }
        }

        fun onLogSessionClicked() {
            val content = _state.value as? ActivityDetailUiState.Content ?: return
            val routineDuration = durationMetricIdFor(content).takeIf { trackRoutineTime }
            val metrics =
                if (trackRoutineTime) {
                    listOfNotNull(
                        routineDuration,
                    )
                } else {
                    content.goalLinks.map { it.metricId }
                }
            val metricInputs =
                metrics.distinct().map { metricId ->
                    val metric = content.metrics.firstOrNull { it.id == metricId }
                    val label = metric?.displayLabel() ?: metricId.value
                    MetricInputState(metricId = metricId, label = label, routineDuration = metricId == routineDuration)
                }
            updateContent {
                it.copy(
                    manualEntryDialogVisible = true,
                    manualEntryDialog =
                        ManualEntryDialogState(
                            date = today().toString(),
                            metricInputs = metricInputs,
                            routineTimeOnly = trackRoutineTime,
                        ),
                )
            }
        }

        fun onManualEntryDialogDismissed() {
            updateContent { it.copy(manualEntryDialogVisible = false) }
        }

        fun onManualEntryDateChanged(value: String) {
            updateManualEntry { it.copy(date = value, hasError = false) }
        }

        fun onManualEntryStatusSelected(status: ExecutionStatus) {
            updateManualEntry { it.copy(status = status, hasError = false) }
        }

        fun onManualEntryMetricValueChanged(
            metricId: MetricId,
            value: String,
        ) {
            updateManualEntry { dialog ->
                dialog.copy(
                    metricInputs =
                        dialog.metricInputs.map { input ->
                            if (input.metricId == metricId) input.copy(value = value, error = false) else input
                        },
                    hasError = false,
                )
            }
        }

        fun onConfirmManualEntry() {
            val content = _state.value as? ActivityDetailUiState.Content
            val dialog = content?.manualEntryDialog
            if (content == null || dialog == null || dialog.isSubmitting) return
            val result = validateManualEntry(dialog)
            val validated = result.validated
            if (validated == null) {
                updateManualEntry {
                    it.copy(
                        hasError = result.dateInvalid,
                        metricInputs =
                            it.metricInputs.map { input ->
                                input.copy(error = input.metricId in result.invalidMetricIds)
                            },
                    )
                }
                return
            }
            updateManualEntry { it.copy(isSubmitting = true, hasError = false) }
            viewModelScope.launch {
                val userId = currentUserId ?: return@launch
                when (saveManualEntry(userId, dialog, validated)) {
                    is AppResult.Success -> updateContent { it.copy(manualEntryDialogVisible = false) }
                    is AppResult.Failure -> updateManualEntry { it.copy(isSubmitting = false, hasError = true) }
                }
            }
        }

        private suspend fun saveManualEntry(
            userId: UserId,
            dialog: ManualEntryDialogState,
            validated: ValidatedManualEntry,
        ): AppResult<Session> {
            if (dialog.routineTimeOnly) {
                val sessionId = routineSessionId(validated.date)
                val current = _state.value as? ActivityDetailUiState.Content
                val existing = current?.sessions?.firstOrNull { it.id == sessionId && it.userId == userId }
                if (existing != null) return updateManualRoutineDuration(userId, existing, validated)
            }
            return completeOccurrenceUseCase.execute(
                CompleteOccurrenceCommand(
                    userId = userId,
                    target = CompletionTarget.OneOff(ExecutableKind.ACTIVITY, activityId.value, validated.date),
                    status = dialog.status,
                    metricValues = validated.metricValues,
                ),
            )
        }

        private suspend fun updateManualRoutineDuration(
            userId: UserId,
            session: Session,
            validated: ValidatedManualEntry,
        ): AppResult<Session> {
            if (session.status == ExecutionStatus.IN_PROGRESS) {
                return AppResult.Failure(AppError.Domain("Finish the active timer before entering time"))
            }
            val duration = validated.metricValues.single()
            return getSessionMetricValuesUseCase.execute(userId, session.id).andThen { existing ->
                val plannedDuration =
                    existing
                        .firstOrNull { it.metricId == duration.metricId && !it.sync.isDeleted }
                        ?.plannedValue
                editSessionUseCase.execute(
                    EditSessionCommand(
                        userId = userId,
                        sessionId = session.id,
                        metricValues =
                            listOf(
                                duration.copy(
                                    plannedValue =
                                        plannedDuration.takeUnless {
                                            duration.actualValue ==
                                                0.0
                                        },
                                ),
                            ),
                    ),
                )
            }
        }

        private fun routineSessionId(date: kotlinx.datetime.LocalDate) =
            SessionIdentity.deterministicId(ExecutableKind.ACTIVITY, activityId.value, date)

        fun onEditSessionClicked(sessionId: SessionId) {
            updateContent { it.copy(editSessionDialog = EditSessionDialogState(sessionId = sessionId)) }
            viewModelScope.launch {
                val userId = currentUserId ?: return@launch
                val content = _state.value as? ActivityDetailUiState.Content ?: return@launch
                when (val result = getSessionMetricValuesUseCase.execute(userId, sessionId)) {
                    is AppResult.Success -> {
                        val inputs =
                            result.value.map { metricValue ->
                                val metric = content.metrics.firstOrNull { it.id == metricValue.metricId }
                                val duration = metric?.key == DURATION_METRIC_KEY
                                val plannedOnly = duration && metricValue.hasPlannedDurationOnly(metricValue.metricId)
                                MetricInputState(
                                    metricId = metricValue.metricId,
                                    label = metric?.displayLabel() ?: metricValue.metricId.value,
                                    plannedValue = metricValue.plannedValue,
                                    value = if (plannedOnly) "" else metricValue.actualValue.toString(),
                                    routineDuration = plannedOnly || (duration && trackRoutineTime),
                                    plannedDurationOnly = plannedOnly,
                                )
                            }
                        updateEditSession {
                            if (it.sessionId == sessionId) it.copy(metricInputs = inputs, isLoading = false) else it
                        }
                    }
                    is AppResult.Failure ->
                        updateEditSession {
                            if (it.sessionId == sessionId) it.copy(isLoading = false, hasError = true) else it
                        }
                }
            }
        }

        fun onEditSessionDialogDismissed() {
            updateContent { it.copy(editSessionDialog = null) }
        }

        fun onEditSessionMetricValueChanged(
            metricId: MetricId,
            value: String,
        ) {
            updateEditSession { dialog ->
                dialog.copy(
                    metricInputs =
                        dialog.metricInputs.map { input ->
                            if (input.metricId == metricId) input.copy(value = value, error = false) else input
                        },
                    hasError = false,
                )
            }
        }

        fun onConfirmEditSession() {
            val dialog = (_state.value as? ActivityDetailUiState.Content)?.editSessionDialog ?: return
            val result = validateMetricInputs(dialog.metricInputs)
            if (result.invalidMetricIds.isNotEmpty()) {
                updateEditSession { dialogState ->
                    dialogState.copy(
                        metricInputs =
                            dialogState.metricInputs.map { input ->
                                input.copy(error = input.metricId in result.invalidMetricIds)
                            },
                    )
                }
                return
            }
            updateEditSession { it.copy(isSubmitting = true, hasError = false) }
            viewModelScope.launch {
                val userId = currentUserId ?: return@launch
                val command =
                    EditSessionCommand(
                        userId = userId,
                        sessionId = dialog.sessionId,
                        metricValues = result.metricValues,
                    )
                when (editSessionUseCase.execute(command)) {
                    is AppResult.Success -> updateContent { it.copy(editSessionDialog = null) }
                    is AppResult.Failure -> updateEditSession { it.copy(isSubmitting = false, hasError = true) }
                }
            }
        }

        fun onDeleteSessionClicked(sessionId: SessionId) {
            updateContent { it.copy(deleteConfirmSessionId = sessionId) }
        }

        fun onDeleteSessionDialogDismissed() {
            updateContent { it.copy(deleteConfirmSessionId = null) }
        }

        fun onConfirmDeleteSession() {
            val content = _state.value as? ActivityDetailUiState.Content ?: return
            val sessionId = content.deleteConfirmSessionId ?: return
            updateContent { it.copy(deleteConfirmSessionId = null) }
            viewModelScope.launch {
                val userId = currentUserId ?: return@launch
                if (deleteSessionUseCase.execute(userId, sessionId) is AppResult.Failure) {
                    _events.emit(DetailActionEvent.ActionFailed)
                }
            }
        }

        fun onTimerAction(action: TimerAction) {
            when (action) {
                TimerAction.Start -> startTimer()
                // Both freeze elapsed time via the same PauseTimerUseCase call (ADR-018) - once
                // paused, Save/Resume/Cancel are offered identically regardless of which button
                // got there (DEV-026 review, design + user-flow reviewers), so there is no longer
                // a distinct "Stop" behavior to keep separate from Pause.
                TimerAction.Pause, TimerAction.Stop -> pauseTimer()
                TimerAction.Resume -> resumeTimer()
                TimerAction.Save -> onSaveRequested()
                TimerAction.Cancel -> updateContent { it.copy(timerCancelConfirmVisible = true) }
            }
        }

        fun onCancelTimerDialogDismissed() {
            updateContent { it.copy(timerCancelConfirmVisible = false) }
        }

        fun onConfirmCancelTimer() {
            updateContent { it.copy(timerCancelConfirmVisible = false) }
            cancelTimer()
        }

        /**
         * Save silently discards the elapsed time (no `StopTimerCommand.durationMetricId` entry
         * gets written) whenever no linked Goal metric is `duration_minutes`
         * ([durationMetricIdFor]) - DEV-026 review (user-flow reviewer, CRITICAL; design
         * reviewer, HIGH): the first draft went straight to [saveTimer] in that case, so a user
         * could run a Timer for real elapsed time and tap Save believing it was logged, only for
         * nothing to actually be recorded, with no warning either way. Routed through the same
         * [ActivityDetailUiState.Content.timerSaveWarningVisible] confirm-dialog pattern
         * [TimerAction.Cancel] already uses, rather than silently proceeding.
         */
        private fun onSaveRequested() {
            val content = _state.value as? ActivityDetailUiState.Content ?: return
            if (durationMetricIdFor(content) == null) {
                updateContent { it.copy(timerSaveWarningVisible = true) }
            } else {
                saveTimer()
            }
        }

        fun onSaveTimerWarningDismissed() {
            updateContent { it.copy(timerSaveWarningVisible = false) }
        }

        fun onConfirmSaveTimerWarning() {
            updateContent { it.copy(timerSaveWarningVisible = false) }
            saveTimer()
        }

        private fun startTimer() {
            updateContent { it.copy(timerError = false) }
            viewModelScope.launch {
                val userId = currentUserId ?: return@launch
                val result = startTimerUseCase.execute(userId, activityId, TimeZone.currentSystemDefault())
                if (result is AppResult.Failure) updateContent { it.copy(timerError = true) }
            }
        }

        private fun pauseTimer() {
            val sessionId = activeTimerSessionId() ?: return
            updateContent { it.copy(timerError = false) }
            viewModelScope.launch {
                val userId = currentUserId ?: return@launch
                if (pauseTimerUseCase.execute(userId, sessionId) is AppResult.Failure) {
                    updateContent { it.copy(timerError = true) }
                }
            }
        }

        private fun resumeTimer() {
            val sessionId = activeTimerSessionId() ?: return
            updateContent { it.copy(timerError = false) }
            viewModelScope.launch {
                val userId = currentUserId ?: return@launch
                if (resumeTimerUseCase.execute(userId, sessionId) is AppResult.Failure) {
                    updateContent { it.copy(timerError = true) }
                }
            }
        }

        private fun saveTimer() {
            val content = _state.value as? ActivityDetailUiState.Content ?: return
            val sessionId = content.activeTimer?.sessionId ?: return
            updateContent { it.copy(timerSubmitting = true, timerError = false) }
            viewModelScope.launch {
                val userId = currentUserId ?: return@launch
                val command =
                    StopTimerCommand(
                        userId = userId,
                        sessionId = sessionId,
                        durationMetricId = durationMetricIdFor(content),
                    )
                when (stopTimerUseCase.execute(command)) {
                    is AppResult.Success -> updateContent { it.copy(timerSubmitting = false) }
                    is AppResult.Failure -> updateContent { it.copy(timerSubmitting = false, timerError = true) }
                }
            }
        }

        private fun cancelTimer() {
            val sessionId = activeTimerSessionId() ?: return
            updateContent { it.copy(timerSubmitting = true, timerError = false) }
            viewModelScope.launch {
                val userId = currentUserId ?: return@launch
                when (cancelTimerUseCase.execute(userId, sessionId)) {
                    is AppResult.Success -> updateContent { it.copy(timerSubmitting = false) }
                    is AppResult.Failure -> updateContent { it.copy(timerSubmitting = false, timerError = true) }
                }
            }
        }

        private fun activeTimerSessionId(): SessionId? =
            (_state.value as? ActivityDetailUiState.Content)?.activeTimer?.sessionId

        /**
         * A time-enabled routine step uses the catalog duration metric even without a goal.
         * The standalone Activity behavior still requires a linked duration metric for Timer Save.
         */
        private fun durationMetricIdFor(content: ActivityDetailUiState.Content): MetricId? {
            val linkedMetricIds = content.goalLinks.map { it.metricId }.toSet()
            return content.metrics
                .firstOrNull {
                    it.key == DURATION_METRIC_KEY && (trackRoutineTime || it.id in linkedMetricIds)
                }?.id
        }

        private fun updateManualEntry(transform: (ManualEntryDialogState) -> ManualEntryDialogState) {
            updateContent { content ->
                val dialog = content.manualEntryDialog ?: return@updateContent content
                content.copy(manualEntryDialog = transform(dialog))
            }
        }

        private fun updateEditSession(transform: (EditSessionDialogState) -> EditSessionDialogState) {
            updateContent { content ->
                val dialog = content.editSessionDialog ?: return@updateContent content
                content.copy(editSessionDialog = transform(dialog))
            }
        }

        private fun updateContent(transform: (ActivityDetailUiState.Content) -> ActivityDetailUiState.Content) {
            val current = _state.value
            if (current is ActivityDetailUiState.Content) {
                _state.value = transform(current)
            }
        }
    }

/**
 * Bundles [ActivityDetailViewModel]'s own `combine()` of five independent reactive sources into
 * one value, so [activityDetailStateFrom] takes `(current, loaded)` rather than six separate
 * parameters - DEV-018 review, architecture reviewer, MEDIUM: the first draft suppressed
 * detekt's `LongParameterList` on the mapper instead of bundling, even though every one of these
 * five results was already available as one object (the ViewModel's own private `Loaded` class)
 * at every call site; promoting that bundle out of `private` removes the suppression entirely
 * rather than justifying it. Defined here, not in `ActivityDetailStateMapper.kt`, so that file
 * keeps exactly one top-level class-like declaration and detekt's `MatchingDeclarationName`
 * doesn't force it to be renamed away from its own established naming convention.
 */
internal data class ActivityDetailLoaded(
    val activity: AppResult<Activity?>,
    val links: AppResult<List<GoalActivityLink>>,
    val goals: AppResult<List<Goal>>,
    val metrics: AppResult<List<Metric>>,
    val sessions: AppResult<List<Session>>,
    val activeTimer: ActiveTimer? = null,
)
