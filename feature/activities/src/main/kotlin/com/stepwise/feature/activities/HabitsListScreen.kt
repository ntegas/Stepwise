@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.activities

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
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
import com.stepwise.core.designsystem.component.StepwiseEmptyState
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwisePanelRow
import com.stepwise.core.designsystem.component.StepwiseSectionLabel
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.Habit
import com.stepwise.core.model.HabitId

@Composable
fun HabitsRoute(
    onHabitClick: (HabitId) -> Unit,
    onAddHabitClick: () -> Unit,
    onBack: () -> Unit,
    viewModel: HabitsListViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            LibraryBar(
                title = stringResource(R.string.habits_title),
                addLabel = stringResource(R.string.habits_add_content_description),
                onAdd = if (state is HabitsListUiState.SignedOut) null else onAddHabitClick,
                onBack = onBack,
            )
        },
    ) { padding ->
        HabitsListScreen(state = state, onHabitClick = onHabitClick, modifier = Modifier.padding(padding))
    }
}

@Composable
fun HabitsListScreen(
    state: HabitsListUiState,
    onHabitClick: (HabitId) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        is HabitsListUiState.Loading -> {
            StepwiseLoadingState(modifier = modifier, label = stringResource(R.string.habits_loading))
        }
        is HabitsListUiState.SignedOut -> Unit
        is HabitsListUiState.Error -> {
            StepwiseErrorState(modifier = modifier, message = stringResource(R.string.habits_error_generic))
        }
        is HabitsListUiState.Content -> {
            HabitsListContent(modifier = modifier, state = state, onHabitClick = onHabitClick)
        }
    }
}

@Composable
private fun HabitsListContent(
    state: HabitsListUiState.Content,
    onHabitClick: (HabitId) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.active.isEmpty() && state.archived.isEmpty()) {
        StepwiseEmptyState(modifier = modifier, message = stringResource(R.string.habits_empty))
        return
    }
    val activeHeader = stringResource(R.string.habits_section_active)
    val archivedHeader = stringResource(R.string.habits_section_archived)
    LazyColumn(modifier = modifier.fillMaxSize().padding(StepwiseSpacing.medium)) {
        item {
            Text(
                stringResource(R.string.habits_hint),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        habitSection(state.active, activeHeader, state.summaries, onHabitClick)
        habitSection(state.archived, archivedHeader, state.summaries, onHabitClick)
    }
}

private fun LazyListScope.habitSection(
    habits: List<Habit>,
    header: String,
    summaries: Map<String, PracticeSummary>,
    onHabitClick: (HabitId) -> Unit,
) {
    if (habits.isEmpty()) return
    item {
        StepwiseSectionLabel(
            header,
            Modifier.padding(top = StepwiseSpacing.large, bottom = StepwiseSpacing.small),
        )
    }
    itemsIndexed(habits, key = { _, row -> row.id.value }) { index, row ->
        StepwisePanelRow(first = index == 0, last = index == habits.lastIndex) {
            LibraryRow(row.title, summaries[row.id.value], showDays = true) { onHabitClick(row.id) }
        }
    }
}
