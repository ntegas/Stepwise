package com.stepwise.app.routine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.app.R
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.ActivityId

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RoutineEditorRoute(
    onBack: () -> Unit,
    viewModel: RoutineEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) {
        if (state.saved) onBack()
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
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text(stringResource(R.string.routine_title)) },
                    singleLine = true,
                )
                Text(stringResource(R.string.routine_next_day))
            }
            itemsIndexed(state.ordered, key = { _, id -> id.value }) { index, id ->
                val activity = state.activities.firstOrNull { it.id == id }
                val title = activity?.title ?: stringResource(R.string.routine_activity_unavailable)
                RoutineEditorChild(title, id, index > 0, state, viewModel)
            }
            item {
                Column {
                    val available = state.activities.filterNot { it.id in state.ordered }
                    if (state.activities.isEmpty() && state.owner != null) {
                        Text(stringResource(R.string.routine_editor_no_activities))
                    }
                    available.forEach { activity ->
                        TextButton(onClick = { viewModel.toggle(activity.id) }) {
                            Text(stringResource(R.string.routine_add_activity, activity.title))
                        }
                    }
                    if (state.failed) Text(stringResource(R.string.routine_error))
                    Button(
                        onClick = viewModel::save,
                        enabled =
                            !state.saving &&
                                state.title.isNotBlank() &&
                                state.ordered.isNotEmpty() &&
                                state.ordered.all { id -> state.activities.any { it.id == id } },
                    ) { Text(stringResource(R.string.routine_save)) }
                }
            }
        }
    }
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
        val selected = state.schedules[id] ?: RoutineInterval.DAILY
        RoutineInterval.entries.forEach { interval ->
            FilterChip(
                selected = interval == selected,
                onClick = { viewModel.schedule(id, interval) },
                label = { Text(stringResource(interval.label())) },
            )
        }
        if (canMove) {
            TextButton(onClick = { viewModel.moveUp(id) }) { Text(stringResource(R.string.routine_move_up)) }
        }
        TextButton(onClick = { viewModel.toggle(id) }) { Text(stringResource(R.string.routine_remove)) }
    }
}

private fun RoutineInterval.label(): Int =
    when (this) {
        RoutineInterval.DAILY -> R.string.routine_daily
        RoutineInterval.ALTERNATE -> R.string.routine_alternate
        RoutineInterval.EVERY_THIRD -> R.string.routine_every_third
    }
