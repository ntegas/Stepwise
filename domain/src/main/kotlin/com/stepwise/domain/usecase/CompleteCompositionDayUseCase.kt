package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.common.IdGenerator
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.OccurrenceIdentity
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.CompositionBatchTransaction
import com.stepwise.domain.repository.CompositionUndoEntry
import com.stepwise.domain.repository.CompositionUndoRepository
import com.stepwise.domain.repository.RecurrenceOccurrenceRepository
import com.stepwise.domain.repository.SessionRepository
import kotlinx.datetime.TimeZone

data class CompositionCompletion(
    val created: List<SessionId>,
    val preserved: List<SessionId>,
    val undoBatchId: String?,
)

@Suppress("LongParameterList") // Canonical write, receipt and transaction collaborators share one batch boundary.
class CompleteCompositionDayUseCase(
    private val getCompositionDay: GetCompositionDayUseCase,
    private val completeOccurrence: CompleteOccurrenceUseCase,
    private val sessions: SessionRepository,
    private val transaction: CompositionBatchTransaction,
    private val clock: Clock,
    private val events: DomainEventBus,
    private val occurrences: RecurrenceOccurrenceRepository,
    private val undo: CompositionUndoRepository,
    private val ids: IdGenerator,
    private val plannedTime: RoutinePlannedTime,
) {
    suspend fun execute(
        userId: UserId,
        compositionId: String,
        timeZone: TimeZone,
    ): AppResult<CompositionCompletion> =
        transaction
            .run {
                val today = clock.todayIn(timeZone)
                getCompositionDay.execute(userId, compositionId, today).andThen { day ->
                    if (day == null) {
                        AppResult.Failure(AppError.Validation("Composition unavailable for today", "compositionId"))
                    } else {
                        completePendingChildren(userId, day.scheduledChildren)
                    }
                }
            }.onSuccess { result ->
                if (result.created.isNotEmpty()) events.publish(DomainEvent.DataChanged(entityKind = "Session"))
            }

    private suspend fun completePendingChildren(
        userId: UserId,
        children: List<ScheduledChild>,
    ): AppResult<CompositionCompletion> {
        val created = mutableListOf<CompositionUndoEntry>()
        val preserved = mutableListOf<SessionId>()
        for (child in children.filterNot { it.skipped }) {
            when (val result = completeIfPending(userId, child)) {
                is AppResult.Failure -> return result
                is AppResult.Success -> {
                    val (sessionId, entry) = result.value
                    if (entry == null) preserved += sessionId else created += entry
                }
            }
        }
        return recordReceipt(userId, created, preserved)
    }

    private suspend fun completeIfPending(
        userId: UserId,
        child: ScheduledChild,
    ): AppResult<Pair<SessionId, CompositionUndoEntry?>> {
        val sessionId = child.linkedSessionId ?: child.target.sessionId()
        return sessions.getById(sessionId).andThen { existing ->
            when {
                existing == null && child.linkedSessionId != null ->
                    AppResult.Failure(AppError.Validation("Linked execution is unavailable", "sessionId"))
                existing == null -> completeNewChild(userId, child, sessionId)
                existing.userId != userId ->
                    AppResult.Failure(AppError.Auth("Composition execution is unavailable"))
                !existing.matches(child.target) ->
                    AppResult.Failure(AppError.Validation("Session belongs to another action", "sessionId"))
                existing.sync.isDeleted ->
                    undo.wasUndone(userId, sessionId).andThen { wasUndone ->
                        if (wasUndone) {
                            completeNewChild(userId, child, sessionId, restoreUndone = true)
                        } else {
                            AppResult.Success(sessionId to null)
                        }
                    }
                else -> AppResult.Success(existing.id to null)
            }
        }
    }

    private suspend fun completeNewChild(
        userId: UserId,
        child: ScheduledChild,
        sessionId: SessionId,
        restoreUndone: Boolean = false,
    ): AppResult<Pair<SessionId, CompositionUndoEntry>> =
        prepareUndoEntry(child.target, sessionId, restoreUndone).andThen { entry ->
            plannedTime.entries(child.placement, ExecutionStatus.DONE).andThen { readings ->
                val command = CompleteOccurrenceCommand(userId, child.target, ExecutionStatus.DONE, readings)
                completeOccurrence
                    .executeWithoutEvent(command, restoreUndone)
                    .map { session -> session.id to entry.copy(sessionId = session.id) }
            }
        }

    private suspend fun prepareUndoEntry(
        target: CompletionTarget,
        sessionId: SessionId,
        restoreUndone: Boolean,
    ): AppResult<CompositionUndoEntry> {
        if (target !is CompletionTarget.Recurring) {
            return AppResult.Success(CompositionUndoEntry(sessionId, null, occurrenceExisted = false))
        }
        val occurrenceId = OccurrenceIdentity.deterministicId(target.recurrenceRuleId, target.date)
        return occurrences.getById(occurrenceId).andThen { existing ->
            val deleted = existing?.sync?.isDeleted == true
            val linkedOrSkipped = existing?.let { it.skipped || it.sessionId != null } == true
            val unavailable = linkedOrSkipped || (deleted && !restoreUndone)
            if (unavailable) {
                AppResult.Failure(AppError.Validation("Occurrence cannot be completed in this batch", "occurrence"))
            } else {
                val existed = existing != null && !deleted
                AppResult.Success(CompositionUndoEntry(sessionId, occurrenceId, occurrenceExisted = existed))
            }
        }
    }

    private suspend fun recordReceipt(
        userId: UserId,
        created: List<CompositionUndoEntry>,
        preserved: List<SessionId>,
    ): AppResult<CompositionCompletion> {
        if (created.isEmpty()) return AppResult.Success(CompositionCompletion(emptyList(), preserved, null))
        val batchId = ids.newId()
        return undo.record(userId, batchId, created).map {
            CompositionCompletion(created.map { it.sessionId }, preserved, batchId)
        }
    }
}
