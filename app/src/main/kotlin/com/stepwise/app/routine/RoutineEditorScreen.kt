package com.stepwise.app.routine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.app.R
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseButton
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseDatePickerField
import com.stepwise.core.designsystem.component.StepwiseDialog
import com.stepwise.core.designsystem.component.StepwiseFilterChip
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTextField
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseDesign
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.RecurrencePattern
import kotlinx.datetime.DayOfWeek
import java.time.format.TextStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RoutineEditorRoute(
    onBack: () -> Unit,
    viewModel: RoutineEditorViewModel = hiltViewModel(),
    onSaved: () -> Unit = onBack,
    onOpenCalendar: (Boolean) -> Unit = { onSaved() },
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val list = rememberLazyListState()
    var pendingStep by rememberSaveable { mutableStateOf(false) }
    val exercisePicker = rememberExercisePickerFields()
    val nextDueDate = state.savedNextDueDate
    LaunchedEffect(state.saved, nextDueDate) {
        if (state.saved && nextDueDate == null) onSaved()
    }
    if (state.saved && nextDueDate != null) {
        RoutineSavedDialog(
            nextDueDate = nextDueDate,
            canOpenCalendar = state.savedCanOpenCalendar,
            onOpenCalendar = { onOpenCalendar(state.savedOpensNextWeek) },
            onDismiss = onSaved,
        )
    }
    LaunchedEffect(state.ordered.size) {
        if (pendingStep && state.ordered.isNotEmpty()) {
            val headerItems = if (state.cycleDayOffsets.isEmpty()) 1 else 2
            list.scrollToItem(headerItems + state.ordered.lastIndex)
            pendingStep = false
        }
    }
    Scaffold(
        modifier = Modifier.imePadding(),
        topBar = {
            StepwiseTopBar(
                title = stringResource(R.string.routine_editor),
                navigationAction =
                    StepwiseTopBarAction(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        stringResource(R.string.routine_back),
                        onBack,
                    ),
            )
        },
        bottomBar = { RoutineSaveBar(state, viewModel::save) },
    ) { padding ->
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = StepwiseDesign.current.gutter),
            verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        ) {
            item { RoutineEditorHeader(state, viewModel) }
            if (state.cycleDayOffsets.isNotEmpty()) {
                item { RoutineCycleSettings(state, viewModel) }
            }
            itemsIndexed(state.ordered, key = { _, id -> id.value }) { index, id ->
                val activity = state.activities.firstOrNull { it.id == id }
                val title =
                    state.newSteps[id] ?: activity?.title ?: stringResource(R.string.routine_activity_unavailable)
                RoutineEditorChild(title, id, index > 0, state, viewModel)
            }
            item { RoutineEditorFooterItem(state, viewModel, exercisePicker) { pendingStep = true } }
        }
    }
}

@Composable
private fun RoutineEditorFooterItem(
    state: RoutineEditorState,
    viewModel: RoutineEditorViewModel,
    exercisePicker: ExercisePickerFields,
    onAdded: () -> Unit,
) {
    RoutineEditorFooter(
        state = state,
        viewModel = viewModel,
        exercisePickerOpen = exercisePicker.open.value,
        onExercisePickerOpenChange = { exercisePicker.open.value = it },
        exerciseQuery = exercisePicker.query.value,
        onExerciseQueryChange = { exercisePicker.query.value = it },
        exerciseVisibleCount = exercisePicker.visibleCount.intValue,
        onExerciseVisibleCountChange = { exercisePicker.visibleCount.intValue = it },
        onAdded = onAdded,
    )
}

@Composable
private fun RoutineEditorHeader(
    state: RoutineEditorState,
    viewModel: RoutineEditorViewModel,
) {
    StepwiseTextField(
        value = state.title,
        onValueChange = viewModel::title,
        readOnly = state.owner == null || state.saving,
        label = stringResource(R.string.routine_title),
    )
    RoutineDateFields(state.dates, viewModel)
    val start = state.dates.start
    val hint =
        when {
            !viewModel.isNewRoutine -> stringResource(R.string.routine_next_day)
            start != null -> stringResource(R.string.routine_starts, start.toDisplayString())
            else -> stringResource(R.string.routine_first_day)
        }
    val time = state.initialSchedule.time
    Text(
        text = if (time == null) hint else stringResource(R.string.routine_time_status, time, hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = StepwiseSpacing.small),
    )
}

@Composable
private fun RoutineDateFields(
    dates: RoutineCycleDates,
    viewModel: RoutineEditorViewModel,
) {
    val confirm = stringResource(R.string.routine_date_confirm)
    val cancel = stringResource(R.string.routine_shift_cancel)
    val start = stringResource(R.string.routine_start_date)
    val end = stringResource(R.string.routine_end_date)
    StepwiseDatePickerField(dates.startText, viewModel::startDate, start, confirm, cancel, start)
    StepwiseDatePickerField(dates.endText, viewModel::endDate, end, confirm, cancel, end)
}

@Composable
private fun RoutineSaveBar(
    state: RoutineEditorState,
    save: () -> Unit,
) {
    val gutter = StepwiseDesign.current.gutter
    Column(Modifier.navigationBarsPadding().padding(horizontal = gutter, vertical = StepwiseSpacing.small)) {
        if (state.scheduleUnavailable || state.failed) {
            val error = if (state.scheduleUnavailable) R.string.routine_cycle_dates_invalid else R.string.routine_error
            Text(stringResource(error), color = MaterialTheme.colorScheme.error)
        }
        StepwiseButton(
            text = stringResource(R.string.routine_save),
            onClick = save,
            modifier = Modifier.fillMaxWidth(),
            enabled = state.canSave,
        )
    }
}

@Composable
@Suppress("LongParameterList") // The exercise picker's state is hoisted here - see its own KDoc.
private fun RoutineEditorFooter(
    state: RoutineEditorState,
    viewModel: RoutineEditorViewModel,
    exercisePickerOpen: Boolean,
    onExercisePickerOpenChange: (Boolean) -> Unit,
    exerciseQuery: String,
    onExerciseQueryChange: (String) -> Unit,
    exerciseVisibleCount: Int,
    onExerciseVisibleCountChange: (Int) -> Unit,
    onAdded: () -> Unit,
) {
    var addingStep by rememberSaveable { mutableStateOf(false) }
    Column {
        StepwiseTextButton(
            text = stringResource(R.string.routine_new_step),
            onClick = { addingStep = true },
            enabled = state.owner != null && !state.saving,
        )
        RoutineExercisePicker(
            state = state,
            open = exercisePickerOpen,
            onOpenChange = onExercisePickerOpenChange,
            query = exerciseQuery,
            onQueryChange = onExerciseQueryChange,
            visibleCount = exerciseVisibleCount,
            onVisibleCountChange = onExerciseVisibleCountChange,
        ) { id ->
            onAdded()
            viewModel.toggle(id)
        }
    }
    if (addingStep) {
        NewRoutineStepDialog(
            onDismiss = { addingStep = false },
            onAdd = { title ->
                onAdded()
                viewModel.addDraftStep(title)
                addingStep = false
            },
        )
    }
}

@Composable
private fun NewRoutineStepDialog(
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit,
) {
    var title by rememberSaveable { mutableStateOf("") }
    StepwiseDialog(
        title = stringResource(R.string.routine_new_step),
        onDismiss = onDismiss,
        confirmLabel = stringResource(R.string.routine_add_step_confirm),
        onConfirm = { onAdd(title) },
        confirmEnabled = title.isNotBlank(),
        dismissLabel = stringResource(R.string.routine_shift_cancel),
        content = {
            StepwiseTextField(
                value = title,
                onValueChange = { title = it },
                label = stringResource(R.string.routine_step_name),
            )
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoutineEditorChild(
    title: String,
    id: ActivityId,
    canMove: Boolean,
    state: RoutineEditorState,
    viewModel: RoutineEditorViewModel,
) {
    StepwiseCard(Modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        RoutineStepSchedule(
            stepTitle = title,
            pattern = state.schedules[id] ?: state.initialSchedule.defaultPattern(),
            cycleLength = state.cycleLength,
            cycleDay = state.cycleDayOffsets[id],
            onChanged = { viewModel.schedule(id, it) },
            onEnableCycleDay = { viewModel.enableCycleDay(id) },
            onCycleDayChanged = { day -> viewModel.setCycleDay(id, day) },
        )
        RoutineStepTimeOptions(title, state.timeTracking[id] ?: RoutineStepTimeDraft()) {
            viewModel.setTimeTracking(id, it)
        }
        FlowRow {
            if (canMove) {
                TextButton(onClick = { viewModel.moveUp(id) }) { Text(stringResource(R.string.routine_move_up)) }
            }
            TextButton(onClick = { viewModel.toggle(id) }) { Text(stringResource(R.string.routine_remove)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoutineStepSchedule(
    stepTitle: String,
    pattern: RecurrencePattern,
    cycleLength: Int,
    cycleDay: Int?,
    onChanged: (RecurrencePattern) -> Unit,
    onEnableCycleDay: () -> Unit,
    onCycleDayChanged: (Int) -> Unit,
) {
    val weekly = pattern as? RecurrencePattern.Weekly
    FlowRow(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall)) {
        StepwiseFilterChip(
            label = stringResource(if (weekly == null) R.string.routine_pick_weekdays else R.string.routine_weekdays),
            selected = weekly != null,
            onSelectedChange = { if (weekly == null) onChanged(RecurrencePattern.Weekly(emptySet())) },
        )
        // FIX-03/04 variant C: a day-sequence/cycle, e.g. a 3-day workout split where each day
        // runs different steps - `com.stepwise.app.routine.RoutineEditorViewModel.enableCycleDay`.
        StepwiseFilterChip(
            label = stringResource(R.string.routine_cycle),
            selected = cycleDay != null,
            onSelectedChange = { if (cycleDay == null) onEnableCycleDay() },
        )
        RoutineInterval.entries.forEach { interval ->
            StepwiseFilterChip(
                label = stringResource(interval.label()),
                selected = cycleDay == null && interval.pattern() == pattern,
                onSelectedChange = { onChanged(interval.pattern()) },
            )
        }
    }
    if (weekly != null) {
        val locale = LocalConfiguration.current.locales[0]
        FlowRow(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall)) {
            DayOfWeek.values().forEach { day ->
                val label =
                    java.time.DayOfWeek
                        .valueOf(day.name)
                        .getDisplayName(TextStyle.SHORT, locale)
                val description = stringResource(R.string.routine_weekday_description, stepTitle, label)
                StepwiseFilterChip(
                    label = label,
                    selected = day in weekly.daysOfWeek,
                    modifier = Modifier.semantics { contentDescription = description },
                    onSelectedChange = { checked ->
                        val days = if (checked) weekly.daysOfWeek + day else weekly.daysOfWeek - day
                        onChanged(RecurrencePattern.Weekly(days))
                    },
                )
            }
        }
        if (weekly.daysOfWeek.isEmpty()) Text(stringResource(R.string.routine_pick_weekday))
    }
    if (cycleDay != null) {
        RoutineDayPicker(cycleLength, cycleDay, onCycleDayChanged)
    }
}

private fun RoutineInterval.label(): Int =
    when (this) {
        RoutineInterval.DAILY -> R.string.routine_daily
        RoutineInterval.ALTERNATE -> R.string.routine_alternate
        RoutineInterval.EVERY_THIRD -> R.string.routine_every_third
    }
