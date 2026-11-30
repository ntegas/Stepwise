package com.stepwise.feature.vision

import com.stepwise.domain.usecase.LifeBalanceOverview
import com.stepwise.domain.usecase.LifePlanOverview

/**
 * `:feature:vision`'s own overview-screen state — the same explicit loading/signed-out/error
 * shape `:feature:goals`' [com.stepwise.feature.goals.GoalsListUiState] already established.
 * [Error] carries no message for the same reason that one doesn't (DEV-016 design review).
 *
 * [Content.lifeBalance] is `null` until its own one-shot fetch resolves, and stays `null` on a
 * Life Balance-specific failure — `/CALCULATION_ENGINE.md`'s "Life Balance" section discloses
 * this screen's core [overview] as the thing that must never be blocked by it: Life Balance is
 * supplementary descriptive analytics, not the strategic overview itself.
 */
sealed interface LifePlanOverviewUiState {
    data object Loading : LifePlanOverviewUiState

    data object SignedOut : LifePlanOverviewUiState

    data class Content(
        val overview: LifePlanOverview,
        val lifeBalance: LifeBalanceOverview? = null,
    ) : LifePlanOverviewUiState

    data object Error : LifePlanOverviewUiState
}
