@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.progress

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.calculation.PeriodKind
import com.stepwise.core.common.formatDurationMinutes
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwiseSingleSelectChipRow
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.ExecutableKind
import kotlin.math.roundToInt

@Composable
fun ProgressRoute(
    onSourceClick: (ExecutableKind, String) -> Unit,
    viewModel: ProgressViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = { StepwiseTopBar(title = stringResource(R.string.progress_title)) },
    ) { padding ->
        ProgressScreen(
            state = state,
            onPeriodChanged = viewModel::onPeriodChanged,
            onCategoryChanged = viewModel::onCategoryChanged,
            onSourceClick = onSourceClick,
            modifier = Modifier.padding(padding),
        )
    }
}

@Composable
fun ProgressScreen(
    state: ProgressUiState,
    onPeriodChanged: (PeriodKind) -> Unit,
    onCategoryChanged: (ProgressCategory) -> Unit,
    onSourceClick: (ExecutableKind, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        is ProgressUiState.Loading -> {
            StepwiseLoadingState(modifier = modifier, label = stringResource(R.string.progress_loading))
        }
        is ProgressUiState.SignedOut -> Unit
        is ProgressUiState.Error -> {
            StepwiseErrorState(modifier = modifier, message = stringResource(R.string.progress_error_generic))
        }
        is ProgressUiState.Content -> {
            ProgressContent(
                state = state,
                onPeriodChanged = onPeriodChanged,
                onCategoryChanged = onCategoryChanged,
                onSourceClick = onSourceClick,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun ProgressContent(
    state: ProgressUiState.Content,
    onPeriodChanged: (PeriodKind) -> Unit,
    onCategoryChanged: (ProgressCategory) -> Unit,
    onSourceClick: (ExecutableKind, String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().padding(StepwiseSpacing.medium)) {
        PeriodSelector(selected = state.period, onPeriodChanged = onPeriodChanged)
        CategorySelector(
            selected = state.category,
            onCategoryChanged = onCategoryChanged,
            modifier = Modifier.padding(top = StepwiseSpacing.small),
        )
        ProgressList(state = state, onSourceClick = onSourceClick)
    }
}

// itemLabel is a plain (T) -> String, not a @Composable lambda (StepwiseSingleSelectChipRow's
// own signature) - calling a @Composable string lookup from inside it fails to compile
// (COMPOSABLE_INVOCATION), caught by DEV-024's own CI run. Every label is resolved up front, in
// this @Composable's own body, into a plain Map the non-composable itemLabel lambda just reads -
// the same shape GoalFormScreen's own chip rows already use for their archived-item suffix.
@Composable
private fun PeriodSelector(
    selected: PeriodKind,
    onPeriodChanged: (PeriodKind) -> Unit,
) {
    val labels = periodLabels()
    StepwiseSingleSelectChipRow(
        items = PeriodKind.entries,
        selectedId = selected.name,
        itemId = { it.name },
        itemLabel = { labels.getValue(it) },
        onSelectedChange = { id -> id?.let { onPeriodChanged(PeriodKind.valueOf(it)) } },
    )
}

@Composable
private fun CategorySelector(
    selected: ProgressCategory,
    onCategoryChanged: (ProgressCategory) -> Unit,
    modifier: Modifier = Modifier,
) {
    val labels = categoryLabels()
    StepwiseSingleSelectChipRow(
        items = ProgressCategory.entries,
        selectedId = selected.name,
        itemId = { it.name },
        itemLabel = { labels.getValue(it) },
        onSelectedChange = { id -> id?.let { onCategoryChanged(ProgressCategory.valueOf(it)) } },
        modifier = modifier,
    )
}

@Composable
private fun ProgressList(
    state: ProgressUiState.Content,
    onSourceClick: (ExecutableKind, String) -> Unit,
) {
    val isEmpty =
        when (state.category) {
            ProgressCategory.GOALS -> state.goals.isEmpty()
            ProgressCategory.ACTIVITIES -> state.activities.isEmpty()
            ProgressCategory.HABITS -> state.habits.isEmpty()
            ProgressCategory.LIFE_AREAS -> state.lifeAreas.isEmpty()
        }
    LazyColumn(modifier = Modifier.fillMaxSize().padding(top = StepwiseSpacing.medium)) {
        if (isEmpty && !state.isLoadingCategory) {
            item { Text(text = stringResource(R.string.progress_empty), style = MaterialTheme.typography.bodyMedium) }
        } else {
            when (state.category) {
                ProgressCategory.GOALS -> goalRows(state.goals)
                ProgressCategory.ACTIVITIES -> sourceStatsRows(state.activities, onSourceClick)
                ProgressCategory.HABITS -> sourceStatsRows(state.habits, onSourceClick)
                ProgressCategory.LIFE_AREAS -> lifeAreaRows(state.lifeAreas)
            }
        }
    }
}

private fun LazyListScope.goalRows(goals: List<GoalProgressRow>) {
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

private fun LazyListScope.sourceStatsRows(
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
    val rate = row.executionRate ?: return stringResource(R.string.progress_no_sessions)
    val rateLabel = stringResource(R.string.progress_execution_rate, rate.roundToInt())
    val trend = row.trend ?: return rateLabel
    val trendLabel = stringResource(R.string.progress_execution_trend, trend.roundToInt())
    return "$rateLabel ($trendLabel)"
}

private fun LazyListScope.lifeAreaRows(rows: List<LifeAreaBalanceRow>) {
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

@Composable
private fun periodLabels(): Map<PeriodKind, String> =
    mapOf(
        PeriodKind.WEEK to stringResource(R.string.progress_period_week),
        PeriodKind.MONTH to stringResource(R.string.progress_period_month),
        PeriodKind.YEAR to stringResource(R.string.progress_period_year),
        PeriodKind.ALL_TIME to stringResource(R.string.progress_period_all_time),
    )

@Composable
private fun categoryLabels(): Map<ProgressCategory, String> =
    mapOf(
        ProgressCategory.GOALS to stringResource(R.string.progress_category_goals),
        ProgressCategory.ACTIVITIES to stringResource(R.string.progress_category_activities),
        ProgressCategory.HABITS to stringResource(R.string.progress_category_habits),
        ProgressCategory.LIFE_AREAS to stringResource(R.string.progress_category_life_areas),
    )
