@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.goals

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
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.LifeAreaId

@Composable
fun ProjectFormRoute(
    onSaved: () -> Unit,
    onBack: () -> Unit,
    viewModel: ProjectFormViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) {
        if (state.saved) onSaved()
    }
    ProjectFormScreen(
        state = state,
        onBack = onBack,
        onTitleChanged = viewModel::onTitleChanged,
        onGoalSelected = viewModel::onGoalSelected,
        onLifeAreaSelected = viewModel::onLifeAreaSelected,
        onArchivedChanged = viewModel::onArchivedChanged,
        onSave = viewModel::save,
    )
}

@Composable
fun ProjectFormScreen(
    state: ProjectFormUiState,
    onBack: () -> Unit,
    onTitleChanged: (String) -> Unit,
    onGoalSelected: (GoalId?) -> Unit,
    onLifeAreaSelected: (LifeAreaId?) -> Unit,
    onArchivedChanged: (Boolean) -> Unit,
    onSave: () -> Unit,
) {
    val titleRes =
        if (state.mode is ProjectFormMode.Edit) {
            R.string.project_form_title_edit
        } else {
            R.string.project_form_title_create
        }
    Scaffold(
        topBar = {
            StepwiseTopBar(
                title = stringResource(titleRes),
                navigationAction =
                    StepwiseTopBarAction(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.project_form_back_content_description),
                        onClick = onBack,
                    ),
            )
        },
    ) { padding ->
        ProjectFormFields(
            state = state,
            onTitleChanged = onTitleChanged,
            onGoalSelected = onGoalSelected,
            onLifeAreaSelected = onLifeAreaSelected,
            onArchivedChanged = onArchivedChanged,
            onSave = onSave,
            modifier = Modifier.padding(padding),
        )
    }
}

@Composable
private fun ProjectFormFields(
    state: ProjectFormUiState,
    onTitleChanged: (String) -> Unit,
    onGoalSelected: (GoalId?) -> Unit,
    onLifeAreaSelected: (LifeAreaId?) -> Unit,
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
            label = stringResource(R.string.project_form_title_label),
            isError = state.titleError,
            supportingText = if (state.titleError) stringResource(R.string.project_form_title_required) else null,
        )
        ProjectActionFields(
            state,
            onGoalSelected,
            onLifeAreaSelected,
            onArchivedChanged,
            onSave,
        )
    }
}

@Composable
fun ProjectActionFields(
    state: ProjectFormUiState,
    onGoalSelected: (GoalId?) -> Unit,
    onLifeAreaSelected: (LifeAreaId?) -> Unit,
    onArchivedChanged: (Boolean) -> Unit,
    onSave: () -> Unit,
) {
    Text(
        text = stringResource(R.string.project_form_goal_label),
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(top = StepwiseSpacing.small),
    )
    StepwiseSingleSelectChipRow(
        items = state.goals,
        selectedId = state.goalId?.value,
        itemId = { it.id.value },
        itemLabel = { it.title },
        onSelectedChange = { id -> onGoalSelected(id?.let(::GoalId)) },
        noneLabel = stringResource(R.string.project_form_goal_none),
    )
    Text(
        text = stringResource(R.string.project_form_life_area_label),
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(top = StepwiseSpacing.small),
    )
    StepwiseSingleSelectChipRow(
        items = state.lifeAreas,
        selectedId = state.lifeAreaId?.value,
        itemId = { it.id.value },
        itemLabel = { it.name },
        onSelectedChange = { id -> onLifeAreaSelected(id?.let(::LifeAreaId)) },
        noneLabel = stringResource(R.string.project_form_life_area_none),
    )
    ProjectFormActions(state = state, onArchivedChanged = onArchivedChanged, onSave = onSave)
}

@Composable
private fun ProjectFormActions(
    state: ProjectFormUiState,
    onArchivedChanged: (Boolean) -> Unit,
    onSave: () -> Unit,
) {
    if (state.mode is ProjectFormMode.Edit) {
        StepwiseFilterChip(
            label = stringResource(R.string.project_form_archived_label),
            selected = state.archived,
            onSelectedChange = onArchivedChanged,
            modifier = Modifier.padding(top = StepwiseSpacing.small),
        )
    }
    if (state.hasError) {
        Text(
            text = stringResource(R.string.project_form_error_generic),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = StepwiseSpacing.small),
        )
    }
    StepwiseButton(
        text = stringResource(R.string.project_form_save),
        onClick = onSave,
        enabled = !state.isSubmitting,
        modifier = Modifier.padding(top = StepwiseSpacing.medium),
    )
}
