@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package com.stepwise.feature.tasksinbox

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import com.stepwise.core.designsystem.component.StepwiseDatePickerField
import com.stepwise.core.designsystem.component.StepwiseFilterChip
import com.stepwise.core.designsystem.component.StepwiseSingleSelectChipRow
import com.stepwise.core.designsystem.component.StepwiseTextField
import com.stepwise.core.designsystem.component.StepwiseTimePickerField
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.ProjectId
import kotlinx.datetime.LocalTime

@Composable
fun TaskFormRoute(
    onSaved: () -> Unit,
    onBack: () -> Unit,
    viewModel: TaskFormViewModel = hiltViewModel(),
    onSavedWithoutDate: () -> Unit = onSaved,
    onScheduleSteps: ((String, List<String>) -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) {
        if (state.saved) {
            if (state.savedWithoutDate) onSavedWithoutDate() else onSaved()
        }
    }
    TaskFormScreen(
        state = state,
        onBack = onBack,
        onTitleChanged = viewModel::onTitleChanged,
        onDateChanged = viewModel::onDateChanged,
        onTimeChanged = viewModel::onTimeChanged,
        onReminderMinutesBeforeSelected = viewModel::onReminderMinutesBeforeSelected,
        onGoalSelected = viewModel::onGoalSelected,
        onProjectSelected = viewModel::onProjectSelected,
        onPriorityChanged = viewModel::onPriorityChanged,
        onArchivedChanged = viewModel::onArchivedChanged,
        onSave = viewModel::save,
        stepsEditor = {
            viewModel.phraseFor(state)?.let { preview ->
                ActionPhrasePreview(preview) { viewModel.applyPhrase(preview) }
            }
            if (!state.hasRepeatRule || state.steps.isNotEmpty()) {
                TaskStepsEditor(
                    state = state,
                    onAdd = viewModel::addStep,
                    onRename = viewModel::renameStep,
                    onRemove = viewModel::removeStep,
                    onCheck = viewModel::checkStep,
                )
            }
            TaskWeekdaysPicker(
                state,
                viewModel::selectRepeatDay,
                onScheduleSteps?.let { navigate -> { navigate(state.title, state.steps.map { it.title }) } },
            )
        },
    )
}

@Composable
@Suppress("LongParameterList") // One field callback per form field this screen renders - its own genuine surface.
fun TaskFormScreen(
    state: TaskFormUiState,
    onBack: () -> Unit,
    onTitleChanged: (String) -> Unit,
    onDateChanged: (String) -> Unit,
    onTimeChanged: (String) -> Unit,
    onReminderMinutesBeforeSelected: (Int?) -> Unit,
    onGoalSelected: (GoalId?) -> Unit,
    onProjectSelected: (ProjectId?) -> Unit,
    onPriorityChanged: (String) -> Unit,
    onArchivedChanged: (Boolean) -> Unit,
    onSave: () -> Unit,
    stepsEditor: @Composable () -> Unit = {},
) {
    val titleRes =
        if (state.mode is TaskFormMode.Edit) R.string.task_form_title_edit else R.string.task_form_title_create
    Scaffold(
        topBar = {
            StepwiseTopBar(
                title = stringResource(titleRes),
                navigationAction =
                    StepwiseTopBarAction(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.task_form_back_content_description),
                        onClick = onBack,
                    ),
            )
        },
    ) { padding ->
        TaskFormFields(
            state = state,
            onTitleChanged = onTitleChanged,
            onDateChanged = onDateChanged,
            onTimeChanged = onTimeChanged,
            onReminderMinutesBeforeSelected = onReminderMinutesBeforeSelected,
            onGoalSelected = onGoalSelected,
            onProjectSelected = onProjectSelected,
            onPriorityChanged = onPriorityChanged,
            onArchivedChanged = onArchivedChanged,
            onSave = onSave,
            stepsEditor = stepsEditor,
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
    onTimeChanged: (String) -> Unit,
    onReminderMinutesBeforeSelected: (Int?) -> Unit,
    onGoalSelected: (GoalId?) -> Unit,
    onProjectSelected: (ProjectId?) -> Unit,
    onPriorityChanged: (String) -> Unit,
    onArchivedChanged: (Boolean) -> Unit,
    onSave: () -> Unit,
    stepsEditor: @Composable () -> Unit,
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
            supportingText = actionTitleHint(state),
        )
        stepsEditor()
        if (!state.hasRepeatRule) TaskDateField(state, onDateChanged)
        StepwiseTimePickerField(
            value = state.time,
            onValueChange = onTimeChanged,
            label = stringResource(R.string.task_form_time_label),
            confirmLabel = stringResource(R.string.task_form_picker_confirm),
            cancelLabel = stringResource(R.string.task_form_picker_cancel),
            pickerContentDescription = stringResource(R.string.task_form_time_picker_content_description),
            isError = state.timeError,
            supportingText = if (state.timeError) stringResource(R.string.task_form_time_invalid) else null,
            modifier = Modifier.padding(top = StepwiseSpacing.small),
        )
        // Directly follows Time, not after the unrelated Goal/Project pickers (DEV-027 review
        // panel, MEDIUM) - the reminder picker's entire enablement depends on Time (ADR-019
        // point 3), so the dependency should be visually adjacent, the same way this form
        // already keeps Date/Time next to each other.
        TaskFormReminderPicker(state = state, onReminderMinutesBeforeSelected = onReminderMinutesBeforeSelected)
        TaskPriorityPicker(state.priority, onPriorityChanged)
        TaskFormAttachmentPickers(
            state = state,
            onGoalSelected = onGoalSelected,
            onProjectSelected = onProjectSelected,
        )
        TaskFormActions(state = state, onArchivedChanged = onArchivedChanged, onSave = onSave)
    }
}

@Composable
private fun TaskDateField(
    state: TaskFormUiState,
    onDateChanged: (String) -> Unit,
) {
    val label = if (state.repeatDays.isEmpty()) R.string.task_form_date_label else R.string.task_repeat_start
    StepwiseDatePickerField(
        value = state.date,
        onValueChange = onDateChanged,
        label = stringResource(label),
        confirmLabel = stringResource(R.string.task_form_picker_confirm),
        cancelLabel = stringResource(R.string.task_form_picker_cancel),
        pickerContentDescription = stringResource(R.string.task_form_date_picker_content_description),
        isError = state.dateError,
        supportingText = if (state.dateError) stringResource(R.string.task_form_date_invalid) else null,
        modifier = Modifier.padding(top = StepwiseSpacing.small),
    )
}

@Composable
private fun TaskPriorityPicker(
    priority: String,
    onSelected: (String) -> Unit,
) {
    val labels =
        mapOf(
            "1" to stringResource(R.string.task_form_priority_low),
            "2" to stringResource(R.string.task_form_priority_normal),
            "3" to stringResource(R.string.task_form_priority_high),
        )
    val items = if (priority.isNotBlank() && priority !in labels) labels.keys + priority else labels.keys
    Text(
        text = stringResource(R.string.task_form_priority_label),
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(top = StepwiseSpacing.small),
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall)) {
        StepwiseFilterChip(
            label = stringResource(R.string.task_form_priority_none),
            selected = priority.isBlank(),
            onSelectedChange = { onSelected("") },
        )
        items.forEach { id ->
            StepwiseFilterChip(
                label = labels[id] ?: id,
                selected = priority == id,
                onSelectedChange = { onSelected(if (priority == id) "" else id) },
            )
        }
    }
}

/**
 * `ADR-019` point 3: a reminder needs a concrete time to anchor to, so this picker only becomes
 * usable once [TaskFormUiState.time] parses to a real [LocalTime] - shown disabled with an
 * explanatory hint otherwise, rather than letting a user pick a reminder that can never actually
 * fire. [REMINDER_PRESETS_MINUTES] are plain preset values, not a free-text field - this form's
 * own established "basic fields now" convention (`TaskFormUiState`'s own KDoc); `priority` stays
 * a plain field for the same reason (`date`/`time` gained real pickers - `StepwiseDatePickerField`/
 * `StepwiseTimePickerField`, closing the standing DEV-016/DEV-027 disclosed gap).
 */
@Composable
private fun TaskFormReminderPicker(
    state: TaskFormUiState,
    onReminderMinutesBeforeSelected: (Int?) -> Unit,
) {
    val hasTime = runCatching { LocalTime.parse(state.time.trim()) }.isSuccess
    Text(
        text = stringResource(R.string.task_form_reminder_label),
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(top = StepwiseSpacing.small),
    )
    if (!hasTime) {
        // onSurfaceVariant, not the default onSurface (DEV-027 review panel, HIGH) - the same
        // de-emphasized/secondary-text token StatusStates.kt already uses, so this reads as "not
        // available yet" rather than a normal label.
        Text(
            text = stringResource(R.string.task_form_reminder_needs_time),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val labels = reminderPresetLabels()
    StepwiseSingleSelectChipRow(
        items = REMINDER_PRESETS_MINUTES,
        selectedId = state.reminderMinutesBefore?.toString(),
        itemId = { it.toString() },
        itemLabel = { minutesBefore -> labels.getValue(minutesBefore) },
        onSelectedChange = { id -> onReminderMinutesBeforeSelected(id?.toIntOrNull()) },
        noneLabel = stringResource(R.string.task_form_reminder_none),
    )
}

private val REMINDER_PRESETS_MINUTES = listOf(10, 30, 60, MINUTES_PER_DAY)
private const val MINUTES_PER_DAY = 24 * 60
private const val PRESET_HOUR = 60

// stringResource is @Composable, so every preset's label is resolved here - inside
// TaskFormReminderPicker's own @Composable body - rather than in the itemLabel lookup
// StepwiseSingleSelectChipRow calls directly (a plain (T) -> String, not @Composable).
@Composable
private fun reminderPresetLabels(): Map<Int, String> {
    val oneDayBefore = stringResource(R.string.task_form_reminder_one_day_before)
    val oneHourBefore = stringResource(R.string.task_form_reminder_one_hour_before)
    return REMINDER_PRESETS_MINUTES.associateWith { minutesBefore ->
        when (minutesBefore) {
            MINUTES_PER_DAY -> oneDayBefore
            PRESET_HOUR -> oneHourBefore
            else -> stringResource(R.string.task_form_reminder_minutes_before, minutesBefore)
        }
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
