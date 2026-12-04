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
import com.stepwise.core.model.elapsedTimerDuration
import com.stepwise.domain.repository.SessionRepository

/**
 * Resumes a paused Timer by shifting [Session.startedAt] forward by the paused duration and
 * clearing [Session.pausedAt] (`ADR-018`'s own mechanism) — keeps elapsed time
 * (`now() − startedAt`) a pure function of two stored timestamps, correctly excluding the paused
 * interval, without ever persisting a running-total counter (`/DATA_MODEL.md` §62/ADR-004).
 *
 * **Idempotent**: resuming a Timer that isn't actually paused is a no-op returning the unchanged
 * [Session], never shifting `startedAt` a second time for the same pause.
 */
class ResumeTimerUseCase(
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
            .andThen { session -> resume(session) }

    private fun verifyRunning(
        session: Session?,
        userId: UserId,
    ): AppResult<Session> =
        when {
            session == null -> AppResult.Failure(AppError.Validation("Session not found", field = "sessionId"))
            session.userId != userId -> AppResult.Failure(AppError.Auth("Not authorized for this Session"))
            session.sync.isDeleted -> AppResult.Failure(AppError.Domain("Cannot resume a deleted Session"))
            session.status != ExecutionStatus.IN_PROGRESS -> AppResult.Failure(AppError.Domain("Timer is not running"))
            else -> AppResult.Success(session)
        }

    private suspend fun resume(session: Session): AppResult<Session> {
        val pausedAt = session.pausedAt ?: return AppResult.Success(session)
        val startedAt = requireNotNull(session.startedAt) { "An IN_PROGRESS Session must have startedAt" }
        val now = clock.now()
        val shiftedStartedAt = now - elapsedTimerDuration(startedAt, pausedAt)
        val updated =
            session.copy(
                startedAt = shiftedStartedAt,
                pausedAt = null,
                sync = session.sync.copy(updatedAt = now),
            )
        return sessionRepository
            .upsertSessionWithMetricValues(updated, metricValues = emptyList())
            .map { updated }
            .onSuccess { domainEventBus.publish(DomainEvent.DataChanged(entityKind = "ActiveTimer")) }
    }
}
