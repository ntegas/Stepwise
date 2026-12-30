package com.stepwise.app.routine

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.stepwise.core.designsystem.component.StepwiseDivider
import com.stepwise.core.designsystem.component.StepwisePanel
import com.stepwise.core.designsystem.component.StepwiseStatusPill
import com.stepwise.core.designsystem.theme.StepwiseDesign
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.domain.usecase.CompletionTarget
import com.stepwise.domain.usecase.CompositionOutcome
import com.stepwise.domain.usecase.RoutineDay
import com.stepwise.feature.plan.PlanRoute
import com.stepwise.feature.plan.RoutineDayMark
import com.stepwise.feature.today.TodayRoute
import com.stepwise.feature.today.TodayRoutineProgress
import com.stepwise.feature.today.TodayViewModel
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
    todayModel: TodayViewModel = hiltViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    val date by todayModel.viewedDate.collectAsStateWithLifecycle()
    val isToday = date == model.today()
    LaunchedEffect(date) { model.dates(setOf(date)) }
    val rows = state.days[date].orEmpty().filter { isToday || it.children.isNotEmpty() }
    var expandedRows by rememberSaveable { mutableStateOf(emptySet<String>()) }
    val content: (@Composable () -> Unit)? =
        if (rows.isEmpty() && !(isToday && state.hasFeedback)) {
            null
        } else {
            {
                RoutineRows(date, rows, state, model, links, expandedRows) { key ->
                    expandedRows = expandedRows.toggled(key)
                }
            }
        }
    val scheduledRoutines = rows.filter { it.children.isNotEmpty() }
    TodayRoute(
        onSettingsClick = onSettings,
        viewModel = todayModel,
        routineProgress =
            TodayRoutineProgress(
                done = scheduledRoutines.count { it.outcome == CompositionOutcome.DONE },
                total = scheduledRoutines.size,
            ),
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
    modeSelector: @Composable () -> Unit,
    onSearchClick: () -> Unit,
    openNextWeek: Boolean = false,
    openDate: LocalDate? = null,
    expandRoutineId: String? = null,
    model: RoutineAgendaViewModel = hiltViewModel(),
) {
    val state by model.state.collectAsStateWithLifecycle()
    val today = model.today()
    val days = state.days.mapValues { (date, rows) -> rows.filter { date == today || it.children.isNotEmpty() } }
    val targets = days.mapValues { state.targets(it.value) }
    val visible = days.filterValues { it.isNotEmpty() }.keys
    val feedbackDate = today.takeIf { state.hasFeedback }
    // Plan §3's own widget deep link: the one card the widget's own expand arrow was already
    // showing opened, not collapsed again, the first time this screen appears for it.
    val initiallyExpanded =
        if (expandRoutineId != null && openDate != null) setOf("$expandRoutineId|$openDate") else emptySet()
    var expandedRows by rememberSaveable { mutableStateOf(initiallyExpanded) }
    PlanRoute(
        onSearchClick = onSearchClick,
        openNextWeek = openNextWeek,
        openDate = openDate,
        onInbox = onInbox,
        onOpenTask = onOpenTask,
        modeSelector = modeSelector,
        onVisibleDates = model::dates,
        routineTargets = targets,
        routineDates = if (feedbackDate == null) visible else visible + feedbackDate,
        routineMarks = state.marks(),
        routineRows = { date ->
            RoutineRows(date, days[date].orEmpty(), state, model, links, expandedRows) { key ->
                expandedRows = expandedRows.toggled(key)
            }
        },
    )
}

private fun Set<String>.toggled(key: String): Set<String> = if (key in this) this - key else this + key

private val RoutineAgendaState.hasFeedback: Boolean
    get() = failed || readFailed || shiftResult != null

private fun RoutineAgendaState.targets(rows: List<RoutineDay>): Set<CompletionTarget> =
    rows.flatMap { row -> row.children.map { it.child.target } }.filter { it in titles }.toSet()

// Calendar marks never include a rest day's entry (owner decision: "a rest day shows no routine
// icon"), even for today - unlike `days` above, which keeps today's empty-children row so the
// list under the grid can still render its rest message.
internal fun RoutineAgendaState.marks(): Map<LocalDate, RoutineDayMark> =
    days
        .mapNotNull { (date, rows) ->
            val scheduled = rows.filter { it.children.isNotEmpty() }
            if (scheduled.isEmpty()) return@mapNotNull null
            val outcomes = scheduled.map { it.outcome }.distinct()
            date to RoutineDayMark(scheduled.size, outcomes.singleOrNull())
        }.toMap()

@Composable
private fun RoutineRows(
    date: LocalDate,
    rows: List<RoutineDay>,
    state: RoutineAgendaState,
    model: RoutineAgendaViewModel,
    links: RoutineRowLinks,
    expandedRows: Set<String>,
    onToggleRow: (String) -> Unit,
) {
    if (state.failed || state.readFailed) Text(stringResource(R.string.routine_error))
    state.shiftResult?.takeIf { (id, _) -> date == model.today() && rows.none { it.day.compositionId == id } }?.let {
        RoutineShiftFeedback(it.second, model::dismissShiftResult)
    }
    for (row in rows) {
        key(row.day.compositionId, date) {
            RoutineRow(date, row, state, model, links, expandedRows, onToggleRow)
        }
    }
}

// expandedRows/onToggleRow are hoisted to the caller (TodayWithRoutines/PlanWithRoutines), not kept
// in a local rememberSaveable here - this row is composed from inside a LazyColumn item (the day
// item in PlanScreen.kt's items(days) {...}, or the single item wrapping TodayWithRoutines' content
// in TodayScreen.kt), and toggling state that also changes that item's own emitted content did not
// survive the item's own recomposition once toggled - the same class of bug fixed for
// RoutineExercisePicker (see its own KDoc).
@Composable
private fun RoutineRow(
    date: LocalDate,
    row: RoutineDay,
    state: RoutineAgendaState,
    model: RoutineAgendaViewModel,
    links: RoutineRowLinks,
    expandedRows: Set<String>,
    onToggleRow: (String) -> Unit,
) {
    val id = row.day.compositionId
    val rowKey = "$id|$date"
    val expanded = rowKey in expandedRows
    val canMark = date == model.today()
    StepwisePanel(modifier = Modifier.fillMaxWidth().padding(bottom = StepwiseSpacing.small)) {
        RoutineHeader(
            row = row,
            expanded = expanded,
            actions = { RoutineActions(row, canMark, state, model, links) },
        ) { onToggleRow(rowKey) }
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
            if (row.children.isEmpty()) RoutineRestMessage()
        }
        state.shiftResult?.takeIf { it.first == id }?.let { (_, result) ->
            RoutineShiftFeedback(result, model::dismissShiftResult)
        }
    }
}

@Composable
private fun RoutineHeader(
    row: RoutineDay,
    expanded: Boolean,
    actions: @Composable () -> Unit,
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
        actions()
    }
}

@Composable
private fun RoutineRestMessage() {
    Text(
        text = stringResource(R.string.routine_no_steps_today),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(horizontal = StepwiseDesign.current.gutter, vertical = StepwiseSpacing.small),
    )
}
