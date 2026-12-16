package com.stepwise.app.routine

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.app.R
import com.stepwise.app.composition.label
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseDialog
import com.stepwise.core.designsystem.component.StepwiseDivider
import com.stepwise.core.designsystem.component.StepwisePanel
import com.stepwise.core.designsystem.component.StepwiseStatusPill
import com.stepwise.core.designsystem.theme.StepwiseDesign
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.domain.usecase.CompletionTarget
import com.stepwise.domain.usecase.RoutineDay
import com.stepwise.domain.usecase.RoutineShiftPreview
import com.stepwise.feature.plan.PlanRoute
import com.stepwise.feature.today.TodayRoute
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDate

@Composable
internal fun TodayWithRoutines(
    onSettings: () -> Unit,
    links: RoutineRowLinks,
    onOpenTask: (String) -> Unit,
    onOpenActivity: (String) -> Unit,
    onOpenHabit: (String) -> Unit,
    onInbox: () -> Unit,
    onOpenGoal: (String) -> Unit,
    onWeeklyReview: () -> Unit,
    onSearchClick: () -> Unit,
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
    TodayRoute(
        onSettingsClick = onSettings,
        onInbox = onInbox,
        onOpenGoal = onOpenGoal,
        routineTargets = state.targets(rows),
        routineRows = content,
        onOpenTask = onOpenTask,
        onOpenActivity = onOpenActivity,
        onOpenHabit = onOpenHabit,
        onWeeklyReview = onWeeklyReview,
        onSearchClick = onSearchClick,
    )
}

@Composable
internal fun PlanWithRoutines(
    links: RoutineRowLinks,
    onInbox: () -> Unit,
    onOpenTask: (String, LocalDate?) -> Unit,
    onLists: () -> Unit,
    onSearchClick: () -> Unit,
    openNextWeek: Boolean = false,
    model: RoutineAgendaViewModel = hiltViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    val today = model.today()
    val days = state.days.mapValues { (date, rows) -> rows.filter { date == today || it.children.isNotEmpty() } }
    val targets = days.mapValues { state.targets(it.value) }
    val visible = days.filterValues { it.isNotEmpty() }.keys
    val errorDate = today.takeIf { state.failed || state.readFailed }
    PlanRoute(
        onSearchClick = onSearchClick,
        openNextWeek = openNextWeek,
        onInbox = onInbox,
        onOpenTask = onOpenTask,
        onLists = onLists,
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

@Composable
private fun RoutineRow(
    date: LocalDate,
    row: RoutineDay,
    state: RoutineAgendaState,
    model: RoutineAgendaViewModel,
    links: RoutineRowLinks,
) {
    val id = row.day.compositionId
    var expanded by rememberSaveable(id, date) { mutableStateOf(false) }
    val canMark = date == model.today()
    StepwisePanel(modifier = Modifier.fillMaxWidth().padding(bottom = StepwiseSpacing.small)) {
        RoutineHeader(row, expanded) { expanded = !expanded }
        if (expanded) {
            for ((scheduled, status) in row.children) {
                val title = state.titles[scheduled.target] ?: continue
                StepwiseDivider()
                RoutineStepRow(
                    title = title,
                    scheduled = scheduled,
                    status = status,
                    today = canMark,
                    busy = state.busy,
                    failed = state.failedTarget == scheduled.target,
                    links = links,
                ) { model.mark(id, date, scheduled.target, it) }
            }
            StepwiseDivider()
            RoutineTools(row, canMark, state, model, links)
        }
    }
}

@Composable
private fun RoutineHeader(
    row: RoutineDay,
    expanded: Boolean,
    toggle: () -> Unit,
) {
    val label = if (expanded) R.string.routine_collapse else R.string.routine_expand
    val done = row.children.count { it.status == ExecutionStatus.DONE }
    val design = StepwiseDesign.current
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = design.gutter, vertical = design.rowPadding),
        horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .heightIn(min = design.rhythm.control)
                        .clickable(role = Role.Button, onClick = toggle),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text(stringResource(label, row.day.title), style = MaterialTheme.typography.titleMedium)
            }
            if (row.children.isNotEmpty()) {
                Text(
                    stringResource(R.string.routine_step_count, done, row.children.size),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (row.children.isEmpty()) {
            StepwiseStatusPill(stringResource(R.string.routine_rest_day))
        } else {
            StepwiseStatusPill(stringResource(row.outcome.label()))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoutineTools(
    row: RoutineDay,
    canMark: Boolean,
    state: RoutineAgendaState,
    model: RoutineAgendaViewModel,
    links: RoutineRowLinks,
) {
    val id = row.day.compositionId
    FlowRow(modifier = Modifier.padding(horizontal = StepwiseSpacing.small)) {
        if (canMark && row.children.any { it.status == null }) {
            TextButton(onClick = { model.completeAll(id, row.day.date) }, enabled = !state.busy) {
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
            RoutineShiftButton(
                preview = preview,
                enabled = !state.busy,
                result = state.shiftResult?.takeIf { it.first == id }?.second,
                onDismissResult = model::dismissShiftResult,
            ) { model.shiftRemaining(id, preview) }
        }
        TextButton(onClick = { links.edit(id) }) { Text(stringResource(R.string.routine_edit)) }
        TextButton(onClick = { links.history(id) }) { Text(stringResource(R.string.composition_history_title)) }
    }
}

@Composable
private fun RoutineShiftButton(
    preview: RoutineShiftPreview,
    enabled: Boolean,
    result: Boolean?,
    onDismissResult: () -> Unit,
    confirm: () -> Unit,
) {
    var showPreview by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { showPreview = true }, enabled = enabled) {
        Text(stringResource(R.string.routine_shift_remaining))
    }
    if (showPreview) {
        // FB-W08/W09 design review (MEDIUM): a distinct, question-phrased title - every other
        // confirm dialog in this app asks a question ("Discard this Timer?", "Delete this task?");
        // reusing the trigger button's own statement-form label here was the only one that didn't.
        StepwiseDialog(
            title = stringResource(R.string.routine_shift_confirm_title),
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
    // FB-W08/W09 user-flow review (MEDIUM): a shift only ever changes a *future* day, so Today's
    // own row showed no visible change either way - a successful shift looked identical to a
    // silently-ignored tap, and a failure fell back to the whole day's shared, unscoped error
    // banner. This result is specific to the one routine this button belongs to.
    if (result != null) {
        val label = stringResource(if (result) R.string.routine_shift_done else R.string.routine_shift_failed)
        Text(label)
        LaunchedEffect(result) {
            delay(SHIFT_RESULT_VISIBLE_MS)
            onDismissResult()
        }
    }
}

private const val SHIFT_RESULT_VISIBLE_MS = 4000L
