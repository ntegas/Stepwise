@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.goals

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.designsystem.component.StepwiseButton
import com.stepwise.core.designsystem.component.StepwiseSingleSelectChipRow
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTextField
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.ProjectId
import java.time.Instant
import java.time.ZoneOffset

@Composable
fun GoalFormRoute(
    onSaved: () -> Unit,
    onBack: () -> Unit,
    viewModel: GoalFormViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) {
        if (state.saved) onSaved()
    }
    GoalFormScreen(
        state = state,
        onBack = onBack,
        onTitleChanged = viewModel::onTitleChanged,
        onTargetValueChanged = viewModel::onTargetValueChanged,
        onUnitChanged = viewModel::onUnitChanged,
        onDeadlineChanged = viewModel::onDeadlineChanged,
        onCategoryChanged = viewModel::onCategoryChanged,
        onDescriptionChanged = viewModel::onDescriptionChanged,
        onPriorityChanged = viewModel::onPriorityChanged,
        onLifeAreaSelected = viewModel::onLifeAreaSelected,
        onProjectSelected = viewModel::onProjectSelected,
        onMoreOptionsToggled = viewModel::onMoreOptionsToggled,
        onSave = viewModel::save,
    )
}

@Composable
fun GoalFormScreen(
    state: GoalFormUiState,
    onBack: () -> Unit,
    onTitleChanged: (String) -> Unit,
    onTargetValueChanged: (String) -> Unit,
    onUnitChanged: (String) -> Unit,
    onDeadlineChanged: (String) -> Unit,
    onCategoryChanged: (String) -> Unit,
    onDescriptionChanged: (String) -> Unit,
    onPriorityChanged: (String) -> Unit,
    onLifeAreaSelected: (LifeAreaId?) -> Unit,
    onProjectSelected: (ProjectId?) -> Unit,
    onMoreOptionsToggled: () -> Unit,
    onSave: () -> Unit,
) {
    val titleRes =
        if (state.mode is GoalFormMode.Edit) R.string.goal_form_title_edit else R.string.goal_form_title_create
    Scaffold(
        topBar = {
            StepwiseTopBar(
                title = stringResource(titleRes),
                navigationAction =
                    StepwiseTopBarAction(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.goal_form_back_content_description),
                        onClick = onBack,
                    ),
            )
        },
    ) { padding ->
        GoalFormContent(
            state = state,
            padding = padding,
            onTitleChanged = onTitleChanged,
            onTargetValueChanged = onTargetValueChanged,
            onUnitChanged = onUnitChanged,
            onDeadlineChanged = onDeadlineChanged,
            onCategoryChanged = onCategoryChanged,
            onDescriptionChanged = onDescriptionChanged,
            onPriorityChanged = onPriorityChanged,
            onLifeAreaSelected = onLifeAreaSelected,
            onProjectSelected = onProjectSelected,
            onMoreOptionsToggled = onMoreOptionsToggled,
            onSave = onSave,
        )
    }
}

@Composable
private fun GoalFormContent(
    state: GoalFormUiState,
    padding: PaddingValues,
    onTitleChanged: (String) -> Unit,
    onTargetValueChanged: (String) -> Unit,
    onUnitChanged: (String) -> Unit,
    onDeadlineChanged: (String) -> Unit,
    onCategoryChanged: (String) -> Unit,
    onDescriptionChanged: (String) -> Unit,
    onPriorityChanged: (String) -> Unit,
    onLifeAreaSelected: (LifeAreaId?) -> Unit,
    onProjectSelected: (ProjectId?) -> Unit,
    onMoreOptionsToggled: () -> Unit,
    onSave: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(StepwiseSpacing.medium)
                .verticalScroll(rememberScrollState()),
    ) {
        GoalFormPrimaryFields(
            state = state,
            onTitleChanged = onTitleChanged,
            onTargetValueChanged = onTargetValueChanged,
            onUnitChanged = onUnitChanged,
            onDeadlineChanged = onDeadlineChanged,
        )
        StepwiseTextButton(
            text = stringResource(R.string.goal_form_more_options),
            onClick = onMoreOptionsToggled,
            modifier = Modifier.padding(top = StepwiseSpacing.medium),
        )
        if (state.moreOptionsExpanded) {
            MoreOptions(
                state = state,
                onCategoryChanged = onCategoryChanged,
                onDescriptionChanged = onDescriptionChanged,
                onPriorityChanged = onPriorityChanged,
                onLifeAreaSelected = onLifeAreaSelected,
                onProjectSelected = onProjectSelected,
            )
        }
        if (state.hasError) {
            Text(
                text = stringResource(R.string.goal_form_error_generic),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = StepwiseSpacing.small),
            )
        }
        StepwiseButton(
            text = stringResource(R.string.goal_form_save),
            onClick = onSave,
            enabled = !state.isSubmitting,
            modifier = Modifier.fillMaxWidth().padding(top = StepwiseSpacing.large),
        )
    }
}

@Composable
private fun GoalFormPrimaryFields(
    state: GoalFormUiState,
    onTitleChanged: (String) -> Unit,
    onTargetValueChanged: (String) -> Unit,
    onUnitChanged: (String) -> Unit,
    onDeadlineChanged: (String) -> Unit,
) {
    StepwiseTextField(
        value = state.title,
        onValueChange = onTitleChanged,
        label = stringResource(R.string.goal_form_name_label),
        isError = state.titleError,
        supportingText = if (state.titleError) stringResource(R.string.goal_form_name_required) else null,
    )
    StepwiseTextField(
        value = state.targetValue,
        onValueChange = onTargetValueChanged,
        label = stringResource(R.string.goal_form_target_label),
        isError = state.targetValueError,
        supportingText = if (state.targetValueError) stringResource(R.string.goal_form_target_invalid) else null,
        keyboardType = KeyboardType.Number,
        modifier = Modifier.padding(top = StepwiseSpacing.small),
    )
    StepwiseTextField(
        value = state.unit,
        onValueChange = onUnitChanged,
        label = stringResource(R.string.goal_form_unit_label),
        isError = state.unitError,
        supportingText = if (state.unitError) stringResource(R.string.goal_form_unit_required) else null,
        modifier = Modifier.padding(top = StepwiseSpacing.small),
    )
    DeadlineField(
        value = state.deadline,
        onValueChange = onDeadlineChanged,
        isError = state.deadlineError,
        modifier = Modifier.padding(top = StepwiseSpacing.small),
    )
}

/**
 * Free-text ISO `yyyy-MM-dd` input stays as a fallback (so an already-valid value pasted in or
 * loaded from Edit mode still works), but the calendar icon is the primary affordance - DEV-016
 * user-flow review (HIGH): `/PRODUCT_CANON.md`'s own Goal-creation example types a deadline as
 * "31 December," which the strict ISO-only text field rejected with no feedback until Save.
 */
@Composable
private fun DeadlineField(
    value: String,
    onValueChange: (String) -> Unit,
    isError: Boolean,
    modifier: Modifier = Modifier,
) {
    var pickerVisible by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        StepwiseTextField(
            value = value,
            onValueChange = onValueChange,
            label = stringResource(R.string.goal_form_deadline_label),
            isError = isError,
            supportingText = if (isError) stringResource(R.string.goal_form_deadline_invalid) else null,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = { pickerVisible = true }) {
            Icon(
                imageVector = Icons.Filled.DateRange,
                contentDescription = stringResource(R.string.goal_form_deadline_picker_content_description),
            )
        }
    }
    if (pickerVisible) {
        val datePickerState = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { pickerVisible = false },
            confirmButton = {
                StepwiseTextButton(
                    text = stringResource(R.string.milestone_save),
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val localDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                            onValueChange(localDate.toString())
                        }
                        pickerVisible = false
                    },
                )
            },
            dismissButton = {
                StepwiseTextButton(
                    text = stringResource(R.string.milestone_cancel),
                    onClick = { pickerVisible = false },
                )
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun MoreOptions(
    state: GoalFormUiState,
    onCategoryChanged: (String) -> Unit,
    onDescriptionChanged: (String) -> Unit,
    onPriorityChanged: (String) -> Unit,
    onLifeAreaSelected: (LifeAreaId?) -> Unit,
    onProjectSelected: (ProjectId?) -> Unit,
) {
    // Resolved once here (stringResource is @Composable; itemLabel below is a plain, non-
    // composable (T) -> String lambda, so it can only use a value already captured in closure).
    val archivedSuffix = stringResource(R.string.goal_form_archived_suffix)
    Column {
        Text(text = stringResource(R.string.goal_form_life_area_label), style = MaterialTheme.typography.labelLarge)
        // Archived Life Areas are left out of new selection (/DATA_MODEL.md's Inbox/Overdue/
        // Archive section) but the current selection still shows even if it was archived after
        // being attached — archiving never detaches an existing Goal from its Life Area. That
        // surviving entry is marked, not pixel-identical to an active one (DEV-021 design/
        // user-flow review, MEDIUM — otherwise a user has no cue it's a special case, and no
        // explanation when it later vanishes from the row).
        StepwiseSingleSelectChipRow(
            items = state.lifeAreas.filter { !it.archived || it.id == state.lifeAreaId },
            selectedId = state.lifeAreaId?.value,
            itemId = { it.id.value },
            itemLabel = { if (it.archived) "${it.name}$archivedSuffix" else it.name },
            onSelectedChange = { id -> onLifeAreaSelected(id?.let(::LifeAreaId)) },
            noneLabel = stringResource(R.string.goal_form_life_area_none),
        )
        Text(
            text = stringResource(R.string.goal_form_project_label),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(top = StepwiseSpacing.small),
        )
        // Same archived-hides-from-new-selection rule, and the same archived marker, as the
        // Life Area picker above (/DATA_MODEL.md's Archive section covers Projects too) —
        // flagged by the DEV-021 architecture review as a pre-existing gap this picker hadn't
        // applied yet.
        StepwiseSingleSelectChipRow(
            items = state.projects.filter { !it.archived || it.id == state.projectId },
            selectedId = state.projectId?.value,
            itemId = { it.id.value },
            itemLabel = { if (it.archived) "${it.title}$archivedSuffix" else it.title },
            onSelectedChange = { id -> onProjectSelected(id?.let(::ProjectId)) },
            noneLabel = stringResource(R.string.goal_form_project_none),
        )
        StepwiseTextField(
            value = state.category,
            onValueChange = onCategoryChanged,
            label = stringResource(R.string.goal_form_category_label),
            modifier = Modifier.padding(top = StepwiseSpacing.small),
        )
        StepwiseTextField(
            value = state.description,
            onValueChange = onDescriptionChanged,
            label = stringResource(R.string.goal_form_description_label),
            singleLine = false,
            modifier = Modifier.padding(top = StepwiseSpacing.small),
        )
        StepwiseTextField(
            value = state.priority,
            onValueChange = onPriorityChanged,
            label = stringResource(R.string.goal_form_priority_label),
            isError = state.priorityError,
            supportingText =
                if (state.priorityError) {
                    stringResource(R.string.goal_form_priority_invalid)
                } else {
                    stringResource(R.string.goal_form_priority_hint)
                },
            keyboardType = KeyboardType.Number,
            modifier = Modifier.padding(top = StepwiseSpacing.small),
        )
    }
}
