package com.stepwise.feature.goals

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.stepwise.core.common.formatDurationMinutes
import com.stepwise.core.designsystem.component.StepwiseMetric
import com.stepwise.core.designsystem.theme.StepwiseDesign
import com.stepwise.core.designsystem.theme.StepwiseLifeAreaColors
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import kotlin.math.roundToInt

@Composable
internal fun AreaMetrics(
    summary: AreaSummary?,
    onEdit: () -> Unit,
) {
    val gap = Arrangement.spacedBy(StepwiseDesign.current.gap)
    val missing = stringResource(R.string.area_value_unavailable)
    val stats = summary?.stats
    val attention = stats?.attentionMinutes?.let { formatDurationMinutes(it.roundToInt()) }
    val execution = stats?.executionRate?.let { stringResource(R.string.area_rate, it.roundToInt()) }
    val trend = stats?.attentionTrendPercent?.let { stringResource(R.string.area_change, it.roundToInt()) }
    Column(verticalArrangement = gap) {
        Row(horizontalArrangement = gap) {
            StepwiseMetric(stringResource(R.string.area_attention), attention ?: missing, Modifier.weight(1f))
            StepwiseMetric(stringResource(R.string.area_execution), execution ?: missing, Modifier.weight(1f))
        }
        Row(horizontalArrangement = gap) {
            val count =
                summary
                    ?.entry
                    ?.goalCounts
                    ?.active
                    ?.toString()
            StepwiseMetric(stringResource(R.string.area_active), count ?: missing, Modifier.weight(1f))
            StepwiseMetric(stringResource(R.string.area_trend), trend ?: missing, Modifier.weight(1f))
        }
        AreaVision(summary?.entry?.vision?.content, onEdit)
    }
}

@Composable
private fun AreaVision(
    vision: String?,
    onEdit: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        onClick = onEdit,
        color = StepwiseLifeAreaColors.first().copy(alpha = VISION_TINT),
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(
            modifier = Modifier.padding(StepwiseSpacing.medium),
            verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall),
        ) {
            Text(stringResource(R.string.area_vision_label).uppercase(), style = MaterialTheme.typography.labelMedium)
            Text(
                text = vision?.takeIf { it.isNotBlank() } ?: stringResource(R.string.area_add_vision),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private const val VISION_TINT = 0.1f
