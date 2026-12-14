@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.stepwise.feature.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseEmptyState
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseFilterChip
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwiseStatusPill
import com.stepwise.core.designsystem.component.StepwiseTextField
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing

@Composable
fun SearchRoute(
    onResultClick: (SearchResult) -> Unit,
    onBack: () -> Unit,
    viewModel: SearchViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            StepwiseTopBar(
                title = stringResource(R.string.search_title),
                navigationAction =
                    StepwiseTopBarAction(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.search_back_content_description),
                        onClick = onBack,
                    ),
            )
        },
    ) { padding ->
        SearchScreen(
            state = state,
            onQueryChanged = viewModel::onQueryChanged,
            onResultClick = onResultClick,
            modifier = Modifier.padding(padding),
        )
    }
}

@Composable
fun SearchScreen(
    state: SearchUiState,
    onQueryChanged: (String) -> Unit,
    onResultClick: (SearchResult) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        is SearchUiState.Loading -> {
            StepwiseLoadingState(modifier = modifier, label = stringResource(R.string.search_loading))
        }
        is SearchUiState.SignedOut -> Unit
        is SearchUiState.Error -> {
            StepwiseErrorState(modifier = modifier, message = stringResource(R.string.search_error_generic))
        }
        is SearchUiState.Content -> {
            SearchContent(
                state = state,
                onQueryChanged = onQueryChanged,
                onResultClick = onResultClick,
                modifier = modifier,
            )
        }
    }
}

@Composable
private fun SearchContent(
    state: SearchUiState.Content,
    onQueryChanged: (String) -> Unit,
    onResultClick: (SearchResult) -> Unit,
    modifier: Modifier = Modifier,
) {
    var filter by rememberSaveable { mutableStateOf(SearchFilter.ALL) }
    val visible = state.results.filter { filter.resultLabel == null || it.typeLabelRes() == filter.resultLabel }
    Column(modifier = modifier.fillMaxSize().imePadding().padding(horizontal = StepwiseSpacing.medium)) {
        SearchField(state.query, onQueryChanged)
        LazyColumn(modifier = Modifier.fillMaxSize()) {
            item {
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(top = StepwiseSpacing.small),
                    horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
                ) {
                    SearchFilter.entries.forEach { option ->
                        StepwiseFilterChip(
                            label = stringResource(option.label),
                            selected = option == filter,
                            onSelectedChange = { filter = if (it) option else SearchFilter.ALL },
                        )
                    }
                }
            }
            when {
                state.query.isBlank() ->
                    item {
                        StepwiseEmptyState(
                            modifier = Modifier.fillMaxWidth().padding(vertical = StepwiseSpacing.extraLarge),
                            message = stringResource(R.string.search_empty_prompt),
                        )
                    }
                visible.isEmpty() ->
                    item {
                        StepwiseEmptyState(
                            modifier = Modifier.fillMaxWidth().padding(vertical = StepwiseSpacing.extraLarge),
                            message = stringResource(R.string.search_empty_no_results),
                        )
                    }
                else -> {
                    item {
                        Text(
                            stringResource(R.string.search_results_title),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = StepwiseSpacing.small),
                        )
                    }
                    items(visible, key = { it.resultKey() }) { result ->
                        SearchResultRow(result = result, onClick = { onResultClick(result) })
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChanged: (String) -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        StepwiseTextField(
            value = query,
            onValueChange = onQueryChanged,
            label = stringResource(R.string.search_query_label),
            modifier = Modifier.weight(1f),
        )
        if (query.isNotEmpty()) {
            IconButton(onClick = { onQueryChanged("") }) {
                Icon(Icons.Filled.Close, stringResource(R.string.search_clear))
            }
        }
    }
}

private enum class SearchFilter(
    val label: Int,
    val resultLabel: Int? = null,
) {
    ALL(R.string.search_filter_all),
    GOALS(R.string.search_filter_goals, R.string.search_type_goal),
    ACTIVITIES(R.string.search_filter_activities, R.string.search_type_activity),
    HABITS(R.string.search_filter_habits, R.string.search_type_habit),
    PROJECTS(R.string.search_filter_projects, R.string.search_type_project),
    ACTIONS(R.string.search_filter_actions, R.string.search_type_task),
}

@Composable
private fun SearchResultRow(
    result: SearchResult,
    onClick: () -> Unit,
) {
    StepwiseCard(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = StepwiseSpacing.small)
                .clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall),
            ) {
                StepwiseStatusPill(
                    label = stringResource(result.typeLabelRes()),
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(text = result.title, style = MaterialTheme.typography.bodyLarge)
            }
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun SearchResult.resultKey(): String =
    when (this) {
        is SearchResult.GoalResult -> "goal/${id.value}"
        is SearchResult.ActivityResult -> "activity/${id.value}"
        is SearchResult.HabitResult -> "habit/${id.value}"
        is SearchResult.ProjectResult -> "project/${id.value}"
        is SearchResult.TaskResult -> "task/${id.value}"
    }

private fun SearchResult.typeLabelRes(): Int =
    when (this) {
        is SearchResult.GoalResult -> R.string.search_type_goal
        is SearchResult.ActivityResult -> R.string.search_type_activity
        is SearchResult.HabitResult -> R.string.search_type_habit
        is SearchResult.ProjectResult -> R.string.search_type_project
        is SearchResult.TaskResult -> R.string.search_type_task
    }
