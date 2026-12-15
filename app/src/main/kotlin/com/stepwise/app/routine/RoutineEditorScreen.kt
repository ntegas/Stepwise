package com.stepwise.app.routine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.OutlinedTextField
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
import com.stepwise.core.designsystem.component.StepwiseDialog
import com.stepwise.core.designsystem.component.StepwiseFilterChip
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTextField
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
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
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) {
        if (state.saved) onSaved()
    }
    Scaffold(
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
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = StepwiseSpacing.medium),
            verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        ) {
            item {
                OutlinedTextField(
                    value = state.title,
                    onValueChange = viewModel::title,
                    enabled = state.owner != null && !state.saving,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.routine_title)) },
                    singleLine = true,
                )
                val hint = if (viewModel.isNewRoutine) R.string.routine_first_day else R.string.routine_next_day
                Text(stringResource(hint))
            }
            if (state.cycleDayOffsets.isNotEmpty()) {
                item { RoutineCycleSettings(state, viewModel) }
            }
            itemsIndexed(state.ordered, key = { _, id -> id.value }) { index, id ->
                val activity = state.activities.firstOrNull { it.id == id }
                val title =
                    state.newSteps[id] ?: activity?.title ?: stringResource(R.string.routine_activity_unavailable)
                RoutineEditorChild(title, id, index > 0, state, viewModel)
            }
            item {
                RoutineEditorFooter(state, viewModel)
            }
        }
    }
}

@Composable
private fun RoutineEditorFooter(
    state: RoutineEditorState,
    viewModel: RoutineEditorViewModel,
) {
    var addingStep by rememberSaveable { mutableStateOf(false) }
    Column {
        val available = state.activities.filterNot { it.archived || it.id in state.ordered }
        StepwiseTextButton(
            text = stringResource(R.string.routine_new_step),
            onClick = { addingStep = true },
            enabled = state.owner != null && !state.saving,
        )
        available.forEach { activity ->
            TextButton(onClick = { viewModel.toggle(activity.id) }) {
                Text(stringResource(R.string.routine_add_activity, activity.title))
            }
        }
        if (state.failed) Text(stringResource(R.string.routine_error))
        Button(onClick = viewModel::save, enabled = state.canSave) {
            Text(stringResource(R.string.routine_save))
        }
    }
    if (addingStep) {
        NewRoutineStepDialog(
            onDismiss = { addingStep = false },
            onAdd = { title ->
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

@Composable
private fun RoutineEditorChild(
    title: String,
    id: ActivityId,
    canMove: Boolean,
    state: RoutineEditorState,
    viewModel: RoutineEditorViewModel,
) {
    Column {
        Text(title)
        RoutineStepSchedule(
            stepTitle = title,
            pattern = state.schedules[id] ?: RecurrencePattern.Daily,
            cycleLength = state.cycleLength,
            cycleDay = state.cycleDayOffsets[id],
            onChanged = { viewModel.schedule(id, it) },
            onEnableCycleDay = { viewModel.enableCycleDay(id) },
            onCycleDayChanged = { day -> viewModel.setCycleDay(id, day) },
        )
        if (canMove) {
            TextButton(onClick = { viewModel.moveUp(id) }) { Text(stringResource(R.string.routine_move_up)) }
        }
        TextButton(onClick = { viewModel.toggle(id) }) { Text(stringResource(R.string.routine_remove)) }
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
        RoutineInterval.entries.forEach { interval ->
            StepwiseFilterChip(
                label = stringResource(interval.label()),
                // `cycleDay == null` guard: cycle mode also uses `EveryNDays`, so without it a
                // 2- or 3-day cycle would spuriously highlight Alternate/EveryThird too.
                selected = cycleDay == null && interval.pattern() == pattern,
                onSelectedChange = { onChanged(interval.pattern()) },
            )
        }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoutineCycleSettings(
    state: RoutineEditorState,
    viewModel: RoutineEditorViewModel,
) {
    var copying by rememberSaveable { mutableStateOf(false) }
    Column {
        Text(stringResource(R.string.routine_cycle_length, state.cycleLength))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall)) {
            for (length in MIN_CYCLE_LENGTH..MAX_CYCLE_LENGTH) {
                StepwiseFilterChip(
                    label = length.toString(),
                    selected = length == state.cycleLength,
                    onSelectedChange = { viewModel.setCycleLength(length) },
                )
            }
        }
        StepwiseTextButton(text = stringResource(R.string.routine_copy_day), onClick = { copying = true })
    }
    if (copying) {
        CopyCycleDayDialog(
            cycleLength = state.cycleLength,
            onDismiss = { copying = false },
            onCopy = viewModel::copyCycleDay,
        )
    }
}

@Composable
private fun CopyCycleDayDialog(
    cycleLength: Int,
    onDismiss: () -> Unit,
    onCopy: (Int, Int) -> Unit,
) {
    var source by rememberSaveable { mutableStateOf(0) }
    // MIN_CYCLE_LENGTH is 2, so day index 1 always exists - a different default from `source`.
    var target by rememberSaveable { mutableStateOf(1) }
    StepwiseDialog(
        title = stringResource(R.string.routine_copy_day_title),
        onDismiss = onDismiss,
        confirmLabel = stringResource(R.string.routine_copy_day_confirm),
        onConfirm = {
            onCopy(source, target)
            onDismiss()
        },
        confirmEnabled = source != target,
        dismissLabel = stringResource(R.string.routine_shift_cancel),
        content = {
            Column {
                Text(stringResource(R.string.routine_copy_day_from))
                RoutineDayPicker(cycleLength, source) { source = it }
                Text(stringResource(R.string.routine_copy_day_to))
                RoutineDayPicker(cycleLength, target) { target = it }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoutineDayPicker(
    cycleLength: Int,
    selectedDay: Int,
    onSelected: (Int) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall)) {
        for (day in 0 until cycleLength) {
            StepwiseFilterChip(
                label = stringResource(R.string.routine_cycle_day, day + 1),
                selected = day == selectedDay,
                onSelectedChange = { onSelected(day) },
            )
        }
    }
}
