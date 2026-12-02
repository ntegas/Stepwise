package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.IdGenerator
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SessionIdentity
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.ActivityRepository
import com.stepwise.domain.repository.SessionRepository
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

/**
 * Starts (or idempotently resumes) a Timer for an Activity (`ADR-012`, `ARCHITECTURE.md`
 * §19.8/§19.14) — writes a `sessions` row with `status = IN_PROGRESS`, `startedAt = now()` at
 * the same deterministic one-off Session id [CompleteOccurrenceUseCase] would later complete
 * ([SessionIdentity.deterministicId] for `(ACTIVITY, activityId, today)`), so [StopTimerUseCase]
 * finalizes this exact row through that already-existing engine rather than opening a second
 * write path.
 *
 * **Timer is Activity-only** — `PRODUCT_CANON.md` §34 ("Для временных Activities") and
 * `ARCHITECTURE.md` §19.14's own `StartTimerUseCase(activityId)` signature both scope this to
 * Activity; Task/Habit have no Timer entry point.
 *
 * **Idempotent, not merely safe to retry**: a double-tap of Start never resets an
 * already-running Timer's `startedAt` (which would silently discard real elapsed time) — if an
 * `IN_PROGRESS` Session already exists for this Activity today, it is returned unchanged.
 *
 * **Correctly revives a same-day Session a user previously deleted**, unlike simply copying its
 * stale `sync` forward would: this Use Case explicitly clears `deletedAt` when overwriting an
 * existing (non-running) row, since the deterministic id this starts from is "this Activity, this
 * calendar day" identity, not a specific Session lifecycle — once the user deletes it, starting
 * again is a genuinely new attempt at the same identity, not a stale write that should be
 * rejected.
 */
class StartTimerUseCase(
    private val activityRepository: ActivityRepository,
    private val sessionRepository: SessionRepository,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
) {
    suspend fun execute(
        userId: UserId,
        activityId: ActivityId,
        timeZone: TimeZone,
    ): AppResult<Session> =
        ActivityAccess.verifyOwnedActivity(activityRepository, userId, activityId).andThen {
            val today = clock.todayIn(timeZone)
            val sessionId = SessionIdentity.deterministicId(ExecutableKind.ACTIVITY, activityId.value, today)
            sessionRepository.getById(sessionId).andThen { existing ->
                verifySessionOwnership(existing, userId).andThen {
                    startOrResume(userId, activityId, today, sessionId, existing)
                }
            }
        }

    private fun verifySessionOwnership(
        existing: Session?,
        userId: UserId,
    ): AppResult<Unit> {
        // Same local defense-in-depth check CompleteOccurrenceUseCase's own KDoc documents for
        // a pre-existing Session row at the same deterministic id - Room has no RLS of its own.
        if (existing != null && existing.userId != userId) {
            return AppResult.Failure(AppError.Auth("Not authorized for this Session"))
        }
        return AppResult.Success(Unit)
    }

    private suspend fun startOrResume(
        userId: UserId,
        activityId: ActivityId,
        today: LocalDate,
        sessionId: SessionId,
        existing: Session?,
    ): AppResult<Session> {
        if (existing != null && existing.status == ExecutionStatus.IN_PROGRESS && !existing.sync.isDeleted) {
            return AppResult.Success(existing)
        }
        val session =
            Session(
                id = sessionId,
                userId = userId,
                sourceType = ExecutableKind.ACTIVITY,
                sourceId = activityId.value,
                date = today,
                status = ExecutionStatus.IN_PROGRESS,
                clientEventId = existing?.clientEventId ?: idGenerator.newId(),
                notes = existing?.notes,
                startedAt = clock.now(),
                pausedAt = null,
                sync =
                    existing
                        ?.sync
                        ?.copy(updatedAt = clock.now(), deletedAt = null)
                        ?: SyncMetadata(updatedAt = clock.now(), version = 1, deletedAt = null),
            )
        return sessionRepository.upsertSessionWithMetricValues(session, metricValues = emptyList()).map { session }
    }
}
