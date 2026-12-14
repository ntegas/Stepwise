package com.stepwise.feature.plan

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.model.TodayItem

@Composable
internal fun PlanItemAction(
    item: TodayItem,
    onRescheduleClicked: (TodayItem) -> Unit,
) {
    if (item.isCompleted && !item.hasChecklist) {
        Icon(
            imageVector = Icons.Filled.CheckCircle,
            contentDescription = stringResource(R.string.plan_item_completed),
            tint = MaterialTheme.colorScheme.primary,
        )
    } else if (!item.hasChecklist || item.recurrenceRuleId == null) {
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
