package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.OccurrenceIdentity
import com.stepwise.core.model.RecurrenceRule
import com.stepwise.core.model.Session
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.CompositionBatchTransaction
import com.stepwise.domain.repository.RecurrenceOccurrenceRepository
import com.stepwise.domain.repository.RecurrenceRuleRepository
import com.stepwise.domain.repository.SessionRepository
import com.stepwise.domain.repository.TaskRepository
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDate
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
    private val occurrences: RecurrenceOccurrenceRepository,
) {
    fun today(zone: TimeZone): LocalDate = clock.todayIn(zone)

    suspend fun checklistDate(
        task: Task,
        date: LocalDate,
    ): LocalDate? {
        val first =
            rules
                .observeForOwner(ExecutableKind.TASK, task.id.value)
                .first()
                .filter { it.userId == task.userId && !it.sync.isDeleted }
                .minOfOrNull { it.startsOn }
        return date.takeIf { first != null && date >= first }
    }

    suspend fun canCheck(
        task: Task,
        date: LocalDate?,
        today: LocalDate,
        rule: RecurrenceRule?,
    ): Boolean {
        if (date == null) return rule == null || (task.date ?: today) < rule.startsOn
        return date == today &&
            rules.observeForOwner(ExecutableKind.TASK, task.id.value).first().any {
                it.userId == task.userId && !it.sync.isDeleted && it.isEditableChecklistDay(date)
            }
    }

    suspend fun execute(
        userId: UserId,
        taskId: TaskId,
        stepId: String,
        checked: Boolean,
        zone: TimeZone,
        occurrenceDate: LocalDate? = null,
    ): AppResult<Task> =
        transaction
            .run {
                TaskAccess.verifyOwnedTask(tasks, userId, taskId).andThen { task ->
                    val taskRules = rules.observeForOwner(ExecutableKind.TASK, taskId.value).first()
                    if (occurrenceDate != null) {
                        val rule =
                            taskRules.singleOrNull {
                                it.userId == userId && !it.sync.isDeleted && it.isEditableChecklistDay(occurrenceDate)
                            }
                        if (rule == null || occurrenceDate != today(zone)) {
                            AppResult.Failure(AppError.Validation("Unavailable checklist day", field = "steps"))
                        } else {
                            val target =
                                CompletionTarget.Recurring(
                                    ExecutableKind.TASK,
                                    taskId.value,
                                    occurrenceDate,
                                    rule.id,
                                )
                            checkRecurring(task, target, stepId, checked)
                        }
                    } else if (taskRules.any { !it.sync.isDeleted && (task.date ?: today(zone)) >= it.startsOn }) {
                        AppResult.Failure(AppError.Validation("Step checks support one-off actions", field = "steps"))
                    } else {
                        setChecked(task, stepId, checked, zone)
                    }
                }
            }.onSuccess { task ->
                if (occurrenceDate != null || task.checklistCompletedOn != null) {
                    events.publish(DomainEvent.DataChanged(entityKind = "Session"))
                }
            }

    private suspend fun checkRecurring(
        task: Task,
        target: CompletionTarget.Recurring,
        stepId: String,
        checked: Boolean,
    ): AppResult<Task> {
        val day = task.forChecklistDay(target.date)
        val step = day.steps.firstOrNull { it.id == stepId }
        return when {
            task.archived || step == null -> AppResult.Failure(AppError.Validation("Unavailable step", field = "steps"))
            step.checked == checked -> AppResult.Success(task)
            day.checklistCompletedOn != null -> AppResult.Failure(AppError.Validation("Already done", field = "steps"))
            else ->
                validateOccurrence(target).andThen { sessions.getById(target.sessionId()) }.andThen { existing ->
                    if (existing != null) {
                        AppResult.Failure(AppError.Validation("An execution is already recorded", field = "steps"))
                    } else {
                        writeRecurring(task, target, stepId, checked)
                    }
                }
        }
    }

    private suspend fun validateOccurrence(target: CompletionTarget.Recurring): AppResult<Unit> =
        occurrences.getById(OccurrenceIdentity.deterministicId(target.recurrenceRuleId, target.date)).andThen { row ->
            val changed = row?.run { sync.isDeleted || skipped || rescheduledToDate != null || sessionId != null }
            if (changed == true) {
                AppResult.Failure(AppError.Validation("Occurrence already changed", field = "steps"))
            } else {
                AppResult.Success(Unit)
            }
        }

    private suspend fun writeRecurring(
        task: Task,
        target: CompletionTarget.Recurring,
        stepId: String,
        checked: Boolean,
    ): AppResult<Task> {
        val previous = task.stepChecksByDate[target.date].orEmpty()
        val checks = if (checked) previous + stepId else previous - stepId
        val history = task.stepChecksByDate.toMutableMap()
        if (checks.isEmpty()) history.remove(target.date) else history[target.date] = checks
        val updated = task.copy(stepChecksByDate = history, sync = task.sync.copy(updatedAt = clock.now()))
        return tasks.upsert(updated).andThen {
            if (updated.forChecklistDay(target.date).checklistCompletedOn == null) {
                AppResult.Success(updated)
            } else {
                complete
                    .executeWithoutEvent(CompleteOccurrenceCommand(task.userId, target, ExecutionStatus.DONE))
                    .map { updated }
            }
        }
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
        return sessions.getById(target.sessionId()).andThen { verifyCanCheck(task, target, it) }.andThen {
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

    private suspend fun verifyCanCheck(
        task: Task,
        target: CompletionTarget.OneOff,
        recorded: Session?,
    ): AppResult<Unit> {
        val conflict = AppResult.Failure(AppError.Validation("An execution is already recorded", field = "steps"))
        if (recorded == null) return AppResult.Success(Unit)
        val isMoveMarker =
            !recorded.sync.isDeleted &&
                recorded.status == ExecutionStatus.RESCHEDULED &&
                recorded.userId == task.userId &&
                recorded.sourceType == target.sourceType &&
                recorded.sourceId == task.id.value &&
                recorded.date == target.date &&
                recorded.notes.isNullOrBlank()
        return if (!isMoveMarker) {
            conflict
        } else {
            sessions.getMetricValuesForSession(recorded.id).andThen { metrics ->
                if (metrics.isEmpty()) AppResult.Success(Unit) else conflict
            }
        }
    }
}
