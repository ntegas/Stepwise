@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.progress

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Search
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
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwisePageHeader
import com.stepwise.core.designsystem.component.StepwiseSegmentedControl
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.LifeAreaId
import com.stepwise.domain.usecase.LifetimePracticeEntry

@Composable
fun ProgressRoute(
    onGoalClick: (GoalId) -> Unit,
    onSourceClick: (ExecutableKind, String, String) -> Unit,
    viewModel: ProgressViewModel = hiltViewModel(),
    onWeeklyReview: (() -> Unit)? = null,
    onPersonalHistory: (() -> Unit)? = null,
    onSearchClick: (() -> Unit)? = null,
    onLifeAreaClick: ((LifeAreaId) -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            StepwisePageHeader(
                title = stringResource(R.string.progress_title),
                leading =
                    onSearchClick?.let {
                        StepwiseTopBarAction(Icons.Filled.Search, stringResource(R.string.progress_open_search), it)
                    },
                actions =
                    listOfNotNull(
                        onPersonalHistory?.let {
                            StepwiseTopBarAction(
                                Icons.AutoMirrored.Filled.List,
                                stringResource(R.string.personal_history),
                                it,
                            )
                        },
                        onWeeklyReview?.let {
                            StepwiseTopBarAction(Icons.Filled.DateRange, stringResource(R.string.week_review), it)
                        },
                    ),
            )
        },
    ) { padding ->
        ProgressScreen(
            state = state,
            onPeriodChanged = viewModel::onPeriodChanged,
            onCategoryChanged = viewModel::onCategoryChanged,
            onGoalClick = onGoalClick,
            onSourceClick = onSourceClick,
            onLifeAreaClick = onLifeAreaClick,
            onLifetimeHoursToggled = viewModel::onLifetimeHoursToggled,
            modifier = Modifier.padding(padding),
        )
    }
}

@Composable
fun ProgressScreen(
    state: ProgressUiState,
    onPeriodChanged: (PeriodKind) -> Unit,
    onCategoryChanged: (ProgressCategory) -> Unit,
    onGoalClick: (GoalId) -> Unit,
    onSourceClick: (ExecutableKind, String, String) -> Unit,
    onLifetimeHoursToggled: () -> Unit,
    modifier: Modifier = Modifier,
    onLifeAreaClick: ((LifeAreaId) -> Unit)? = null,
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
                onGoalClick = onGoalClick,
                onSourceClick = onSourceClick,
                onLifeAreaClick = onLifeAreaClick,
                onLifetimeHoursToggled = onLifetimeHoursToggled,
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
    onGoalClick: (GoalId) -> Unit,
    onSourceClick: (ExecutableKind, String, String) -> Unit,
    onLifeAreaClick: ((LifeAreaId) -> Unit)?,
    onLifetimeHoursToggled: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxSize().padding(StepwiseSpacing.medium)) {
        PeriodSelector(selected = state.period, onPeriodChanged = onPeriodChanged)
        ProgressList(
            state = state,
            onCategoryChanged = onCategoryChanged,
            onGoalClick = onGoalClick,
            onSourceClick = onSourceClick,
            onLifeAreaClick = onLifeAreaClick,
            onLifetimeHoursToggled = onLifetimeHoursToggled,
        )
    }
}

@Composable
private fun ProgressList(
    state: ProgressUiState.Content,
    onCategoryChanged: (ProgressCategory) -> Unit,
    onGoalClick: (GoalId) -> Unit,
    onSourceClick: (ExecutableKind, String, String) -> Unit,
    onLifeAreaClick: ((LifeAreaId) -> Unit)?,
    onLifetimeHoursToggled: () -> Unit,
) {
    val isEmpty =
        when (state.category) {
            ProgressCategory.GOALS -> state.goals.isEmpty()
            ProgressCategory.ACTIVITIES -> state.activities.isEmpty()
            ProgressCategory.HABITS -> state.habits.isEmpty()
            ProgressCategory.LIFE_AREAS -> state.lifeAreas.isEmpty()
        }
    LazyColumn(modifier = Modifier.fillMaxSize().padding(top = StepwiseSpacing.medium)) {
        executionSummary(state.execution, state.recordedMinutes)
        item {
            CategorySelector(
                selected = state.category,
                onCategoryChanged = onCategoryChanged,
                modifier = Modifier.padding(bottom = StepwiseSpacing.medium),
            )
        }
        when {
            // DEV-024 design/user-flow review (MEDIUM): switching to a category/period not yet
            // loaded this session left the list area blank with no feedback at all between the
            // tap and the fanned-out per-row stat calls finishing - this small inline indicator
            // fills that gap without a second full-screen StepwiseLoadingState (reserved for the
            // very first load).
            isEmpty && state.isLoadingCategory -> item { ProgressListLoadingRow() }
            isEmpty -> {
                item {
                    Text(text = stringResource(R.string.progress_empty), style = MaterialTheme.typography.bodyMedium)
                }
            }
            else -> {
                when (state.category) {
                    ProgressCategory.GOALS -> goalRows(state.goals, onGoalClick)
                    ProgressCategory.ACTIVITIES -> sourceStatsRows(state.activities, onSourceClick)
                    ProgressCategory.HABITS -> sourceStatsRows(state.habits, onSourceClick)
                    ProgressCategory.LIFE_AREAS -> lifeAreaRows(state.lifeAreas, onLifeAreaClick)
                }
            }
        }
        if (state.category == ProgressCategory.ACTIVITIES) {
            lifetimeHoursSection(
                expanded = state.lifetimeHoursExpanded,
                isLoading = state.isLoadingLifetimeHours,
                rows = resolveLifetimeHoursRows(state.lifetimeHours, state.activities),
                onToggle = onLifetimeHoursToggled,
                onSourceClick = onSourceClick,
            )
        }
    }
}

// Split out of ProgressList's own body (detekt CyclomaticComplexMethod - the title lookup's
// elvis fallback pushed that function's branch count past the threshold) rather than suppressed;
// resolving titles still happens on every ProgressList render, same render-time guarantee the
// lifetimeHoursSection KDoc documents.
private fun resolveLifetimeHoursRows(
    entries: List<LifetimePracticeEntry>,
    activities: List<SourceStatsRow>,
): List<LifetimeHoursRow> {
    val titles = activities.associateBy({ it.sourceId }, { it.title })
    return entries.map { entry ->
        LifetimeHoursRow(
            sourceId = entry.sourceId,
            title = titles[entry.sourceId] ?: entry.sourceId,
            totalMinutes = entry.totalMinutes,
        )
    }
}

// optionLabel is a plain (T) -> String, not a @Composable lambda (StepwiseSegmentedControl's own
// signature) - calling a @Composable string lookup from inside it fails to compile
// (COMPOSABLE_INVOCATION), caught by DEV-024's own CI run against the chip row this replaces.
// Every label is resolved up front, in this @Composable's own body, into a plain Map the
// non-composable optionLabel lambda just reads - the same shape GoalFormScreen's own chip rows
// already use for their archived-item suffix.
//
// FB-D05: DESIGN_HANDOFF.md §3 names this screen's Week/Month/Year/All-time and
// Goals/Activities/Habits/LifeAreas pickers as exactly StepwiseSegmentedControl's own worked
// examples (a short, fixed option set in one continuous pill) - StepwiseSingleSelectChipRow's
// separately-outlined, scrollable chips are the right shape for a long/variable list (e.g. Life
// Areas elsewhere in this app), not this screen's two always-four-item pickers.
@Composable
private fun PeriodSelector(
    selected: PeriodKind,
    onPeriodChanged: (PeriodKind) -> Unit,
) {
    val labels = periodLabels()
    StepwiseSegmentedControl(
        options = PeriodKind.entries,
        selected = selected,
        optionLabel = { labels.getValue(it) },
        onSelectedChange = onPeriodChanged,
    )
}

@Composable
private fun CategorySelector(
    selected: ProgressCategory,
    onCategoryChanged: (ProgressCategory) -> Unit,
    modifier: Modifier = Modifier,
) {
    val labels = categoryLabels()
    StepwiseSegmentedControl(
        options = ProgressCategory.entries,
        selected = selected,
        optionLabel = { labels.getValue(it) },
        onSelectedChange = onCategoryChanged,
        modifier = modifier,
    )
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
