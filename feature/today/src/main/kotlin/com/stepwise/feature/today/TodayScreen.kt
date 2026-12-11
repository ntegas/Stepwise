@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.CheckCircle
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseEmptyState
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLargeTitleHeader
import com.stepwise.core.designsystem.component.StepwiseLinearProgressIndicator
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing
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
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val pendingItemKeys by viewModel.pendingItemKeys.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val completionFailedMessage = stringResource(R.string.today_completion_failed)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is TodayEvent.CompletionFailed -> snackbarHostState.showSnackbar(completionFailedMessage)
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
            onOpenTask = onOpenTask,
            onOpenActivity = onOpenActivity,
            onOpenHabit = onOpenHabit,
        )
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
                onOpenTask = onOpenTask,
                onOpenActivity = onOpenActivity,
                onOpenHabit = onOpenHabit,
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
    modifier: Modifier = Modifier,
) {
    if (agenda.items.isEmpty() && agenda.overdue.isEmpty() && routineRows == null) {
        StepwiseEmptyState(modifier = modifier, message = stringResource(R.string.today_empty))
        return
    }
    // Order matches /PRODUCT_CANON.md §9's own mockup: Focus, then the day's list, then
    // Progress as a trailing summary - an earlier draft showed Progress before the list it
    // summarizes (DEV-015 review, design reviewer, MEDIUM).
    LazyColumn(modifier = modifier.fillMaxSize().padding(StepwiseSpacing.medium)) {
        agenda.focus?.takeUnless { it.toCompletionTarget() in routineTargets }?.let { focus ->
            item {
                val text = stringResource(R.string.today_focus, focus.title)
                Text(text = text, style = MaterialTheme.typography.titleMedium)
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
            item {
                Text(
                    text = stringResource(R.string.today_progress, agenda.completedCount, agenda.totalCount),
                    modifier = Modifier.padding(top = StepwiseSpacing.small),
                )
                StepwiseLinearProgressIndicator(
                    progress = agenda.completedCount.toFloat() / agenda.totalCount,
                    modifier = Modifier.padding(top = StepwiseSpacing.extraSmall, bottom = StepwiseSpacing.medium),
                )
            }
        }
        if (agenda.overdue.isNotEmpty()) {
            item {
                val text = stringResource(R.string.today_overdue_header)
                Text(text = text, style = MaterialTheme.typography.titleMedium)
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
                )
            }
        }
    }
}

@Composable
private fun TodayItemRow(
    item: TodayItem,
    isPending: Boolean,
    onQuickDone: (TodayItem) -> Unit,
    onOpenTask: ((String) -> Unit)?,
    onOpenActivity: ((String) -> Unit)? = null,
    onOpenHabit: ((String) -> Unit)? = null,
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
            Column(modifier = Modifier.weight(1f, fill = false)) {
                Text(
                    text = item.time?.let { "${it.formatted()} — ${item.title}" } ?: item.title,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = titleClick,
                )
                item.taskStatus?.let { TodayTaskStatus(it) }
            }
            TodayItemTrailingIcon(
                item = item,
                isPending = isPending,
                onQuickDone = onQuickDone,
                open = open,
                onOpenActivity = onOpenActivity,
            )
        }
    }
}

// Split out of TodayItemRow (detekt CyclomaticComplexMethod, 2026-12-11 CI) once the
// Activity play-icon branch pushed that function's complexity past the module's threshold.
@Composable
private fun TodayItemTrailingIcon(
    item: TodayItem,
    isPending: Boolean,
    onQuickDone: (TodayItem) -> Unit,
    open: ((String) -> Unit)?,
    onOpenActivity: ((String) -> Unit)?,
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
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (item.sourceType == ExecutableKind.ACTIVITY && onOpenActivity != null && !item.isCompleted) {
                // Routes to the existing Activity Detail screen's own Timer UI (DEV-026) rather
                // than duplicating timer-start logic inline on this row - same resolution
                // RoutineNavGraph.kt's links.activityDetail already uses (ADR-025 decision 4).
                // Shown alongside, not instead of, Quick Done below - user-flow review
                // (CRITICAL): an earlier draft let this icon replace the checkmark outright,
                // breaking the one-tap "Boxing ✓" promise PRODUCT_CANON.md §9 makes for every
                // ExecutableKind, not just Task.
                IconButton(onClick = { onOpenActivity(item.sourceId) }) {
                    Icon(
                        imageVector = Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.today_open_activity),
                    )
                }
            }
            val icon = if (item.isCompleted) Icons.Filled.CheckCircle else Icons.Outlined.CheckCircle
            val descriptionRes = if (item.isCompleted) R.string.today_item_completed else R.string.today_item_mark_done
            IconButton(onClick = { onQuickDone(item) }, enabled = !item.isCompleted) {
                Icon(imageVector = icon, contentDescription = stringResource(descriptionRes))
            }
        }
    }
}

@Composable
private fun TodayTaskStatus(status: TaskStatus) {
    val label =
        when (status) {
            TaskStatus.DONE -> DesignSystemR.string.action_status_done
            TaskStatus.PARTIAL -> DesignSystemR.string.action_status_partial
            TaskStatus.NOT_DONE -> DesignSystemR.string.action_status_not_done
        }
    Text(text = stringResource(label), style = MaterialTheme.typography.bodySmall)
}

private fun LocalTime.formatted(): String = "%02d:%02d".format(hour, minute)
