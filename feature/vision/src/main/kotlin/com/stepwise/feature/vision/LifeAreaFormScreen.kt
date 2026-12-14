@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.vision

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import com.stepwise.core.designsystem.component.StepwiseAssistChip
import com.stepwise.core.designsystem.component.StepwiseButton
import com.stepwise.core.designsystem.component.StepwiseFilterChip
import com.stepwise.core.designsystem.component.StepwiseIconPickerField
import com.stepwise.core.designsystem.component.StepwiseTextField
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing

@Composable
fun LifeAreaFormRoute(
    onSaved: () -> Unit,
    onBack: () -> Unit,
    viewModel: LifeAreaFormViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) {
        if (state.saved) onSaved()
    }
    LifeAreaFormScreen(
        state = state,
        onBack = onBack,
        onNameChanged = viewModel::onNameChanged,
        onIconChanged = viewModel::onIconChanged,
        onCategoryChanged = viewModel::onCategoryChanged,
        onArchivedChanged = viewModel::onArchivedChanged,
        onSave = viewModel::save,
    )
}

@Composable
fun LifeAreaFormScreen(
    state: LifeAreaFormUiState,
    onBack: () -> Unit,
    onNameChanged: (String) -> Unit,
    onIconChanged: (String) -> Unit,
    onCategoryChanged: (String) -> Unit,
    onArchivedChanged: (Boolean) -> Unit,
    onSave: () -> Unit,
) {
    val titleRes =
        if (state.mode is LifeAreaFormMode.Edit) {
            R.string.life_area_form_title_edit
        } else {
            R.string.life_area_form_title_create
        }
    Scaffold(
        topBar = {
            StepwiseTopBar(
                title = stringResource(titleRes),
                navigationAction =
                    StepwiseTopBarAction(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.life_area_form_back_content_description),
                        onClick = onBack,
                    ),
            )
        },
    ) { padding ->
        LifeAreaFormFields(
            state = state,
            onNameChanged = onNameChanged,
            onIconChanged = onIconChanged,
            onCategoryChanged = onCategoryChanged,
            onArchivedChanged = onArchivedChanged,
            onSave = onSave,
            modifier = Modifier.padding(padding),
        )
    }
}

@Composable
private fun LifeAreaFormFields(
    state: LifeAreaFormUiState,
    onNameChanged: (String) -> Unit,
    onIconChanged: (String) -> Unit,
    onCategoryChanged: (String) -> Unit,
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
        if (state.mode is LifeAreaFormMode.Create) {
            Text(
                text = stringResource(R.string.life_area_form_presets_header),
                style = MaterialTheme.typography.titleSmall,
            )
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall),
                modifier = Modifier.padding(top = StepwiseSpacing.small, bottom = StepwiseSpacing.small),
            ) {
                items(LifeAreaPresets, key = { it.key }) { preset ->
                    val presetName = stringResource(preset.nameRes)
                    StepwiseAssistChip(
                        label = presetName,
                        onClick = {
                            onNameChanged(presetName)
                            onIconChanged(preset.iconKey)
                        },
                    )
                }
            }
        }
        StepwiseTextField(
            value = state.name,
            onValueChange = onNameChanged,
            label = stringResource(R.string.life_area_form_name_label),
            isError = state.nameError,
            supportingText = if (state.nameError) stringResource(R.string.life_area_form_name_required) else null,
        )
        StepwiseIconPickerField(
            selectedKey = state.icon,
            onSelectedKeyChange = onIconChanged,
            label = stringResource(R.string.life_area_form_icon_label),
            iconLabel = { key -> lifeAreaIconLabel(key) },
            modifier = Modifier.padding(top = StepwiseSpacing.small),
        )
        StepwiseTextField(
            value = state.category,
            onValueChange = onCategoryChanged,
            label = stringResource(R.string.life_area_form_category_label),
            supportingText = stringResource(R.string.life_area_form_category_supporting_text),
            modifier = Modifier.padding(top = StepwiseSpacing.small),
        )
        LifeAreaFormActions(state = state, onArchivedChanged = onArchivedChanged, onSave = onSave)
    }
}

@Composable
private fun LifeAreaFormActions(
    state: LifeAreaFormUiState,
    onArchivedChanged: (Boolean) -> Unit,
    onSave: () -> Unit,
) {
    if (state.mode is LifeAreaFormMode.Edit) {
        StepwiseFilterChip(
            label = stringResource(R.string.life_area_form_archived_label),
            selected = state.archived,
            onSelectedChange = onArchivedChanged,
            modifier = Modifier.padding(top = StepwiseSpacing.small),
        )
    }
    if (state.hasError) {
        Text(
            text = stringResource(R.string.life_area_form_error_generic),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = StepwiseSpacing.small),
        )
    }
    StepwiseButton(
        text = stringResource(R.string.life_area_form_save),
        onClick = onSave,
        enabled = !state.isSubmitting,
        modifier = Modifier.padding(top = StepwiseSpacing.medium),
    )
}
