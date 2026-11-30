package com.stepwise.feature.vision

import com.stepwise.domain.usecase.LifePlanOverview

/**
 * `:feature:vision`'s own overview-screen state — the same explicit loading/signed-out/error
 * shape `:feature:goals`' [com.stepwise.feature.goals.GoalsListUiState] already established.
 * [Error] carries no message for the same reason that one doesn't (DEV-016 design review).
 */
sealed interface LifePlanOverviewUiState {
    data object Loading : LifePlanOverviewUiState

    data object SignedOut : LifePlanOverviewUiState

    data class Content(
        val overview: LifePlanOverview,
    ) : LifePlanOverviewUiState

    data object Error : LifePlanOverviewUiState
}
