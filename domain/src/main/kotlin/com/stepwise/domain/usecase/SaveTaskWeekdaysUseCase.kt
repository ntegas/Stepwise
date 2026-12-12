package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.plusDays
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.RecurrencePattern
import com.stepwise.core.model.RecurrenceRule
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.CompositionBatchTransaction
import com.stepwise.domain.repository.RecurrenceOccurrenceRepository
import com.stepwise.domain.repository.RecurrenceRuleRepository
import com.stepwise.domain.repository.TaskRepository
import kotlinx.coroutines.flow.first
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone

@Suppress("LongParameterList") // The existing task/rule writers and the shared transaction own their respective writes.
class SaveTaskWeekdaysUseCase(
    private val tasks: TaskRepository,
    private val rules: RecurrenceRuleRepository,
    private val occurrences: RecurrenceOccurrenceRepository,
    private val createTask: CreateTaskUseCase,
    private val editTask: EditTaskUseCase,
    private val createRule: CreateRecurrenceRuleUseCase,
    private val transaction: CompositionBatchTransaction,
    private val clock: Clock,
) {
    suspend fun currentRule(
        userId: UserId,
        taskId: TaskId,
        zone: TimeZone,
    ): RecurrenceRule? {
        val today = clock.todayIn(zone)
        return ownedRules(userId, taskId)
            .filter { (it.endsOn ?: today) >= today }
            .maxByOrNull(RecurrenceRule::startsOn)
    }

    suspend fun create(
        command: CreateTaskCommand,
        days: Set<DayOfWeek>,
        zone: TimeZone,
    ): AppResult<Task> =
        when {
            days.isEmpty() -> createTask.execute(command)
            command.steps.any { it.checked } -> unsupportedSchedule()
            else -> {
                val today = clock.todayIn(zone)
                val start = maxOf(command.date ?: today, today)
                transaction.run {
                    createTask.execute(command.copy(date = start)).andThen { task ->
                        newRule(task, RecurrencePattern.Weekly(days), start, command.time).map { task }
                    }
                }
            }
        }

    suspend fun edit(
        command: EditTaskCommand,
        days: Set<DayOfWeek>,
        zone: TimeZone,
        expectedCurrentRuleId: String?,
    ): AppResult<Task> {
        if (days.isEmpty()) return editTask.execute(command)
        val today = clock.todayIn(zone)
        return transaction.run {
            TaskAccess.verifyOwnedTask(tasks, command.userId, command.taskId).andThen { task ->
                saveEdit(task, command, RecurrencePattern.Weekly(days), today, expectedCurrentRuleId)
            }
        }
    }

    private suspend fun saveEdit(
        task: Task,
        command: EditTaskCommand,
        pattern: RecurrencePattern.Weekly,
        today: LocalDate,
        expectedCurrentRuleId: String?,
    ): AppResult<Task> {
        val owned = ownedRules(task.userId, task.id)
        val current = owned.filter { (it.endsOn ?: today) >= today }.maxByOrNull(RecurrenceRule::startsOn)
        // Optimistic-concurrency guard: the caller observed `expectedCurrentRuleId` (or no rule
        // at all) before editing. If a concurrent edit (another device, or a second open editor
        // on this one) already replaced/created the "current" rule since then, re-resolving it
        // fresh above would otherwise silently mutate whatever rule happens to be current now -
        // discarding the other edit with no conflict signal, and on two offline devices each
        // minting their own new rule, leaving two simultaneously-active unbounded weekly rules
        // on one Task (found by this project's own adversarial review of this exact file).
        return when {
            current?.id?.value != expectedCurrentRuleId -> scheduleChanged()
            isUnsupportedEdit(task, command, current, owned) -> unsupportedSchedule()
            else -> applyScheduleEdit(task, command, pattern, today, current)
        }
    }

    private fun isUnsupportedEdit(
        task: Task,
        command: EditTaskCommand,
        current: RecurrenceRule?,
        owned: List<RecurrenceRule>,
    ): Boolean {
        val startsWhileArchived = current == null && (command.archived ?: task.archived)
        val scheduleUnavailable = current != null && (!current.isEditableTaskWeekdays || owned.overlaps(current))
        val priorChecks = current == null && (task.checklistCompletedOn != null || task.steps.any { it.checked })
        return startsWhileArchived || priorChecks || scheduleUnavailable
    }

    private suspend fun applyScheduleEdit(
        task: Task,
        command: EditTaskCommand,
        pattern: RecurrencePattern.Weekly,
        today: LocalDate,
        current: RecurrenceRule?,
    ): AppResult<Task> {
        val cutover = today.plusDays(1)
        val start = current?.startsOn ?: maxOf(command.date ?: cutover, cutover)
        // When editing an already-active schedule, `start` binds to the OLD rule's own
        // `startsOn`, not `cutover` - this only keeps `task.date` meaningful because no other
        // path ever moves `task.date` on a recurring Task (`EditTaskUseCase` strips date/time
        // edits to no-ops whenever a recurrence rule exists). If that ever changes, this line
        // would silently regress the date backward to the old rule's historical start.
        val placedDate = task.date?.takeIf { it < start } ?: start
        val updated = command.copy(date = placedDate, clearDate = false)
        return editTask.execute(updated).andThen { saved ->
            replaceFutureRule(saved, current, pattern, command.time, start, cutover).map { saved }
        }
    }

    private suspend fun replaceFutureRule(
        task: Task,
        current: RecurrenceRule?,
        pattern: RecurrencePattern.Weekly,
        time: LocalTime?,
        start: LocalDate,
        cutover: LocalDate,
    ): AppResult<Unit> =
        when {
            current == null -> newRule(task, pattern, start, time).map {}
            current.pattern == pattern && current.time == time -> AppResult.Success(Unit)
            current.startsOn >= cutover ->
                occurrences.getAllForRule(current.id).andThen { rows ->
                    if (rows.any { !it.sync.isDeleted }) {
                        unsupportedSchedule()
                    } else {
                        rules.upsert(
                            current.copy(
                                pattern = pattern,
                                time = time,
                                sync = current.sync.copy(updatedAt = clock.now()),
                            ),
                        )
                    }
                }
            else ->
                rules
                    .upsert(
                        current.copy(endsOn = cutover.plusDays(-1), sync = current.sync.copy(updatedAt = clock.now())),
                    ).andThen { newRule(task, pattern, cutover, time).map {} }
        }

    private suspend fun newRule(
        task: Task,
        pattern: RecurrencePattern.Weekly,
        start: LocalDate,
        time: LocalTime?,
    ): AppResult<RecurrenceRule> =
        createRule.execute(
            CreateRecurrenceRuleCommand(task.userId, ExecutableKind.TASK, task.id.value, pattern, start, time),
        )

    private suspend fun ownedRules(
        userId: UserId,
        taskId: TaskId,
    ): List<RecurrenceRule> =
        rules.observeForOwner(ExecutableKind.TASK, taskId.value).first().filter {
            it.userId == userId &&
                !it.sync.isDeleted
        }
}

private fun List<RecurrenceRule>.overlaps(current: RecurrenceRule): Boolean =
    any { it.id != current.id && (it.endsOn ?: current.startsOn) >= current.startsOn }

val RecurrenceRule.isEditableTaskWeekdays: Boolean
    get() = pattern is RecurrencePattern.Weekly && endsOn == null

private fun unsupportedSchedule(): AppResult.Failure =
    AppResult.Failure(AppError.Validation("This action's weekly schedule cannot be changed here", field = "weekdays"))

private fun scheduleChanged(): AppResult.Failure =
    AppResult.Failure(
        AppError.Validation("This action's schedule changed elsewhere - reopen it and try again", field = "weekdays"),
    )
