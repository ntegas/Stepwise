@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.app.programme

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
import androidx.compose.material3.MaterialTheme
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

@Composable
internal fun ProgrammeEditorRoute(
    onBack: () -> Unit,
    viewModel: ProgrammeEditorViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) {
        if (state.saved) onBack()
    }
    Scaffold(
        topBar = { ProgrammeEditorTopBar(onBack = onBack) },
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
                    label = { Text(stringResource(R.string.programme_title)) },
                    singleLine = true,
                )
                Text(stringResource(R.string.programme_next_day))
            }
            itemsIndexed(state.ordered, key = { _, id -> id.value }) { index, id ->
                val activity = state.activities.firstOrNull { it.id == id }
                val title = activity?.title ?: stringResource(R.string.programme_activity_unavailable)
                ProgrammeEditorChild(title, id, index > 0, state, viewModel)
            }
            item {
                ProgrammeEditorLibrary(state, viewModel)
            }
        }
    }
}

// Split out of ProgrammeEditorRoute, the same extraction pattern DEV-033's accessibility audit
// already used for ActivityDetailTopBar (StepwiseTopBarAction's bundled construction costs a
// few more lines than three flat parameters would).
@Composable
private fun ProgrammeEditorTopBar(onBack: () -> Unit) {
    StepwiseTopBar(
        title = stringResource(R.string.programme_editor),
        navigationAction =
            StepwiseTopBarAction(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.programme_back),
                onClick = onBack,
            ),
    )
}

/**
 * The Activity Library (§79): every not-yet-added Activity, grouped by its own Life Area -
 * reusing [com.stepwise.domain.repository.LifeAreaRepository] rather than inventing a parallel
 * grouping concept. An Activity with no Life Area falls into "Ungrouped."
 */
@Composable
private fun ProgrammeEditorLibrary(
    state: ProgrammeEditorState,
    viewModel: ProgrammeEditorViewModel,
) {
    Column {
        if (state.activities.isEmpty() && state.owner != null) {
            Text(stringResource(R.string.programme_editor_no_activities))
        }
        state.activitiesByLifeArea().forEach { (lifeArea, activitiesInArea) ->
            val available = activitiesInArea.filterNot { it.id in state.ordered }
            if (available.isNotEmpty()) {
                Text(
                    text = lifeArea?.name ?: stringResource(R.string.programme_ungrouped_life_area),
                    style = MaterialTheme.typography.titleSmall,
                )
                available.forEach { activity ->
                    TextButton(onClick = { viewModel.toggle(activity.id) }) {
                        Text(stringResource(R.string.programme_add_activity, activity.title))
                    }
                }
            }
        }
        if (state.failed) Text(stringResource(R.string.programme_error))
        Button(onClick = viewModel::save, enabled = state.canSave) {
            Text(stringResource(R.string.programme_save))
        }
    }
}

@Composable
private fun ProgrammeEditorChild(
    title: String,
    id: ActivityId,
    canMove: Boolean,
    state: ProgrammeEditorState,
    viewModel: ProgrammeEditorViewModel,
) {
    Column {
        Text(title)
        val selected = state.schedules[id] ?: ProgrammeSchedule.ON_DEMAND
        ProgrammeSchedule.entries.forEach { schedule ->
            FilterChip(
                selected = schedule == selected,
                onClick = { viewModel.schedule(id, schedule) },
                label = { Text(stringResource(schedule.label())) },
            )
        }
        if (canMove) {
            TextButton(onClick = { viewModel.moveUp(id) }) { Text(stringResource(R.string.programme_move_up)) }
        }
        TextButton(onClick = { viewModel.toggle(id) }) { Text(stringResource(R.string.programme_remove)) }
    }
}

private fun ProgrammeSchedule.label(): Int =
    when (this) {
        ProgrammeSchedule.ON_DEMAND -> R.string.programme_on_demand
        ProgrammeSchedule.SCHEDULED -> R.string.programme_scheduled
    }
