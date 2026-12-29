package com.stepwise.feature.goals

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.calculation.PeriodRange
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.Milestone
import com.stepwise.core.model.MilestoneId
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.AddMilestoneCommand
import com.stepwise.domain.usecase.AddMilestoneUseCase
import com.stepwise.domain.usecase.DeleteMilestoneCommand
import com.stepwise.domain.usecase.DeleteMilestoneUseCase
import com.stepwise.domain.usecase.EditMilestoneCommand
import com.stepwise.domain.usecase.EditMilestoneUseCase
import com.stepwise.domain.usecase.GetGoalProgressUseCase
import com.stepwise.domain.usecase.GetGoalSourcesUseCase
import com.stepwise.domain.usecase.GetMilestonesUseCase
import com.stepwise.domain.usecase.GetProjectByIdUseCase
import com.stepwise.domain.usecase.ObserveGoalUseCase
import com.stepwise.domain.usecase.UpdateGoalStatusUseCase
import com.stepwise.domain.usecase.forecastFromProgress
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import javax.inject.Inject

private const val KEY_GOAL_ID = "goalId"

/**
 * Goal Detail (`/ROADMAP.md` DEV-016) — Goal metadata, lifecycle actions, and the Milestones
 * checklist. Uses [ObserveGoalUseCase] (a narrow, ownership-checked, PK-scoped Room query) rather
 * than filtering [com.stepwise.domain.usecase.GetGoalsUseCase]'s entire per-user list, fixed at
 * DEV-016 architecture review (MEDIUM) after the first draft did exactly that - the "one broad
 * query multiple screens over-recompose from" anti-pattern `/ARCHITECTURE.md` §22 names. Both
 * [ObserveGoalUseCase] and [GetMilestonesUseCase] verify ownership centrally (DEV-016 logic
 * review, HIGH), so this ViewModel no longer needs its own ad hoc check. (Goal, Milestones) ->
 * [GoalDetailUiState] mapping lives in [goalDetailStateFrom], extracted out of this class once it
 * crossed detekt's TooManyFunctions threshold.
 */
@Suppress("TooManyFunctions") // One handler per lifecycle action/milestone dialog field, plus load/mutation plumbing.
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class GoalDetailViewModel
    @Inject
    @Suppress("LongParameterList") // One repository/Use Case per thing this screen loads, acts on, or saves to.
    constructor(
        savedStateHandle: SavedStateHandle,
        private val authRepository: AuthRepository,
        private val observeGoalUseCase: ObserveGoalUseCase,
        private val getMilestonesUseCase: GetMilestonesUseCase,
        private val getProjectByIdUseCase: GetProjectByIdUseCase,
        private val getGoalProgressUseCase: GetGoalProgressUseCase,
        private val updateGoalStatusUseCase: UpdateGoalStatusUseCase,
        private val addMilestoneUseCase: AddMilestoneUseCase,
        private val editMilestoneUseCase: EditMilestoneUseCase,
        private val deleteMilestoneUseCase: DeleteMilestoneUseCase,
        private val clock: Clock,
        private val sources: GetGoalSourcesUseCase,
    ) : ViewModel() {
        private val goalId: GoalId = GoalId(checkNotNull(savedStateHandle.get<String>(KEY_GOAL_ID)))

        private var progressJob: Job? = null
        private val _state = MutableStateFlow<GoalDetailUiState>(GoalDetailUiState.Loading)
        val state: StateFlow<GoalDetailUiState> = _state.asStateFlow()

        init {
            viewModelScope.launch {
                authRepository
                    .observeUserId()
                    .flatMapLatest { userId ->
                        if (userId == null) {
                            val noGoal = AppResult.Success<Goal?>(null)
                            val noMilestones = AppResult.Success<List<Milestone>>(emptyList())
                            flowOf(Triple(userId, noGoal, noMilestones))
                        } else {
                            observeGoalUseCase
                                .execute(userId, goalId)
                                .combine(getMilestonesUseCase.execute(userId, goalId)) { goalResult, milestonesResult ->
                                    Triple(userId, goalResult, milestonesResult)
                                }
                        }
                    }.collect { (userId, goalResult, milestonesResult) ->
                        applyLoaded(userId, goalResult, milestonesResult)
                    }
            }
        }

        private fun applyLoaded(
            userId: UserId?,
            goalResult: AppResult<Goal?>,
            milestonesResult: AppResult<List<Milestone>>,
        ) {
            _state.value = goalDetailStateFrom(_state.value, goalResult, milestonesResult)
            loadAttachedProject(userId, (goalResult as? AppResult.Success)?.value?.projectId)
            loadProgress(userId, (goalResult as? AppResult.Success)?.value)
        }

        // DEV-023 user-flow review, HIGH: the Goal's own attached Project (set from the Project's
        // own edit form, an independent pointer from Goal.projectId - see ProjectAccess's own
        // KDoc) was previously invisible from this screen, reading as "nothing happened" to a
        // user even though the write succeeded. A missing/failed-to-load Project collapses to
        // null here the same way NotFound/Error already do elsewhere on this screen - never
        // surfaced as a Goal-detail-level error.
        private fun loadAttachedProject(
            userId: UserId?,
            projectId: ProjectId?,
        ) {
            if (userId == null || projectId == null) {
                updateContent { it.copy(project = null) }
                return
            }
            viewModelScope.launch {
                val result = getProjectByIdUseCase.execute(userId, projectId)
                updateContent { it.copy(project = (result as? AppResult.Success)?.value) }
            }
        }

        // FB-D04 design-alignment review's single largest cross-cutting finding: the
        // Calculation Engine (DEV-019) was built with no UI consumer anywhere outside
        // :feature:progress. A Failure here (GoalProgressMode.MANUAL has no stored value, per
        // GetGoalProgressUseCase's own KDoc, or any other error) collapses to "no progress to
        // show" rather than a Goal-detail-level error, the same non-disclosure convention
        // [project]/[NotFound]/[Error] already use on this screen - a Goal without a numeric
        // progress isn't broken, it's just not measured that way.
        private fun loadProgress(
            userId: UserId?,
            goal: Goal?,
        ) {
            progressJob?.cancel()
            updateContent { it.copy(progress = null, forecast = null, sources = null) }
            if (userId == null || goal == null) return
            progressJob =
                viewModelScope.launch {
                    val zone = TimeZone.currentSystemDefault()
                    val today = clock.todayIn(zone)
                    launch {
                        flow { emit(sources.execute(userId, goal.id, today)) }
                            .catch { updateContent { it.copy(sources = null) } }
                            .collect { data ->
                                if (data is AppResult.Success &&
                                    isActive
                                ) {
                                    updateContent { it.copy(sources = data.value) }
                                }
                            }
                    }
                    val result = getGoalProgressUseCase.execute(userId, goal.id, PeriodRange.allTime(today))
                    if (result is AppResult.Success && isActive) {
                        val progress = result.value
                        val forecast = forecastFromProgress(goal, progress.currentValue, today, zone)
                        updateContent { it.copy(progress = progress, forecast = forecast) }
                    }
                }
        }

        internal fun refreshDetails() {
            val content = state.value as? GoalDetailUiState.Content ?: return
            loadProgress(content.goal.userId, content.goal)
        }

        fun pause() = updateStatus(LifecycleStatus.PAUSED)

        fun resume() = updateStatus(LifecycleStatus.ACTIVE)

        fun complete() = updateStatus(LifecycleStatus.COMPLETED)

        fun archive() = updateStatus(LifecycleStatus.ARCHIVED)

        fun reopen() = updateStatus(LifecycleStatus.ACTIVE)

        private fun updateStatus(status: LifecycleStatus) {
            updateContent { it.copy(actionFailed = false) }
            viewModelScope.launch {
                val userId = authRepository.observeUserId().first()
                if (userId == null) {
                    updateContent { it.copy(actionFailed = true) }
                    return@launch
                }
                val result = updateGoalStatusUseCase.execute(userId, goalId, status)
                if (result is AppResult.Failure) {
                    updateContent { it.copy(actionFailed = true) }
                }
            }
        }

        fun onAddMilestoneClicked() {
            updateContent {
                it.copy(
                    milestoneDialogVisible = true,
                    milestoneTitle = "",
                    milestoneWeight = "",
                    milestoneIsBinary = true,
                    milestoneTitleError = false,
                    milestoneWeightError = false,
                    milestoneHasError = false,
                )
            }
        }

        fun onMilestoneDialogDismissed() {
            updateContent { it.copy(milestoneDialogVisible = false) }
        }

        fun onMilestoneTitleChanged(value: String) {
            updateContent { it.copy(milestoneTitle = value, milestoneTitleError = false, milestoneHasError = false) }
        }

        fun onMilestoneWeightChanged(value: String) {
            updateContent { it.copy(milestoneWeight = value, milestoneWeightError = false, milestoneHasError = false) }
        }

        fun onMilestoneIsBinaryChanged(isBinary: Boolean) {
            updateContent { it.copy(milestoneIsBinary = isBinary) }
        }

        fun saveMilestone() {
            val content = (_state.value as? GoalDetailUiState.Content)?.takeIf { !it.milestoneSaving } ?: return
            val title = content.milestoneTitle.trim()
            val weight = content.milestoneWeight.trim().toDoubleOrNull()
            val titleInvalid = title.isBlank()
            val weightInvalid = weight == null || !weight.isFinite() || weight <= 0.0
            if (titleInvalid || weightInvalid) {
                updateContent { it.copy(milestoneTitleError = titleInvalid, milestoneWeightError = weightInvalid) }
                return
            }
            updateContent { it.copy(milestoneSaving = true, milestoneHasError = false) }
            viewModelScope.launch {
                val userId = authRepository.observeUserId().first()
                if (userId == null) {
                    updateContent { it.copy(milestoneSaving = false, milestoneHasError = true) }
                    return@launch
                }
                val command =
                    AddMilestoneCommand(
                        userId = userId,
                        goalId = goalId,
                        title = title,
                        sortOrder = content.milestones.size,
                        weight = checkNotNull(weight),
                        isBinary = content.milestoneIsBinary,
                    )
                when (addMilestoneUseCase.execute(command)) {
                    is AppResult.Success -> {
                        updateContent { it.copy(milestoneSaving = false, milestoneDialogVisible = false) }
                    }
                    is AppResult.Failure -> {
                        updateContent { it.copy(milestoneSaving = false, milestoneHasError = true) }
                    }
                }
            }
        }

        fun toggleMilestone(milestone: Milestone) {
            if (!milestone.isBinary) return
            updateContent { it.copy(actionFailed = false) }
            viewModelScope.launch {
                val userId = authRepository.observeUserId().first()
                if (userId == null) {
                    updateContent { it.copy(actionFailed = true) }
                    return@launch
                }
                val command =
                    EditMilestoneCommand(
                        userId = userId,
                        goalId = goalId,
                        milestoneId = milestone.id,
                        completed = !milestone.completed,
                    )
                reportActionFailure(editMilestoneUseCase.execute(command))
            }
        }

        fun updateMilestoneProgress(
            milestone: Milestone,
            progressPercent: Double,
        ) {
            if (milestone.isBinary) return
            updateContent { it.copy(actionFailed = false) }
            viewModelScope.launch {
                val userId = authRepository.observeUserId().first()
                if (userId == null) {
                    updateContent { it.copy(actionFailed = true) }
                    return@launch
                }
                val command =
                    EditMilestoneCommand(
                        userId = userId,
                        goalId = goalId,
                        milestoneId = milestone.id,
                        progressPercent = progressPercent,
                    )
                reportActionFailure(editMilestoneUseCase.execute(command))
            }
        }

        fun onDeleteMilestoneClicked(milestoneId: MilestoneId) {
            updateContent { it.copy(milestonePendingDeleteId = milestoneId, milestoneDeleteError = false) }
        }

        fun onDeleteMilestoneDismissed() {
            updateContent { it.copy(milestonePendingDeleteId = null) }
        }

        fun onDeleteMilestoneConfirmed() {
            val content = _state.value as? GoalDetailUiState.Content ?: return
            val milestoneId = content.milestonePendingDeleteId ?: return
            viewModelScope.launch {
                val userId = authRepository.observeUserId().first()
                if (userId == null) {
                    updateContent { it.copy(milestonePendingDeleteId = null, milestoneDeleteError = true) }
                    return@launch
                }
                val command = DeleteMilestoneCommand(userId = userId, goalId = goalId, milestoneId = milestoneId)
                when (deleteMilestoneUseCase.execute(command)) {
                    is AppResult.Success -> updateContent { it.copy(milestonePendingDeleteId = null) }
                    is AppResult.Failure -> {
                        updateContent { it.copy(milestonePendingDeleteId = null, milestoneDeleteError = true) }
                    }
                }
            }
        }

        private fun reportActionFailure(result: AppResult<Milestone>) {
            if (result is AppResult.Failure) {
                updateContent { it.copy(actionFailed = true) }
            }
        }

        private fun updateContent(transform: (GoalDetailUiState.Content) -> GoalDetailUiState.Content) {
            val current = _state.value
            if (current is GoalDetailUiState.Content) {
                _state.value = transform(current)
            }
        }
    }
