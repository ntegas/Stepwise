@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.plan

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.PlanAgenda
import com.stepwise.core.model.PlanDay
import com.stepwise.core.model.TaskStatus
import com.stepwise.core.model.TodayItem
import com.stepwise.domain.usecase.CompletionTarget
import com.stepwise.domain.usecase.toCompletionTarget
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.toJavaLocalDate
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
    routineRows: @Composable (LocalDate) -> Unit = {},
    onInbox: (() -> Unit)? = null,
    onOpenTask: ((String) -> Unit)? = null,
    onLists: (() -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val rescheduleFailedMessage = stringResource(R.string.plan_action_error)
    val visible = (state as? PlanUiState.Content)?.agenda?.days
    LaunchedEffect(visible?.map { it.date }) {
        onVisibleDates(visible?.mapTo(mutableSetOf()) { it.date }.orEmpty())
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is PlanEvent.RescheduleFailed -> snackbarHostState.showSnackbar(rescheduleFailedMessage)
            }
        }
    }

    Scaffold(
        topBar = {
            StepwiseTopBar(
                title = stringResource(R.string.plan_title),
                navigationAction =
                    onLists?.let {
                        StepwiseTopBarAction(
                            Icons.Filled.Menu,
                            stringResource(R.string.plan_open_lists),
                            it,
                        )
                    },
                action =
                    onInbox?.let {
                        StepwiseTopBarAction(
                            Icons.AutoMirrored.Filled.List,
                            stringResource(R.string.plan_open_inbox),
                            it,
                        )
                    },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        PlanScreen(
            state = state,
            modifier = Modifier.padding(padding),
            onPreviousWeek = viewModel::onPreviousWeek,
            onOpenDay = viewModel::onOpenDay,
            onNextWeek = viewModel::onNextWeek,
            onJumpToToday = viewModel::onJumpToToday,
            onRescheduleClicked = viewModel::onRescheduleClicked,
            onRescheduleDialogDismissed = viewModel::onRescheduleDialogDismissed,
            onRescheduleDateSelected = viewModel::onRescheduleDateSelected,
            routineTargets = routineTargets,
            routineDates = routineDates,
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
    onRescheduleClicked: (TodayItem) -> Unit,
    onRescheduleDialogDismissed: () -> Unit,
    onRescheduleDateSelected: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    routineTargets: Map<LocalDate, Set<CompletionTarget>> = emptyMap(),
    routineDates: Set<LocalDate> = emptySet(),
    routineRows: @Composable (LocalDate) -> Unit = {},
    onOpenTask: ((String) -> Unit)? = null,
    onOpenDay: (LocalDate) -> Unit = {},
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
                onOpenDay = onOpenDay,
                onNextWeek = onNextWeek,
                onJumpToToday = onJumpToToday,
                onRescheduleClicked = onRescheduleClicked,
                onRescheduleDialogDismissed = onRescheduleDialogDismissed,
                onRescheduleDateSelected = onRescheduleDateSelected,
                routineTargets = routineTargets,
                routineDates = routineDates,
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
    onRescheduleClicked: (TodayItem) -> Unit,
    onRescheduleDialogDismissed: () -> Unit,
    onRescheduleDateSelected: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    routineTargets: Map<LocalDate, Set<CompletionTarget>>,
    routineDates: Set<LocalDate>,
    routineRows: @Composable (LocalDate) -> Unit,
    onOpenTask: ((String) -> Unit)?,
    onOpenDay: (LocalDate) -> Unit,
) {
    var month by rememberSaveable { mutableStateOf(false) }
    val start = state.today.takeIf { it in state.agenda.range } ?: state.agenda.range.start
    val picker = if (month) rememberDatePickerState(initialSelectedDateMillis = start.toPickerMillis()) else null
    val selectedDay = picker?.selectedDateMillis?.toPickerDate()
    LaunchedEffect(selectedDay) { selectedDay?.let(onOpenDay) }
    val days = if (month) state.agenda.days.filter { it.date == selectedDay } else state.agenda.days
    Column(modifier = modifier.fillMaxSize()) {
        if (month) {
            StepwiseTextButton(text = stringResource(R.string.plan_week), onClick = { month = false })
        } else {
            WeekHeader(
                agenda = state.agenda,
                onOpenMonth = { month = true },
                onPreviousWeek = onPreviousWeek,
                onNextWeek = onNextWeek,
                onJumpToToday = onJumpToToday,
            )
        }
        LazyColumn(modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = StepwiseSpacing.medium)) {
            if (picker != null) {
                item(
                    key = "calendar",
                ) { DatePicker(state = picker, title = null, headline = null, showModeToggle = false) }
            }
            items(days, key = { it.date.toString() }) { day ->
                PlanDayRow(
                    day = day,
                    today = state.today,
                    onRescheduleClicked = onRescheduleClicked,
                    routineTargets = routineTargets[day.date].orEmpty(),
                    hasRoutines = day.date in routineDates,
                    routineRows = routineRows,
                    onOpenTask = onOpenTask,
                )
            }
        }
    }
    val target = state.rescheduleTarget
    if (target != null) {
        RescheduleDialog(
            title = target.title,
            isRecurring = target.isRecurring,
            onDismiss = onRescheduleDialogDismissed,
            onDateSelected = onRescheduleDateSelected,
        )
    }
}

@Composable
private fun WeekHeader(
    agenda: PlanAgenda,
    onOpenMonth: () -> Unit,
    onPreviousWeek: () -> Unit,
    onNextWeek: () -> Unit,
    onJumpToToday: () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(StepwiseSpacing.medium),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = "${agenda.range.start.toDisplayString()} – ${agenda.range.endInclusive.toDisplayString()}",
            style = MaterialTheme.typography.titleMedium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onPreviousWeek) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.plan_previous_week_content_description),
                )
            }
            StepwiseTextButton(text = stringResource(R.string.plan_month), onClick = onOpenMonth)
            StepwiseTextButton(text = stringResource(R.string.plan_jump_to_today), onClick = onJumpToToday)
            IconButton(onClick = onNextWeek) {
                Icon(
                    imageVector = Icons.Filled.KeyboardArrowRight,
                    contentDescription = stringResource(R.string.plan_next_week_content_description),
                )
            }
        }
    }
}

@Composable
private fun PlanDayRow(
    day: PlanDay,
    today: LocalDate,
    onRescheduleClicked: (TodayItem) -> Unit,
    routineTargets: Set<CompletionTarget>,
    hasRoutines: Boolean,
    routineRows: @Composable (LocalDate) -> Unit,
    onOpenTask: ((String) -> Unit)?,
) {
    val isToday = day.date == today
    val dayLabel = day.date.toDisplayString()
    Text(
        text = if (isToday) stringResource(R.string.plan_day_today, dayLabel) else dayLabel,
        style = MaterialTheme.typography.labelLarge,
        color = if (isToday) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(top = StepwiseSpacing.small),
    )
    if (hasRoutines) routineRows(day.date)
    val standalone = day.items.filterNot { it.toCompletionTarget() in routineTargets }
    if (standalone.isEmpty() && !hasRoutines) {
        Text(
            text = stringResource(R.string.plan_day_empty),
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(bottom = StepwiseSpacing.small),
        )
    } else {
        standalone.forEach { item -> PlanItemRow(item, onRescheduleClicked, onOpenTask) }
    }
}

@Composable
private fun PlanItemRow(
    item: TodayItem,
    onRescheduleClicked: (TodayItem) -> Unit,
    onOpenTask: ((String) -> Unit)?,
) {
    val open = onOpenTask?.takeIf { item.sourceType == ExecutableKind.TASK }
    val titleClick = if (open == null) Modifier else Modifier.clickable { open(item.sourceId) }
    StepwiseCard(modifier = Modifier.fillMaxWidth().padding(bottom = StepwiseSpacing.small)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    text = item.time?.let { "${it.formatted()} — ${item.title}" } ?: item.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = titleClick,
                )
                val statusLabel =
                    when (item.taskStatus) {
                        TaskStatus.DONE -> DesignSystemR.string.action_status_done
                        TaskStatus.PARTIAL -> DesignSystemR.string.action_status_partial
                        TaskStatus.NOT_DONE -> DesignSystemR.string.action_status_not_done
                        null -> null
                    }
                if (statusLabel != null) {
                    Text(text = stringResource(statusLabel), style = MaterialTheme.typography.bodySmall)
                }
            }
            if (item.isCompleted && !item.hasChecklist) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = stringResource(R.string.plan_item_completed),
                    tint = MaterialTheme.colorScheme.primary,
                )
            } else {
                IconButton(onClick = { onRescheduleClicked(item) }) {
                    Icon(
                        imageVector = Icons.Filled.DateRange,
                        contentDescription = stringResource(R.string.plan_reschedule_content_description),
                    )
                }
            }
        }
    }
}

@Composable
private fun RescheduleDialog(
    title: String,
    isRecurring: Boolean,
    onDismiss: () -> Unit,
    onDateSelected: (LocalDate) -> Unit,
) {
    val datePickerState = rememberDatePickerState()
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            StepwiseTextButton(
                text = stringResource(R.string.plan_reschedule_confirm),
                enabled = datePickerState.selectedDateMillis != null,
                onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->
                        val localDate = millis.toPickerDate()
                        onDateSelected(localDate)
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
        DatePicker(state = datePickerState)
    }
}

private fun LocalDate.toPickerMillis(): Long = toJavaLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

private fun Long.toPickerDate(): LocalDate =
    Instant
        .ofEpochMilli(this)
        .atZone(ZoneOffset.UTC)
        .toLocalDate()
        .toKotlinLocalDate()

private fun LocalTime.formatted(): String = "%02d:%02d".format(hour, minute)
