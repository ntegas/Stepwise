@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.goals

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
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
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.Project
import com.stepwise.core.model.ProjectId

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
            StepwiseTopBar(
                title = stringResource(R.string.project_list_title),
                navigationAction =
                    StepwiseTopBarAction(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.project_form_back_content_description),
                        onClick = onBack,
                    ),
            )
        },
        floatingActionButton = {
            if (state !is ProjectListUiState.SignedOut) {
                FloatingActionButton(onClick = onAddProjectClick) {
                    Icon(
                        imageVector = Icons.Filled.Add,
                        contentDescription = stringResource(R.string.project_list_add_content_description),
                    )
                }
            }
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
    LazyColumn(modifier = modifier.fillMaxSize().padding(StepwiseSpacing.medium)) {
        if (isEmpty) {
            item {
                Text(
                    text = stringResource(R.string.project_list_empty),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        } else {
            projectSection(state.active, activeHeader, onProjectClick)
            projectSection(state.archived, archivedHeader, onProjectClick)
        }
    }
}

private fun LazyListScope.projectSection(
    projects: List<Project>,
    header: String,
    onProjectClick: (ProjectId) -> Unit,
) {
    if (projects.isEmpty()) return
    item { Text(text = header, style = MaterialTheme.typography.titleMedium) }
    items(projects, key = { it.id.value }) { project -> ProjectRow(project = project, onClick = onProjectClick) }
}

@Composable
private fun ProjectRow(
    project: Project,
    onClick: (ProjectId) -> Unit,
) {
    StepwiseCard(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(bottom = StepwiseSpacing.small)
                .clickable { onClick(project.id) },
    ) {
        Text(text = project.title, style = MaterialTheme.typography.titleMedium)
    }
}
