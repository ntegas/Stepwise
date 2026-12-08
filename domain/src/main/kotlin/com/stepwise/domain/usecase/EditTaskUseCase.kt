package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.ReminderId
import com.stepwise.core.model.Task
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.CompositionBatchTransaction
import com.stepwise.domain.repository.GoalRepository
import com.stepwise.domain.repository.LifeAreaRepository
import com.stepwise.domain.repository.ProjectRepository
import com.stepwise.domain.repository.RecurrenceRuleRepository
import com.stepwise.domain.repository.TaskRepository
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDate

/**
 * Edits an existing [Task]'s own fields (`/ROADMAP.md` DEV-013) — never a Session/execution
 * field, same reasoning [CreateTaskUseCase] states. Re-verifies [goalId][EditTaskCommand.goalId]/
 * [projectId][EditTaskCommand.projectId]/[lifeAreaId][EditTaskCommand.lifeAreaId] ownership on
 * the resulting Task the same way [EditGoalUseCase] does, since an edit can re-point any of them.
 */
@Suppress("LongParameterList") // The existing edit validates attachments and schedule ownership inside one transaction.
class EditTaskUseCase(
    private val taskRepository: TaskRepository,
    private val goalRepository: GoalRepository,
    private val projectRepository: ProjectRepository,
    private val lifeAreaRepository: LifeAreaRepository,
    private val clock: Clock,
    private val transaction: CompositionBatchTransaction,
    private val recurrenceRules: RecurrenceRuleRepository,
) {
    suspend fun execute(command: EditTaskCommand): AppResult<Task> =
        transaction.run {
            TaskAccess.verifyOwnedTask(taskRepository, command.userId, command.taskId).andThen { existing ->
                val wantsScheduleFields =
                    command.date != null || command.clearDate || command.time != null || !command.steps.isNullOrEmpty()
                val recurring = wantsScheduleFields && hasRecurrence(existing)
                if (recurring && !command.steps.isNullOrEmpty()) {
                    AppResult.Failure(
                        AppError.Validation("Repeating actions cannot have checklist steps", field = "steps"),
                    )
                } else {
                    val edit = if (recurring) command.copy(date = null, time = null, clearDate = false) else command
                    writeEdit(existing, edit)
                }
            }
        }

    private suspend fun hasRecurrence(task: Task): Boolean =
        recurrenceRules
            .observeForOwner(ExecutableKind.TASK, task.id.value)
            .first()
            .any { it.userId == task.userId && !it.sync.isDeleted }

    private suspend fun writeEdit(
        existing: Task,
        command: EditTaskCommand,
    ): AppResult<Task> {
        val updated = applyEdits(existing, command)
        return TaskValidation
            .validatePlannedResult(updated.plannedResult)
            .andThen {
                verifySteps(existing, updated, command.steps != null)
            }.andThen {
                verifyAttachments(updated.userId, updated.goalId, updated.projectId, updated.lifeAreaId).andThen {
                    taskRepository.upsert(updated).map { updated }
                }
            }
    }

    private fun verifySteps(
        existing: Task,
        updated: Task,
        editingSteps: Boolean,
    ): AppResult<Unit> {
        val removesLastUncheckedStep =
            existing.steps.any { !it.checked } && updated.steps.isNotEmpty() && updated.steps.all { it.checked }
        return when {
            existing.checklistCompletedOn != null && editingSteps ->
                AppResult.Failure(AppError.Validation("Completed steps cannot be edited", field = "steps"))
            removesLastUncheckedStep ->
                AppResult.Failure(AppError.Validation("Keep a step to check or clear all the steps", field = "steps"))
            else -> TaskValidation.validateSteps(updated.steps)
        }
    }

    private suspend fun verifyAttachments(
        userId: UserId,
        goalId: GoalId?,
        projectId: ProjectId?,
        lifeAreaId: LifeAreaId?,
    ): AppResult<Unit> =
        CrossEntityOwnership.verifyGoal(goalRepository, userId, goalId).andThen {
            CrossEntityOwnership.verifyProject(projectRepository, userId, projectId).andThen {
                CrossEntityOwnership.verifyLifeArea(lifeAreaRepository, userId, lifeAreaId)
            }
        }

    private fun applyEdits(
        existing: Task,
        command: EditTaskCommand,
    ): Task =
        existing.copy(
            title = command.title ?: existing.title,
            goalId = resolveGoalId(existing, command),
            projectId = resolveProjectId(existing, command),
            lifeAreaId = command.lifeAreaId ?: existing.lifeAreaId,
            date = resolveDate(existing, command),
            time = command.time ?: existing.time,
            deadline = command.deadline ?: existing.deadline,
            durationMinutes = command.durationMinutes ?: existing.durationMinutes,
            priority = if (command.clearPriority) null else command.priority ?: existing.priority,
            reminderId = resolveReminderId(existing, command),
            metricId = command.metricId ?: existing.metricId,
            plannedResult = command.plannedResult ?: existing.plannedResult,
            goalImpactScore = command.goalImpactScore ?: existing.goalImpactScore,
            archived = command.archived ?: existing.archived,
            sync = existing.sync.copy(updatedAt = clock.now()),
            steps =
                command.steps?.map { step ->
                    step.copy(checked = existing.steps.any { it.id == step.id && it.checked })
                } ?: existing.steps,
        )

    private fun resolveDate(
        existing: Task,
        command: EditTaskCommand,
    ): LocalDate? = if (command.clearDate) null else (command.date ?: existing.date)

    private fun resolveGoalId(
        existing: Task,
        command: EditTaskCommand,
    ): GoalId? = if (command.clearGoal) null else (command.goalId ?: existing.goalId)

    private fun resolveProjectId(
        existing: Task,
        command: EditTaskCommand,
    ): ProjectId? = if (command.clearProject) null else (command.projectId ?: existing.projectId)

    private fun resolveReminderId(
        existing: Task,
        command: EditTaskCommand,
    ): ReminderId? = if (command.clearReminder) null else (command.reminderId ?: existing.reminderId)
}
