package com.stepwise.feature.tasksinbox

import androidx.lifecycle.SavedStateHandle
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
import com.stepwise.domain.repository.CompositionBatchTransaction
import com.stepwise.domain.repository.RecurrenceRuleRepository
import com.stepwise.domain.usecase.CreateProjectCommand
import com.stepwise.domain.usecase.CreateProjectUseCase
import com.stepwise.domain.usecase.CreateTaskUseCase
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetProjectsUseCase
import com.stepwise.domain.usecase.GetTaskInboxUseCase
import com.stepwise.domain.usecase.ScheduleListTasksUseCase
import com.stepwise.domain.usecase.TaskListCounts
import com.stepwise.domain.usecase.countsByList
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import javax.inject.Inject

internal sealed interface TaskListsState {
    data object Loading : TaskListsState

    data object Unavailable : TaskListsState

    data class Content(
        val owner: UserId,
        val lists: List<Project>,
        val selected: Project?,
        val tasks: List<TaskWithStatus>,
        val recurring: Set<TaskId>,
        val counts: Map<ProjectId, TaskListCounts>,
        val goalTitles: Map<GoalId, String>,
    ) : TaskListsState
}

internal enum class ListSaveState { IDLE, SAVING, SAVED, SCHEDULED, FAILED }

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
internal class TaskListsViewModel
    @Inject
    @Suppress("LongParameterList") // Reads and writes share the same owner-scoped domain services as the task editor.
    constructor(
        private val auth: AuthRepository,
        projects: GetProjectsUseCase,
        goals: GetGoalsUseCase,
        tasks: GetTaskInboxUseCase,
        private val createProject: CreateProjectUseCase,
        private val createTask: CreateTaskUseCase,
        private val transaction: CompositionBatchTransaction,
        rules: RecurrenceRuleRepository,
        private val scheduleTasks: ScheduleListTasksUseCase,
        handle: SavedStateHandle,
    ) : ViewModel() {
        private val projectId = handle.get<String>("listId")?.let(::ProjectId)
        private val mutableSave = MutableStateFlow(ListSaveState.IDLE)
        val saveStatus = mutableSave.asStateFlow()
        val state =
            auth
                .observeUserId()
                .flatMapLatest { owner ->
                    if (owner == null) {
                        flowOf(TaskListsState.Unavailable)
                    } else {
                        val rows = projectId?.let { tasks.forProject(owner, it) } ?: tasks.forLists(owner)
                        val recurring =
                            rules.observeAll(owner).map { ownerRules ->
                                ownerRules
                                    .filter { it.ownerType == ExecutableKind.TASK && !it.sync.isDeleted }
                                    .mapTo(mutableSetOf()) { TaskId(it.ownerId) }
                            }
                        val titles =
                            goals.execute(owner).map { result ->
                                if (result is AppResult.Success) {
                                    result.value
                                        .filter { it.userId == owner && !it.sync.isDeleted }
                                        .associate { it.id to it.title }
                                } else {
                                    emptyMap()
                                }
                            }
                        combine(projects.execute(owner), rows, recurring, titles) { lists, result, repeats, names ->
                            content(owner, lists, result, repeats, names)
                        }.onStart { emit(TaskListsState.Loading) }
                            .catch { emit(TaskListsState.Unavailable) }
                    }
                }.stateIn(viewModelScope, SharingStarted.Eagerly, TaskListsState.Loading)

        fun save(title: String) {
            val content = state.value as? TaskListsState.Content ?: return
            if (title.isBlank() || mutableSave.value == ListSaveState.SAVING) return
            mutableSave.value = ListSaveState.SAVING
            viewModelScope.launch {
                val owner = auth.observeUserId().first()
                val saved =
                    when {
                        owner == null || owner != content.owner -> false
                        projectId == null ->
                            createProject.execute(
                                CreateProjectCommand(owner, title.trim()),
                            ) is AppResult.Success
                        else ->
                            createTask.inActiveProject(owner, projectId, title.trim(), transaction) is AppResult.Success
                    }
                mutableSave.value = if (saved) ListSaveState.SAVED else ListSaveState.FAILED
            }
        }

        fun clearSaveStatus() {
            if (mutableSave.value != ListSaveState.SAVING) mutableSave.value = ListSaveState.IDLE
        }

        fun scheduleToday(selected: Set<TaskId>) {
            val content = state.value as? TaskListsState.Content ?: return
            if (projectId == null || selected.isEmpty() || mutableSave.value == ListSaveState.SAVING) return
            mutableSave.value = ListSaveState.SAVING
            viewModelScope.launch {
                val owner = auth.observeUserId().first()
                val scheduled =
                    owner == content.owner &&
                        scheduleTasks.forToday(
                            content.owner,
                            projectId,
                            selected,
                            TimeZone.currentSystemDefault(),
                        ) is AppResult.Success
                mutableSave.value = if (scheduled) ListSaveState.SCHEDULED else ListSaveState.FAILED
            }
        }

        private fun content(
            owner: UserId,
            projectResult: AppResult<List<Project>>,
            taskResult: AppResult<List<TaskWithStatus>>,
            recurring: Set<TaskId>,
            titles: Map<GoalId, String>,
        ): TaskListsState {
            if (projectResult !is AppResult.Success || taskResult !is AppResult.Success) {
                return TaskListsState.Unavailable
            }
            val projects = projectResult.value.filterNot { it.archived || it.sync.isDeleted }
            val selected = projects.firstOrNull { it.id == projectId }
            return if (projectId != null && selected == null) {
                TaskListsState.Unavailable
            } else {
                TaskListsState.Content(
                    owner,
                    projects.sortedBy(Project::title),
                    selected,
                    if (selected == null) emptyList() else taskResult.value.sortedBy { it.task.date },
                    recurring,
                    taskResult.value.countsByList(recurring),
                    titles,
                )
            }
        }
    }
