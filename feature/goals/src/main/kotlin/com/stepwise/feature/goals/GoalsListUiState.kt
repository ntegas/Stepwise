package com.stepwise.feature.goals
import com.stepwise.core.calculation.PaceForecastResult
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.LifeArea

/**
 * `:feature:goals`'s own list-screen state — a loading/error/signed-out moment is always explicit.
 * [Error] carries no message: `GoalsListScreen` resolves its own fixed, localized
 * `goals_error_generic` string instead of surfacing a raw [com.stepwise.core.common.AppError]
 * message (DEV-016 design review, HIGH — a non-English-locale user otherwise sees untranslated
 * developer-facing English text on a load failure).
 *
 * [Content.progressByGoalId] wires `GetGoalProgressUseCase` (FB-D04 slice 4b, continuing the
 * same design-alignment finding slice 4a closed for Goal Detail) into every row on this list. A
 * Goal absent from the map means "nothing to compute from yet" (`GoalProgressMode.MANUAL`, a load
 * failure, or simply not computed) - never a Goal-detail-level error, the same non-disclosure
 * convention `GoalDetailUiState.Content.progress` already uses.
 */
sealed interface GoalsListUiState {
    data object Loading : GoalsListUiState

    data object SignedOut : GoalsListUiState

    data class Content(
        val active: List<Goal>,
        val completed: List<Goal>,
        val archived: List<Goal>,
        val lifeAreas: List<LifeArea>,
        val progressByGoalId: Map<GoalId, Double> = emptyMap(),
        val forecasts: Map<GoalId, PaceForecastResult> = emptyMap(),
        val currentByGoalId: Map<GoalId, Double> = emptyMap(),
    ) : GoalsListUiState

    data object Error : GoalsListUiState
}
