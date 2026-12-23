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
import com.stepwise.core.model.Activity
import com.stepwise.core.model.ActivityId

@Composable
fun ActivitiesRoute(
    onActivityClick: (ActivityId) -> Unit,
    onAddActivityClick: () -> Unit,
    onBack: () -> Unit,
    viewModel: ActivitiesListViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            LibraryBar(
                title = stringResource(R.string.activities_title),
                addLabel = stringResource(R.string.activities_add_content_description),
                onAdd = if (state is ActivitiesListUiState.SignedOut) null else onAddActivityClick,
                onBack = onBack,
            )
        },
    ) { padding ->
        ActivitiesListScreen(
            state = state,
            onActivityClick = onActivityClick,
            modifier = Modifier.padding(padding),
        )
    }
}

@Composable
fun ActivitiesListScreen(
    state: ActivitiesListUiState,
    onActivityClick: (ActivityId) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        is ActivitiesListUiState.Loading -> {
            StepwiseLoadingState(modifier = modifier, label = stringResource(R.string.activities_loading))
        }
        is ActivitiesListUiState.SignedOut -> Unit
        is ActivitiesListUiState.Error -> {
            StepwiseErrorState(modifier = modifier, message = stringResource(R.string.activities_error_generic))
        }
        is ActivitiesListUiState.Content -> {
            ActivitiesListContent(modifier = modifier, state = state, onActivityClick = onActivityClick)
        }
    }
}

@Composable
private fun ActivitiesListContent(
    state: ActivitiesListUiState.Content,
    onActivityClick: (ActivityId) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (state.active.isEmpty() && state.archived.isEmpty()) {
        StepwiseEmptyState(modifier = modifier, message = stringResource(R.string.activities_empty))
        return
    }
    val activeHeader = stringResource(R.string.activities_section_active)
    val archivedHeader = stringResource(R.string.activities_section_archived)
    LazyColumn(modifier = modifier.fillMaxSize().padding(StepwiseSpacing.medium)) {
        item {
            Text(
                stringResource(R.string.activities_hint),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        activitySection(state.active, activeHeader, state.summaries, onActivityClick)
        activitySection(state.archived, archivedHeader, state.summaries, onActivityClick)
    }
}

private fun LazyListScope.activitySection(
    activities: List<Activity>,
    header: String,
    summaries: Map<String, PracticeSummary>,
    onActivityClick: (ActivityId) -> Unit,
) {
    if (activities.isEmpty()) return
    item {
        StepwiseSectionLabel(
            header,
            Modifier.padding(top = StepwiseSpacing.large, bottom = StepwiseSpacing.small),
        )
    }
    itemsIndexed(activities, key = { _, row -> row.id.value }) { index, row ->
        StepwisePanelRow(first = index == 0, last = index == activities.lastIndex) {
            LibraryRow(row.title, summaries[row.id.value], showDays = false) { onActivityClick(row.id) }
        }
    }
}
