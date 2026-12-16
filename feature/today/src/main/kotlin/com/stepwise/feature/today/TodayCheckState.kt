package com.stepwise.feature.today

import com.stepwise.core.designsystem.component.StepwiseCheckState
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.TaskStatus
import com.stepwise.core.model.TodayItem
import com.stepwise.core.designsystem.R as DesignSystemR

internal fun TodayItem.checkState(): StepwiseCheckState =
    when (markStatus) {
        TaskStatus.PARTIAL -> StepwiseCheckState.PARTIAL
        TaskStatus.NOT_DONE -> StepwiseCheckState.IDLE
        TaskStatus.DONE -> StepwiseCheckState.DONE
    }

internal fun TodayItem.checkDescription(): Int =
    when {
        !isCompleted -> R.string.today_item_mark_done
        markStatus == TaskStatus.PARTIAL -> DesignSystemR.string.action_status_partial
        markStatus == TaskStatus.NOT_DONE -> DesignSystemR.string.action_status_not_done
        else -> R.string.today_item_completed
    }

internal fun TodayItem.canStartActivity(pending: Boolean): Boolean =
    sourceType == ExecutableKind.ACTIVITY && !isCompleted && !pending
