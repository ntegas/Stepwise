package com.stepwise.feature.progress

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.stepwise.core.common.formatDurationMinutes
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.LifeAreaId
import kotlin.math.roundToInt

// Split out of ProgressScreen.kt (detekt TooManyFunctions - row rendering for all four
// Progress categories pushed that file past the 11-function-per-file threshold), purely a
// file-boundary extraction, not a behavior change.

internal fun LazyListScope.goalRows(
    goals: List<GoalProgressRow>,
    onGoalClick: (GoalId) -> Unit,
) {
    items(goals, key = { it.goalId.value }) { row ->
        StepwiseCard(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = StepwiseSpacing.small)
                    .clickable(onClick = { onGoalClick(row.goalId) }),
        ) {
            Text(text = row.title, style = MaterialTheme.typography.titleMedium)
            Text(
                text =
                    row.percent?.let { stringResource(R.string.progress_goal_percent, it.roundToInt()) }
                        ?: stringResource(R.string.progress_goal_no_data),
                style = MaterialTheme.typography.bodySmall,
            )
            ProgressMeter(row.percent)
        }
    }
}

internal fun LazyListScope.sourceStatsRows(
    rows: List<SourceStatsRow>,
    onSourceClick: (ExecutableKind, String, String) -> Unit,
) {
    items(rows, key = { "${it.sourceType}-${it.sourceId}" }) { row ->
        SourceStatsCard(row = row, onClick = { onSourceClick(row.sourceType, row.sourceId, row.title) })
    }
}

@Composable
internal fun ProgressListLoadingRow() {
    Box(
        modifier = Modifier.fillMaxWidth().padding(StepwiseSpacing.medium),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator()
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
        ProgressMeter(row.executionRate)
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

/**
 * One already-title-resolved Lifetime Hours entry. The caller ([ProgressScreen]) resolves
 * [title] from the same already-loaded Activities list [sourceStatsRows] above renders from, at
 * render time rather than once at load time (FB-W10 logic review, MEDIUM: the two loads race, so
 * baking a title in at load time could permanently freeze a raw id).
 */
internal data class LifetimeHoursRow(
    val sourceId: String,
    val title: String,
    val totalMinutes: Double,
)

/**
 * `ADR-025`'s "lifetime map" (`ARCHITECTURE.md` P11: "secondary map/optional controls") - a
 * collapsed-by-default section under Activities, never loaded until [onToggle] first expands it
 * ([ProgressViewModel.onLifetimeHoursToggled]'s own lazy-load guard). Each card shares
 * [onSourceClick] with [sourceStatsRows]' own `SourceStatsCard` (FB-W10 design review, MEDIUM) -
 * the same Activity shown twice on this screen drills into the same place either time.
 */
internal fun LazyListScope.lifetimeHoursSection(
    expanded: Boolean,
    isLoading: Boolean,
    rows: List<LifetimeHoursRow>,
    onToggle: () -> Unit,
    onSourceClick: (ExecutableKind, String, String) -> Unit,
) {
    item { LifetimeHoursHeader(expanded = expanded, onToggle = onToggle) }
    if (expanded) {
        when {
            isLoading -> item { ProgressListLoadingRow() }
            rows.isEmpty() -> {
                item {
                    Text(
                        text = stringResource(R.string.progress_lifetime_hours_empty),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            else -> {
                items(rows, key = { "lifetime-${it.sourceId}" }) { row ->
                    LifetimeHoursCard(
                        title = row.title,
                        totalMinutes = row.totalMinutes,
                        onClick = { onSourceClick(ExecutableKind.ACTIVITY, row.sourceId, row.title) },
                    )
                }
            }
        }
    }
}

// Parameterized the same way routine_expand/routine_collapse already are ("%1$s ▾"/"%1$s ▴",
// `app/src/main/res/values/routine_strings.xml`) rather than baking the label into two separate
// strings (FB-W10 design review, MEDIUM: one expand/collapse affordance had drifted into two
// shapes in the same app) - :feature:progress can't reference :app's own string resources, so
// this is the same shape under a module-local string, not the literal shared string.
@Composable
private fun LifetimeHoursHeader(
    expanded: Boolean,
    onToggle: () -> Unit,
) {
    val title = stringResource(R.string.progress_lifetime_hours_title)
    TextButton(onClick = onToggle, modifier = Modifier.fillMaxWidth()) {
        val label = if (expanded) R.string.progress_lifetime_hours_collapse else R.string.progress_lifetime_hours_expand
        Text(text = stringResource(label, title))
    }
}

@Composable
private fun LifetimeHoursCard(
    title: String,
    totalMinutes: Double,
    onClick: () -> Unit,
) {
    StepwiseCard(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = StepwiseSpacing.small)
                .clickable(onClick = onClick),
    ) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Text(
            text = formatDurationMinutes(totalMinutes.roundToInt()),
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

internal fun LazyListScope.lifeAreaRows(
    rows: List<LifeAreaBalanceRow>,
    onLifeAreaClick: ((LifeAreaId) -> Unit)?,
) {
    items(rows, key = { it.lifeAreaId.value }) { row ->
        val open =
            if (onLifeAreaClick == null) {
                Modifier
            } else {
                Modifier.clickable(role = Role.Button) {
                    onLifeAreaClick(row.lifeAreaId)
                }
            }
        StepwiseCard(modifier = Modifier.fillMaxWidth().padding(bottom = StepwiseSpacing.small).then(open)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(text = row.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                if (onLifeAreaClick != null) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(text = lifeAreaSummary(row), style = MaterialTheme.typography.bodySmall)
            ProgressMeter(row.executionRate)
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
