package com.stepwise.feature.vision

import com.stepwise.core.model.LifeArea

/**
 * `:feature:vision`'s own Life Area list state — the same explicit loading/signed-out/error
 * shape `:feature:goals`' `GoalsListUiState` already established.
 */
sealed interface LifeAreaListUiState {
    data object Loading : LifeAreaListUiState

    data object SignedOut : LifeAreaListUiState

    data class Content(
        val active: List<LifeArea>,
        val archived: List<LifeArea>,
    ) : LifeAreaListUiState

    data object Error : LifeAreaListUiState
}
