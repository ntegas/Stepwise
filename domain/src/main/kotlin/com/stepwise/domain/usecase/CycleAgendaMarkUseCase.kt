package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Session
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.TaskWithStatus
import com.stepwise.core.model.TodayItem
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.CompositionBatchTransaction
import com.stepwise.domain.repository.RecurrenceRuleRepository
import com.stepwise.domain.repository.SessionRepository
import com.stepwise.domain.repository.TaskRepository
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDate

/**
 * One tap advances exactly the result the user saw. Reading and writing inside the same transaction
 * prevents a stale double tap from advancing twice or erasing details just entered elsewhere.
 * A one-off moved after completion retains its original Session identity until the mark is cleared.
 */
@Suppress("LongParameterList") // Reads and writes share the same transaction, followed by one refresh.
class CycleAgendaMarkUseCase(
    private val sessionRepository: SessionRepository,
    private val deleteSession: DeleteSessionUseCase,
    private val complete: CompleteOccurrenceUseCase,
    private val transaction: CompositionBatchTransaction,
    private val events: DomainEventBus,
    private val tasks: TaskRepository,
    private val rules: RecurrenceRuleRepository,
) {
    suspend fun execute(
        userId: UserId,
        item: TodayItem,
    ): AppResult<Unit> {
        val target = item.toCompletionTarget()
        val original =
            if (target is CompletionTarget.OneOff) target.copy(date = item.recordedDate ?: target.date) else target
        if (item.hasChecklist || (item.isCompleted && item.recordedStatus == null)) return requiresDetailView()
        return cycle(userId, original, item.recordedStatus, item.date)
    }

    suspend fun execute(
        userId: UserId,
        row: TaskWithStatus,
        today: LocalDate,
    ): AppResult<Unit> {
        val date = row.recordedDate ?: row.task.date ?: today
        val target = CompletionTarget.OneOff(ExecutableKind.TASK, row.task.id.value, date)
        return cycle(userId, target, row.recordedStatus, row.task.date, fromList = true)
    }

    private suspend fun cycle(
        userId: UserId,
        target: CompletionTarget,
        expected: ExecutionStatus?,
        displayDate: LocalDate?,
        fromList: Boolean = false,
    ): AppResult<Unit> =
        transaction
            .run {
                verifyPlainTask(userId, target, displayDate, fromList).andThen {
                    sessionRepository.getById(target.sessionId()).andThen { session ->
                        val current = session?.takeUnless { it.sync.isDeleted }
                        when {
                            session != null && (session.userId != userId || !session.matches(target)) ->
                                AppResult.Failure(AppError.Auth("Execution is unavailable"))
                            current?.status != expected -> requiresDetailView()
                            current == null -> write(userId, target, ExecutionStatus.DONE)
                            else -> correct(userId, target, current)
                        }
                    }
                }
            }.onSuccess { events.publish(DomainEvent.DataChanged(entityKind = "Session")) }

    private suspend fun verifyPlainTask(
        userId: UserId,
        target: CompletionTarget,
        displayDate: LocalDate?,
        fromList: Boolean,
    ): AppResult<Unit> {
        if (target.sourceType != ExecutableKind.TASK) return AppResult.Success(Unit)
        return TaskAccess.verifyOwnedTask(tasks, userId, TaskId(target.sourceId)).andThen { task ->
            val moved = target is CompletionTarget.OneOff && task.date != displayDate
            val repeating =
                fromList &&
                    rules
                        .observeForOwner(ExecutableKind.TASK, target.sourceId)
                        .first()
                        .any { it.userId == userId && !it.sync.isDeleted }
            val unavailable = task.archived || task.steps.isNotEmpty()
            if (moved || repeating || unavailable) {
                requiresDetailView()
            } else {
                AppResult.Success(Unit)
            }
        }
    }

    private suspend fun correct(
        userId: UserId,
        target: CompletionTarget,
        current: Session,
    ): AppResult<Unit> =
        sessionRepository.hasRecordedDetails(current).andThen { detailed ->
            when {
                detailed -> requiresDetailView()
                current.status == ExecutionStatus.DONE -> write(userId, target, ExecutionStatus.PARTIAL)
                current.status == ExecutionStatus.PARTIAL -> deleteSession.executeWithoutEvent(userId, current.id)
                current.status == ExecutionStatus.MISSED -> write(userId, target, ExecutionStatus.DONE)
                current.status == ExecutionStatus.RESCHEDULED && target is CompletionTarget.Recurring ->
                    write(userId, target, ExecutionStatus.DONE)
                else -> requiresDetailView()
            }
        }

    private suspend fun write(
        userId: UserId,
        target: CompletionTarget,
        status: ExecutionStatus,
    ): AppResult<Unit> = complete.executeWithoutEvent(CompleteOccurrenceCommand(userId, target, status)).map { }
}
