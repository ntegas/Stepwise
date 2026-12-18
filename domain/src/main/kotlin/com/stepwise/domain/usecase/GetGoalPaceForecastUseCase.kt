package com.stepwise.domain.usecase

import com.stepwise.core.calculation.PaceForecastInput
import com.stepwise.core.calculation.PaceForecastResult
import com.stepwise.core.calculation.PeriodRange
import com.stepwise.core.calculation.isGoalEligibleForPaceForecast
import com.stepwise.core.calculation.paceForecast
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.GoalRepository
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/**
 * Computes one Goal's Pace & Forecast (`CALCULATION_ENGINE.md`'s "Pace & Forecast") — the
 * `:domain`-side half of that contract: this class does the repository read and the
 * [GetGoalProgressUseCase] call that supplies `currentValue`, `:core:calculation`'s
 * [paceForecast] does every actual formula. A plain one-shot `suspend fun`, same "no reactive
 * consumer exists yet" reasoning as [GetGoalProgressUseCase]/[GetActivityStatsUseCase].
 *
 * Checks [isGoalEligibleForPaceForecast] *before* calling [getGoalProgressUseCase] — not an
 * optimization, a correctness requirement: [GetGoalProgressUseCase] returns an explicit
 * [com.stepwise.core.common.AppError.Domain] failure for `GoalProgressMode.MANUAL` (no stored
 * value to read), which would otherwise propagate through [AppResult.map] as a confusing error
 * instead of this Use Case's own clean [PaceForecastResult.NotApplicable].
 *
 * Ownership is checked twice (once here via [GoalAccess], once inside [getGoalProgressUseCase]'s
 * own call, when it's actually made) rather than threading an already-verified `Goal` through a
 * changed `GetGoalProgressUseCase` signature — [GoalAccess.verifyOwnedGoal] is the one canonical
 * check either way, so this is ordinary reuse of it twice, not a second implementation.
 */
class GetGoalPaceForecastUseCase(
    private val goalRepository: GoalRepository,
    private val getGoalProgressUseCase: GetGoalProgressUseCase,
    private val clock: Clock,
) {
    suspend fun execute(
        userId: UserId,
        goalId: GoalId,
        timeZone: TimeZone,
    ): AppResult<PaceForecastResult> =
        GoalAccess.verifyOwnedGoal(goalRepository, userId, goalId).andThen { goal ->
            val today = clock.todayIn(timeZone)
            val eligible =
                isGoalEligibleForPaceForecast(goal.progressMode, goal.status, goal.targetValue, goal.deadline)
            if (!eligible) {
                AppResult.Success(PaceForecastResult.NotApplicable)
            } else {
                getGoalProgressUseCase.execute(userId, goalId, PeriodRange.allTime(today)).map { progress ->
                    forecastFromProgress(goal, progress.currentValue, today, timeZone)
                }
            }
        }
}

/** Use a single ownership-checked progress snapshot for both the detail card and its forecast. */
fun forecastFromProgress(
    goal: Goal,
    currentValue: Double?,
    today: LocalDate,
    timeZone: TimeZone,
): PaceForecastResult =
    paceForecast(
        PaceForecastInput(
            progressMode = goal.progressMode,
            status = goal.status,
            targetValue = goal.targetValue,
            currentValue = currentValue,
            deadline = goal.deadline,
            createdOn = goal.createdAt.toLocalDateTime(timeZone).date,
        ),
        today,
    )
