package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.SessionRepository
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

enum class CompositionOutcome {
    EMPTY,
    PENDING,
    DONE,
    PARTIAL,
    MISSED,
}

class GetCompositionOutcomeUseCase(
    private val getCompositionDay: GetCompositionDayUseCase,
    private val sessionRepository: SessionRepository,
    private val clock: Clock,
) {
    suspend fun execute(
        userId: UserId,
        compositionId: String,
        date: LocalDate,
        timeZone: TimeZone,
    ): AppResult<CompositionOutcome?> =
        getCompositionDay.execute(userId, compositionId, date).andThen { day ->
            if (day == null) {
                AppResult.Success(null)
            } else {
                readDay(userId, day, date < clock.todayIn(timeZone)).map { it.outcome }
            }
        }

    internal suspend fun readDay(
        userId: UserId,
        day: CompositionDay,
        pastDay: Boolean,
    ): AppResult<RoutineDay> {
        val children = mutableListOf<RoutineChildOutcome>()
        for (child in day.scheduledChildren.filterNot { it.skipped }) {
            when (val result = readOutcome(userId, child.target, child.linkedSessionId ?: child.target.sessionId())) {
                is AppResult.Failure -> return result
                is AppResult.Success ->
                    if (result.value !=
                        ExecutionStatus.CANCELLED
                    ) {
                        children.add(RoutineChildOutcome(child, result.value))
                    }
            }
        }
        val outcome = summarize(children.map { it.status }, pastDay)
        return AppResult.Success(RoutineDay(day, outcome, children))
    }

    internal suspend fun readOutcome(
        userId: UserId,
        target: CompletionTarget,
        sessionId: SessionId = target.sessionId(),
    ): AppResult<ExecutionStatus?> =
        sessionRepository.getById(sessionId).andThen { session ->
            when {
                session == null || session.sync.isDeleted -> AppResult.Success(null)
                session.userId != userId -> AppResult.Failure(AppError.Auth("Composition execution is unavailable"))
                !session.matches(target) ->
                    AppResult.Failure(AppError.Validation("Session belongs to another action", "sessionId"))
                else -> AppResult.Success(session.status)
            }
        }

    private fun summarize(
        outcomes: List<ExecutionStatus?>,
        pastDay: Boolean,
    ): CompositionOutcome =
        when {
            outcomes.isEmpty() -> CompositionOutcome.EMPTY
            outcomes.all { it == ExecutionStatus.DONE } -> CompositionOutcome.DONE
            outcomes.any { it == ExecutionStatus.DONE || it == ExecutionStatus.PARTIAL } -> CompositionOutcome.PARTIAL
            pastDay -> CompositionOutcome.MISSED
            else -> CompositionOutcome.PENDING
        }
}

internal fun Session.matches(target: CompletionTarget): Boolean =
    sourceType == target.sourceType && sourceId == target.sourceId && date == target.date
