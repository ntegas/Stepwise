package com.stepwise.feature.tasksinbox

import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId

/**
 * The same explicit loading/signed-out/error shape `ProjectListUiState`/`GoalsListUiState`
 * already established. [Content.taskPendingDeleteId] drives a confirm dialog the same way
 * `GoalDetailUiState.Content.milestonePendingDeleteId` already does for Milestone delete.
 */
sealed interface TaskInboxUiState {
    data object Loading : TaskInboxUiState

    data object SignedOut : TaskInboxUiState

    data class Content(
        val tasks: List<Task>,
        val taskPendingDeleteId: TaskId? = null,
        val actionError: Boolean = false,
    ) : TaskInboxUiState

    data object Error : TaskInboxUiState
}
