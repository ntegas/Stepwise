package com.stepwise.feature.progress

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.stepwise.core.common.formatDurationMinutes
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.ExecutableKind
import kotlin.math.roundToInt

// Split out of ProgressScreen.kt (detekt TooManyFunctions - row rendering for all four
// Progress categories pushed that file past the 11-function-per-file threshold), purely a
// file-boundary extraction, not a behavior change.

internal fun LazyListScope.goalRows(goals: List<GoalProgressRow>) {
    items(goals, key = { it.goalId.value }) { row ->
        StepwiseCard(modifier = Modifier.fillMaxWidth().padding(bottom = StepwiseSpacing.small)) {
            Text(text = row.title, style = MaterialTheme.typography.titleMedium)
            Text(
                text =
                    row.percent?.let { stringResource(R.string.progress_goal_percent, it.roundToInt()) }
                        ?: stringResource(R.string.progress_goal_no_data),
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

internal fun LazyListScope.sourceStatsRows(
    rows: List<SourceStatsRow>,
    onSourceClick: (ExecutableKind, String) -> Unit,
) {
    items(rows, key = { "${it.sourceType}-${it.sourceId}" }) { row ->
        SourceStatsCard(row = row, onClick = { onSourceClick(row.sourceType, row.sourceId) })
    }
}

@Composable
private fun SourceStatsCard(
    row: SourceStatsRow,
    onClick: () -> Unit,
) {
    StepwiseCard(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = StepwiseSpacing.small)
                .clickable(onClick = onClick),
    ) {
        Text(text = row.title, style = MaterialTheme.typography.titleMedium)
        Text(text = sourceStatsSummary(row), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun sourceStatsSummary(row: SourceStatsRow): String {
    val rate = row.executionRate
    val trend = row.trend
    return when {
        rate == null -> stringResource(R.string.progress_no_sessions)
        trend == null -> stringResource(R.string.progress_execution_rate, rate.roundToInt())
        else -> {
            val rateLabel = stringResource(R.string.progress_execution_rate, rate.roundToInt())
            val trendLabel = stringResource(R.string.progress_execution_trend, trend.roundToInt())
            "$rateLabel ($trendLabel)"
        }
    }
}

internal fun LazyListScope.lifeAreaRows(rows: List<LifeAreaBalanceRow>) {
    items(rows, key = { it.lifeAreaId.value }) { row ->
        StepwiseCard(modifier = Modifier.fillMaxWidth().padding(bottom = StepwiseSpacing.small)) {
            Text(text = row.name, style = MaterialTheme.typography.titleMedium)
            Text(text = lifeAreaSummary(row), style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun lifeAreaSummary(row: LifeAreaBalanceRow): String {
    val parts = mutableListOf<String>()
    row.attentionMinutes?.let { minutes ->
        parts += stringResource(R.string.progress_attention, formatDurationMinutes(minutes.roundToInt()))
    }
    row.executionRate?.let { rate ->
        parts += stringResource(R.string.progress_execution_rate, rate.roundToInt())
    }
    return if (parts.isEmpty()) stringResource(R.string.progress_no_sessions) else parts.joinToString(" · ")
}
