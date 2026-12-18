package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.common.plusDays
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.CompositionRevision
import com.stepwise.core.model.RecurrencePattern
import com.stepwise.core.model.UserId
import com.stepwise.core.model.occurrenceDatesIn
import com.stepwise.domain.repository.CompositionBatchTransaction
import com.stepwise.domain.repository.CompositionRepository
import com.stepwise.domain.repository.SaveCompositionRevisionCommand
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

data class RoutineShiftPreview internal constructor(
    val firstDate: LocalDate,
    val shiftedDate: LocalDate,
    internal val cutover: LocalDate,
    internal val revision: CompositionRevision,
)

internal fun CompositionRevision.shiftPreview(cutover: LocalDate): RoutineShiftPreview? {
    val shifted = shiftRoutinePlacements(placements, cutover) as? AppResult.Success ?: return null
    val first =
        shifted.value
            .mapNotNull { it.startsOn }
            .filter { it > cutover }
            .minOrNull()
    return first?.let { RoutineShiftPreview(it.plusDays(-1), it, cutover, this) }
}

class ShiftRoutineScheduleUseCase(
    private val compositions: CompositionRepository,
    private val transaction: CompositionBatchTransaction,
    private val clock: Clock,
    private val events: DomainEventBus,
) {
    suspend fun execute(
        userId: UserId,
        routineId: String,
        timeZone: TimeZone,
        preview: RoutineShiftPreview? = null,
    ): AppResult<Unit> =
        executeWithoutEvent(userId, routineId, timeZone, preview)
            .onSuccess { events.publish(DomainEvent.DataChanged(entityKind = "Composition")) }

    internal suspend fun executeWithoutEvent(
        userId: UserId,
        routineId: String,
        timeZone: TimeZone,
        preview: RoutineShiftPreview? = null,
    ): AppResult<Unit> {
        val cutover = clock.todayIn(timeZone).plusDays(1)
        return transaction.run {
            compositions.routineDayMoves(userId).andThen { moves ->
                val blocked = moves.any { it.routineId == routineId && (it.from >= cutover || it.to >= cutover) }
                if (blocked) {
                    AppResult.Failure(AppError.Validation("Routine has a pending day move", "schedule"))
                } else {
                    shiftRevision(userId, routineId, timeZone, cutover, preview)
                }
            }
        }
    }

    private suspend fun shiftRevision(
        userId: UserId,
        routineId: String,
        timeZone: TimeZone,
        cutover: LocalDate,
        preview: RoutineShiftPreview?,
    ): AppResult<Unit> =
        compositions.getRevisionAtDate(userId, routineId, cutover).andThen { routine ->
            val revision = routine?.revision
            if (routine?.kind != CompositionKind.ROUTINE || revision == null) {
                AppResult.Failure(AppError.Validation("Routine is unavailable", "routineId"))
            } else if (preview != null && (preview.cutover != cutover || preview.revision != revision)) {
                AppResult.Failure(AppError.Validation("Routine schedule changed", "schedule"))
            } else {
                saveShift(userId, routineId, timeZone, cutover, revision)
            }
        }

    private suspend fun saveShift(
        userId: UserId,
        routineId: String,
        timeZone: TimeZone,
        cutover: LocalDate,
        revision: CompositionRevision,
    ): AppResult<Unit> =
        shiftRoutinePlacements(revision.placements, cutover).andThen { shifted ->
            val command =
                SaveCompositionRevisionCommand(
                    userId,
                    routineId,
                    CompositionKind.ROUTINE,
                    revision.title,
                    shifted,
                    timeZone,
                    expectedEffectiveOn = cutover,
                )
            compositions.saveNextRevision(command).map { }
        }
}

internal fun shiftRoutinePlacements(
    placements: List<CompositionPlacement>,
    cutover: LocalDate,
): AppResult<List<CompositionPlacement>> {
    if (placements.any { !it.shiftable() }) {
        return AppResult.Failure(AppError.Validation("This routine schedule cannot be shifted", "schedule"))
    }
    val remaining = placements.mapNotNull { it.firstRemainingDate(cutover)?.let { first -> it to first } }
    // FB-W08/W09 logic review (HIGH): this previously only checked "every remaining placement
    // looks alike" (same first date + same endsOn across all of them), which is true - and wrongly
    // rejects a real shift - for a single *bounded* daily placement too, since "distinct().size == 1"
    // is trivially true for one element regardless of its own endsOn. The actual no-op condition is
    // narrower: a daily/EveryNDays(1) placement with no endsOn covers every day forever, so shifting
    // it changes nothing; one with an endsOn slides its whole window and is a real, different shift.
    val sameDailyPlan =
        remaining.isNotEmpty() &&
            remaining.all { (placement, _) -> placement.isDaily() && placement.endsOn == null }
    return if (remaining.isEmpty() || sameDailyPlan) {
        AppResult.Failure(AppError.Validation("This routine has no changing schedule to shift", "schedule"))
    } else {
        AppResult.Success(shiftPlacements(placements, remaining.toMap()))
    }
}

private fun shiftPlacements(
    placements: List<CompositionPlacement>,
    firstDates: Map<CompositionPlacement, LocalDate>,
): List<CompositionPlacement> =
    placements.map { placement ->
        val first = firstDates[placement]
        if (first == null) {
            placement
        } else {
            placement.copy(
                pattern = placement.pattern.shiftWeekdays(),
                startsOn = first.plusDays(1),
                endsOn = placement.endsOn?.plusDays(1),
            )
        }
    }

private fun RecurrencePattern?.shiftWeekdays(): RecurrencePattern? =
    if (this is RecurrencePattern.Weekly) {
        val weekdays = DayOfWeek.values()
        RecurrencePattern.Weekly(daysOfWeek.map { weekday -> weekdays[(weekday.ordinal + 1) % weekdays.size] }.toSet())
    } else {
        this
    }

private fun CompositionPlacement.isDaily(): Boolean =
    pattern == RecurrencePattern.Daily || (pattern as? RecurrencePattern.EveryNDays)?.intervalDays == 1

private fun CompositionPlacement.shiftable(): Boolean =
    ruleId == null &&
        when (val recurrence = pattern) {
            null, RecurrencePattern.Daily -> true
            is RecurrencePattern.EveryNDays -> recurrence.intervalDays > 0
            is RecurrencePattern.Weekly -> recurrence.daysOfWeek.isNotEmpty()
            else -> false
        }

private fun CompositionPlacement.firstRemainingDate(cutover: LocalDate): LocalDate? {
    val start = startsOn ?: return null
    val earliest = maxOf(start, cutover)
    val first =
        when (val recurrence = pattern) {
            null -> start.takeIf { it >= cutover }
            // FB-W08/W09 architecture review (HIGH): this used to hand-roll the same modular-
            // arithmetic "next date satisfying (date - anchor) % interval == 0" RecurrenceDateGenerator
            // already owns (DEVELOPMENT_PROTOCOL.md rule A7: one component owns recurrence-date math,
            // never reimplemented separately) - a window of exactly intervalDays days starting at
            // `earliest` always contains precisely one occurrence, by the same periodicity the
            // generator itself relies on.
            is RecurrencePattern.EveryNDays -> {
                val window = earliest..earliest.plusDays(recurrence.intervalDays)
                recurrence.occurrenceDatesIn(start, endsOn, window).firstOrNull()
            }
            is RecurrencePattern.Weekly -> {
                val window = earliest..earliest.plusDays(DayOfWeek.values().size - 1)
                recurrence.occurrenceDatesIn(start, endsOn, window).firstOrNull()
            }
            else -> earliest
        }
    val end = endsOn
    return first?.takeUnless { end != null && it > end }
}
