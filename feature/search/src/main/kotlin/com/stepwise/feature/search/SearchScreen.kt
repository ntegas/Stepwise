package com.stepwise.feature.search

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseEmptyState
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwisePanelRow
import com.stepwise.core.designsystem.component.StepwiseSectionLabel
import com.stepwise.core.designsystem.theme.StepwiseDesign
import com.stepwise.core.designsystem.theme.StepwiseLifeAreaColors
import com.stepwise.core.designsystem.theme.StepwiseSpacing

@Composable
fun SearchRoute(
    onResultClick: (SearchResult) -> Unit,
    onBack: () -> Unit,
    viewModel: SearchViewModel = hiltViewModel(),
    listSearch: Boolean = false,
    activitiesOnly: Boolean = false,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val emptyPromptRes =
        if (activitiesOnly) R.string.search_empty_prompt_activities_only else R.string.search_empty_prompt
    Scaffold { padding ->
        SearchScreen(
            state = state,
            onQueryChanged = viewModel::onQueryChanged,
            onResultClick = onResultClick,
            modifier = Modifier.padding(padding),
            onBack = onBack,
            showFilters = !listSearch && !activitiesOnly,
            emptyPromptRes = emptyPromptRes,
        )
    }
}

@Composable
fun SearchScreen(
    state: SearchUiState,
    onQueryChanged: (String) -> Unit,
    onResultClick: (SearchResult) -> Unit,
    modifier: Modifier = Modifier,
    onBack: () -> Unit = {},
    showFilters: Boolean = true,
    emptyPromptRes: Int = R.string.search_empty_prompt,
) {
    Column(modifier.fillMaxSize().imePadding().padding(horizontal = StepwiseDesign.current.gutter)) {
        SearchField((state as? SearchUiState.Content)?.query.orEmpty(), onQueryChanged, onBack)
        when (state) {
            is SearchUiState.Loading -> StepwiseLoadingState(label = stringResource(R.string.search_loading))
            is SearchUiState.SignedOut -> Unit
            is SearchUiState.Error -> StepwiseErrorState(message = stringResource(R.string.search_error_generic))
            is SearchUiState.Content -> SearchContent(state, onResultClick, showFilters, emptyPromptRes)
        }
    }
}

@Composable
private fun SearchContent(
    state: SearchUiState.Content,
    onResultClick: (SearchResult) -> Unit,
    showFilters: Boolean,
    emptyPromptRes: Int,
) {
    var filter by rememberSaveable { mutableStateOf(SearchFilter.ALL) }
    val visible = state.results.filter { filter.resultLabel == null || it.typeLabelRes() == filter.resultLabel }
    LazyColumn(Modifier.fillMaxSize()) {
        if (showFilters) item { Filters(filter) { filter = it } }
        if (state.query.isBlank() || visible.isEmpty()) {
            item {
                val prompt = if (state.query.isBlank()) emptyPromptRes else R.string.search_empty_no_results
                StepwiseEmptyState(
                    modifier = Modifier.fillMaxWidth().padding(vertical = StepwiseSpacing.extraLarge),
                    message = stringResource(prompt),
                )
            }
        } else {
            item {
                StepwiseSectionLabel(
                    stringResource(R.string.search_results_title),
                    Modifier.padding(vertical = StepwiseSpacing.small),
                )
            }
            itemsIndexed(visible, key = { _, result -> result.resultKey() }) { index, result ->
                StepwisePanelRow(first = index == 0, last = index == visible.lastIndex) {
                    SearchResultRow(result) { onResultClick(result) }
                }
            }
        }
    }
}

@Composable
private fun Filters(
    selected: SearchFilter,
    onSelect: (SearchFilter) -> Unit,
) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SearchFilter.entries.forEach { option ->
            val active = option == selected
            Surface(
                selected = active,
                onClick = { onSelect(if (active) SearchFilter.ALL else option) },
                shape = CircleShape,
                color = if (active) StepwiseDesign.current.ink else MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = if (active) StepwiseDesign.current.onInk else MaterialTheme.colorScheme.onSurface,
            ) {
                Text(
                    text = stringResource(option.label),
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.padding(horizontal = StepwiseSpacing.medium, vertical = StepwiseSpacing.small),
                )
            }
        }
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChanged: (String) -> Unit,
    onBack: () -> Unit,
) {
    val back = stringResource(R.string.search_back_content_description)
    val label = stringResource(R.string.search_query_label)
    Row(
        Modifier.fillMaxWidth().padding(vertical = StepwiseSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BasicTextField(
            value = query,
            onValueChange = onQueryChanged,
            singleLine = true,
            modifier = Modifier.weight(1f).semantics { contentDescription = label },
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            decorationBox = { field ->
                Row(
                    modifier =
                        Modifier
                            .fillMaxWidth()
                            .heightIn(min = StepwiseSpacing.extraExtraLarge)
                            .background(MaterialTheme.colorScheme.surfaceContainerLow, CircleShape)
                            .padding(start = StepwiseDesign.current.gap),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
                ) {
                    Icon(Icons.Filled.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    Box(Modifier.weight(1f)) {
                        if (query.isEmpty()) {
                            Text(
                                label,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        field()
                    }
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChanged("") }) {
                            Icon(Icons.Filled.Close, stringResource(R.string.search_clear))
                        }
                    }
                }
            },
        )
        TextButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = back }) {
            Text(stringResource(R.string.search_cancel), style = MaterialTheme.typography.bodyLarge)
        }
    }
}

private enum class SearchFilter(
    val label: Int,
    val resultLabel: Int? = null,
) {
    ALL(R.string.search_filter_all),
    GOALS(R.string.search_filter_goals, R.string.search_type_goal),
    ACTIONS(R.string.search_filter_actions, R.string.search_type_task),
    ACTIVITIES(R.string.search_filter_activities, R.string.search_type_activity),
    HABITS(R.string.search_filter_habits, R.string.search_type_habit),
    PROJECTS(R.string.search_filter_projects, R.string.search_type_project),
}

@Composable
private fun SearchResultRow(
    result: SearchResult,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = StepwiseDesign.current.gutter, vertical = StepwiseDesign.current.rowPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(StepwiseDesign.current.gap),
    ) {
        val tint =
            when (result) {
                is SearchResult.GoalResult -> StepwiseDesign.current.palette.goal
                is SearchResult.ActivityResult -> StepwiseLifeAreaColors.last()
                is SearchResult.HabitResult -> StepwiseLifeAreaColors[HABIT_COLOR]
                is SearchResult.ProjectResult -> StepwiseLifeAreaColors[PROJECT_COLOR]
                is SearchResult.TaskResult -> StepwiseLifeAreaColors.first()
            }
        Surface(color = tint, shape = MaterialTheme.shapes.small, modifier = Modifier.weight(TYPE_WEIGHT)) {
            Text(
                text = stringResource(result.typeLabelRes()),
                style = MaterialTheme.typography.labelMedium,
                color = StepwiseDesign.current.onInk,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(StepwiseSpacing.extraSmall),
            )
        }
        Column(Modifier.weight(1f)) {
            Text(result.title, style = MaterialTheme.typography.bodyLarge)
            val note = result.subtitle()
            if (note != null) {
                Text(
                    note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Icon(
            Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun SearchResult.subtitle(): String? =
    when (this) {
        is SearchResult.GoalResult -> deadline?.let { stringResource(R.string.search_due, it.toDisplayString()) }
        is SearchResult.TaskResult -> listTitle ?: date?.toDisplayString() ?: stringResource(R.string.search_no_date)
        else -> null
    }

private const val HABIT_COLOR = 3
private const val PROJECT_COLOR = 4
private const val TYPE_WEIGHT = 0.45f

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
        is SearchResult.ProjectResult -> if (namedList) R.string.search_type_list else R.string.search_type_project
        is SearchResult.TaskResult -> R.string.search_type_task
    }
