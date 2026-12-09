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
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.app.R
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.ActivityId
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant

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
        // FB-W07 user-flow review (LOW): a load failure (unsupported/corrupt revision) showed the
        // same "Could not update" text a save failure would, on top of an otherwise-empty, usable-
        // looking form - replacing the form with this message is the only honest option once
        // there's no draft to edit at all.
        if (state.loadFailed) {
            Text(
                text = stringResource(R.string.programme_load_error),
                modifier = Modifier.fillMaxSize().padding(padding).padding(StepwiseSpacing.medium),
            )
            return@Scaffold
        }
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
                ProgrammeEditorChild(title, id, index > 0, state, viewModel, viewModel.scheduledStartsOn)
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
        if (state.activities.all { it.archived } && state.owner != null) {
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
    scheduledStartsOn: LocalDate,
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
        // FB-W07 user-flow review (HIGH): shown right next to the chip it describes, not only in
        // the one banner at the top of the screen a user may have already scrolled past.
        if (selected == ProgrammeSchedule.SCHEDULED) {
            val date = state.dates[id] ?: scheduledStartsOn
            ProgrammeScheduledDate(date, scheduledStartsOn, id !in state.linkedSchedules) {
                viewModel.date(id, it)
            }
        }
        if (canMove) {
            TextButton(onClick = { viewModel.moveUp(id) }) { Text(stringResource(R.string.programme_move_up)) }
        }
        TextButton(onClick = { viewModel.toggle(id) }) { Text(stringResource(R.string.programme_remove)) }
    }
}

@Composable
private fun ProgrammeScheduledDate(
    date: LocalDate,
    minimum: LocalDate,
    editable: Boolean,
    onDate: (LocalDate) -> Unit,
) {
    val label = stringResource(R.string.programme_starts_on, date.toDisplayString())
    if (editable) {
        var picking by rememberSaveable { mutableStateOf(false) }
        StepwiseTextButton(text = label, onClick = { picking = true })
        if (picking) {
            ProgrammeDatePicker(date, minimum, onDismiss = { picking = false }) {
                onDate(it)
                picking = false
            }
        }
    } else {
        Text(label)
        // FB-W08/W09 user-flow review (LOW): the plain, non-button Text above is the only signal
        // that this one is different from every other scheduled child's own tappable date - this
        // names the actual reason, rather than leaving the user to infer "recurrence" unexplained.
        Text(stringResource(R.string.programme_linked_schedule), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ProgrammeDatePicker(
    date: LocalDate,
    minimum: LocalDate,
    onDismiss: () -> Unit,
    onDate: (LocalDate) -> Unit,
) {
    val first = minimum.atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds()
    val selectable =
        remember(first) {
            object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long): Boolean = utcTimeMillis >= first
            }
        }
    val state =
        rememberDatePickerState(
            initialSelectedDateMillis = maxOf(date, minimum).atStartOfDayIn(TimeZone.UTC).toEpochMilliseconds(),
            selectableDates = selectable,
        )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            StepwiseTextButton(
                text = stringResource(R.string.programme_choose_date),
                enabled = state.selectedDateMillis != null,
                onClick = {
                    state.selectedDateMillis?.let { millis ->
                        onDate(Instant.fromEpochMilliseconds(millis).toLocalDateTime(TimeZone.UTC).date)
                    }
                },
            )
        },
        dismissButton = {
            StepwiseTextButton(text = stringResource(R.string.programme_cancel_date), onClick = onDismiss)
        },
    ) {
        DatePicker(
            state = state,
            // FB-W08/W09 design/user-flow review (MEDIUM): earlier dates were only disabled by
            // Material3's own default greyed-out styling, with no explanation anywhere in the
            // dialog for why - this names the constraint instead of leaving it to be inferred.
            title = {
                Text(
                    text = stringResource(R.string.programme_date_minimum, minimum.toDisplayString()),
                    modifier = Modifier.padding(StepwiseSpacing.medium),
                )
            },
        )
    }
}

private fun ProgrammeSchedule.label(): Int =
    when (this) {
        ProgrammeSchedule.ON_DEMAND -> R.string.programme_on_demand
        ProgrammeSchedule.SCHEDULED -> R.string.programme_scheduled
    }
