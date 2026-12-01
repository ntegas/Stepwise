@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.tasksinbox

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.designsystem.component.StepwiseButton
import com.stepwise.core.designsystem.component.StepwiseFilterChip
import com.stepwise.core.designsystem.component.StepwiseSingleSelectChipRow
import com.stepwise.core.designsystem.component.StepwiseTextField
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.ProjectId

@Composable
fun TaskFormRoute(
    onSaved: () -> Unit,
    onBack: () -> Unit,
    viewModel: TaskFormViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) {
        if (state.saved) onSaved()
    }
    TaskFormScreen(
        state = state,
        onBack = onBack,
        onTitleChanged = viewModel::onTitleChanged,
        onDateChanged = viewModel::onDateChanged,
        onGoalSelected = viewModel::onGoalSelected,
        onProjectSelected = viewModel::onProjectSelected,
        onPriorityChanged = viewModel::onPriorityChanged,
        onArchivedChanged = viewModel::onArchivedChanged,
        onSave = viewModel::save,
    )
}

@Composable
fun TaskFormScreen(
    state: TaskFormUiState,
    onBack: () -> Unit,
    onTitleChanged: (String) -> Unit,
    onDateChanged: (String) -> Unit,
    onGoalSelected: (GoalId?) -> Unit,
    onProjectSelected: (ProjectId?) -> Unit,
    onPriorityChanged: (String) -> Unit,
    onArchivedChanged: (Boolean) -> Unit,
    onSave: () -> Unit,
) {
    val titleRes =
        if (state.mode is TaskFormMode.Edit) R.string.task_form_title_edit else R.string.task_form_title_create
    Scaffold(
        topBar = {
            StepwiseTopBar(
                title = stringResource(titleRes),
                navigationIcon = Icons.AutoMirrored.Filled.ArrowBack,
                navigationIconContentDescription = stringResource(R.string.task_form_back_content_description),
                onNavigationClick = onBack,
            )
        },
    ) { padding ->
        TaskFormFields(
            state = state,
            onTitleChanged = onTitleChanged,
            onDateChanged = onDateChanged,
            onGoalSelected = onGoalSelected,
            onProjectSelected = onProjectSelected,
            onPriorityChanged = onPriorityChanged,
            onArchivedChanged = onArchivedChanged,
            onSave = onSave,
            modifier = Modifier.padding(padding),
        )
    }
}

@Composable
@Suppress("LongParameterList") // One field callback per form field this screen renders - its own genuine surface.
private fun TaskFormFields(
    state: TaskFormUiState,
    onTitleChanged: (String) -> Unit,
    onDateChanged: (String) -> Unit,
    onGoalSelected: (GoalId?) -> Unit,
    onProjectSelected: (ProjectId?) -> Unit,
    onPriorityChanged: (String) -> Unit,
    onArchivedChanged: (Boolean) -> Unit,
    onSave: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxSize()
                .padding(StepwiseSpacing.medium)
                .verticalScroll(rememberScrollState()),
    ) {
        StepwiseTextField(
            value = state.title,
            onValueChange = onTitleChanged,
            label = stringResource(R.string.task_form_title_label),
            isError = state.titleError,
            supportingText = if (state.titleError) stringResource(R.string.task_form_title_required) else null,
        )
        StepwiseTextField(
            value = state.date,
            onValueChange = onDateChanged,
            label = stringResource(R.string.task_form_date_label),
            isError = state.dateError,
            supportingText = if (state.dateError) stringResource(R.string.task_form_date_invalid) else null,
            modifier = Modifier.padding(top = StepwiseSpacing.small),
        )
        StepwiseTextField(
            value = state.priority,
            onValueChange = onPriorityChanged,
            label = stringResource(R.string.task_form_priority_label),
            isError = state.priorityError,
            supportingText = if (state.priorityError) stringResource(R.string.task_form_priority_invalid) else null,
            modifier = Modifier.padding(top = StepwiseSpacing.small),
        )
        TaskFormAttachmentPickers(
            state = state,
            onGoalSelected = onGoalSelected,
            onProjectSelected = onProjectSelected,
        )
        TaskFormActions(state = state, onArchivedChanged = onArchivedChanged, onSave = onSave)
    }
}

@Composable
private fun TaskFormAttachmentPickers(
    state: TaskFormUiState,
    onGoalSelected: (GoalId?) -> Unit,
    onProjectSelected: (ProjectId?) -> Unit,
) {
    Text(
        text = stringResource(R.string.task_form_goal_label),
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(top = StepwiseSpacing.small),
    )
    StepwiseSingleSelectChipRow(
        items = state.goals,
        selectedId = state.goalId?.value,
        itemId = { it.id.value },
        itemLabel = { it.title },
        onSelectedChange = { id -> onGoalSelected(id?.let(::GoalId)) },
        noneLabel = stringResource(R.string.task_form_goal_none),
    )
    Text(
        text = stringResource(R.string.task_form_project_label),
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(top = StepwiseSpacing.small),
    )
    StepwiseSingleSelectChipRow(
        items = state.projects,
        selectedId = state.projectId?.value,
        itemId = { it.id.value },
        itemLabel = { it.title },
        onSelectedChange = { id -> onProjectSelected(id?.let(::ProjectId)) },
        noneLabel = stringResource(R.string.task_form_project_none),
    )
}

@Composable
private fun TaskFormActions(
    state: TaskFormUiState,
    onArchivedChanged: (Boolean) -> Unit,
    onSave: () -> Unit,
) {
    if (state.mode is TaskFormMode.Edit) {
        StepwiseFilterChip(
            label = stringResource(R.string.task_form_archived_label),
            selected = state.archived,
            onSelectedChange = onArchivedChanged,
            modifier = Modifier.padding(top = StepwiseSpacing.small),
        )
    }
    if (state.hasError) {
        Text(
            text = stringResource(R.string.task_form_error_generic),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = StepwiseSpacing.small),
        )
    }
    StepwiseButton(
        text = stringResource(R.string.task_form_save),
        onClick = onSave,
        enabled = !state.isSubmitting,
        modifier = Modifier.padding(top = StepwiseSpacing.medium),
    )
}
