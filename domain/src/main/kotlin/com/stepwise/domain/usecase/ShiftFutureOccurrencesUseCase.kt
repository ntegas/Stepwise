package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.IdGenerator
import com.stepwise.core.model.RecurrencePattern
import com.stepwise.core.model.RecurrenceRule
import com.stepwise.core.model.RecurrenceRuleId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.CompositionBatchTransaction
import com.stepwise.domain.repository.RecurrenceRuleRepository
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate

/**
 * FIX-10-15 #4 (reschedule-scope disambiguation, owner-approved 2026-12-15: "extend ADR-024's
 * mechanism") — the plain-[RecurrenceRule] counterpart to [ShiftRoutineScheduleUseCase]'s
 * Composition-only "shift remaining" (`ADR-024` decision 2). A Task/Activity/Habit occurrence's
 * single-occurrence reschedule already existed ([CompleteOccurrenceUseCase]'s
 * `rescheduledToDate`, unchanged by this class); this is the "this and all future occurrences"
 * half that was missing.
 *
 * **Why this can't just mutate [RecurrenceRule.startsOn] in place, the way [ShiftRoutineScheduleUseCase]
 * can for a Composition placement**: Composition protects history via revisioning (a day before
 * the shift's cutover always reads the pre-shift revision, `ADR-024` decision 3) — a plain
 * [RecurrenceRule] has no such mechanism, it's one mutable row. Mutating it in place would
 * retroactively change which dates the rule generates for *any* past query too (a past virtual
 * "missed" day could silently stop existing, corrupting historical execution-rate denominators).
 * Reuses the mechanism `ADR-027`/[SaveTaskWeekdaysUseCase] already established for this exact
 * problem instead: truncate the current rule's [RecurrenceRule.endsOn] to the day before the
 * shift point (so it keeps generating, unchanged, for every date before it — "preserves
 * originally planned past dates", `ADR-027`), and give everything from the shift point forward a
 * new rule row. **Not extracted into one shared helper with [SaveTaskWeekdaysUseCase.replaceFutureRule]**
 * — that function also replaces the pattern/time (a weekday-schedule edit), this one only ever
 * shifts dates under an unchanged pattern; forcing them through one parametrized function was
 * judged more confusing than two call sites following the same documented split shape, the same
 * trade-off [GoalProgressCalculator] already makes with one function per Goal progress mode
 * rather than one mega-function.
 *
 * **Scope restriction, carried over from `ADR-024`'s own [ShiftRoutineScheduleUseCase]
 * `shiftable()` rule, not invented here**: only `Daily`, `EveryNDays`, and `Weekly` patterns can
 * be shifted. `Monthly`/`Custom` are excluded — shifting "by N days" has no single obviously
 * correct meaning for either (which day of the month should a shifted Monthly land on; a
 * `Custom` RRULE's own day selection isn't expressible as a day offset at all) and ADR-024 never
 * decided one for Composition either. [execute] rejects those with a validation error rather
 * than guessing. `Weekly`'s own days-of-week set rotates by the same delta
 * ([ShiftRoutineScheduleUseCase]'s own `shiftWeekdays()`, generalized here from a fixed "+1 day"
 * to an arbitrary delta) — `Daily`/`EveryNDays` need no pattern change, only the new rule's
 * `startsOn` moves, since their own phase is anchored there already.
 */
class ShiftFutureOccurrencesUseCase(
    private val recurrenceRuleRepository: RecurrenceRuleRepository,
    private val idGenerator: IdGenerator,
    private val clock: Clock,
    private val transaction: CompositionBatchTransaction,
) {
    suspend fun execute(
        userId: UserId,
        recurrenceRuleId: RecurrenceRuleId,
        fromDate: LocalDate,
        toDate: LocalDate,
    ): AppResult<Unit> =
        RecurrenceRuleAccess.verifyOwnedRule(recurrenceRuleRepository, userId, recurrenceRuleId).andThen { rule ->
            validate(rule, fromDate, toDate).andThen { shift(rule, fromDate, toDate) }
        }

    private fun validate(
        rule: RecurrenceRule,
        fromDate: LocalDate,
        toDate: LocalDate,
    ): AppResult<Unit> =
        when {
            !rule.pattern.isShiftable() ->
                AppResult.Failure(AppError.Validation("This action's schedule cannot be shifted", "pattern"))
            fromDate < rule.startsOn ->
                AppResult.Failure(AppError.Validation("fromDate precedes this rule", "fromDate"))
            toDate <= fromDate ->
                AppResult.Failure(AppError.Validation("The new date must be after the original date", "toDate"))
            else -> AppResult.Success(Unit)
        }

    private suspend fun shift(
        rule: RecurrenceRule,
        fromDate: LocalDate,
        toDate: LocalDate,
    ): AppResult<Unit> {
        val deltaDays = (toDate.toEpochDays() - fromDate.toEpochDays()).toInt()
        val shiftedPattern = rule.pattern.shiftedBy(deltaDays)
        val shiftedEndsOn = rule.endsOn?.let { LocalDate.fromEpochDays(it.toEpochDays() + deltaDays) }
        return if (fromDate == rule.startsOn) {
            // Nothing could have occurred before this rule's own first date - no history to
            // protect, so the rule can be moved in place rather than split in two.
            recurrenceRuleRepository.upsert(
                rule.copy(
                    pattern = shiftedPattern,
                    startsOn = toDate,
                    endsOn = shiftedEndsOn,
                    sync = rule.sync.copy(updatedAt = clock.now()),
                ),
            )
        } else {
            val truncated =
                rule.copy(
                    endsOn = LocalDate.fromEpochDays(fromDate.toEpochDays() - 1),
                    sync = rule.sync.copy(updatedAt = clock.now()),
                )
            val continuation =
                RecurrenceRule(
                    id = RecurrenceRuleId(idGenerator.newId()),
                    userId = rule.userId,
                    ownerType = rule.ownerType,
                    ownerId = rule.ownerId,
                    pattern = shiftedPattern,
                    time = rule.time,
                    startsOn = toDate,
                    endsOn = shiftedEndsOn,
                    sync = SyncMetadata(updatedAt = clock.now(), version = 1, deletedAt = null),
                )
            // Both writes commit together - a failure between them must never leave the old
            // rule truncated with no continuation picking up the dates after it (ADR-027's own
            // split in SaveTaskWeekdaysUseCase.replaceFutureRule runs under the same transaction
            // for the identical reason).
            transaction.run {
                recurrenceRuleRepository.upsert(truncated).andThen { recurrenceRuleRepository.upsert(continuation) }
            }
        }
    }
}

private fun RecurrencePattern.isShiftable(): Boolean =
    when (this) {
        RecurrencePattern.Daily -> true
        is RecurrencePattern.EveryNDays -> intervalDays > 0
        is RecurrencePattern.Weekly -> daysOfWeek.isNotEmpty()
        else -> false
    }

private fun RecurrencePattern.shiftedBy(deltaDays: Int): RecurrencePattern =
    if (this is RecurrencePattern.Weekly) {
        val weekdays = DayOfWeek.values()
        val rotation = ((deltaDays % weekdays.size) + weekdays.size) % weekdays.size
        RecurrencePattern.Weekly(daysOfWeek.map { weekdays[(it.ordinal + rotation) % weekdays.size] }.toSet())
    } else {
        this
    }
