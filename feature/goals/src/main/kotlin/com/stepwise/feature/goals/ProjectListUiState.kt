package com.stepwise.feature.goals

import com.stepwise.core.model.Project

/** The same explicit loading/signed-out/error shape [GoalsListUiState]/`LifeAreaListUiState` already established. */
sealed interface ProjectListUiState {
    data object Loading : ProjectListUiState

    data object SignedOut : ProjectListUiState

    data class Content(
        val active: List<Project>,
        val archived: List<Project>,
    ) : ProjectListUiState

    data object Error : ProjectListUiState
}
