package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.CompositionRepository
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

data class RoutineDay(
    val day: CompositionDay,
    val outcome: CompositionOutcome,
    val children: List<RoutineChildOutcome>,
)

data class RoutineChildOutcome(
    val child: ScheduledChild,
    val status: ExecutionStatus?,
)

/** Shared dated routine projection for Today and Plan. It reads only the revision active on the requested date. */
class GetRoutineDaysUseCase(
    private val compositions: CompositionRepository,
    private val days: GetCompositionDayUseCase,
    private val outcomes: GetCompositionOutcomeUseCase,
    private val clock: Clock,
) {
    suspend fun execute(
        userId: UserId,
        date: LocalDate,
        timeZone: TimeZone,
    ): AppResult<List<RoutineDay>> =
        compositions.getRoutineIds(userId).andThen { ids ->
            val routines = mutableListOf<RoutineDay>()
            val pastDay = date < clock.todayIn(timeZone)
            for (id in ids) {
                val next =
                    days.execute(userId, id, date).andThen { day ->
                        if (day == null) AppResult.Success(null) else outcomes.readDay(userId, day, pastDay)
                    }
                when (next) {
                    is AppResult.Failure -> return next
                    is AppResult.Success -> next.value?.let(routines::add)
                }
            }
            AppResult.Success(routines)
        }
}
