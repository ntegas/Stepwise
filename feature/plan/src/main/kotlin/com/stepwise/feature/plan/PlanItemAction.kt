package com.stepwise.feature.plan

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import com.stepwise.core.designsystem.component.StepwiseCheckCircle
import com.stepwise.core.designsystem.component.StepwiseCheckState
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.TaskStatus
import com.stepwise.core.model.TodayItem
import com.stepwise.core.designsystem.R as DesignSystemR

@Composable
internal fun PlanMark(
    item: TodayItem,
    isPending: Boolean,
    onCycleMark: (TodayItem) -> Unit,
) {
    if (isPending) {
        CircularProgressIndicator(modifier = Modifier.size(PendingIndicatorSize))
    } else {
        val (check, label) =
            when (item.markStatus) {
                TaskStatus.DONE -> StepwiseCheckState.DONE to R.string.plan_item_completed
                TaskStatus.PARTIAL -> StepwiseCheckState.PARTIAL to DesignSystemR.string.action_status_partial
                TaskStatus.NOT_DONE -> StepwiseCheckState.IDLE to R.string.plan_mark_done
            }
        StepwiseCheckCircle(check, { onCycleMark(item) }, stringResource(label))
    }
}

@Composable
internal fun PlanItemAction(
    item: TodayItem,
    isPending: Boolean,
    onRescheduleClicked: (TodayItem) -> Unit,
) {
    val canMove = if (item.hasChecklist) item.recurrenceRuleId == null else !item.isCompleted
    if (!isPending && canMove) {
        if (LocalConfiguration.current.screenWidthDp >= MIN_RESCHEDULE_WIDTH * LocalDensity.current.fontScale) {
            StepwiseTextButton(
                text = stringResource(R.string.plan_reschedule_content_description),
                onClick = { onRescheduleClicked(item) },
            )
        } else {
            IconButton(onClick = { onRescheduleClicked(item) }) {
                Icon(
                    imageVector = Icons.Filled.DateRange,
                    contentDescription = stringResource(R.string.plan_reschedule_content_description),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

private const val MIN_RESCHEDULE_WIDTH = 390
private val PendingIndicatorSize = StepwiseSpacing.large
