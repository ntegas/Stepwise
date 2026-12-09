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
import androidx.compose.material3.AlertDialog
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
                Text(stringResource(R.string.routine_next_day))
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
    AlertDialog(
        title = { Text(stringResource(R.string.routine_new_step)) },
        onDismissRequest = onDismiss,
        text = {
            StepwiseTextField(
                value = title,
                onValueChange = { title = it },
                label = stringResource(R.string.routine_step_name),
            )
        },
        confirmButton = {
            StepwiseTextButton(
                text = stringResource(R.string.routine_add_step_confirm),
                enabled = title.isNotBlank(),
                onClick = { onAdd(title) },
            )
        },
        dismissButton = {
            StepwiseTextButton(text = stringResource(R.string.routine_shift_cancel), onClick = onDismiss)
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
        RoutineStepSchedule(title, state.schedules[id] ?: RecurrencePattern.Daily) { viewModel.schedule(id, it) }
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
    onChanged: (RecurrencePattern) -> Unit,
) {
    val weekly = pattern as? RecurrencePattern.Weekly
    FlowRow(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall)) {
        RoutineInterval.entries.forEach { interval ->
            StepwiseFilterChip(
                label = stringResource(interval.label()),
                selected = interval.pattern() == pattern,
                onSelectedChange = { onChanged(interval.pattern()) },
            )
        }
        StepwiseFilterChip(
            label = stringResource(if (weekly == null) R.string.routine_pick_weekdays else R.string.routine_weekdays),
            selected = weekly != null,
            onSelectedChange = { if (weekly == null) onChanged(RecurrencePattern.Weekly(emptySet())) },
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
}

private fun RoutineInterval.label(): Int =
    when (this) {
        RoutineInterval.DAILY -> R.string.routine_daily
        RoutineInterval.ALTERNATE -> R.string.routine_alternate
        RoutineInterval.EVERY_THIRD -> R.string.routine_every_third
    }
