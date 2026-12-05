package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.CompositionBatchTransaction
import com.stepwise.domain.repository.SessionRepository
import kotlinx.datetime.TimeZone

data class CompositionCompletion(
    val created: List<SessionId>,
    val preserved: List<SessionId>,
)

class CompleteCompositionDayUseCase(
    private val getCompositionDay: GetCompositionDayUseCase,
    private val completeOccurrence: CompleteOccurrenceUseCase,
    private val sessions: SessionRepository,
    private val transaction: CompositionBatchTransaction,
    private val clock: Clock,
    private val events: DomainEventBus,
) {
    suspend fun execute(
        userId: UserId,
        compositionId: String,
        timeZone: TimeZone,
    ): AppResult<CompositionCompletion> =
        transaction
            .run {
                val today = clock.todayIn(timeZone)
                getCompositionDay.execute(userId, compositionId, today).andThen { day ->
                    if (day == null) {
                        AppResult.Failure(AppError.Validation("Composition unavailable for today", "compositionId"))
                    } else {
                        completePendingChildren(userId, day.scheduledChildren)
                    }
                }
            }.onSuccess { result ->
                if (result.created.isNotEmpty()) events.publish(DomainEvent.DataChanged(entityKind = "Session"))
            }

    private suspend fun completePendingChildren(
        userId: UserId,
        children: List<ScheduledChild>,
    ): AppResult<CompositionCompletion> {
        val created = mutableListOf<SessionId>()
        val preserved = mutableListOf<SessionId>()
        for (child in children.filterNot { it.skipped }) {
            when (val result = completeIfPending(userId, child)) {
                is AppResult.Failure -> return result
                is AppResult.Success -> {
                    val (sessionId, written) = result.value
                    if (written) created += sessionId else preserved += sessionId
                }
            }
        }
        return AppResult.Success(CompositionCompletion(created, preserved))
    }

    private suspend fun completeIfPending(
        userId: UserId,
        child: ScheduledChild,
    ): AppResult<Pair<SessionId, Boolean>> {
        val sessionId = child.linkedSessionId ?: child.target.sessionId()
        return sessions.getById(sessionId).andThen { existing ->
            when {
                existing == null && child.linkedSessionId != null ->
                    AppResult.Failure(AppError.Validation("Linked execution is unavailable", "sessionId"))
                existing == null ->
                    completeOccurrence
                        .executeWithoutEvent(CompleteOccurrenceCommand(userId, child.target, ExecutionStatus.DONE))
                        .map { it.id to true }
                existing.userId != userId ->
                    AppResult.Failure(AppError.Auth("Composition execution is unavailable"))
                !existing.matches(child.target) ->
                    AppResult.Failure(AppError.Validation("Session belongs to another action", "sessionId"))
                else -> AppResult.Success(existing.id to false)
            }
        }
    }
}
