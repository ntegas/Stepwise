@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.stepwise.feature.vision

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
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
import com.stepwise.core.designsystem.component.StepwiseIconPickerField
import com.stepwise.core.designsystem.component.StepwiseInlineField
import com.stepwise.core.designsystem.component.StepwisePanel
import com.stepwise.core.designsystem.component.StepwiseSectionLabel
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
        bottomBar = {
            StepwiseButton(
                text = stringResource(R.string.life_area_form_save),
                onClick = onSave,
                enabled = !state.isSubmitting && !state.saved,
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(StepwiseSpacing.medium),
            )
        },
    ) { padding ->
        LifeAreaFormFields(
            state = state,
            onNameChanged = onNameChanged,
            onIconChanged = onIconChanged,
            onCategoryChanged = onCategoryChanged,
            onArchivedChanged = onArchivedChanged,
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
            LifeAreaChoices(state, onNameChanged, onIconChanged)
        }
        StepwisePanel(Modifier.fillMaxWidth()) {
            StepwiseInlineField(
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
            )
            if (state.mode is LifeAreaFormMode.Edit) {
                StepwiseInlineField(
                    value = state.category,
                    onValueChange = onCategoryChanged,
                    label = stringResource(R.string.life_area_form_category_label),
                )
            }
        }
        LifeAreaFormActions(state, onArchivedChanged)
    }
}

@Composable
private fun LifeAreaChoices(
    state: LifeAreaFormUiState,
    onNameChanged: (String) -> Unit,
    onIconChanged: (String) -> Unit,
) {
    StepwiseSectionLabel(stringResource(R.string.life_area_form_presets_header))
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        modifier = Modifier.fillMaxWidth().padding(vertical = StepwiseSpacing.small),
    ) {
        LifeAreaPresets.forEach { preset ->
            val name = stringResource(preset.nameRes)
            StepwiseFilterChip(
                label = name,
                selected = state.name == name && state.icon == preset.iconKey,
                onSelectedChange = {
                    onNameChanged(name)
                    onIconChanged(preset.iconKey)
                },
            )
        }
    }
}

@Composable
private fun LifeAreaFormActions(
    state: LifeAreaFormUiState,
    onArchivedChanged: (Boolean) -> Unit,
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
}
