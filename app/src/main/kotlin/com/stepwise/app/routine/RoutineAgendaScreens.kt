package com.stepwise.app.routine

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.app.R
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseDialog
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.domain.usecase.CompletionTarget
import com.stepwise.domain.usecase.CompositionOutcome
import com.stepwise.domain.usecase.RoutineDay
import com.stepwise.domain.usecase.RoutineShiftPreview
import com.stepwise.feature.plan.PlanRoute
import com.stepwise.feature.today.TodayRoute
import kotlinx.datetime.LocalDate

@Composable
internal fun TodayWithRoutines(
    onSettings: () -> Unit,
    links: RoutineRowLinks,
    model: RoutineAgendaViewModel = hiltViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    val date = model.today()
    LaunchedEffect(date) { model.dates(setOf(date)) }
    val rows = state.days[date].orEmpty()
    val content: (@Composable () -> Unit)? =
        if (rows.isEmpty() && !state.failed && !state.readFailed) {
            null
        } else {
            { RoutineRows(date, rows, state, model, links) }
        }
    TodayRoute(onSettingsClick = onSettings, routineTargets = state.targets(rows), routineRows = content)
}

@Composable
internal fun PlanWithRoutines(
    links: RoutineRowLinks,
    model: RoutineAgendaViewModel = hiltViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    val today = model.today()
    val days = state.days.mapValues { (date, rows) -> rows.filter { date == today || it.children.isNotEmpty() } }
    val targets = days.mapValues { state.targets(it.value) }
    val visible = days.filterValues { it.isNotEmpty() }.keys
    val errorDate = today.takeIf { state.failed || state.readFailed }
    PlanRoute(
        onVisibleDates = model::dates,
        routineTargets = targets,
        routineDates = if (errorDate == null) visible else visible + errorDate,
        routineRows = { date -> RoutineRows(date, days[date].orEmpty(), state, model, links) },
    )
}

private fun RoutineAgendaState.targets(rows: List<RoutineDay>): Set<CompletionTarget> =
    rows.flatMap { row -> row.children.map { it.child.target } }.filter { it in titles }.toSet()

@Composable
private fun RoutineRows(
    date: LocalDate,
    rows: List<RoutineDay>,
    state: RoutineAgendaState,
    model: RoutineAgendaViewModel,
    links: RoutineRowLinks,
) {
    if (state.failed || state.readFailed) Text(stringResource(R.string.routine_error))
    for (row in rows) {
        key(row.day.compositionId, date) {
            RoutineRow(date, row, state, model, links)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoutineRow(
    date: LocalDate,
    row: RoutineDay,
    state: RoutineAgendaState,
    model: RoutineAgendaViewModel,
    links: RoutineRowLinks,
) {
    val id = row.day.compositionId
    var expanded by rememberSaveable { mutableStateOf(false) }
    val canMark = date == model.today()
    StepwiseCard(modifier = Modifier.fillMaxWidth().padding(bottom = StepwiseSpacing.small)) {
        Column {
            TextButton(onClick = { expanded = !expanded }) {
                val label = if (expanded) R.string.routine_collapse else R.string.routine_expand
                Text(stringResource(label, row.day.title))
            }
            Text(stringResource(row.outcome.label()))
            if (expanded) {
                for ((scheduled, status) in row.children) {
                    val title = state.titles[scheduled.target] ?: continue
                    Text(title)
                    if (canMark) {
                        RoutineMarks(status, enabled = !state.busy) { model.mark(id, date, scheduled.target, it) }
                    } else {
                        Text(stringResource(status.label()))
                    }
                }
                FlowRow {
                    if (canMark && row.children.any { it.status == null }) {
                        TextButton(onClick = { model.completeAll(id, date) }, enabled = !state.busy) {
                            Text(stringResource(R.string.routine_bulk_done))
                        }
                    }
                    if (canMark && state.undo?.first == id) {
                        TextButton(onClick = { model.undoAll(id) }, enabled = !state.busy) {
                            Text(stringResource(R.string.routine_undo))
                        }
                    }
                    val preview = row.shiftPreview
                    if (canMark && preview != null) {
                        RoutineShiftButton(preview, enabled = !state.busy) { model.shiftRemaining(id, preview) }
                    }
                    TextButton(onClick = { links.edit(id) }) { Text(stringResource(R.string.routine_edit)) }
                    TextButton(
                        onClick = { links.history(id) },
                    ) { Text(stringResource(R.string.composition_history_title)) }
                }
            }
        }
    }
}

@Composable
private fun RoutineShiftButton(
    preview: RoutineShiftPreview,
    enabled: Boolean,
    confirm: () -> Unit,
) {
    var showPreview by rememberSaveable { mutableStateOf(false) }
    val title = stringResource(R.string.routine_shift_remaining)
    TextButton(onClick = { showPreview = true }, enabled = enabled) { Text(title) }
    if (showPreview) {
        StepwiseDialog(
            title = title,
            text =
                stringResource(
                    R.string.routine_shift_preview,
                    preview.firstDate.toDisplayString(),
                    preview.shiftedDate.toDisplayString(),
                ),
            confirmLabel = stringResource(R.string.routine_shift_confirm),
            onConfirm = {
                showPreview = false
                confirm()
            },
            onDismiss = { showPreview = false },
            dismissLabel = stringResource(R.string.routine_shift_cancel),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoutineMarks(
    status: ExecutionStatus?,
    enabled: Boolean,
    mark: (ExecutionStatus) -> Unit,
) {
    FlowRow {
        for (choice in listOf(ExecutionStatus.DONE, ExecutionStatus.MISSED, ExecutionStatus.PARTIAL)) {
            FilterChip(
                selected = choice == status,
                onClick = { if (choice != status) mark(choice) },
                enabled = enabled,
                label = { Text(stringResource(choice.label())) },
            )
        }
    }
}

private fun CompositionOutcome.label(): Int =
    when (this) {
        CompositionOutcome.DONE -> R.string.routine_done
        CompositionOutcome.PARTIAL -> R.string.routine_partial
        else -> R.string.routine_not_done
    }

private fun ExecutionStatus?.label(): Int =
    when (this) {
        ExecutionStatus.DONE -> R.string.routine_done
        ExecutionStatus.PARTIAL -> R.string.routine_partial
        else -> R.string.routine_not_done
    }
