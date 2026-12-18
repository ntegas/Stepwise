package com.stepwise.data.repository

import com.stepwise.core.common.AppResult
import com.stepwise.core.database.CompositionUndoDao
import com.stepwise.core.database.CompositionUndoEntity
import com.stepwise.core.model.RecurrenceOccurrenceId
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.UserId
import com.stepwise.data.runCatchingDatabaseCall
import com.stepwise.domain.repository.CompositionUndoEntry
import com.stepwise.domain.repository.CompositionUndoRepository

class RoomCompositionUndoRepository(
    private val dao: CompositionUndoDao,
) : CompositionUndoRepository {
    override suspend fun record(
        userId: UserId,
        batchId: String,
        entries: List<CompositionUndoEntry>,
    ): AppResult<Unit> =
        runCatchingDatabaseCall {
            dao.insert(
                entries.map {
                    CompositionUndoEntity(
                        userId.value,
                        batchId,
                        it.sessionId.value,
                        it.occurrenceId?.value,
                        it.occurrenceExisted,
                        it.invalidated,
                    )
                },
            )
        }

    override suspend fun entries(
        userId: UserId,
        batchId: String,
    ): AppResult<List<CompositionUndoEntry>> =
        runCatchingDatabaseCall {
            dao.entries(userId.value, batchId).map {
                CompositionUndoEntry(
                    SessionId(it.sessionId),
                    it.occurrenceId?.let(::RecurrenceOccurrenceId),
                    it.occurrenceExisted,
                    it.invalidated,
                )
            }
        }

    override suspend fun wasUndone(
        userId: UserId,
        sessionId: SessionId,
    ): AppResult<Boolean> =
        runCatchingDatabaseCall {
            dao.wasUndone(userId.value, sessionId.value)
        }

    override suspend fun consume(
        userId: UserId,
        batchId: String,
        sessionId: SessionId,
    ): AppResult<Unit> =
        runCatchingDatabaseCall {
            dao.consume(userId.value, batchId, sessionId.value)
        }
}
