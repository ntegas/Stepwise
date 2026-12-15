package com.stepwise.feature.plan

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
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
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.TodayItem

@Composable
internal fun PlanItemAction(
    item: TodayItem,
    isPending: Boolean,
    onUncomplete: (TodayItem) -> Unit,
    onRescheduleClicked: (TodayItem) -> Unit,
) {
    if (item.isCompleted && !item.hasChecklist) {
        // Always enabled - the same "a recorded result must stay correctable" rule ERR-004
        // already enforces on Today (`ERROR_REGISTER.md`); this circle used to be a dead
        // decorative Icon with no onClick at all, locking a mistaken mark exactly the way
        // Today's did before that fix - never audited/extended here until FIX-10-15 #7.
        if (isPending) {
            CircularProgressIndicator(modifier = Modifier.size(PendingIndicatorSize))
        } else {
            IconButton(onClick = { onUncomplete(item) }) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = stringResource(R.string.plan_item_completed),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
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
private val PendingIndicatorSize = StepwiseSpacing.large
