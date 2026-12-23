package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.CompositionBatchTransaction
import com.stepwise.domain.repository.CompositionUndoEntry
import com.stepwise.domain.repository.CompositionUndoRepository
import com.stepwise.domain.repository.RecurrenceOccurrenceRepository
import com.stepwise.domain.repository.SessionRepository

data class CompositionUndoResult(
    val undone: List<SessionId>,
    val preserved: List<SessionId>,
)

@Suppress("LongParameterList") // The existing deletion, occurrence and receipt operations share one transaction.
class UndoCompositionCompletionUseCase(
    private val undo: CompositionUndoRepository,
    private val deleteSession: DeleteSessionUseCase,
    private val sessions: SessionRepository,
    private val occurrences: RecurrenceOccurrenceRepository,
    private val transaction: CompositionBatchTransaction,
    private val clock: Clock,
    private val events: DomainEventBus,
) {
    suspend fun execute(
        userId: UserId,
        batchId: String,
    ): AppResult<CompositionUndoResult> =
        transaction
            .run { undo.entries(userId, batchId).andThen { undoEntries(userId, batchId, it) } }
            .onSuccess { result ->
                if (result.undone.isNotEmpty()) events.publish(DomainEvent.DataChanged(entityKind = "Session"))
            }

    private suspend fun undoEntries(
        userId: UserId,
        batchId: String,
        entries: List<CompositionUndoEntry>,
    ): AppResult<CompositionUndoResult> {
        val undone = mutableListOf<SessionId>()
        val preserved = mutableListOf<SessionId>()
        for (entry in entries) {
            when (val result = undoEntry(userId, batchId, entry)) {
                is AppResult.Failure -> return result
                is AppResult.Success -> if (result.value) undone += entry.sessionId else preserved += entry.sessionId
            }
        }
        return AppResult.Success(CompositionUndoResult(undone, preserved))
    }

    private suspend fun undoEntry(
        userId: UserId,
        batchId: String,
        entry: CompositionUndoEntry,
    ): AppResult<Boolean> {
        if (entry.invalidated) return AppResult.Success(false)
        return sessions.getById(entry.sessionId).andThen { session ->
            when {
                session == null || session.sync.isDeleted -> AppResult.Success(false)
                session.userId != userId -> AppResult.Failure(AppError.Auth("Composition execution is unavailable"))
                else -> restoreAndDelete(userId, batchId, entry)
            }
        }
    }

    private suspend fun restoreAndDelete(
        userId: UserId,
        batchId: String,
        entry: CompositionUndoEntry,
    ): AppResult<Boolean> =
        restoreOccurrence(entry).andThen { restored ->
            if (!restored) {
                AppResult.Success(false)
            } else {
                deleteSession.executeWithoutEvent(userId, entry.sessionId, removeMetrics = true).andThen {
                    undo.consume(userId, batchId, entry.sessionId).map { true }
                }
            }
        }

    private suspend fun restoreOccurrence(entry: CompositionUndoEntry): AppResult<Boolean> {
        val id = entry.occurrenceId ?: return AppResult.Success(true)
        return occurrences.getById(id).andThen { occurrence ->
            if (occurrence == null || occurrence.sync.isDeleted || occurrence.sessionId != entry.sessionId) {
                AppResult.Success(false)
            } else {
                val now = clock.now()
                val deletedAt = now.takeUnless { entry.occurrenceExisted }
                val sync = occurrence.sync.copy(updatedAt = now, deletedAt = deletedAt)
                val restored = occurrence.copy(sessionId = null, sync = sync)
                occurrences.upsert(restored).map { true }
            }
        }
    }
}
