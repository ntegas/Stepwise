@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.stepwise.feature.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseCheckCircle
import com.stepwise.core.designsystem.component.StepwiseCheckState
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLinearProgressIndicator
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwisePanelRow
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.designsystem.theme.StepwiseStatusColors
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.TaskStatus
import com.stepwise.core.model.TodayAgenda
import com.stepwise.core.model.TodayItem
import com.stepwise.domain.usecase.CompletionTarget
import com.stepwise.domain.usecase.stableKey
import com.stepwise.domain.usecase.toCompletionTarget
import kotlinx.datetime.LocalTime
import com.stepwise.core.designsystem.R as DesignSystemR

/** Matches the icon size `IconButton`'s default content occupies, so the pending swap doesn't shift the row. */
private val PendingIndicatorSize = StepwiseSpacing.large

@Composable
fun TodayRoute(
    onSettingsClick: () -> Unit,
    viewModel: TodayViewModel = hiltViewModel(),
    routineTargets: Set<CompletionTarget> = emptySet(),
    routineRows: (@Composable () -> Unit)? = null,
    onOpenTask: ((String) -> Unit)? = null,
    onOpenActivity: ((String) -> Unit)? = null,
    onOpenHabit: ((String) -> Unit)? = null,
    onSearchClick: (() -> Unit)? = null,
    onInbox: (() -> Unit)? = null,
    onOpenGoal: ((String) -> Unit)? = null,
    onWeeklyReview: (() -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pendingItemKeys by viewModel.pendingItemKeys.collectAsStateWithLifecycle()
    val rescheduleItem by viewModel.rescheduleItem.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val completionFailedMessage = stringResource(R.string.today_completion_failed)
    val rescheduleFailedMessage = stringResource(R.string.today_reschedule_failed)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is TodayEvent.CompletionFailed -> snackbarHostState.showSnackbar(completionFailedMessage)
                is TodayEvent.RescheduleFailed -> snackbarHostState.showSnackbar(rescheduleFailedMessage)
            }
        }
    }

    Scaffold(
        topBar = {
            TodayHeader(state, viewModel.today(), onSettingsClick, onSearchClick)
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        TodayScreen(
            state = state,
            pendingItemKeys = pendingItemKeys,
            onQuickDone = viewModel::onQuickDone,
            onUncomplete = viewModel::onUncomplete,
            modifier = Modifier.padding(padding),
            routineTargets = routineTargets,
            routineRows = routineRows,
            onInbox = onInbox,
            onOpenGoal = onOpenGoal,
            onOpenTask = onOpenTask,
            onOpenActivity = onOpenActivity,
            onOpenHabit = onOpenHabit,
            onWeeklyReview = onWeeklyReview,
            onReschedule = viewModel::onRescheduleClicked,
        )
    }
    rescheduleItem?.let {
        OverdueDateDialog(it, viewModel.today(), viewModel::onRescheduleDismissed, viewModel::onRescheduleDateSelected)
    }
}

@Composable
fun TodayScreen(
    state: TodayUiState,
    pendingItemKeys: Set<String>,
    onQuickDone: (TodayItem) -> Unit,
    onUncomplete: (TodayItem) -> Unit,
    modifier: Modifier = Modifier,
    routineTargets: Set<CompletionTarget> = emptySet(),
    routineRows: (@Composable () -> Unit)? = null,
    onOpenTask: ((String) -> Unit)? = null,
    onOpenActivity: ((String) -> Unit)? = null,
    onOpenHabit: ((String) -> Unit)? = null,
    onInbox: (() -> Unit)? = null,
    onOpenGoal: ((String) -> Unit)? = null,
    onWeeklyReview: (() -> Unit)? = null,
    onReschedule: ((TodayItem) -> Unit)? = null,
) {
    when (state) {
        is TodayUiState.Loading -> {
            StepwiseLoadingState(modifier = modifier, label = stringResource(R.string.today_loading))
        }
        is TodayUiState.SignedOut -> Unit
        is TodayUiState.Error -> StepwiseErrorState(modifier = modifier, message = state.message)
        is TodayUiState.Content -> {
            TodayAgendaContent(
                modifier = modifier,
                agenda = state.agenda,
                pendingItemKeys = pendingItemKeys,
                onQuickDone = onQuickDone,
                onUncomplete = onUncomplete,
                routineTargets = routineTargets,
                routineRows = routineRows,
                onInbox = onInbox,
                onOpenGoal = onOpenGoal,
                onOpenTask = onOpenTask,
                onOpenActivity = onOpenActivity,
                onOpenHabit = onOpenHabit,
                onWeeklyReview = onWeeklyReview,
                onReschedule = onReschedule,
            )
        }
    }
}

@Composable
private fun TodayAgendaContent(
    agenda: TodayAgenda,
    pendingItemKeys: Set<String>,
    onQuickDone: (TodayItem) -> Unit,
    onUncomplete: (TodayItem) -> Unit,
    routineTargets: Set<CompletionTarget>,
    routineRows: (@Composable () -> Unit)?,
    onOpenTask: ((String) -> Unit)?,
    onOpenActivity: ((String) -> Unit)?,
    onOpenHabit: ((String) -> Unit)?,
    onInbox: (() -> Unit)?,
    onOpenGoal: ((String) -> Unit)?,
    onWeeklyReview: (() -> Unit)?,
    onReschedule: ((TodayItem) -> Unit)?,
    modifier: Modifier = Modifier,
) {
    // Chips and empty content share a scroll container even when the remaining viewport
    // below the header is shorter than one line plus the standard empty-state padding.
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = StepwiseSpacing.medium, vertical = StepwiseSpacing.small),
    ) {
        if (agenda.totalCount > 0) {
            item {
                StepwiseLinearProgressIndicator(
                    progress = agenda.completedCount.toFloat() / agenda.totalCount,
                    color = StepwiseStatusColors.success,
                    modifier = Modifier.padding(bottom = StepwiseSpacing.medium).height(StepwiseSpacing.small),
                )
            }
        }
        agenda.focus?.takeUnless { it.toCompletionTarget() in routineTargets }?.let { focus ->
            item { FocusCard(focus, agenda.focusGoalId?.value, onOpenGoal) }
        }
        item { InboxLink(agenda.inboxCount, onInbox, onWeeklyReview) }
        if (agenda.items.isEmpty() && agenda.overdue.isEmpty() && routineRows == null) {
            item {
                Text(
                    text = stringResource(R.string.today_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = StepwiseSpacing.small),
                )
            }
        }
        val actions = AgendaActions(onQuickDone, onUncomplete, onOpenTask, onOpenActivity, onOpenHabit)
        if (agenda.overdue.isNotEmpty()) {
            item { AgendaLabel(R.string.today_overdue_header) }
            agendaItems(agenda.overdue, pendingItemKeys, actions, onReschedule)
        }
        val standalone = agenda.items.filterNot { it.toCompletionTarget() in routineTargets }
        if (standalone.isNotEmpty() || routineRows != null) item { AgendaLabel(R.string.agenda_today) }
        routineRows?.let { rows -> item { rows() } }
        agendaItems(standalone, pendingItemKeys, actions, null)
    }
}

private class AgendaActions(
    val done: (TodayItem) -> Unit,
    val uncomplete: (TodayItem) -> Unit,
    val task: ((String) -> Unit)?,
    val activity: ((String) -> Unit)?,
    val habit: ((String) -> Unit)?,
)

private fun LazyListScope.agendaItems(
    rows: List<TodayItem>,
    pending: Set<String>,
    actions: AgendaActions,
    move: ((TodayItem) -> Unit)?,
) {
    itemsIndexed(rows, key = { _, row -> row.stableKey() }) { index, row ->
        StepwisePanelRow(first = index == 0, last = index == rows.lastIndex) {
            with(actions) {
                TodayItemRow(row, row.stableKey() in pending, done, uncomplete, task, activity, habit, move)
            }
        }
    }
}

@Composable
private fun TodayItemRow(
    item: TodayItem,
    isPending: Boolean,
    onQuickDone: (TodayItem) -> Unit,
    onUncomplete: (TodayItem) -> Unit,
    onOpenTask: ((String) -> Unit)?,
    onOpenActivity: ((String) -> Unit)? = null,
    onOpenHabit: ((String) -> Unit)? = null,
    onReschedule: ((TodayItem) -> Unit)? = null,
) {
    // Every ExecutableKind gets a tap target now - previously only TASK did, which left
    // Activities/Habits with zero way to reach their own detail screen from Today (confirmed
    // HIGH finding, 2026-12-11 design-alignment review).
    val open =
        when (item.sourceType) {
            ExecutableKind.TASK -> onOpenTask
            ExecutableKind.ACTIVITY -> onOpenActivity
            ExecutableKind.HABIT -> onOpenHabit
        }
    val titleClick = if (open == null) Modifier else Modifier.clickable { open(item.sourceId) }
    Column(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = if (onReschedule == null) StepwiseSpacing.small else StepwiseSpacing.medium)
                .padding(vertical = StepwiseSpacing.small),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onReschedule == null) TodayCheck(item, isPending, onQuickDone, onUncomplete, open)
            Column(modifier = Modifier.weight(1f).then(titleClick)) {
                TodayItemTitle(item)
                if (onReschedule != null) {
                    Text(
                        stringResource(R.string.today_overdue_date, item.date.toDisplayString()),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
            if (item.canStartActivity(isPending) && onOpenActivity != null) {
                IconButton(onClick = { onOpenActivity(item.sourceId) }) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.today_open_activity),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }
        if (onReschedule != null) {
            OverdueActions(item, isPending, open, onQuickDone, onReschedule)
        }
    }
}

@Composable
private fun TodayItemTitle(item: TodayItem) {
    val done = item.checkState() == StepwiseCheckState.DONE
    val colors = MaterialTheme.colorScheme
    Text(
        text = item.title,
        style = MaterialTheme.typography.titleMedium,
        color = if (done) colors.onSurfaceVariant else colors.onSurface,
        textDecoration = if (done) TextDecoration.LineThrough else null,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
    )
    val label =
        when (item.taskStatus) {
            TaskStatus.DONE -> DesignSystemR.string.action_status_done
            TaskStatus.PARTIAL -> DesignSystemR.string.action_status_partial
            TaskStatus.NOT_DONE -> DesignSystemR.string.action_status_not_done
            null -> null
        }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
        item.time?.let {
            Text(
                it.formatted(),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
        if (label != null) {
            Text(stringResource(label), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun TodayCheck(
    item: TodayItem,
    isPending: Boolean,
    onQuickDone: (TodayItem) -> Unit,
    onUncomplete: (TodayItem) -> Unit,
    open: ((String) -> Unit)?,
) {
    if (isPending) {
        CircularProgressIndicator(modifier = Modifier.size(PendingIndicatorSize))
    } else if (item.hasChecklist && !item.isCompleted && open != null) {
        IconButton(onClick = { open(item.sourceId) }) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.List,
                contentDescription = stringResource(R.string.today_open_steps),
            )
        }
    } else {
        val state = item.checkState()
        // Always enabled - a recorded result must stay correctable with one more tap (ERR-004,
        // `ERROR_REGISTER.md`), not lock the circle the way it did before this fix.
        StepwiseCheckCircle(
            state = state,
            onClick = { if (item.isCompleted) onUncomplete(item) else onQuickDone(item) },
            enabled = true,
            contentDescription =
                stringResource(
                    item.checkDescription(),
                ),
        )
    }
}

private fun LocalTime.formatted(): String = "%02d:%02d".format(hour, minute)
