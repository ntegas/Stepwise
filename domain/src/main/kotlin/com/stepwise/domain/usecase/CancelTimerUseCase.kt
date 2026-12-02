package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.SessionRepository

/**
 * Cancel — discards a running Timer without creating a completed Session (`ADR-018`). A thin
 * wrapper over the already-existing [DeleteSessionUseCase] (tombstone pattern) rather than a
 * second delete path, with one added guard: this only tombstones a Session that is still
 * [ExecutionStatus.IN_PROGRESS], so a mislabeled or stale Cancel action can never discard an
 * already-completed Session a [StopTimerUseCase] call (or any other completion) already wrote.
 */
class CancelTimerUseCase(
    private val sessionRepository: SessionRepository,
    private val deleteSessionUseCase: DeleteSessionUseCase,
) {
    suspend fun execute(
        userId: UserId,
        sessionId: SessionId,
    ): AppResult<Unit> =
        sessionRepository
            .getById(sessionId)
            .andThen { existing -> verifyCancelable(existing, userId) }
            .andThen { deleteSessionUseCase.execute(userId, sessionId) }

    private fun verifyCancelable(
        session: Session?,
        userId: UserId,
    ): AppResult<Unit> =
        when {
            session == null -> AppResult.Failure(AppError.Validation("Session not found", field = "sessionId"))
            session.userId != userId -> AppResult.Failure(AppError.Auth("Not authorized for this Session"))
            session.status != ExecutionStatus.IN_PROGRESS ->
                AppResult.Failure(AppError.Domain("Only a running Timer can be cancelled"))
            else -> AppResult.Success(Unit)
        }
}
