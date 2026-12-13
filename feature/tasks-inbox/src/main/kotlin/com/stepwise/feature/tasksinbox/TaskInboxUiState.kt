package com.stepwise.feature.tasksinbox

import com.stepwise.core.model.TaskId
import com.stepwise.core.model.TaskWithStatus

/**
 * The same explicit loading/signed-out/error shape `ProjectListUiState`/`GoalsListUiState`
 * already established. [Content.taskPendingDeleteId] drives a confirm dialog the same way
 * `GoalDetailUiState.Content.milestonePendingDeleteId` already does for Milestone delete.
 */
sealed interface TaskInboxUiState {
    data object Loading : TaskInboxUiState

    data object SignedOut : TaskInboxUiState

    data class Content(
        val tasks: List<TaskWithStatus>,
        val taskPendingDeleteId: TaskId? = null,
        val actionError: Boolean = false,
        val captureTitle: String = "",
        val capturePending: Boolean = false,
        val captureError: Boolean = false,
    ) : TaskInboxUiState

    data object Error : TaskInboxUiState
}
