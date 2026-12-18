package com.stepwise.feature.goals

import com.stepwise.core.model.GoalId
import com.stepwise.core.model.Project
import com.stepwise.core.model.ProjectId
import com.stepwise.domain.usecase.TaskListCounts

/** The same explicit loading/signed-out/error shape [GoalsListUiState]/`LifeAreaListUiState` already established. */
sealed interface ProjectListUiState {
    data object Loading : ProjectListUiState

    data object SignedOut : ProjectListUiState

    /**
     * [counts]/[goalTitles] mirror `TaskListsState.Content`'s own shape (`:feature:tasks-inbox`) -
     * same [com.stepwise.domain.usecase.GetTaskInboxUseCase.forLists]/`countsByList` aggregation,
     * duplicated per screen only because feature modules don't depend on each other
     * (DEVELOPMENT_PROTOCOL.md module-boundary rule), not because the logic itself differs.
     */
    data class Content(
        val active: List<Project>,
        val archived: List<Project>,
        val counts: Map<ProjectId, TaskListCounts>,
        val goalTitles: Map<GoalId, String>,
    ) : ProjectListUiState

    data object Error : ProjectListUiState
}
