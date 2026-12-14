package com.stepwise.feature.goals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.Project
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.TaskWithStatus
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.repository.RecurrenceRuleRepository
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetProjectsUseCase
import com.stepwise.domain.usecase.GetTaskInboxUseCase
import com.stepwise.domain.usecase.TaskListCounts
import com.stepwise.domain.usecase.countsByList
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The Project management list (`/ROADMAP.md` DEV-023) — reactively driven by [GetProjectsUseCase],
 * the same reactivity [LifeAreaListViewModel] already established for its own management list.
 * [getTasksUseCase]/[rules]/[getGoalsUseCase] feed the same per-project `done/total` + linked-Goal
 * name aggregation `TaskListsViewModel` (`:feature:tasks-inbox`) already established for Lists —
 * `Projects.dc.html` needs the identical numbers, just rendered under Goals instead.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ProjectListViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
        private val getProjectsUseCase: GetProjectsUseCase,
        private val getGoalsUseCase: GetGoalsUseCase,
        private val getTasksUseCase: GetTaskInboxUseCase,
        private val rules: RecurrenceRuleRepository,
    ) : ViewModel() {
        private val _state = MutableStateFlow<ProjectListUiState>(ProjectListUiState.Loading)
        val state: StateFlow<ProjectListUiState> = _state.asStateFlow()

        init {
            viewModelScope.launch {
                authRepository
                    .observeUserId()
                    .flatMapLatest { userId -> userId?.let { contentFlow(it) } ?: flowOf(ProjectListUiState.SignedOut) }
                    .collect { state -> _state.value = state }
            }
        }

        private fun contentFlow(userId: UserId): Flow<ProjectListUiState> =
            combine(
                getProjectsUseCase.execute(userId),
                getTasksUseCase.forLists(userId),
                recurringTaskIds(userId),
                goalTitles(userId),
            ) { projects, tasks, recurring, titles -> toUiState(projects, tasks, recurring, titles) }

        private fun recurringTaskIds(userId: UserId): Flow<Set<TaskId>> =
            rules.observeAll(userId).map { ownerRules ->
                ownerRules
                    .filter { it.ownerType == ExecutableKind.TASK && !it.sync.isDeleted }
                    .mapTo(mutableSetOf()) { TaskId(it.ownerId) }
            }

        private fun goalTitles(userId: UserId): Flow<Map<GoalId, String>> =
            getGoalsUseCase.execute(userId).map { result ->
                if (result is AppResult.Success) {
                    result.value.filter { it.userId == userId && !it.sync.isDeleted }.associate { it.id to it.title }
                } else {
                    emptyMap()
                }
            }

        private fun toUiState(
            projectResult: AppResult<List<Project>>,
            taskResult: AppResult<List<TaskWithStatus>>,
            recurring: Set<TaskId>,
            goalTitles: Map<GoalId, String>,
        ): ProjectListUiState {
            if (projectResult !is AppResult.Success) return ProjectListUiState.Error
            val counts = (taskResult as? AppResult.Success)?.value?.countsByList(recurring).orEmpty()
            return projectResult.value.toContentState(counts, goalTitles)
        }

        private fun List<Project>.toContentState(
            counts: Map<ProjectId, TaskListCounts>,
            goalTitles: Map<GoalId, String>,
        ): ProjectListUiState.Content =
            ProjectListUiState.Content(
                active = filterNot { it.archived }.sortedBy { it.title },
                archived = filter { it.archived }.sortedBy { it.title },
                counts = counts,
                goalTitles = goalTitles,
            )
    }
