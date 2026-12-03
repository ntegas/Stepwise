package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.SessionRepository

/**
 * Freezes a running Timer's elapsed time (`ADR-018`) by setting [Session.pausedAt] — the UI's
 * "Stop" action (entering Review) reuses this same Use Case rather than a third timestamp, since
 * freezing elapsed time is the whole mechanism either action needs; the Session stays
 * `IN_PROGRESS` throughout, so a process death during Pause or Review is still resumable.
 *
 * **Idempotent**: pausing an already-paused Timer is a no-op returning the unchanged [Session],
 * never overwriting the original `pausedAt` with a later one (which would silently discard
 * elapsed time the user already earned before the first Pause).
 */
class PauseTimerUseCase(
    private val sessionRepository: SessionRepository,
    private val clock: Clock,
    private val domainEventBus: DomainEventBus,
) {
    suspend fun execute(
        userId: UserId,
        sessionId: SessionId,
    ): AppResult<Session> =
        sessionRepository
            .getById(sessionId)
            .andThen { existing -> verifyRunning(existing, userId) }
            .andThen { session -> pause(session) }

    private fun verifyRunning(
        session: Session?,
        userId: UserId,
    ): AppResult<Session> =
        when {
            session == null -> AppResult.Failure(AppError.Validation("Session not found", field = "sessionId"))
            session.userId != userId -> AppResult.Failure(AppError.Auth("Not authorized for this Session"))
            session.sync.isDeleted -> AppResult.Failure(AppError.Domain("Cannot pause a deleted Session"))
            session.status != ExecutionStatus.IN_PROGRESS -> AppResult.Failure(AppError.Domain("Timer is not running"))
            else -> AppResult.Success(session)
        }

    private suspend fun pause(session: Session): AppResult<Session> {
        if (session.pausedAt != null) return AppResult.Success(session)
        val updated = session.copy(pausedAt = clock.now(), sync = session.sync.copy(updatedAt = clock.now()))
        return sessionRepository
            .upsertSessionWithMetricValues(updated, metricValues = emptyList())
            .map { updated }
            .onSuccess { domainEventBus.publish(DomainEvent.DataChanged(entityKind = "ActiveTimer")) }
    }
}
