@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.plan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseChecklistMark
import com.stepwise.core.designsystem.component.StepwiseChecklistToggle
import com.stepwise.core.designsystem.component.StepwiseDivider
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseFilterChip
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwisePageHeader
import com.stepwise.core.designsystem.component.StepwisePanel
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseDesign
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.PlanDay
import com.stepwise.core.model.TaskStatus
import com.stepwise.core.model.TodayItem
import com.stepwise.domain.usecase.CompletionTarget
import com.stepwise.domain.usecase.canCheckInline
import com.stepwise.domain.usecase.stableKey
import com.stepwise.domain.usecase.toCompletionTarget
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.toKotlinLocalDate
import java.time.Instant
import java.time.ZoneOffset
import com.stepwise.core.designsystem.R as DesignSystemR

@Composable
fun PlanRoute(
    viewModel: PlanViewModel = hiltViewModel(),
    onVisibleDates: (Set<LocalDate>) -> Unit = {},
    routineTargets: Map<LocalDate, Set<CompletionTarget>> = emptyMap(),
    routineDates: Set<LocalDate> = emptySet(),
    routineMarks: Map<LocalDate, RoutineDayMark> = emptyMap(),
    routineRows: @Composable (LocalDate) -> Unit = {},
    onInbox: (() -> Unit)? = null,
    onOpenTask: ((String, LocalDate?) -> Unit)? = null,
    modeSelector: @Composable () -> Unit = {},
    openNextWeek: Boolean = false,
    openDate: LocalDate? = null,
    onSearchClick: (() -> Unit)? = null,
) {
    // openDate is in the key too (plan §3's widget deep link): tapping a second widget routine
    // while already on Plan must jump again even though viewModel/openNextWeek haven't changed.
    LaunchedEffect(viewModel, openNextWeek, openDate) {
        if (openNextWeek) viewModel.onNextWeek(onlyIfFresh = true)
        openDate?.let { viewModel.onJumpToDate(it) }
    }
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pendingItemKeys by viewModel.pendingItemKeys.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val rescheduleFailedMessage = stringResource(R.string.plan_action_error)
    val completionFailedMessage = stringResource(R.string.plan_completion_failed)
    val content = state as? PlanUiState.Content
    val visible = content?.displayedDays?.mapTo(mutableSetOf()) { it.date }.orEmpty()
    // Routine calendar markers need every date the grid actually draws, not just the list's
    // displayedDays (which for MONTH is the single selected day) - restricted to WEEK/MONTH,
    // matching CalendarOverview's own per-period marker scope just below.
    val calendarGrid =
        content
            ?.takeIf { it.window.period == PlanPeriod.WEEK || it.window.period == PlanPeriod.MONTH }
            ?.agenda
            ?.days
            ?.mapTo(mutableSetOf()) { it.date }
            .orEmpty()
    val neededDates = visible + calendarGrid
    LaunchedEffect(neededDates) { onVisibleDates(neededDates) }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is PlanEvent.RescheduleFailed -> snackbarHostState.showSnackbar(rescheduleFailedMessage)
                is PlanEvent.CompletionFailed -> snackbarHostState.showSnackbar(completionFailedMessage)
            }
        }
    }

    Scaffold(
        topBar = {
            Column {
                PlanHeader(onInbox, onSearchClick)
                modeSelector()
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        PlanScreen(
            state = state,
            pendingItemKeys = pendingItemKeys,
            modifier = Modifier.padding(padding),
            onPreviousWeek = viewModel::onPreviousWeek,
            onWindow = viewModel::selectWindow,
            onNextWeek = { viewModel.onNextWeek() },
            onJumpToToday = viewModel::onJumpToToday,
            onCycleMark = viewModel::onCycleMark,
            onChecklistMark = viewModel::onChecklistMark,
            onRescheduleClicked = viewModel::onRescheduleClicked,
            onRescheduleDialogDismissed = viewModel::onRescheduleDialogDismissed,
            onRescheduleDateSelected = viewModel::onRescheduleDateSelected,
            routineTargets = routineTargets,
            routineDates = routineDates,
            routineMarks = routineMarks,
            routineRows = routineRows,
            onOpenTask = onOpenTask,
        )
    }
}

@Composable
fun PlanScreen(
    state: PlanUiState,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onJumpToToday: () -> Unit,
    onCycleMark: (TodayItem) -> Unit,
    onChecklistMark: (TodayItem, String, Boolean) -> Unit,
    onRescheduleClicked: (TodayItem) -> Unit,
    onRescheduleDialogDismissed: () -> Unit,
    onRescheduleDateSelected: (LocalDate, RescheduleScope) -> Unit,
    modifier: Modifier = Modifier,
    pendingItemKeys: Set<String> = emptySet(),
    routineTargets: Map<LocalDate, Set<CompletionTarget>> = emptyMap(),
    routineDates: Set<LocalDate> = emptySet(),
    routineMarks: Map<LocalDate, RoutineDayMark> = emptyMap(),
    routineRows: @Composable (LocalDate) -> Unit = {},
    onOpenTask: ((String, LocalDate?) -> Unit)? = null,
    onWindow: (PlanWindow) -> Unit = {},
) {
    when (state) {
        is PlanUiState.Loading -> {
            StepwiseLoadingState(modifier = modifier, label = stringResource(R.string.plan_loading))
        }
        is PlanUiState.SignedOut -> Unit
        is PlanUiState.Error -> StepwiseErrorState(modifier = modifier, message = stringResource(R.string.plan_error))
        is PlanUiState.Content -> {
            PlanContent(
                state = state,
                modifier = modifier,
                onPreviousWeek = onPreviousWeek,
                onWindow = onWindow,
                onNextWeek = onNextWeek,
                onJumpToToday = onJumpToToday,
                pendingItemKeys = pendingItemKeys,
                onCycleMark = onCycleMark,
                onChecklistMark = onChecklistMark,
                onRescheduleClicked = onRescheduleClicked,
                onRescheduleDialogDismissed = onRescheduleDialogDismissed,
                onRescheduleDateSelected = onRescheduleDateSelected,
                routineTargets = routineTargets,
                routineDates = routineDates,
                routineMarks = routineMarks,
                routineRows = routineRows,
                onOpenTask = onOpenTask,
            )
        }
    }
}

@Composable
private fun PlanContent(
    state: PlanUiState.Content,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onJumpToToday: () -> Unit,
    onCycleMark: (TodayItem) -> Unit,
    onChecklistMark: (TodayItem, String, Boolean) -> Unit,
    onRescheduleClicked: (TodayItem) -> Unit,
    onRescheduleDialogDismissed: () -> Unit,
    onRescheduleDateSelected: (LocalDate, RescheduleScope) -> Unit,
    modifier: Modifier = Modifier,
    pendingItemKeys: Set<String>,
    routineTargets: Map<LocalDate, Set<CompletionTarget>>,
    routineDates: Set<LocalDate>,
    routineMarks: Map<LocalDate, RoutineDayMark>,
    routineRows: @Composable (LocalDate) -> Unit,
    onOpenTask: ((String, LocalDate?) -> Unit)?,
    onWindow: (PlanWindow) -> Unit,
) {
    val window = state.window
    Column(modifier = modifier.fillMaxSize()) {
        val days = state.displayedDays
        PlanPeriodHeader(window, onWindow, onPreviousWeek, onNextWeek, onJumpToToday.takeIf { days.isEmpty() })
        key(window.period, state.agenda.range.start) {
            LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = StepwiseSpacing.medium)) {
                item(key = "calendar") { CalendarOverview(state, onWindow, routineMarks, routineTargets) }
                items(days, key = { it.date.toString() }) { day ->
                    PlanDayRow(
                        day = day,
                        jumpToToday = onJumpToToday.takeIf { day.date == days.first().date },
                        today = state.today,
                        pendingItemKeys = pendingItemKeys,
                        onCycleMark = onCycleMark,
                        onChecklistMark = onChecklistMark,
                        onRescheduleClicked = onRescheduleClicked,
                        routineTargets = routineTargets[day.date].orEmpty(),
                        hasRoutines = day.date in routineDates,
                        routineRows = routineRows,
                        onOpenTask = onOpenTask,
                    )
                }
            }
        }
    }
    val target = state.rescheduleTarget
    if (target != null) {
        RescheduleDialog(
            title = target.title,
            isRecurring = target.isRecurring,
            allowsFutureScope = target.isRecurring,
            onDismiss = onRescheduleDialogDismissed,
            onDateSelected = onRescheduleDateSelected,
        )
    }
}

@Composable
private fun PlanDayRow(
    day: PlanDay,
    jumpToToday: (() -> Unit)?,
    today: LocalDate,
    pendingItemKeys: Set<String>,
    onCycleMark: (TodayItem) -> Unit,
    onChecklistMark: (TodayItem, String, Boolean) -> Unit,
    onRescheduleClicked: (TodayItem) -> Unit,
    routineTargets: Set<CompletionTarget>,
    hasRoutines: Boolean,
    routineRows: @Composable (LocalDate) -> Unit,
    onOpenTask: ((String, LocalDate?) -> Unit)?,
) {
    val isToday = day.date == today
    val dayLabel = day.date.toDisplayString()
    PlanDayHeading(
        label = if (isToday) stringResource(R.string.plan_day_today, dayLabel) else dayLabel,
        jumpToToday = jumpToToday,
    )
    if (hasRoutines) routineRows(day.date)
    val standalone = day.items.filterNot { it.toCompletionTarget() in routineTargets }
    if (standalone.isEmpty() && !hasRoutines) {
        Text(
            text = stringResource(R.string.plan_day_empty),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(bottom = StepwiseSpacing.small),
        )
    } else if (standalone.isNotEmpty()) {
        StepwisePanel(Modifier.fillMaxWidth()) {
            standalone.forEachIndexed { index, item ->
                if (index > 0) StepwiseDivider()
                key(item.stableKey()) {
                    PlanItemRow(
                        item,
                        today,
                        item.stableKey() in pendingItemKeys,
                        onCycleMark,
                        onChecklistMark,
                        onRescheduleClicked,
                        onOpenTask,
                    )
                }
            }
        }
    }
}

@Composable
private fun PlanItemRow(
    item: TodayItem,
    today: LocalDate,
    isPending: Boolean,
    onCycleMark: (TodayItem) -> Unit,
    onChecklistMark: (TodayItem, String, Boolean) -> Unit,
    onRescheduleClicked: (TodayItem) -> Unit,
    onOpenTask: ((String, LocalDate?) -> Unit)?,
) {
    var expanded by rememberSaveable(item.stableKey()) { mutableStateOf(false) }
    Column {
        PlanItemHeading(item, isPending, onCycleMark, onRescheduleClicked, onOpenTask, expanded) {
            expanded = !expanded
        }
        if (expanded) {
            val enabled = !isPending && item.canCheckInline(today)
            for (step in item.checklistSteps) {
                key(step.id) {
                    StepwiseChecklistMark(step.title, step.checked, enabled) { onChecklistMark(item, step.id, it) }
                }
            }
        }
    }
}

@Composable
private fun PlanItemHeading(
    item: TodayItem,
    isPending: Boolean,
    onCycleMark: (TodayItem) -> Unit,
    onRescheduleClicked: (TodayItem) -> Unit,
    onOpenTask: ((String, LocalDate?) -> Unit)?,
    expanded: Boolean,
    onExpand: () -> Unit,
) {
    val open = onOpenTask?.takeIf { item.sourceType == ExecutableKind.TASK }
    val titleClick = if (open == null) Modifier else Modifier.clickable { open(item.sourceId, item.occurrenceDate) }
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = StepwiseSpacing.extraExtraLarge)
                .padding(horizontal = StepwiseDesign.current.rowPadding, vertical = StepwiseSpacing.small),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        item.time?.let {
            Text(
                it.formatted(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = StepwiseSpacing.small),
            )
        }
        if (item.hasChecklist) {
            StepwiseChecklistToggle(item.title, expanded, onExpand)
        } else {
            PlanMark(item, isPending, onCycleMark)
        }
        Column(modifier = Modifier.weight(1f).then(titleClick)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val statusLabel =
                when (item.markStatus) {
                    TaskStatus.DONE -> DesignSystemR.string.action_status_done
                    TaskStatus.PARTIAL -> DesignSystemR.string.action_status_partial
                    TaskStatus.NOT_DONE -> DesignSystemR.string.action_status_not_done
                }
            if (item.taskStatus != null || item.isCompleted) {
                Text(
                    text = stringResource(statusLabel),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        PlanItemAction(item, isPending, onRescheduleClicked)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RescheduleDialog(
    title: String,
    isRecurring: Boolean,
    allowsFutureScope: Boolean,
    onDismiss: () -> Unit,
    onDateSelected: (LocalDate, RescheduleScope) -> Unit,
) {
    val datePickerState = rememberDatePickerState()
    var scope by remember { mutableStateOf(RescheduleScope.ONLY_THIS) }
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            StepwiseTextButton(
                text = stringResource(R.string.plan_reschedule_confirm),
                enabled = datePickerState.selectedDateMillis != null,
                onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        val localDate = millis.toPickerDate()
                        onDateSelected(localDate, scope)
                    }
                },
            )
        },
        dismissButton = {
            StepwiseTextButton(text = stringResource(R.string.plan_reschedule_cancel), onClick = onDismiss)
        },
    ) {
        val hintRes =
            if (isRecurring) R.string.plan_reschedule_hint_recurring else R.string.plan_reschedule_hint_one_off
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = StepwiseSpacing.medium),
        )
        Text(
            text = stringResource(hintRes),
            style = MaterialTheme.typography.bodySmall,
            modifier =
                Modifier.padding(horizontal = StepwiseSpacing.medium).padding(bottom = StepwiseSpacing.small),
        )
        if (allowsFutureScope) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall),
                modifier =
                    Modifier.padding(horizontal = StepwiseSpacing.medium).padding(bottom = StepwiseSpacing.small),
            ) {
                StepwiseFilterChip(
                    label = stringResource(R.string.plan_reschedule_scope_only_this),
                    selected = scope == RescheduleScope.ONLY_THIS,
                    onSelectedChange = { scope = RescheduleScope.ONLY_THIS },
                )
                StepwiseFilterChip(
                    label = stringResource(R.string.plan_reschedule_scope_this_and_future),
                    selected = scope == RescheduleScope.THIS_AND_FUTURE,
                    onSelectedChange = { scope = RescheduleScope.THIS_AND_FUTURE },
                )
            }
        }
        DatePicker(state = datePickerState)
    }
}

private fun Long.toPickerDate(): LocalDate =
    Instant
        .ofEpochMilli(this)
        .atZone(ZoneOffset.UTC)
        .toLocalDate()
        .toKotlinLocalDate()

private fun LocalTime.formatted(): String = "%02d:%02d".format(hour, minute)

@Composable
private fun PlanHeader(
    onInbox: (() -> Unit)?,
    onSearchClick: (() -> Unit)?,
) {
    StepwisePageHeader(
        title = stringResource(R.string.plan_title),
        actions =
            listOfNotNull(
                onInbox?.let {
                    StepwiseTopBarAction(
                        Icons.AutoMirrored.Filled.List,
                        stringResource(R.string.plan_open_inbox),
                        it,
                    )
                },
                onSearchClick?.let {
                    StepwiseTopBarAction(
                        Icons.Filled.Search,
                        stringResource(R.string.plan_open_search),
                        it,
                    )
                },
            ),
    )
}
