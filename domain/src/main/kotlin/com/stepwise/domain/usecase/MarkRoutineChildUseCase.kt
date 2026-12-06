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

data class MarkRoutineChildCommand(
    val userId: UserId,
    val routineId: String,
    val date: LocalDate,
    val target: CompletionTarget,
    val status: ExecutionStatus,
)

@Suppress("LongParameterList") // Eligibility and preservation reads must share the canonical write transaction.
class MarkRoutineChildUseCase(
    private val days: GetCompositionDayUseCase,
    private val complete: CompleteOccurrenceUseCase,
    private val sessions: SessionRepository,
    private val undo: CompositionUndoRepository,
    private val transaction: CompositionBatchTransaction,
    private val events: DomainEventBus,
) {
    suspend fun execute(command: MarkRoutineChildCommand): AppResult<Unit> =
        transaction
            .run { verifyPlacement(command).andThen { markCurrentSession(command) } }
            .onSuccess { changed ->
                if (changed) events.publish(DomainEvent.DataChanged(entityKind = "Session"))
            }.map { }

    private suspend fun verifyPlacement(command: MarkRoutineChildCommand): AppResult<Unit> =
        days.execute(command.userId, command.routineId, command.date).andThen { day ->
            val child = day?.scheduledChildren?.singleOrNull { it.target == command.target && !it.skipped }
            val validStatus = command.status in quickStatuses
            val linked = child?.linkedSessionId
            val eligible = day?.kind == CompositionKind.ROUTINE && child != null
            val linkMatches = linked == null || linked == command.target.sessionId()
            if (!validStatus || !eligible || !linkMatches) {
                AppResult.Failure(AppError.Validation("Routine action is unavailable", "status"))
            } else {
                AppResult.Success(Unit)
            }
        }

    private suspend fun markCurrentSession(command: MarkRoutineChildCommand): AppResult<Boolean> {
        val id = command.target.sessionId()
        return sessions.getById(id).andThen { session ->
            when {
                session == null -> write(command)
                session.userId != command.userId || !session.matches(command.target) ->
                    AppResult.Failure(AppError.Auth("Routine execution is unavailable"))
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
        command: MarkRoutineChildCommand,
        session: Session,
    ): AppResult<Boolean> =
        sessions.getMetricValuesForSession(session.id).andThen { metrics ->
            val hasDetails = metrics.any { !it.sync.isDeleted } || !session.notes.isNullOrBlank()
            if (hasDetails || session.status !in quickStatuses) detailedExecution() else write(command)
        }

    private suspend fun write(
        command: MarkRoutineChildCommand,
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
