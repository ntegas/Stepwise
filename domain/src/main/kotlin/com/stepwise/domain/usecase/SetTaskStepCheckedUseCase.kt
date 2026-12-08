package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.CompositionBatchTransaction
import com.stepwise.domain.repository.RecurrenceRuleRepository
import com.stepwise.domain.repository.SessionRepository
import com.stepwise.domain.repository.TaskRepository
import kotlinx.coroutines.flow.first
import kotlinx.datetime.TimeZone

@Suppress("LongParameterList") // Reads, execution, transaction, clock and post-commit refresh are separate contracts.
class SetTaskStepCheckedUseCase(
    private val tasks: TaskRepository,
    private val rules: RecurrenceRuleRepository,
    private val sessions: SessionRepository,
    private val transaction: CompositionBatchTransaction,
    private val complete: CompleteOccurrenceUseCase,
    private val clock: Clock,
    private val events: DomainEventBus,
) {
    suspend fun execute(
        userId: UserId,
        taskId: TaskId,
        stepId: String,
        checked: Boolean,
        zone: TimeZone,
    ): AppResult<Task> =
        transaction
            .run {
                TaskAccess.verifyOwnedTask(tasks, userId, taskId).andThen { task ->
                    val taskRules = rules.observeForOwner(ExecutableKind.TASK, taskId.value).first()
                    if (taskRules.any { !it.sync.isDeleted }) {
                        AppResult.Failure(AppError.Validation("Step checks support one-off actions", field = "steps"))
                    } else {
                        setChecked(task, stepId, checked, zone)
                    }
                }
            }.onSuccess { task ->
                if (task.checklistCompletedOn != null) events.publish(DomainEvent.DataChanged(entityKind = "Session"))
            }

    private suspend fun setChecked(
        task: Task,
        stepId: String,
        checked: Boolean,
        zone: TimeZone,
    ): AppResult<Task> {
        val step = task.steps.firstOrNull { it.id == stepId }
        return when {
            task.archived || step == null ->
                AppResult.Failure(AppError.Validation("Step is unavailable", field = "steps"))
            step.checked == checked -> AppResult.Success(task)
            task.checklistCompletedOn != null ->
                AppResult.Failure(AppError.Validation("Completed steps cannot be changed", field = "steps"))
            else -> writeStep(task, stepId, checked, zone)
        }
    }

    private suspend fun writeStep(
        task: Task,
        stepId: String,
        checked: Boolean,
        zone: TimeZone,
    ): AppResult<Task> {
        val steps = task.steps.map { if (it.id == stepId) it.copy(checked = checked) else it }
        val target = CompletionTarget.OneOff(ExecutableKind.TASK, task.id.value, task.date ?: clock.todayIn(zone))
        val completedOn = target.date.takeIf { steps.all { step -> step.checked } }
        val updated =
            task.copy(
                steps = steps,
                checklistCompletedOn = completedOn,
                sync = task.sync.copy(updatedAt = clock.now()),
            )
        return sessions.getById(target.sessionId()).andThen { recorded ->
            if (recorded != null) {
                AppResult.Failure(
                    AppError.Validation("An execution is already recorded for this action", field = "steps"),
                )
            } else {
                tasks.upsert(updated).andThen {
                    if (completedOn == null) {
                        AppResult.Success(updated)
                    } else {
                        val command = CompleteOccurrenceCommand(task.userId, target, ExecutionStatus.DONE)
                        complete.executeWithoutEvent(command).map { updated }
                    }
                }
            }
        }
    }
}
