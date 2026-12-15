@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.goals

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.designsystem.component.StepwiseButton
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseDatePickerField
import com.stepwise.core.designsystem.component.StepwiseDivider
import com.stepwise.core.designsystem.component.StepwiseEditHeader
import com.stepwise.core.designsystem.component.StepwiseFilterChip
import com.stepwise.core.designsystem.component.StepwiseInlineField
import com.stepwise.core.designsystem.component.StepwisePanel
import com.stepwise.core.designsystem.component.StepwiseSingleSelectChipRow
import com.stepwise.core.designsystem.component.StepwiseTextField
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.ProjectId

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
        onTrackingChoiceChanged = viewModel::onTrackingChoiceChanged,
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
    onTrackingChoiceChanged: (GoalTrackingChoice) -> Unit,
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
            StepwiseEditHeader(
                title = stringResource(titleRes),
                onClose = onBack,
                closeLabel = stringResource(R.string.milestone_cancel),
                closeDescription = stringResource(R.string.goal_form_back_content_description),
                saveLabel = stringResource(R.string.goal_form_save),
                onSave = onSave,
                enabled = !state.isSubmitting && !state.saved,
            )
        },
        bottomBar = {
            if (state.mode !is GoalFormMode.Edit) {
                StepwiseButton(
                    text = stringResource(R.string.goal_create_cta),
                    onClick = onSave,
                    enabled = !state.isSubmitting && !state.saved,
                    modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(StepwiseSpacing.medium),
                )
            }
        },
    ) { padding ->
        GoalFormContent(
            state = state,
            padding = padding,
            onTitleChanged = onTitleChanged,
            onTrackingChoiceChanged = onTrackingChoiceChanged,
            onTargetValueChanged = onTargetValueChanged,
            onUnitChanged = onUnitChanged,
            onDeadlineChanged = onDeadlineChanged,
            onCategoryChanged = onCategoryChanged,
            onDescriptionChanged = onDescriptionChanged,
            onPriorityChanged = onPriorityChanged,
            onLifeAreaSelected = onLifeAreaSelected,
            onProjectSelected = onProjectSelected,
            onMoreOptionsToggled = onMoreOptionsToggled,
        )
    }
}

@Composable
private fun GoalFormContent(
    state: GoalFormUiState,
    padding: PaddingValues,
    onTitleChanged: (String) -> Unit,
    onTrackingChoiceChanged: (GoalTrackingChoice) -> Unit,
    onTargetValueChanged: (String) -> Unit,
    onUnitChanged: (String) -> Unit,
    onDeadlineChanged: (String) -> Unit,
    onCategoryChanged: (String) -> Unit,
    onDescriptionChanged: (String) -> Unit,
    onPriorityChanged: (String) -> Unit,
    onLifeAreaSelected: (LifeAreaId?) -> Unit,
    onProjectSelected: (ProjectId?) -> Unit,
    onMoreOptionsToggled: () -> Unit,
) {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(padding)
                .imePadding()
                .padding(StepwiseSpacing.medium)
                .verticalScroll(rememberScrollState()),
    ) {
        StepwisePanel(Modifier.fillMaxWidth()) {
            GoalNameField(state, onTitleChanged)
            // FIX-08 (2026-12-15): an explicit, visible tracking-type choice, not an inference
            // from whether Target/Unit happen to be filled in - the owner's own answer to "how
            // should a fact-only goal get created" (DEVELOPMENT_LOG.md). Create mode only -
            // GoalFormCommandMapper.toEditGoalCommand never redefines an existing Goal's mode.
            if (state.mode is GoalFormMode.Create) {
                StepwiseDivider()
                GoalTrackingChoiceRow(state.trackingChoice, onTrackingChoiceChanged)
            }
            // PRODUCT_CANON.md §12 names Target explicitly as part of the basic form, alongside
            // Goal name and Deadline ("100 Hours Boxing / 100 hours / 31 December" -> Save) - not
            // among the "More Options" list it gives separately. A prior comment here defended the
            // opposite placement as deliberate; that directly contradicted already-decided canon
            // text, so this is a confirmed bug fix (FB-D04 design-alignment review), not a design
            // preference needing an owner decision. Now shown only once FIX-08's tracking choice
            // above is MEASURABLE - the rest of that same canon text ("Target... /100 hours/")
            // only ever described a Goal that actually has a numeric target.
            if (state.mode !is GoalFormMode.Create || state.trackingChoice == GoalTrackingChoice.MEASURABLE) {
                StepwiseDivider()
                GoalMeasurementFields(
                    state = state,
                    onTargetValueChanged = onTargetValueChanged,
                    onUnitChanged = onUnitChanged,
                )
            }
            StepwiseDivider()
            GoalDeadlineField(state, onDeadlineChanged)
        }
        Text(
            text = stringResource(entryHintFor(state)),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = StepwiseSpacing.small),
        )
        MoreOptionsToggle(state.moreOptionsExpanded, onMoreOptionsToggled)
        if (state.moreOptionsExpanded) {
            StepwiseCard(Modifier.fillMaxWidth().padding(top = StepwiseSpacing.small)) {
                MoreOptions(
                    state = state,
                    onCategoryChanged = onCategoryChanged,
                    onDescriptionChanged = onDescriptionChanged,
                    onPriorityChanged = onPriorityChanged,
                    onLifeAreaSelected = onLifeAreaSelected,
                    onProjectSelected = onProjectSelected,
                )
            }
        }
        if (state.hasError) {
            Text(
                text = stringResource(R.string.goal_form_error_generic),
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = StepwiseSpacing.small),
            )
        }
    }
}

private fun entryHintFor(state: GoalFormUiState): Int =
    if (state.mode !is GoalFormMode.Create) {
        R.string.goal_entry_hint
    } else {
        when (state.trackingChoice) {
            GoalTrackingChoice.SIMPLE -> R.string.goal_entry_hint_simple
            GoalTrackingChoice.MEASURABLE -> R.string.goal_entry_hint_measurable
            GoalTrackingChoice.MILESTONES -> R.string.goal_entry_hint_milestones
        }
    }

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GoalTrackingChoiceRow(
    selected: GoalTrackingChoice,
    onChanged: (GoalTrackingChoice) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall),
        modifier = Modifier.padding(StepwiseSpacing.medium),
    ) {
        StepwiseFilterChip(
            label = stringResource(R.string.goal_tracking_simple),
            selected = selected == GoalTrackingChoice.SIMPLE,
            onSelectedChange = { onChanged(GoalTrackingChoice.SIMPLE) },
        )
        StepwiseFilterChip(
            label = stringResource(R.string.goal_tracking_measurable),
            selected = selected == GoalTrackingChoice.MEASURABLE,
            onSelectedChange = { onChanged(GoalTrackingChoice.MEASURABLE) },
        )
        StepwiseFilterChip(
            label = stringResource(R.string.goal_tracking_milestones),
            selected = selected == GoalTrackingChoice.MILESTONES,
            onSelectedChange = { onChanged(GoalTrackingChoice.MILESTONES) },
        )
    }
}

@Composable
private fun MoreOptionsToggle(
    expanded: Boolean,
    toggle: () -> Unit,
) {
    val state = stringResource(if (expanded) R.string.goal_options_expanded else R.string.goal_options_collapsed)
    StepwiseCard(
        Modifier
            .fillMaxWidth()
            .padding(top = StepwiseSpacing.medium)
            .clickable(onClick = toggle)
            .semantics { stateDescription = state },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.goal_form_more_options),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            Icon(
                if (expanded) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun GoalNameField(
    state: GoalFormUiState,
    onTitleChanged: (String) -> Unit,
) {
    StepwiseInlineField(
        value = state.title,
        onValueChange = onTitleChanged,
        label = stringResource(R.string.goal_form_name_label),
        isError = state.titleError,
        supportingText = if (state.titleError) stringResource(R.string.goal_form_name_required) else null,
    )
}

@Composable
private fun GoalDeadlineField(
    state: GoalFormUiState,
    onDeadlineChanged: (String) -> Unit,
) {
    // Free-text ISO yyyy-MM-dd input stays as a fallback (so an already-valid value pasted in or
    // loaded from Edit mode still works), but the calendar icon is the primary affordance -
    // DEV-016 user-flow review (HIGH): /PRODUCT_CANON.md's own Goal-creation example types a
    // deadline as "31 December," which the strict ISO-only text field rejected with no feedback
    // until Save. Extracted to :core:designsystem's StepwiseDatePickerField once TaskFormScreen
    // needed the identical fix (DEVELOPMENT_PROTOCOL.md rule 20).
    StepwiseDatePickerField(
        value = state.deadline,
        onValueChange = onDeadlineChanged,
        label = stringResource(R.string.goal_form_deadline_label),
        confirmLabel = stringResource(R.string.milestone_save),
        cancelLabel = stringResource(R.string.milestone_cancel),
        pickerContentDescription = stringResource(R.string.goal_form_deadline_picker_content_description),
        isError = state.deadlineError,
        supportingText = if (state.deadlineError) stringResource(R.string.goal_form_deadline_invalid) else null,
        modifier = Modifier.padding(StepwiseSpacing.medium),
    )
}

@Composable
private fun GoalMeasurementFields(
    state: GoalFormUiState,
    onTargetValueChanged: (String) -> Unit,
    onUnitChanged: (String) -> Unit,
) {
    StepwiseInlineField(
        value = state.targetValue,
        onValueChange = onTargetValueChanged,
        label = stringResource(R.string.goal_form_target_label),
        isError = state.targetValueError,
        supportingText = if (state.targetValueError) stringResource(R.string.goal_form_target_invalid) else null,
        keyboardType = KeyboardType.Number,
    )
    StepwiseDivider()
    StepwiseInlineField(
        value = state.unit,
        onValueChange = onUnitChanged,
        label = stringResource(R.string.goal_form_unit_label),
        isError = state.unitError,
        supportingText = if (state.unitError) stringResource(R.string.goal_form_unit_required) else null,
    )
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
