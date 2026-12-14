package com.stepwise.feature.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import com.stepwise.core.calculation.PaceForecastResult
import com.stepwise.core.calculation.PaceStatus
import com.stepwise.core.common.formatGoalNumber
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseLinearProgressIndicator
import com.stepwise.core.designsystem.component.StepwiseStatusPill
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.designsystem.theme.StepwiseStatusColors
import com.stepwise.core.model.GoalProgressMode
import com.stepwise.core.model.LifecycleStatus
import kotlin.math.roundToInt

internal const val GOAL_PERCENT_SCALE = 100.0

@Composable
internal fun GoalProgressCard(state: GoalDetailUiState.Content) {
    val goal = state.goal
    val target = goal.targetValue
    val current = state.progress?.currentValue
    val percent = state.progress?.percent
    val measured = goal.progressMode == GoalProgressMode.METRIC || goal.progressMode == GoalProgressMode.TARGET_VALUE
    if (target == null && percent == null && goal.status != LifecycleStatus.PAUSED) return
    StepwiseCard(modifier = Modifier.fillMaxWidth().padding(bottom = StepwiseSpacing.medium)) {
        if (goal.status == LifecycleStatus.PAUSED) StepwiseStatusPill(stringResource(R.string.goals_status_paused))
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
            Text(label, style = MaterialTheme.typography.headlineLarge)
        }
        if (percent != null) {
            Text(
                stringResource(R.string.goal_detail_progress_label, percent.roundToInt()),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = StepwiseSpacing.small),
            )
            StepwiseLinearProgressIndicator(
                progress = (percent / GOAL_PERCENT_SCALE).toFloat().coerceIn(0f, 1f),
                color = goalProgressColor(state.forecast),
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
    StepwiseCard(modifier = Modifier.fillMaxWidth().padding(vertical = StepwiseSpacing.medium)) {
        Column(verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
            Text(stringResource(R.string.goal_forecast), style = MaterialTheme.typography.titleLarge)
            when (forecast) {
                is PaceForecastResult.OnTrack -> ForecastDetails(forecast, unit.orEmpty())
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
    GoalPacePill(LifecycleStatus.ACTIVE, forecast)
    Text(stringResource(R.string.goal_remaining, goalNumber(forecast.remaining), unit))
    Text(stringResource(R.string.goal_required_pace, goalNumber(forecast.requiredPacePerWeek, rate = true), unit))
    Text(stringResource(R.string.goal_actual_pace, goalNumber(forecast.currentPacePerWeek, rate = true), unit))
    Text(
        stringResource(R.string.goal_estimate, forecast.estimatedCompletion.toDisplayString()),
        style = MaterialTheme.typography.titleMedium,
    )
    Text(
        stringResource(R.string.goal_estimate_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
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
