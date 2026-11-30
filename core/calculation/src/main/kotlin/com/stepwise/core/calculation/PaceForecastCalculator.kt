package com.stepwise.core.calculation

import com.stepwise.core.common.plusDays
import com.stepwise.core.model.GoalProgressMode
import com.stepwise.core.model.LifecycleStatus
import kotlinx.datetime.LocalDate
import kotlin.math.ceil

private const val DAYS_IN_WEEK = 7

/** Ahead-of or behind the pace a Goal's deadline requires - `CALCULATION_ENGINE.md`'s "Pace & Forecast". */
enum class PaceStatus { AHEAD, BEHIND }

/**
 * Every already-fetched fact [paceForecast] needs about one Goal - the caller (`:domain`'s
 * `GetGoalPaceForecastUseCase`) does the repository reads and the `GoalProgressCalculator` call
 * that produces [currentValue]; this function only does the pace/forecast arithmetic itself.
 */
data class PaceForecastInput(
    val progressMode: GoalProgressMode,
    val status: LifecycleStatus,
    val targetValue: Double?,
    val currentValue: Double?,
    val deadline: LocalDate?,
    val createdOn: LocalDate,
)

/**
 * The five explicit states `CALCULATION_ENGINE.md`'s "Pace & Forecast" section names - never a
 * nullable number that could be misread as a computed answer when the real answer is "this
 * doesn't apply" or "not enough data yet."
 */
sealed class PaceForecastResult {
    /** Wrong `progressMode`, missing `targetValue`/`deadline`, or not an `ACTIVE` Goal. */
    data object NotApplicable : PaceForecastResult()

    /** `remaining <= 0` - the Goal has met or exceeded its target already. */
    data class AlreadyReached(
        val completedOn: LocalDate? = null,
    ) : PaceForecastResult()

    /** `remaining > 0`, deadline still ahead, but too little data to compute a pace from. */
    data object NoHistoryYet : PaceForecastResult()

    /** `remaining > 0` and the deadline is today or in the past - no forecast, only context. */
    data class DeadlinePassed(
        val remaining: Double,
        val currentPacePerWeek: Double?,
    ) : PaceForecastResult()

    /** The normal case: a deadline still ahead, a computable pace, and a real forecast. */
    data class OnTrack(
        val remaining: Double,
        val requiredPacePerWeek: Double,
        val currentPacePerWeek: Double,
        val status: PaceStatus,
        val paceDeltaPerWeek: Double,
        val estimatedCompletion: LocalDate,
        val daysAheadOfDeadline: Int,
    ) : PaceForecastResult()
}

/**
 * See `CALCULATION_ENGINE.md`'s "Pace & Forecast" section for the full derivation and the exact
 * precedence this checks the five [PaceForecastResult] states in. [today] is always supplied by
 * the caller, never read internally - the same rule [PeriodRange] already follows.
 */
fun paceForecast(
    input: PaceForecastInput,
    today: LocalDate,
): PaceForecastResult {
    val eligible =
        isGoalEligibleForPaceForecast(input.progressMode, input.status, input.targetValue, input.deadline)
    val targetValue = input.targetValue
    val deadline = input.deadline
    return if (!eligible || targetValue == null || deadline == null) {
        PaceForecastResult.NotApplicable
    } else {
        val currentValue = input.currentValue ?: 0.0
        val remaining = targetValue - currentValue
        val currentPacePerWeek = currentPacePerWeek(currentValue, input.createdOn, today)
        val daysUntilDeadline = daysBetween(today, deadline)
        when {
            remaining <= 0.0 -> PaceForecastResult.AlreadyReached()
            daysUntilDeadline <= 0 -> PaceForecastResult.DeadlinePassed(remaining, currentPacePerWeek)
            currentPacePerWeek == null || currentPacePerWeek <= 0.0 -> PaceForecastResult.NoHistoryYet
            else -> onTrack(remaining, daysUntilDeadline, currentPacePerWeek, today, deadline)
        }
    }
}

/**
 * Whether a Goal with these fields can have a Pace/Forecast computed at all - exposed
 * separately from [paceForecast] (not just a private helper of it) so `:domain`'s
 * `GetGoalPaceForecastUseCase` can check this *before* reading progress, rather than always
 * calling `GetGoalProgressUseCase` and discovering only afterward that the answer doesn't apply.
 * This matters concretely for `GoalProgressMode.MANUAL`: `GetGoalProgressUseCase` returns an
 * explicit failure for that mode (no stored value to read), which would otherwise leak through
 * as a confusing error instead of a clean [PaceForecastResult.NotApplicable].
 */
fun isGoalEligibleForPaceForecast(
    progressMode: GoalProgressMode,
    status: LifecycleStatus,
    targetValue: Double?,
    deadline: LocalDate?,
): Boolean =
    status == LifecycleStatus.ACTIVE &&
        (progressMode == GoalProgressMode.METRIC || progressMode == GoalProgressMode.TARGET_VALUE) &&
        targetValue != null &&
        deadline != null

private fun currentPacePerWeek(
    currentValue: Double,
    createdOn: LocalDate,
    today: LocalDate,
): Double? {
    val weeksSinceStart = daysBetween(createdOn, today) / DAYS_IN_WEEK.toDouble()
    return if (weeksSinceStart > 0.0 && currentValue > 0.0) currentValue / weeksSinceStart else null
}

private fun onTrack(
    remaining: Double,
    daysUntilDeadline: Int,
    currentPacePerWeek: Double,
    today: LocalDate,
    deadline: LocalDate,
): PaceForecastResult.OnTrack {
    val weeksUntilDeadline = daysUntilDeadline / DAYS_IN_WEEK.toDouble()
    val requiredPacePerWeek = remaining / weeksUntilDeadline
    val paceDeltaPerWeek = currentPacePerWeek - requiredPacePerWeek
    val weeksNeeded = remaining / currentPacePerWeek
    val estimatedCompletion = today.plusDays(ceil(weeksNeeded * DAYS_IN_WEEK).toInt())
    return PaceForecastResult.OnTrack(
        remaining = remaining,
        requiredPacePerWeek = requiredPacePerWeek,
        currentPacePerWeek = currentPacePerWeek,
        status = if (paceDeltaPerWeek >= 0.0) PaceStatus.AHEAD else PaceStatus.BEHIND,
        paceDeltaPerWeek = paceDeltaPerWeek,
        estimatedCompletion = estimatedCompletion,
        daysAheadOfDeadline = daysBetween(estimatedCompletion, deadline),
    )
}

private fun daysBetween(
    from: LocalDate,
    to: LocalDate,
): Int = (to.toEpochDays() - from.toEpochDays()).toInt()
