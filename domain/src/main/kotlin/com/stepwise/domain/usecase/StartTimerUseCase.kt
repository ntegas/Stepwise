package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBus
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
import kotlinx.coroutines.flow.first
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
 * **Resumes any already-running Timer for this Activity, not only today's own** — DEV-026
 * review (logic reviewer), HIGH: `ARCHITECTURE.md` §19.8 states the invariant as "if an
 * in-progress Session already exists for that Activity, it's resumed/shown rather than a second
 * one created," with no "today" qualifier; the first draft only ever checked the Session at
 * *today's own* deterministic id, so a Timer left running from a prior day (an explicitly
 * accepted product state, `ADR-018`: "no auto-expiry") was invisible to this check, letting a
 * second, genuinely distinct `IN_PROGRESS` Session be created for the same Activity. [execute]
 * now looks across every Session for this Activity, any date, before deciding whether today's
 * own row even needs creating — the same self-defending idempotency
 * [CompleteOccurrenceUseCase] already has structurally, not merely relied on from the UI layer
 * (which previously only hid the Start button while a timer was active, a real gap once a future
 * Widget `ActionCallback` or a second, not-yet-synced device could call this directly).
 *
 * **Never silently overwrites an already-completed same-day Session** — DEV-026 review (logic +
 * user-flow reviewers), CRITICAL: the first draft's own guard only special-cased an existing
 * `IN_PROGRESS` row; any other live, non-deleted status (`DONE`/`PARTIAL`/`MISSED`/
 * `RESCHEDULED`/`CANCELLED` — e.g. from the Manual Entry dialog this same screen exposes) fell
 * through to an unconditional overwrite, silently flipping that completed record back to
 * `IN_PROGRESS` and discarding its canonical `status`/metric values with no warning. Worse,
 * [CancelTimerUseCase]'s own `IN_PROGRESS`-only guard was then trivially satisfied by this
 * Use Case's own prior overwrite, so Start-then-Cancel could tombstone an already-completed
 * Session — defeating that guard's own documented purpose. [startOrResume] now fails instead of
 * overwriting whenever a live, non-`IN_PROGRESS` same-day Session already exists; this is a
 * disclosed limit of the pre-existing one-Session-per-source-per-day identity scheme (DEV-009),
 * not a new one DEV-026 invents — a safe, visible failure instead of silent data loss, not a fix
 * to that underlying identity scheme itself (a real product question, tracked in
 * `/PROJECT_STATE.md`'s VERIFICATION DEBT rather than decided unilaterally here).
 *
 * **Correctly revives a same-day Session a user previously deleted**, unlike simply copying its
 * stale `sync` forward would: this Use Case explicitly clears `deletedAt` when overwriting an
 * existing *deleted* row, since the deterministic id this starts from is "this Activity, this
 * calendar day" identity, not a specific Session lifecycle — once the user deletes it, starting
 * again is a genuinely new attempt at the same identity, not a stale write that should be
 * rejected.
 */
class StartTimerUseCase(
    private val activityRepository: ActivityRepository,
    private val sessionRepository: SessionRepository,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
    private val domainEventBus: DomainEventBus,
) {
    suspend fun execute(
        userId: UserId,
        activityId: ActivityId,
        timeZone: TimeZone,
    ): AppResult<Session> =
        ActivityAccess.verifyOwnedActivity(activityRepository, userId, activityId).andThen {
            val running = findAnyRunningTimer(userId, activityId)
            if (running != null) {
                AppResult.Success(running)
            } else {
                val today = clock.todayIn(timeZone)
                val sessionId = SessionIdentity.deterministicId(ExecutableKind.ACTIVITY, activityId.value, today)
                sessionRepository.getById(sessionId).andThen { existing ->
                    verifySessionOwnership(existing, userId).andThen {
                        startOrResume(userId, activityId, today, sessionId, existing)
                    }
                }
            }
        }

    /** Any date, not just today - see this class's own KDoc for why. */
    private suspend fun findAnyRunningTimer(
        userId: UserId,
        activityId: ActivityId,
    ): Session? =
        sessionRepository
            .observeForSource(ExecutableKind.ACTIVITY, activityId.value)
            .first()
            .firstOrNull { it.userId == userId && it.status == ExecutionStatus.IN_PROGRESS }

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
        // findAnyRunningTimer already handled the IN_PROGRESS case above - anything live here is
        // a completed/terminal record from today that Start must never silently overwrite.
        if (existing != null && !existing.sync.isDeleted) {
            return AppResult.Failure(
                AppError.Domain(
                    "This Activity already has a completed Session today - edit or delete it " +
                        "from Session history first",
                ),
            )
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
        return sessionRepository
            .upsertSessionWithMetricValues(session, metricValues = emptyList())
            .map { session }
            .onSuccess { domainEventBus.publish(DomainEvent.DataChanged(entityKind = "ActiveTimer")) }
    }
}
