@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.search

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseEmptyState
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLoadingState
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
    Column(modifier = modifier.fillMaxSize().padding(StepwiseSpacing.medium)) {
        StepwiseTextField(
            value = state.query,
            onValueChange = onQueryChanged,
            label = stringResource(R.string.search_query_label),
        )
        when {
            state.query.isBlank() -> {
                StepwiseEmptyState(
                    modifier = Modifier.fillMaxSize(),
                    message = stringResource(R.string.search_empty_prompt),
                )
            }
            state.results.isEmpty() -> {
                StepwiseEmptyState(
                    modifier = Modifier.fillMaxSize(),
                    message = stringResource(R.string.search_empty_no_results),
                )
            }
            else -> {
                LazyColumn(modifier = Modifier.fillMaxSize().padding(top = StepwiseSpacing.small)) {
                    items(state.results, key = { it.resultKey() }) { result ->
                        SearchResultRow(result = result, onClick = { onResultClick(result) })
                    }
                }
            }
        }
    }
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
        Text(text = result.title, style = MaterialTheme.typography.titleMedium)
        Text(
            text = stringResource(result.typeLabelRes()),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = StepwiseSpacing.extraSmall),
        )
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
