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
import com.stepwise.core.model.SessionId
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

@Suppress(
    "LongParameterList", // Reads, execution, transaction, clock and post-commit refresh are separate contracts.
    "TooManyFunctions", // One private helper per real sub-step (check/reopen/resurrect × one-off/recurring).
)
class SetTaskStepCheckedUseCase(
    private val tasks: TaskRepository,
    private val rules: RecurrenceRuleRepository,
    private val sessions: SessionRepository,
    private val transaction: CompositionBatchTransaction,
    private val complete: CompleteOccurrenceUseCase,
    private val clock: Clock,
    private val events: DomainEventBus,
    private val occurrences: RecurrenceOccurrenceRepository,
    private val deleteSession: DeleteSessionUseCase,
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
    ): AppResult<Task> {
        var before: Task? = null
        return transaction
            .run {
                TaskAccess.verifyOwnedTask(tasks, userId, taskId).andThen { task ->
                    before = task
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
                // A one-off reopen (uncheck after full completion) deletes a Session without
                // the day ever re-completing, so it needs the same downstream recompute
                // (§61 EDIT/DELETE RECOMPUTATION) a fresh completion gets - compare against
                // the pre-write task rather than only checking the new state.
                val sessionChanged = (before?.checklistCompletedOn != null) != (task.checklistCompletedOn != null)
                if (occurrenceDate != null || sessionChanged) {
                    events.publish(DomainEvent.DataChanged(entityKind = "Session"))
                }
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
            // Only reachable for an uncheck (checked == step.checked is handled above, and a day
            // that is already fully checked can't need a further check) - §61 EDIT/DELETE
            // RECOMPUTATION makes reopening a completed day a correction, not a locked-forever
            // state: tombstone the recorded Session and unlink the occurrence rather than
            // refusing the tap outright.
            day.checklistCompletedOn != null -> reopenRecurring(task, target, stepId)
            else ->
                validateOccurrence(target).andThen { sessions.getById(target.sessionId()) }.andThen { existing ->
                    verifyCanResurrect(existing).andThen {
                        writeRecurring(task, target, stepId, checked, restoreUndone = existing?.sync?.isDeleted == true)
                    }
                }
        }
    }

    /**
     * A tombstoned row at this deterministic id is most likely this same use case's own
     * `reopenOneOff`/`reopenRecurring` - but only MOST likely, not certainly, unlike
     * [MarkRoutineChildUseCase]'s resurrection (gated by a real [CompositionUndoRepository]
     * ledger entry, not just "is it deleted"). A plain DONE checklist completion with no manual
     * notes/metrics is exactly what this use case ever writes, so requiring that shape before
     * resurrecting - rather than any tombstone whatsoever - is the narrower, honest version of
     * "ours to flip back": a richly-detailed tombstoned Session from some other path still hits
     * the normal "already recorded" conflict instead of being silently revived and overwritten.
     */
    private suspend fun verifyCanResurrect(existing: Session?): AppResult<Unit> {
        val conflict = AppResult.Failure(AppError.Validation("An execution is already recorded", field = "steps"))
        return when {
            existing == null -> AppResult.Success(Unit)
            !existing.sync.isDeleted -> conflict
            else -> isPlainCompletion(existing).andThen { if (it) AppResult.Success(Unit) else conflict }
        }
    }

    private suspend fun isPlainCompletion(session: Session): AppResult<Boolean> {
        if (!session.notes.isNullOrBlank()) return AppResult.Success(false)
        return sessions.getMetricValuesForSession(session.id).map { it.isEmpty() }
    }

    private suspend fun reopenRecurring(
        task: Task,
        target: CompletionTarget.Recurring,
        stepId: String,
    ): AppResult<Task> {
        val previous = task.stepChecksByDate[target.date].orEmpty()
        val checks = previous - stepId
        val history = task.stepChecksByDate.toMutableMap()
        if (checks.isEmpty()) history.remove(target.date) else history[target.date] = checks
        val updated = task.copy(stepChecksByDate = history, sync = task.sync.copy(updatedAt = clock.now()))
        val sessionId = target.sessionId()
        return deleteSession
            .executeWithoutEvent(task.userId, sessionId)
            .andThen { unlinkOccurrence(target, sessionId) }
            .andThen { tasks.upsert(updated) }
            .map { updated }
    }

    private suspend fun unlinkOccurrence(
        target: CompletionTarget.Recurring,
        sessionId: SessionId,
    ): AppResult<Unit> {
        val occurrenceId = OccurrenceIdentity.deterministicId(target.recurrenceRuleId, target.date)
        return occurrences.getById(occurrenceId).andThen { existing ->
            if (existing == null || existing.sessionId != sessionId) {
                AppResult.Success(Unit)
            } else {
                occurrences
                    .upsertAtomically(existing.id) { current ->
                        val row = current ?: existing
                        val sync = row.sync.copy(updatedAt = clock.now())
                        AppResult.Success(row.copy(sessionId = null, sync = sync))
                    }.map { }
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
        restoreUndone: Boolean = false,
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
                val command = CompleteOccurrenceCommand(task.userId, target, ExecutionStatus.DONE)
                complete.executeWithoutEvent(command, restoreUndone).map { updated }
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
            // Same correction path as `reopenRecurring` - only reachable for an uncheck.
            task.checklistCompletedOn != null -> reopenOneOff(task, stepId, zone)
            else -> writeStep(task, stepId, checked, zone)
        }
    }

    private suspend fun reopenOneOff(
        task: Task,
        stepId: String,
        zone: TimeZone,
    ): AppResult<Task> {
        val target = CompletionTarget.OneOff(ExecutableKind.TASK, task.id.value, task.date ?: clock.todayIn(zone))
        val steps = task.steps.map { if (it.id == stepId) it.copy(checked = false) else it }
        val updated =
            task.copy(steps = steps, checklistCompletedOn = null, sync = task.sync.copy(updatedAt = clock.now()))
        return deleteSession
            .executeWithoutEvent(task.userId, target.sessionId())
            .andThen { tasks.upsert(updated) }
            .map { updated }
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
            verifyCanCheck(task, target, recorded).andThen {
                tasks.upsert(updated).andThen {
                    if (completedOn == null) {
                        AppResult.Success(updated)
                    } else {
                        val command = CompleteOccurrenceCommand(task.userId, target, ExecutionStatus.DONE)
                        // `verifyCanCheck` already proved this tombstone (if any) is a plain
                        // completion safe to resurrect, not an unrelated detailed record.
                        val restoreUndone = recorded?.sync?.isDeleted == true
                        complete.executeWithoutEvent(command, restoreUndone).map { updated }
                    }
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
        val isMoveMarker =
            recorded != null &&
                recorded.status == ExecutionStatus.RESCHEDULED &&
                recorded.userId == task.userId &&
                recorded.sourceType == target.sourceType &&
                recorded.sourceId == task.id.value &&
                recorded.date == target.date &&
                recorded.notes.isNullOrBlank()
        return when {
            recorded == null -> AppResult.Success(Unit)
            // Only a plain DONE completion with no manual notes/metrics resurrects silently -
            // see `verifyCanResurrect`'s KDoc for why a tombstone alone isn't proof of provenance.
            recorded.sync.isDeleted ->
                isPlainCompletion(recorded).andThen { if (it) AppResult.Success(Unit) else conflict }
            !isMoveMarker -> conflict
            else ->
                sessions.getMetricValuesForSession(recorded.id).andThen { metrics ->
                    if (metrics.isEmpty()) AppResult.Success(Unit) else conflict
                }
        }
    }
}
