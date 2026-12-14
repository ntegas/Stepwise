@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.stepwise.feature.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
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
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseAssistChip
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseCheckCircle
import com.stepwise.core.designsystem.component.StepwiseCheckState
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLargeTitleHeader
import com.stepwise.core.designsystem.component.StepwiseLinearProgressIndicator
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.designsystem.theme.StepwiseStatusColors
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.TaskStatus
import com.stepwise.core.model.TodayAgenda
import com.stepwise.core.model.TodayItem
import com.stepwise.domain.usecase.CompletionTarget
import com.stepwise.domain.usecase.toCompletionTarget
import kotlinx.datetime.LocalTime
import com.stepwise.core.designsystem.R as DesignSystemR

/** Matches the icon size `IconButton`'s default content occupies, so the pending swap doesn't shift the row. */
private val PendingIndicatorSize = 24.dp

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
            // FB-D03/DESIGN_HANDOFF.md §4: replaces the former StepwiseTopBar with the
            // redesign's large-title header - Settings keeps its DEV-030/ADR-021 entry point
            // (Today is this app's home screen, the only tab with no other
            // goal/task-management place Settings would fit), and Search moves here as the
            // header's trailing action per the owner-approved nav map (previously reachable
            // only from Goals).
            StepwiseLargeTitleHeader(
                title = stringResource(R.string.today_title),
                leadingAction =
                    StepwiseTopBarAction(
                        icon = Icons.Filled.Settings,
                        contentDescription = stringResource(R.string.today_settings_content_description),
                        onClick = onSettingsClick,
                    ),
                trailingActions =
                    onSearchClick?.let {
                        listOf(
                            StepwiseTopBarAction(
                                icon = Icons.Filled.Search,
                                contentDescription = stringResource(R.string.today_search_content_description),
                                onClick = it,
                            ),
                        )
                    } ?: emptyList(),
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        TodayScreen(
            state = state,
            pendingItemKeys = pendingItemKeys,
            onQuickDone = viewModel::onQuickDone,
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
        agenda.focus?.takeUnless { it.toCompletionTarget() in routineTargets }?.let { focus ->
            item {
                FocusCard(focus, agenda.focusGoalId?.value, onOpenGoal)
            }
            item { Spacer(modifier = Modifier.height(StepwiseSpacing.small)) }
        }
        routineRows?.let { rows -> item { rows() } }
        val standalone = agenda.items.filterNot { it.toCompletionTarget() in routineTargets }
        items(standalone, key = { it.stableKey() }) { todayItem ->
            val isPending = todayItem.stableKey() in pendingItemKeys
            TodayItemRow(
                item = todayItem,
                isPending = isPending,
                onQuickDone = onQuickDone,
                onOpenTask = onOpenTask,
                onOpenActivity = onOpenActivity,
                onOpenHabit = onOpenHabit,
            )
        }
        if (agenda.totalCount > 0) {
            item { DayProgress(agenda) }
        }
        if (agenda.overdue.isNotEmpty()) {
            item {
                val text = stringResource(R.string.today_overdue_header)
                Text(text = text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
            }
            items(agenda.overdue, key = { it.stableKey() }) { todayItem ->
                val isPending = todayItem.stableKey() in pendingItemKeys
                TodayItemRow(
                    item = todayItem,
                    isPending = isPending,
                    onQuickDone = onQuickDone,
                    onOpenTask = onOpenTask,
                    onOpenActivity = onOpenActivity,
                    onOpenHabit = onOpenHabit,
                    onReschedule = onReschedule,
                )
            }
        }
    }
}

@Composable
private fun DayProgress(agenda: TodayAgenda) {
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = StepwiseSpacing.small),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        agenda.items.firstOrNull()?.let { item ->
            Text(
                item.date.toDisplayString(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(end = StepwiseSpacing.small),
            )
        }
        Text(
            text = stringResource(R.string.today_progress, agenda.completedCount, agenda.totalCount),
            style = MaterialTheme.typography.titleMedium,
        )
    }
    StepwiseLinearProgressIndicator(
        progress = agenda.completedCount.toFloat() / agenda.totalCount,
        color = StepwiseStatusColors.success,
        modifier = Modifier.padding(top = StepwiseSpacing.extraSmall, bottom = StepwiseSpacing.medium),
    )
}

@Composable
private fun TodayItemRow(
    item: TodayItem,
    isPending: Boolean,
    onQuickDone: (TodayItem) -> Unit,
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
    StepwiseCard(modifier = Modifier.fillMaxWidth().padding(bottom = StepwiseSpacing.small)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (onReschedule == null) TodayCheck(item, isPending, onQuickDone, open)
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
        text = item.time?.let { "${it.formatted()} — ${item.title}" } ?: item.title,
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
            null -> return
        }
    Text(
        text = stringResource(label),
        style = MaterialTheme.typography.bodySmall,
        color = colors.onSurfaceVariant,
    )
}

@Composable
private fun InboxLink(
    count: Int,
    onInbox: (() -> Unit)?,
    onWeeklyReview: (() -> Unit)?,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
        if (count > 0 && onInbox != null) {
            StepwiseAssistChip(label = stringResource(R.string.today_inbox, count), onClick = onInbox)
        }
        if (onWeeklyReview != null) {
            StepwiseAssistChip(label = stringResource(R.string.today_weekly_review), onClick = onWeeklyReview)
        }
    }
}

@Composable
private fun FocusCard(
    focus: TodayItem,
    goalId: String?,
    onOpenGoal: ((String) -> Unit)?,
) {
    val link = if (goalId != null && onOpenGoal != null) Modifier.clickable { onOpenGoal(goalId) } else Modifier
    Surface(
        modifier = Modifier.fillMaxWidth().then(link),
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(Modifier.padding(StepwiseSpacing.medium)) {
            Text(
                stringResource(R.string.today_focus, focus.title),
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (goalId != null && onOpenGoal != null) {
                Row(
                    modifier = Modifier.padding(top = StepwiseSpacing.small),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.today_linked_goal),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                }
            }
        }
    }
}

@Composable
private fun TodayCheck(
    item: TodayItem,
    isPending: Boolean,
    onQuickDone: (TodayItem) -> Unit,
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
        StepwiseCheckCircle(
            state = state,
            onClick = { onQuickDone(item) },
            enabled = !item.isCompleted,
            contentDescription =
                stringResource(
                    item.checkDescription(),
                ),
        )
    }
}

private fun LocalTime.formatted(): String = "%02d:%02d".format(hour, minute)
