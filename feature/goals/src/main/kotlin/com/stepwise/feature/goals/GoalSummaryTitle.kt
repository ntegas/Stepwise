@file:OptIn(ExperimentalLayoutApi::class)

package com.stepwise.feature.goals
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalProgressMode
import kotlin.math.roundToInt

@Composable
internal fun GoalSummaryTitle(
    goal: Goal,
    current: Double?,
    percent: Double?,
) {
    val measured =
        goal.progressMode == GoalProgressMode.METRIC ||
            goal.progressMode == GoalProgressMode.TARGET_VALUE
    val target = goal.targetValue
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = goal.title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(end = StepwiseSpacing.small),
        )
        when {
            measured && current != null && target != null ->
                Text(
                    stringResource(
                        R.string.goal_current_target,
                        goalNumber(current),
                        goalNumber(target),
                        goal.unit.orEmpty(),
                    ),
                    style = MaterialTheme.typography.titleMedium,
                )
            target != null ->
                Text(
                    stringResource(R.string.goals_target_label, goalNumber(target), goal.unit.orEmpty()),
                    style = MaterialTheme.typography.bodyMedium,
                )
            percent != null ->
                Text(
                    stringResource(R.string.goal_summary_percent, percent.roundToInt()),
                    style = MaterialTheme.typography.titleMedium,
                )
            else -> Unit
        }
    }
}
