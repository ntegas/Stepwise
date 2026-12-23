package com.stepwise.feature.progress

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import com.stepwise.core.common.formatDurationMinutes
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.designsystem.theme.StepwiseStatusColors
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.domain.usecase.PeriodExecution
import kotlin.math.roundToInt

internal fun LazyListScope.executionSummary(
    summary: PeriodExecution?,
    recordedMinutes: Double?,
) {
    if (summary == null) return
    item {
        StepwiseCard(modifier = Modifier.fillMaxWidth().padding(bottom = StepwiseSpacing.medium)) {
            ExecutionHeading(summary, MaterialTheme.colorScheme.onSurfaceVariant)
            recordedMinutes?.let { time ->
                Row(
                    Modifier.fillMaxWidth().padding(top = StepwiseSpacing.small),
                    horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.large),
                ) {
                    Column(Modifier.weight(1f, fill = false)) {
                        Text(
                            stringResource(R.string.week_recorded_time),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            formatDurationMinutes(time.roundToInt()),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                }
            }
            StatusDistribution(summary.counts)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ExecutionHeading(
    summary: PeriodExecution,
    headingColor: Color,
) {
    val rate = summary.rate
    Text(
        text = stringResource(R.string.progress_execution_heading),
        style = MaterialTheme.typography.labelLarge,
        color = headingColor,
    )
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        if (rate == null) {
            Text(stringResource(R.string.progress_execution_unrated), style = MaterialTheme.typography.bodyMedium)
        } else {
            Text(
                text = stringResource(R.string.progress_execution_percent, rate.roundToInt()),
                style = MaterialTheme.typography.displayLarge.copy(fontFeatureSettings = "tnum"),
                fontWeight = FontWeight.Bold,
            )
        }
        summary.trend?.let {
            Text(
                text = stringResource(R.string.progress_execution_change, it.roundToInt()),
                modifier = Modifier.align(Alignment.CenterVertically).padding(vertical = StepwiseSpacing.extraSmall),
                style = MaterialTheme.typography.labelLarge,
                color = headingColor,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun StatusDistribution(counts: Map<ExecutionStatus, Int>) {
    val palette =
        mapOf(
            ExecutionStatus.DONE to StepwiseStatusColors.success,
            ExecutionStatus.PARTIAL to StepwiseStatusColors.partial,
            ExecutionStatus.MISSED to StepwiseStatusColors.danger,
            ExecutionStatus.RESCHEDULED to MaterialTheme.colorScheme.secondary,
        )
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = StepwiseSpacing.medium)
                .height(StepwiseSpacing.small)
                .clip(CircleShape),
    ) {
        for ((status, color) in palette) {
            val count = counts[status] ?: 0
            if (count > 0) Spacer(modifier = Modifier.weight(count.toFloat()).fillMaxHeight().background(color))
        }
    }
    FlowRow(
        modifier = Modifier.padding(top = StepwiseSpacing.small),
        horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.medium),
        verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall),
    ) {
        for ((status, color) in palette) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall),
            ) {
                Spacer(modifier = Modifier.size(StepwiseSpacing.small).background(color, CircleShape))
                val label = stringResource(executionStatusLabelRes(status))
                Text(
                    text = stringResource(R.string.progress_status_count, label, counts[status] ?: 0),
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
