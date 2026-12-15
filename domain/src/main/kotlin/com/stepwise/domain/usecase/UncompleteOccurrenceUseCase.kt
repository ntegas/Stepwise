package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.SessionRepository

/**
 * Reverts a quick completion back to "not done" with one tap — the owner's 2026-12-15 protocol's
 * "marks must always be correctable" rule (`ERROR_REGISTER.md` ERR-004: `StepwiseCheckCircle` on
 * Today previously disabled itself permanently once `item.isCompleted`, with no way back short of
 * the item's detail/history screen). Tombstones the Session via [DeleteSessionUseCase] — the same
 * primitive [UndoCompositionCompletionUseCase] already reuses for Composition's own undo, so this
 * is not a new write path.
 *
 * Refuses, rather than silently discarding data, when the session carries details a blind tap
 * could lose, or isn't itself a quick-set status — the exact same
 * [hasRecordedDetails]/[QUICK_COMPLETION_STATUSES] gate [MarkRoutineChildUseCase] already
 * established for Routine children, generalized here for any occurrence instead of copied. The
 * caller should open the item's own detail/history view in that case — the existing correction
 * path for a rich result.
 */
class UncompleteOccurrenceUseCase(
    private val sessionRepository: SessionRepository,
    private val deleteSession: DeleteSessionUseCase,
) {
    suspend fun execute(
        userId: UserId,
        target: CompletionTarget,
    ): AppResult<Boolean> {
        val sessionId = target.sessionId()
        return sessionRepository.getById(sessionId).andThen { session ->
            when {
                session == null || session.sync.isDeleted -> AppResult.Success(false)
                session.userId != userId -> AppResult.Failure(AppError.Auth("Not authorized for this Session"))
                session.status !in QUICK_COMPLETION_STATUSES -> requiresDetailView()
                else ->
                    sessionRepository.hasRecordedDetails(session).andThen { hasDetails ->
                        if (hasDetails) requiresDetailView() else deleteSession.execute(userId, sessionId).map { true }
                    }
            }
        }
    }
}
