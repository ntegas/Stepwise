package com.stepwise.domain.repository

import com.stepwise.core.common.AppResult
import com.stepwise.core.model.RecurrenceOccurrenceId
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.UserId

data class CompositionUndoEntry(
    val sessionId: SessionId,
    val occurrenceId: RecurrenceOccurrenceId?,
    val occurrenceExisted: Boolean,
    val invalidated: Boolean = false,
)

interface CompositionUndoRepository {
    suspend fun record(
        userId: UserId,
        batchId: String,
        entries: List<CompositionUndoEntry>,
    ): AppResult<Unit>

    suspend fun entries(
        userId: UserId,
        batchId: String,
    ): AppResult<List<CompositionUndoEntry>>

    suspend fun wasUndone(
        userId: UserId,
        sessionId: SessionId,
    ): AppResult<Boolean>

    suspend fun consume(
        userId: UserId,
        batchId: String,
        sessionId: SessionId,
    ): AppResult<Unit>
}
