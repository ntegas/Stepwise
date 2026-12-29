package com.stepwise.feature.today

import com.stepwise.core.model.TodayAgenda

/** `:feature:today`'s own screen state — a loading/error/signed-out moment is always explicit. */
sealed interface TodayUiState {
    data object Loading : TodayUiState

    data object SignedOut : TodayUiState

    data class Content(
        val agenda: TodayAgenda,
    ) : TodayUiState

    data class Error(
        val message: String,
    ) : TodayUiState
}
