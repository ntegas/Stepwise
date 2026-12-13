package com.stepwise.feature.today

import com.stepwise.core.designsystem.component.StepwiseCheckState
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.TaskStatus
import com.stepwise.core.model.TodayItem
import com.stepwise.core.designsystem.R as DesignSystemR

// A recorded result locks Quick Done even when the outcome wasn't Done.
internal fun TodayItem.checkState(): StepwiseCheckState =
    when (taskStatus) {
        TaskStatus.PARTIAL -> StepwiseCheckState.PARTIAL
        TaskStatus.NOT_DONE -> StepwiseCheckState.IDLE
        TaskStatus.DONE -> StepwiseCheckState.DONE
        null -> if (isCompleted) StepwiseCheckState.DONE else StepwiseCheckState.IDLE
    }

internal fun TodayItem.checkDescription(): Int =
    when {
        !isCompleted -> R.string.today_item_mark_done
        taskStatus == TaskStatus.PARTIAL -> DesignSystemR.string.action_status_partial
        taskStatus == TaskStatus.NOT_DONE -> DesignSystemR.string.action_status_not_done
        else -> R.string.today_item_completed
    }

internal fun TodayItem.canStartActivity(pending: Boolean): Boolean =
    sourceType == ExecutableKind.ACTIVITY && !isCompleted && !pending
