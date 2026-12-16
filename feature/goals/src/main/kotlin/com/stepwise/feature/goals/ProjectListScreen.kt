@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.goals

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.designsystem.component.StepwiseDivider
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLinearProgressIndicator
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwisePageHeader
import com.stepwise.core.designsystem.component.StepwisePanel
import com.stepwise.core.designsystem.component.StepwiseSectionLabel
import com.stepwise.core.designsystem.component.StepwiseTile
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.designsystem.theme.StepwiseStatusColors
import com.stepwise.core.model.Project
import com.stepwise.core.model.ProjectId
import com.stepwise.domain.usecase.TaskListCounts
import com.stepwise.domain.usecase.isComplete

@Composable
fun ProjectListRoute(
    onProjectClick: (ProjectId) -> Unit,
    onAddProjectClick: () -> Unit,
    onBack: () -> Unit,
    viewModel: ProjectListViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            StepwisePageHeader(
                title = stringResource(R.string.project_list_title),
                subtitle = stringResource(R.string.project_list_subtitle),
                leading =
                    StepwiseTopBarAction(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.project_form_back_content_description),
                        onClick = onBack,
                    ),
                actions =
                    if (state is ProjectListUiState.SignedOut) {
                        emptyList()
                    } else {
                        listOf(
                            StepwiseTopBarAction(
                                Icons.Filled.Add,
                                stringResource(R.string.project_list_add_content_description),
                                onAddProjectClick,
                            ),
                        )
                    },
            )
        },
    ) { padding ->
        ProjectListScreen(
            state = state,
            onProjectClick = onProjectClick,
            modifier = Modifier.padding(padding),
        )
    }
}

@Composable
fun ProjectListScreen(
    state: ProjectListUiState,
    onProjectClick: (ProjectId) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        is ProjectListUiState.Loading -> {
            StepwiseLoadingState(modifier = modifier, label = stringResource(R.string.project_list_loading))
        }
        is ProjectListUiState.SignedOut -> Unit
        is ProjectListUiState.Error -> {
            StepwiseErrorState(modifier = modifier, message = stringResource(R.string.project_list_error_generic))
        }
        is ProjectListUiState.Content -> {
            ProjectListContent(modifier = modifier, state = state, onProjectClick = onProjectClick)
        }
    }
}

@Composable
private fun ProjectListContent(
    state: ProjectListUiState.Content,
    onProjectClick: (ProjectId) -> Unit,
    modifier: Modifier = Modifier,
) {
    val activeHeader = stringResource(R.string.project_list_section_active)
    val archivedHeader = stringResource(R.string.project_list_section_archived)
    val isEmpty = state.active.isEmpty() && state.archived.isEmpty()
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(StepwiseSpacing.medium),
        verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.medium),
    ) {
        if (isEmpty) {
            item {
                Text(
                    text = stringResource(R.string.project_list_empty),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            projectSection(state.active, activeHeader, state, onProjectClick)
            projectSection(state.archived, archivedHeader, state, onProjectClick)
        }
    }
}

private fun LazyListScope.projectSection(
    projects: List<Project>,
    header: String,
    state: ProjectListUiState.Content,
    onProjectClick: (ProjectId) -> Unit,
) {
    if (projects.isEmpty()) return
    item {
        Column(verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
            StepwiseSectionLabel(text = header)
            StepwisePanel {
                projects.forEachIndexed { index, project ->
                    ProjectRow(
                        project = project,
                        counts = state.counts[project.id],
                        goalTitle = project.goalId?.let { state.goalTitles[it] },
                        onClick = onProjectClick,
                    )
                    if (index != projects.lastIndex) {
                        StepwiseDivider()
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectRow(
    project: Project,
    counts: TaskListCounts?,
    goalTitle: String?,
    onClick: (ProjectId) -> Unit,
) {
    val complete = counts?.isComplete == true
    val accent = if (complete) StepwiseStatusColors.success else MaterialTheme.colorScheme.primary
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable { onClick(project.id) }
                .padding(StepwiseSpacing.medium),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
    ) {
        StepwiseTile(if (complete) Icons.Filled.Check else Icons.AutoMirrored.Filled.List, accent)
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall),
        ) {
            Text(text = project.title, style = MaterialTheme.typography.titleMedium)
            goalTitle?.let {
                Text(
                    text = stringResource(R.string.project_list_goal, it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ProjectProgress(counts, complete)
        }
    }
}

@Composable
private fun ProjectProgress(
    counts: TaskListCounts?,
    complete: Boolean,
) {
    if (counts == null || counts.oneOff == 0) return
    val label = if (counts.repeating > 0) R.string.project_list_single_done else R.string.project_list_done
    Row(
        horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepwiseLinearProgressIndicator(
            progress = counts.done.toFloat() / counts.oneOff,
            color = if (complete) StepwiseStatusColors.success else MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = stringResource(label, counts.done, counts.oneOff),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    if (counts.repeating > 0) {
        Text(
            text = stringResource(R.string.project_list_repeats, counts.repeating),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
