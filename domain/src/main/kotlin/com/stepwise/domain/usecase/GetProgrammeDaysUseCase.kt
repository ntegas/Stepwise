package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.CompositionRepository
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

data class ProgrammeDay(
    val day: CompositionDay,
    val outcome: CompositionOutcome,
    val children: List<ProgrammeChildOutcome>,
)

data class ProgrammeChildOutcome(
    val child: ScheduledChild,
    val status: ExecutionStatus?,
)

/**
 * [GetRoutineDaysUseCase]'s own sibling for [com.stepwise.core.model.CompositionKind.PROGRAMME]
 * (FB-W07) - same shared dated projection for Today/Plan, reusing
 * [GetCompositionOutcomeUseCase.readDay] (the same scheduled-children/outcome computation
 * [GetRoutineDaysUseCase] already uses - that logic never branches on [CompositionKind], only on
 * the [CompositionDay] it's handed). Returns [ProgrammeDay]/[ProgrammeChildOutcome] rather than
 * the Routine-named types `readDay` happens to return internally, so a Programme-specific caller
 * never has to read a value through a type named after the other kind.
 *
 * Deliberately only projects [CompositionDay.scheduledChildren] here, matching
 * [GetRoutineDaysUseCase] exactly - on-demand access to [CompositionDay.onDemandChildren] (the
 * part of §79 that's actually new relative to Routine) is a separate read, not a dated projection,
 * and belongs on the surface that offers it (the Library/on-demand UI), not this Today/Plan one.
 */
class GetProgrammeDaysUseCase(
    private val compositions: CompositionRepository,
    private val days: GetCompositionDayUseCase,
    private val outcomes: GetCompositionOutcomeUseCase,
    private val clock: Clock,
) {
    suspend fun execute(
        userId: UserId,
        date: LocalDate,
        timeZone: TimeZone,
    ): AppResult<List<ProgrammeDay>> =
        compositions.getProgrammeIds(userId).andThen { ids ->
            val programmes = mutableListOf<ProgrammeDay>()
            val pastDay = date < clock.todayIn(timeZone)
            for (id in ids) {
                val next =
                    days.execute(userId, id, date).andThen { day ->
                        if (day == null) AppResult.Success(null) else outcomes.readDay(userId, day, pastDay)
                    }
                when (next) {
                    is AppResult.Failure -> return next
                    is AppResult.Success -> next.value?.let { programmes.add(it.toProgrammeDay()) }
                }
            }
            AppResult.Success(programmes)
        }

    private fun RoutineDay.toProgrammeDay(): ProgrammeDay =
        ProgrammeDay(day, outcome, children.map { ProgrammeChildOutcome(it.child, it.status) })
}
