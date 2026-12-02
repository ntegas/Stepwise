package com.stepwise.domain.usecase

import com.stepwise.core.model.ActiveTimer
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Session
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.SessionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Reads the one currently-running Timer, reactively (`ARCHITECTURE.md` §19.8/§19.14) — App and
 * Widget both collect this same `Flow`, so a Timer started on either surface is the same Timer
 * on the other by construction (§19.3's own "App and Widget call the identical Use Case"
 * reasoning, applied here to a read rather than a write).
 *
 * [activityId] scopes the read to one Activity's own Timer
 * ([com.stepwise.domain.repository.SessionRepository.observeForSource] — correct and
 * unambiguous, since [StartTimerUseCase]'s own idempotency keeps at most one
 * `IN_PROGRESS` Session per Activity per day). `null` reads across every Session the user owns
 * ([SessionRepository.observeAll]) for a global "Timer running somewhere" indicator —
 * **no canonical doc states whether more than one Activity's Timer can run at once**, so if that
 * ever happens this returns an arbitrary one of them, not a list; disclosed here rather than
 * silently inventing a single-global-Timer lock [StartTimerUseCase] doesn't actually enforce.
 */
class GetActiveTimerUseCase(
    private val sessionRepository: SessionRepository,
) {
    fun execute(
        userId: UserId,
        activityId: ActivityId? = null,
    ): Flow<ActiveTimer?> {
        val sessions =
            if (activityId != null) {
                sessionRepository.observeForSource(ExecutableKind.ACTIVITY, activityId.value)
            } else {
                sessionRepository.observeAll(userId)
            }
        return sessions.map { list -> activeTimerFrom(list, userId) }
    }

    private fun activeTimerFrom(
        sessions: List<Session>,
        userId: UserId,
    ): ActiveTimer? =
        sessions
            .firstOrNull { it.userId == userId && it.status == ExecutionStatus.IN_PROGRESS && !it.sync.isDeleted }
            ?.let { session ->
                ActiveTimer(
                    sessionId = session.id,
                    sourceType = session.sourceType,
                    sourceId = session.sourceId,
                    startedAt = requireNotNull(session.startedAt) { "An IN_PROGRESS Session must have startedAt" },
                    pausedAt = session.pausedAt,
                )
            }
}
