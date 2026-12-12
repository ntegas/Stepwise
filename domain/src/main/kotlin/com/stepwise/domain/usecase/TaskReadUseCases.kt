package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.Session
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.TaskWithStatus
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.SessionRepository
import com.stepwise.domain.repository.TaskRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Task's own read-side Use Cases (`/ROADMAP.md` DEV-025) - the same thin
 * repository-pass-through-plus-`.catch` shape [GoalReadUseCases.kt]'s own KDoc already
 * establishes, built now because this task is the first to need a UI-facing read of every Task
 * (DEV-013 built the domain layer and [CreateTaskUseCase]/[EditTaskUseCase] already route
 * through [TaskAccess], but nothing before this task ever listed or loaded one for display).
 * [GetTaskByIdUseCase] routes through [TaskAccess.verifyOwnedTask] rather than a bare
 * `getById`, the same "not found and not yours read back identically" rule [GetGoalByIdUseCase]
 * already follows.
 */
class GetTasksUseCase(
    private val taskRepository: TaskRepository,
) {
    fun execute(userId: UserId): Flow<AppResult<List<Task>>> =
        taskRepository
            .observeAll(userId)
            .map<List<Task>, AppResult<List<Task>>> { AppResult.Success(it) }
            .catch { cause ->
                emit(AppResult.Failure(AppError.Unexpected(cause.message ?: "Failed to load tasks", cause)))
            }
}

/**
 * Inbox/Unscheduled (`/PRODUCT_CANON.md` §17: "Capture now. Organize later.") - every Task with
 * no [Task.date], same filter [TaskRepository.observeInbox]/`TaskDao.observeInbox` already apply.
 */
class GetTaskInboxUseCase(
    private val taskRepository: TaskRepository,
    private val sessionRepository: SessionRepository,
) {
    fun execute(userId: UserId): Flow<AppResult<List<TaskWithStatus>>> =
        withStatus(userId, taskRepository.observeInbox(userId))

    fun forProject(
        userId: UserId,
        projectId: ProjectId,
    ): Flow<AppResult<List<TaskWithStatus>>> =
        withStatus(
            userId,
            taskRepository.observeAll(userId).map { tasks ->
                tasks.filter { it.projectId == projectId && !it.archived && !it.sync.isDeleted }
            },
        )

    private fun withStatus(
        userId: UserId,
        tasksFlow: Flow<List<Task>>,
    ): Flow<AppResult<List<TaskWithStatus>>> =
        combine(tasksFlow, sessionRepository.observeAll(userId)) { tasks, sessions ->
            val executions = OneOffTaskExecutions(sessions.associateBy(Session::id))
            tasks.map { task -> TaskWithStatus(task, task.statusFrom(executions.forTask(task))) }
        }.distinctUntilChanged()
            .map<List<TaskWithStatus>, AppResult<List<TaskWithStatus>>> { AppResult.Success(it) }
            .catch { cause ->
                emit(AppResult.Failure(AppError.Unexpected(cause.message ?: "Failed to load the Inbox", cause)))
            }
}

class GetTaskByIdUseCase(
    private val taskRepository: TaskRepository,
) {
    suspend fun execute(
        userId: UserId,
        taskId: TaskId,
    ): AppResult<Task> = TaskAccess.verifyOwnedTask(taskRepository, userId, taskId)
}
