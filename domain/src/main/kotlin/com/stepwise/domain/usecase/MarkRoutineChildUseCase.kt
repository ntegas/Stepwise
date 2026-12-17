package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.CompositionPlacement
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
    private val plannedTime: RoutinePlannedTime,
) {
    suspend fun execute(command: MarkRoutineChildCommand): AppResult<Unit> =
        transaction
            .run { verifyPlacement(command).andThen { placement -> markCurrentSession(command, placement) } }
            .onSuccess { changed ->
                if (changed) events.publish(DomainEvent.DataChanged(entityKind = "Session"))
            }.map { }

    private suspend fun verifyPlacement(command: MarkRoutineChildCommand): AppResult<CompositionPlacement> =
        days.execute(command.userId, command.routineId, command.date).andThen { day ->
            val child = day?.scheduledChildren?.singleOrNull { it.target == command.target && !it.skipped }
            val validDay = day?.kind == CompositionKind.ROUTINE && command.status in QUICK_COMPLETION_STATUSES
            val linked = child?.linkedSessionId
            val linkMatches = linked == null || linked == command.target.sessionId()
            if (!validDay || child == null || !linkMatches) {
                AppResult.Failure(AppError.Validation("Routine action is unavailable", "status"))
            } else {
                AppResult.Success(child.placement)
            }
        }

    private suspend fun markCurrentSession(
        command: MarkRoutineChildCommand,
        placement: CompositionPlacement,
    ): AppResult<Boolean> {
        val id = command.target.sessionId()
        return sessions.getById(id).andThen { session ->
            when {
                session == null -> write(command, placement)
                session.userId != command.userId || !session.matches(command.target) ->
                    AppResult.Failure(AppError.Auth("Routine execution is unavailable"))
                session.sync.isDeleted ->
                    undo.wasUndone(command.userId, id).andThen { reverted ->
                        if (reverted) write(command, placement, restoreUndone = true) else requiresDetailView()
                    }
                session.status == command.status -> AppResult.Success(false)
                else -> markExisting(command, session, placement)
            }
        }
    }

    private suspend fun markExisting(
        command: MarkRoutineChildCommand,
        session: Session,
        placement: CompositionPlacement,
    ): AppResult<Boolean> =
        plannedTime.hasProtectedDetails(sessions, session).andThen { hasDetails ->
            if (hasDetails || session.status !in QUICK_COMPLETION_STATUSES) {
                requiresDetailView()
            } else {
                write(command, placement)
            }
        }

    private suspend fun write(
        command: MarkRoutineChildCommand,
        placement: CompositionPlacement,
        restoreUndone: Boolean = false,
    ): AppResult<Boolean> =
        plannedTime.entries(placement, command.status).andThen { entries ->
            complete
                .executeWithoutEvent(
                    CompleteOccurrenceCommand(command.userId, command.target, command.status, metricValues = entries),
                    restoreUndone,
                ).map { true }
        }
}
