package com.stepwise.app.calendar

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.app.R
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseButton
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseDialog
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTextField
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.Task

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TaskCalendarRoute(
    onBack: () -> Unit,
    onOpenTask: (String) -> Unit,
    viewModel: TaskCalendarViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val permissions =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            viewModel.refresh()
        }
    LifecycleResumeEffect(viewModel) {
        viewModel.refresh()
        onPauseOrDispose {}
    }
    Scaffold(
        topBar = {
            StepwiseTopBar(
                title = stringResource(R.string.phone_calendar_title),
                navigationAction =
                    StepwiseTopBarAction(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        stringResource(R.string.phone_calendar_back),
                        onBack,
                    ),
            )
        },
    ) { padding ->
        TaskCalendarContent(
            state = state,
            viewModel = viewModel,
            onGrant = { permissions.launch(calendarPermissions) },
            onOpenTask = onOpenTask,
            modifier = Modifier.padding(padding),
        )
    }
}

@Composable
private fun TaskCalendarContent(
    state: CalendarUiState,
    viewModel: TaskCalendarViewModel,
    onGrant: () -> Unit,
    onOpenTask: (String) -> Unit,
    modifier: Modifier,
) {
    if (state.overview == null && state.busy) {
        StepwiseLoadingState(modifier = modifier, label = stringResource(R.string.phone_calendar_loading))
        return
    }
    var pending by remember { mutableStateOf<Task?>(null) }
    val overview = state.overview
    LazyColumn(
        modifier = modifier.padding(horizontal = StepwiseSpacing.medium),
        verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
    ) {
        if (state.failed) {
            item { Text(stringResource(R.string.phone_calendar_error), color = MaterialTheme.colorScheme.error) }
        }
        if (overview == null) {
            item {
                StepwiseTextButton(
                    stringResource(R.string.phone_calendar_refresh),
                    viewModel::refresh,
                    enabled = !state.busy,
                )
            }
        } else if (!overview.hasPermission) {
            item { StepwiseButton(stringResource(R.string.phone_calendar_enable), onGrant, enabled = !state.busy) }
        } else {
            item {
                overview.selected?.let { Text(stringResource(R.string.phone_calendar_connected, it.name)) }
                StepwiseTextButton(
                    stringResource(R.string.phone_calendar_refresh),
                    viewModel::refresh,
                    enabled = !state.busy,
                )
            }
            if (overview.calendars.isEmpty()) item { Text(stringResource(R.string.phone_calendar_empty_calendars)) }
            if (overview.items.isEmpty()) item { Text(stringResource(R.string.phone_calendar_empty_actions)) }
            items(overview.items, key = { it.task.id.value }) { item ->
                CalendarActionCard(
                    item = item,
                    enabled = !state.busy && overview.calendars.isNotEmpty(),
                    onAdd = { pending = item.task },
                    onOpen = { onOpenTask(item.task.id.value) },
                    onResolve = { conflict, usePhone -> viewModel.resolve(item.task.id, conflict, usePhone) },
                )
            }
        }
    }
    val task = pending
    if (task != null && overview != null) {
        CalendarConnectDialog(task, overview, onDismiss = { pending = null }) { calendar, duration ->
            pending = null
            viewModel.connect(task.id, calendar, duration)
        }
    }
}

@Composable
private fun CalendarActionCard(
    item: CalendarItem,
    enabled: Boolean,
    onAdd: () -> Unit,
    onOpen: () -> Unit,
    onResolve: (CalendarStatus.Conflict, Boolean) -> Unit,
) {
    StepwiseCard(modifier = Modifier.fillMaxWidth()) {
        StepwiseTextButton(item.task.title, onOpen, enabled = enabled)
        item.task.date?.let { Text(it.toDisplayString()) }
        when (val status = item.status) {
            CalendarStatus.Available -> {
                val description = stringResource(R.string.phone_calendar_add_action, item.task.title)
                StepwiseTextButton(
                    stringResource(R.string.phone_calendar_add),
                    onAdd,
                    modifier = Modifier.semantics { contentDescription = description },
                    enabled = enabled,
                )
            }
            CalendarStatus.Linked -> Text(stringResource(R.string.phone_calendar_linked))
            CalendarStatus.Paused -> Text(stringResource(R.string.phone_calendar_paused))
            is CalendarStatus.Conflict -> {
                Text(stringResource(R.string.phone_calendar_conflict))
                val local = status.stepwise?.toDisplayString() ?: stringResource(R.string.phone_calendar_no_date)
                StepwiseTextButton(
                    stringResource(R.string.phone_calendar_keep_stepwise, local),
                    { onResolve(status, false) },
                    enabled = enabled,
                )
                StepwiseTextButton(
                    stringResource(R.string.phone_calendar_keep_phone, status.phone.toDisplayString()),
                    { onResolve(status, true) },
                    enabled = enabled,
                )
            }
        }
    }
}

@Composable
private fun CalendarConnectDialog(
    task: Task,
    overview: CalendarOverview,
    onDismiss: () -> Unit,
    onConnect: (PhoneCalendar, Int?) -> Unit,
) {
    var selected by remember { mutableStateOf(overview.selected) }
    var minutes by rememberSaveable { mutableStateOf("") }
    val needsDuration = task.time != null && (task.durationMinutes ?: 0) <= 0
    val duration = minutes.toIntOrNull()?.takeIf { it > 0 }
    StepwiseDialog(
        title = task.title,
        onDismiss = onDismiss,
        confirmLabel = stringResource(R.string.phone_calendar_confirm),
        onConfirm = { selected?.let { onConnect(it, duration) } },
        confirmEnabled = selected != null && (!needsDuration || duration != null),
        dismissLabel = stringResource(R.string.phone_calendar_cancel),
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
                Text(stringResource(R.string.phone_calendar_sharing))
                CalendarDestinationPicker(overview, selected) { selected = it }
                if (needsDuration) {
                    StepwiseTextField(
                        value = minutes,
                        onValueChange = { minutes = it },
                        label = stringResource(R.string.phone_calendar_minutes),
                        keyboardType = KeyboardType.Number,
                    )
                }
            }
        },
    )
}

@Composable
private fun CalendarDestinationPicker(
    overview: CalendarOverview,
    selected: PhoneCalendar?,
    onSelected: (PhoneCalendar) -> Unit,
) {
    if (overview.selected != null && selected != null) {
        Text(stringResource(R.string.phone_calendar_connected, selected.name))
    } else {
        LazyColumn(Modifier.heightIn(max = 180.dp)) {
            items(overview.calendars, key = { it.id }) { calendar ->
                StepwiseTextButton(
                    stringResource(R.string.phone_calendar_destination, calendar.name, calendar.account),
                    { onSelected(calendar) },
                    enabled = calendar != selected,
                )
            }
        }
    }
}
