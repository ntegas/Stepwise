package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Session
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.CompositionBatchTransaction
import com.stepwise.domain.repository.CompositionUndoRepository
import com.stepwise.domain.repository.SessionRepository
import kotlinx.datetime.LocalDate

data class MarkProgrammeChildCommand(
    val userId: UserId,
    val programmeId: String,
    val date: LocalDate,
    val target: CompletionTarget,
    val status: ExecutionStatus,
)

/**
 * [MarkRoutineChildUseCase]'s own sibling for [CompositionKind.PROGRAMME] (FB-W07), sharing the
 * identical session-matching/undo/detailed-execution logic. The one real difference: a
 * Programme's defining feature over Routine is on-demand access (§79), so eligibility also
 * accepts a match in [CompositionDay.onDemandChildren], not only [CompositionDay.scheduledChildren]
 * - an on-demand child has no `skipped`/`linkedSessionId` state to check (it's not dated at all).
 */
@Suppress("LongParameterList") // Eligibility and preservation reads must share the canonical write transaction.
class MarkProgrammeChildUseCase(
    private val days: GetCompositionDayUseCase,
    private val complete: CompleteOccurrenceUseCase,
    private val sessions: SessionRepository,
    private val undo: CompositionUndoRepository,
    private val transaction: CompositionBatchTransaction,
    private val events: DomainEventBus,
) {
    suspend fun execute(command: MarkProgrammeChildCommand): AppResult<Unit> =
        transaction
            .run { verifyPlacement(command).andThen { markCurrentSession(command) } }
            .onSuccess { changed ->
                if (changed) events.publish(DomainEvent.DataChanged(entityKind = "Session"))
            }.map { }

    private suspend fun verifyPlacement(command: MarkProgrammeChildCommand): AppResult<Unit> =
        days.execute(command.userId, command.programmeId, command.date).andThen { day ->
            val scheduled = day?.scheduledChildren?.singleOrNull { it.target == command.target && !it.skipped }
            val onDemand = day?.onDemandChildren?.singleOrNull { it.target == command.target }
            val validStatus = command.status in quickStatuses
            val linked = scheduled?.linkedSessionId
            val eligible = day?.kind == CompositionKind.PROGRAMME && (scheduled != null || onDemand != null)
            val linkMatches = linked == null || linked == command.target.sessionId()
            if (!validStatus || !eligible || !linkMatches) {
                AppResult.Failure(AppError.Validation("Programme action is unavailable", "status"))
            } else {
                AppResult.Success(Unit)
            }
        }

    private suspend fun markCurrentSession(command: MarkProgrammeChildCommand): AppResult<Boolean> {
        val id = command.target.sessionId()
        return sessions.getById(id).andThen { session ->
            when {
                session == null -> write(command)
                session.userId != command.userId || !session.matches(command.target) ->
                    AppResult.Failure(AppError.Auth("Programme execution is unavailable"))
                session.sync.isDeleted ->
                    undo.wasUndone(command.userId, id).andThen { reverted ->
                        if (reverted) write(command, restoreUndone = true) else detailedExecution()
                    }
                session.status == command.status -> AppResult.Success(false)
                else -> markExisting(command, session)
            }
        }
    }

    private suspend fun markExisting(
        command: MarkProgrammeChildCommand,
        session: Session,
    ): AppResult<Boolean> =
        sessions.getMetricValuesForSession(session.id).andThen { metrics ->
            val hasDetails = metrics.any { !it.sync.isDeleted } || !session.notes.isNullOrBlank()
            if (hasDetails || session.status !in quickStatuses) detailedExecution() else write(command)
        }

    private suspend fun write(
        command: MarkProgrammeChildCommand,
        restoreUndone: Boolean = false,
    ): AppResult<Boolean> =
        complete
            .executeWithoutEvent(
                CompleteOccurrenceCommand(command.userId, command.target, command.status),
                restoreUndone,
            ).map { true }

    private fun detailedExecution(): AppResult.Failure =
        AppResult.Failure(AppError.Validation("This execution requires correction in its detail view", "status"))

    private companion object {
        val quickStatuses = setOf(ExecutionStatus.DONE, ExecutionStatus.MISSED, ExecutionStatus.PARTIAL)
    }
}
