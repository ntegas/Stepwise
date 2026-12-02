package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.SessionRepository
import kotlin.time.DurationUnit

/**
 * Save — finalizes a running Timer (`ADR-018`) by computing its elapsed duration and delegating
 * the actual write to the already-existing [CompleteOccurrenceUseCase] (`ARCHITECTURE.md`
 * §19.3's "the one entry point... a second path physically impossible to compile") rather than
 * opening a second write path. [CompleteOccurrenceUseCase]'s own `Session` reconstruction never
 * names `startedAt`/`pausedAt`, so finalizing a Timer this way correctly reads them back `null`
 * once [CompleteOccurrenceUseCase.execute] returns, with no change needed to that
 * already-reviewed class.
 *
 * [CompleteOccurrenceUseCase.execute] resolves to the exact same deterministic Session id
 * [StartTimerUseCase] already wrote to — same `(sourceType, sourceId, date)` seed
 * ([com.stepwise.core.model.SessionIdentity]) — so this finalizes the one row Start/Pause/Resume
 * were already updating, never a second Session for the same Timer run.
 *
 * [command].[StopTimerCommand.durationMetricId], if given, is resolved to the elapsed duration in
 * minutes (`metrics.duration_minutes`'s own canonical unit, `/DATA_MODEL.md`) and merged into
 * [StopTimerCommand.metricValues] — an explicit entry for the same metric in [metricValues]
 * overrides the computed elapsed value rather than being silently dropped, since a user reviewing
 * the Timer before Save may have corrected it by hand.
 */
class StopTimerUseCase(
    private val sessionRepository: SessionRepository,
    private val completeOccurrenceUseCase: CompleteOccurrenceUseCase,
    private val clock: Clock,
) {
    suspend fun execute(command: StopTimerCommand): AppResult<Session> =
        sessionRepository
            .getById(command.sessionId)
            .andThen { existing -> verifyRunning(existing, command.userId) }
            .andThen { session -> complete(session, command) }

    private fun verifyRunning(
        session: Session?,
        userId: UserId,
    ): AppResult<Session> =
        when {
            session == null -> AppResult.Failure(AppError.Validation("Session not found", field = "sessionId"))
            session.userId != userId -> AppResult.Failure(AppError.Auth("Not authorized for this Session"))
            session.sync.isDeleted -> AppResult.Failure(AppError.Domain("Cannot stop a deleted Session"))
            session.status != ExecutionStatus.IN_PROGRESS -> AppResult.Failure(AppError.Domain("Timer is not running"))
            else -> AppResult.Success(session)
        }

    private suspend fun complete(
        session: Session,
        command: StopTimerCommand,
    ): AppResult<Session> {
        val startedAt = requireNotNull(session.startedAt) { "An IN_PROGRESS Session must have startedAt" }
        val elapsed = (session.pausedAt ?: clock.now()) - startedAt
        val metricValues = mergeDurationEntry(command, elapsed.toDouble(DurationUnit.MINUTES))
        val target = CompletionTarget.OneOff(session.sourceType, session.sourceId, session.date)
        val completionCommand =
            CompleteOccurrenceCommand(
                userId = command.userId,
                target = target,
                status = command.status,
                metricValues = metricValues,
                notes = command.notes ?: session.notes,
            )
        return completeOccurrenceUseCase.execute(completionCommand)
    }

    private fun mergeDurationEntry(
        command: StopTimerCommand,
        elapsedMinutes: Double,
    ): List<MetricEntry> {
        val durationMetricId = command.durationMetricId
        val alreadyPresent = durationMetricId != null && command.metricValues.any { it.metricId == durationMetricId }
        return if (durationMetricId == null || alreadyPresent) {
            command.metricValues
        } else {
            val durationEntry =
                MetricEntry(metricId = durationMetricId, plannedValue = null, actualValue = elapsedMinutes)
            command.metricValues + durationEntry
        }
    }
}

/**
 * @param durationMetricId the [MetricId] (an Activity-scoped `duration_minutes` metric) the
 *   Timer's own elapsed time is logged against, if any - an Activity has no entity-level default
 *   metric ([MetricResolver]'s own rule), so the caller names which one the running Timer counts
 *   toward. `null` means Save logs only [metricValues] with no automatic duration entry.
 */
data class StopTimerCommand(
    val userId: UserId,
    val sessionId: SessionId,
    val status: ExecutionStatus = ExecutionStatus.DONE,
    val durationMetricId: MetricId? = null,
    val metricValues: List<MetricEntry> = emptyList(),
    val notes: String? = null,
)
