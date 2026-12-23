package com.stepwise.feature.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import com.stepwise.core.calculation.PaceForecastResult
import com.stepwise.core.calculation.PaceStatus
import com.stepwise.core.common.formatGoalNumber
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseDivider
import com.stepwise.core.designsystem.component.StepwiseLinearProgressIndicator
import com.stepwise.core.designsystem.component.StepwisePanel
import com.stepwise.core.designsystem.component.StepwiseSectionLabel
import com.stepwise.core.designsystem.component.StepwiseStatusPill
import com.stepwise.core.designsystem.theme.StepwiseDesign
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.designsystem.theme.StepwiseStatusColors
import com.stepwise.core.model.GoalProgressMode
import com.stepwise.core.model.LifecycleStatus
import kotlin.math.roundToInt

internal const val GOAL_PERCENT_SCALE = 100.0

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun GoalProgressCard(state: GoalDetailUiState.Content) {
    val goal = state.goal
    val target = goal.targetValue
    val current = state.progress?.currentValue
    val percent = state.progress?.percent
    val measured = goal.progressMode == GoalProgressMode.METRIC || goal.progressMode == GoalProgressMode.TARGET_VALUE
    if (target == null && percent == null && goal.status != LifecycleStatus.PAUSED) return
    StepwiseCard(modifier = Modifier.fillMaxWidth().padding(bottom = StepwiseSpacing.medium)) {
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            if (target != null) {
                val label =
                    if (measured && current != null) {
                        stringResource(
                            R.string.goal_current_target,
                            goalNumber(current),
                            goalNumber(target),
                            goal.unit.orEmpty(),
                        )
                    } else {
                        stringResource(R.string.goals_target_label, goalNumber(target), goal.unit.orEmpty())
                    }
                val primary = if (measured && current != null) goalNumber(current) else label
                val emphasis = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold)
                Text(
                    text =
                        buildAnnotatedString {
                            append(label)
                            if (label.startsWith(primary)) addStyle(emphasis.toSpanStyle(), 0, primary.length)
                        },
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            GoalPacePill(goal.status, state.forecast)
        }
        if (percent != null) {
            StepwiseLinearProgressIndicator(
                progress = (percent / GOAL_PERCENT_SCALE).toFloat().coerceIn(0f, 1f),
                color = goalProgressColor(state.forecast),
                modifier = Modifier.padding(top = StepwiseSpacing.medium),
            )
            Text(
                stringResource(R.string.goal_detail_progress_label, percent.roundToInt()),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = StepwiseSpacing.small),
            )
        }
    }
}

@Composable
internal fun goalProgressColor(forecast: PaceForecastResult?): Color =
    when (forecast) {
        is PaceForecastResult.OnTrack ->
            if (forecast.status == PaceStatus.BEHIND) MaterialTheme.colorScheme.error else StepwiseStatusColors.success
        is PaceForecastResult.AlreadyReached -> StepwiseStatusColors.success
        is PaceForecastResult.DeadlinePassed -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.primary
    }

@Composable
internal fun GoalForecastCard(
    forecast: PaceForecastResult?,
    unit: String?,
) {
    if (forecast == null || forecast == PaceForecastResult.NotApplicable) return
    StepwiseSectionLabel(
        stringResource(R.string.goal_forecast),
        Modifier.padding(top = StepwiseSpacing.medium, bottom = StepwiseSpacing.small),
    )
    if (forecast is PaceForecastResult.OnTrack) {
        ForecastDetails(forecast, unit.orEmpty())
        return
    }
    StepwiseCard(modifier = Modifier.fillMaxWidth()) {
        Column(verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
            when (forecast) {
                is PaceForecastResult.OnTrack -> Unit
                is PaceForecastResult.DeadlinePassed -> {
                    Text(stringResource(R.string.goal_due_remaining, goalNumber(forecast.remaining), unit.orEmpty()))
                    forecast.currentPacePerWeek?.let {
                        Text(
                            stringResource(R.string.goal_actual_pace, goalNumber(it, rate = true), unit.orEmpty()),
                        )
                    }
                }
                is PaceForecastResult.AlreadyReached ->
                    StepwiseStatusPill(
                        label = stringResource(R.string.goal_reached),
                        color = StepwiseStatusColors.success,
                    )
                PaceForecastResult.NoHistoryYet -> Text(stringResource(R.string.goal_need_history))
                PaceForecastResult.NotApplicable -> Unit
            }
        }
    }
}

@Composable
private fun ForecastDetails(
    forecast: PaceForecastResult.OnTrack,
    unit: String,
) {
    val remaining = goalNumber(forecast.remaining)
    val required = goalNumber(forecast.requiredPacePerWeek, rate = true)
    val current = goalNumber(forecast.currentPacePerWeek, rate = true)
    val estimated = forecast.estimatedCompletion.toDisplayString()
    StepwisePanel(modifier = Modifier.fillMaxWidth()) {
        ForecastValue(
            stringResource(R.string.goal_stat_remaining),
            stringResource(R.string.goal_stat_value, remaining, unit),
            stringResource(R.string.goal_remaining, remaining, unit),
        )
        StepwiseDivider()
        ForecastValue(
            stringResource(R.string.goal_stat_required),
            stringResource(R.string.goal_stat_value, required, unit),
            stringResource(R.string.goal_required_pace, required, unit),
        )
        StepwiseDivider()
        ForecastValue(
            stringResource(R.string.goal_stat_current),
            stringResource(R.string.goal_stat_value, current, unit),
            stringResource(R.string.goal_actual_pace, current, unit),
            goalProgressColor(forecast),
        )
        StepwiseDivider()
        ForecastValue(
            stringResource(R.string.goal_stat_finish),
            estimated,
            stringResource(R.string.goal_estimate, estimated),
        )
        StepwiseDivider()
        Text(
            stringResource(R.string.goal_estimate_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(StepwiseSpacing.medium),
        )
    }
}

@Composable
private fun ForecastValue(
    label: String,
    value: String,
    description: String,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = StepwiseSpacing.extraExtraLarge)
                .padding(horizontal = StepwiseDesign.current.rowPadding, vertical = StepwiseSpacing.small)
                .clearAndSetSemantics { contentDescription = description },
        horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Text(
            value,
            color = color,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.titleMedium,
        )
    }
}

@Composable
internal fun goalNumber(
    value: Double,
    rate: Boolean = false,
): String = formatGoalNumber(value, LocalConfiguration.current.locales[0], rate)

@Composable
internal fun GoalPacePill(
    status: LifecycleStatus,
    forecast: PaceForecastResult?,
) {
    when {
        status == LifecycleStatus.PAUSED -> StepwiseStatusPill(stringResource(R.string.goals_status_paused))
        forecast is PaceForecastResult.OnTrack -> {
            val behind = forecast.status == PaceStatus.BEHIND
            StepwiseStatusPill(
                label = stringResource(if (behind) R.string.goal_behind else R.string.goal_on_pace),
                color = if (behind) StepwiseStatusColors.danger else StepwiseStatusColors.success,
            )
        }
        forecast is PaceForecastResult.AlreadyReached ->
            StepwiseStatusPill(
                label = stringResource(R.string.goal_reached),
                color = StepwiseStatusColors.success,
            )
        forecast is PaceForecastResult.DeadlinePassed ->
            StepwiseStatusPill(
                label = stringResource(R.string.goal_due_reached),
                color = StepwiseStatusColors.danger,
            )
    }
}
