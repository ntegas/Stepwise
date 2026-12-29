@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
// One screen's whole render pipeline (route -> screen -> content -> row-building helpers), split
// across small single-purpose functions on purpose rather than a few large ones - splitting it
// into a second file would only move the same functions, not reduce how many there are.
@file:Suppress("TooManyFunctions")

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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseCheckCircle
import com.stepwise.core.designsystem.component.StepwiseCheckState
import com.stepwise.core.designsystem.component.StepwiseChecklistMark
import com.stepwise.core.designsystem.component.StepwiseChecklistToggle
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
import com.stepwise.domain.usecase.canCheckInline
import com.stepwise.domain.usecase.stableKey
import com.stepwise.domain.usecase.toCompletionTarget
import kotlinx.datetime.LocalDate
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
    routineProgress: TodayRoutineProgress = TodayRoutineProgress(),
    onOpenTask: ((String) -> Unit)? = null,
    onOpenActivity: ((String) -> Unit)? = null,
    onOpenHabit: ((String) -> Unit)? = null,
    onSearchClick: (() -> Unit)? = null,
    onInbox: (() -> Unit)? = null,
    onOpenGoal: ((String) -> Unit)? = null,
    onWeeklyReview: (() -> Unit)? = null,
) {
    val rawState by viewModel.state.collectAsStateWithLifecycle()
    val pendingItemKeys by viewModel.pendingItemKeys.collectAsStateWithLifecycle()
    val rescheduleItem by viewModel.rescheduleItem.collectAsStateWithLifecycle()
    val isEditingOrder by viewModel.isEditingOrder.collectAsStateWithLifecycle()
    val orderMode by viewModel.orderMode.collectAsStateWithLifecycle()
    val viewedDate by viewModel.viewedDate.collectAsStateWithLifecycle()
    // Routine rows are supplied by RoutineAgendaViewModel keyed to the real device date
    // (model.today()), not to viewedDate — it has no awareness of Today's own date-nav.
    // Rendering them (or their done/total progress) on a browsed, non-today date would let a
    // tap on a routine step mark the WRONG day's composition done. Until Block 1.2/1.3 merges
    // routine steps into the viewedDate-aware agenda pipeline, hide them outright while
    // browsing — the same disclosed-scope treatment already applied to Overdue and manual
    // reorder.
    val showRoutines = viewedDate == viewModel.today
    val effectiveRoutineTargets = if (showRoutines) routineTargets else emptySet()
    val effectiveRoutineRows = if (showRoutines) routineRows else null
    val effectiveRoutineProgress = if (showRoutines) routineProgress else TodayRoutineProgress()
    val state = rawState.withRoutineProgress(effectiveRoutineTargets, effectiveRoutineProgress)
    var showJumpToDate by rememberSaveable { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    TodayEventSnackbar(viewModel, snackbarHostState)
    // Self-heals viewedDate across a midnight rollover that happened while this screen's
    // ViewModel stayed alive backgrounded - see TodayViewModel.onResumed's own KDoc.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResumed() }

    Scaffold(
        topBar = {
            TodayTopBar(
                state = state,
                viewedDate = viewedDate,
                today = viewModel.today,
                onSettingsClick = onSettingsClick,
                onSearchClick = onSearchClick,
                viewModel = viewModel,
                onDateClick = { showJumpToDate = true },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        TodayScreen(
            state = state,
            pendingItemKeys = pendingItemKeys,
            onCycleMark = viewModel::onCycleMark,
            onChecklistMark = viewModel::onChecklistMark,
            today = viewModel.today,
            viewedDate = viewedDate,
            modifier = Modifier.padding(padding),
            routineTargets = effectiveRoutineTargets,
            routineRows = effectiveRoutineRows,
            onInbox = onInbox,
            onOpenGoal = onOpenGoal,
            onOpenTask = onOpenTask,
            onOpenActivity = onOpenActivity,
            onOpenHabit = onOpenHabit,
            onWeeklyReview = onWeeklyReview,
            onReschedule = viewModel::onRescheduleClicked,
            isEditingOrder = isEditingOrder,
            onToggleEditOrder = viewModel::onToggleEditOrder,
            onMoveItemUp = { item, visible -> viewModel.onMoveItem(item, visible, MoveDirection.UP) },
            onMoveItemDown = { item, visible -> viewModel.onMoveItem(item, visible, MoveDirection.DOWN) },
            orderMode = orderMode,
            onOrderModeSelected = viewModel::onOrderModeSelected,
            onDragReordered = viewModel::onDragReordered,
        )
    }
    TodayDialogs(viewModel, rescheduleItem, viewedDate, showJumpToDate) { showJumpToDate = false }
}

@Composable
fun TodayScreen(
    state: TodayUiState,
    pendingItemKeys: Set<String>,
    onCycleMark: (TodayItem) -> Unit,
    onChecklistMark: (TodayItem, String, Boolean) -> Unit,
    today: LocalDate,
    modifier: Modifier = Modifier,
    viewedDate: LocalDate = today,
    routineTargets: Set<CompletionTarget> = emptySet(),
    routineRows: (@Composable () -> Unit)? = null,
    onOpenTask: ((String) -> Unit)? = null,
    onOpenActivity: ((String) -> Unit)? = null,
    onOpenHabit: ((String) -> Unit)? = null,
    onInbox: (() -> Unit)? = null,
    onOpenGoal: ((String) -> Unit)? = null,
    onWeeklyReview: (() -> Unit)? = null,
    onReschedule: ((TodayItem) -> Unit)? = null,
    isEditingOrder: Boolean = false,
    onToggleEditOrder: () -> Unit = {},
    onMoveItemUp: (TodayItem, List<TodayItem>) -> Unit = { _, _ -> },
    onMoveItemDown: (TodayItem, List<TodayItem>) -> Unit = { _, _ -> },
    orderMode: TodayOrderMode = TodayOrderMode.MANUAL,
    onOrderModeSelected: (TodayOrderMode) -> Unit = {},
    onDragReordered: (List<TodayItem>) -> Unit = {},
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
                onCycleMark = onCycleMark,
                onChecklistMark = onChecklistMark,
                today = today,
                viewedDate = viewedDate,
                routineTargets = routineTargets,
                routineRows = routineRows,
                onInbox = onInbox,
                onOpenGoal = onOpenGoal,
                onOpenTask = onOpenTask,
                onOpenActivity = onOpenActivity,
                onOpenHabit = onOpenHabit,
                onWeeklyReview = onWeeklyReview,
                onReschedule = onReschedule,
                isEditingOrder = isEditingOrder,
                onToggleEditOrder = onToggleEditOrder,
                onMoveItemUp = onMoveItemUp,
                onMoveItemDown = onMoveItemDown,
                orderMode = orderMode,
                onOrderModeSelected = onOrderModeSelected,
                onDragReordered = onDragReordered,
            )
        }
    }
}

@Composable
private fun TodayAgendaContent(
    agenda: TodayAgenda,
    pendingItemKeys: Set<String>,
    onCycleMark: (TodayItem) -> Unit,
    onChecklistMark: (TodayItem, String, Boolean) -> Unit,
    today: LocalDate,
    viewedDate: LocalDate,
    routineTargets: Set<CompletionTarget>,
    routineRows: (@Composable () -> Unit)?,
    onOpenTask: ((String) -> Unit)?,
    onOpenActivity: ((String) -> Unit)?,
    onOpenHabit: ((String) -> Unit)?,
    onInbox: (() -> Unit)?,
    onOpenGoal: ((String) -> Unit)?,
    onWeeklyReview: (() -> Unit)?,
    onReschedule: ((TodayItem) -> Unit)?,
    isEditingOrder: Boolean,
    onToggleEditOrder: () -> Unit,
    onMoveItemUp: (TodayItem, List<TodayItem>) -> Unit,
    onMoveItemDown: (TodayItem, List<TodayItem>) -> Unit,
    orderMode: TodayOrderMode,
    onOrderModeSelected: (TodayOrderMode) -> Unit,
    onDragReordered: (List<TodayItem>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val standalone = agenda.items.filterNot { it.toCompletionTarget() in routineTargets }
    val lazyListState = rememberLazyListState()
    // Manual reorder (drag included) is real-today-only - TodayOrderStore is single-slot-per-
    // owner, not per-date (see TodayViewModel's _viewedDate KDoc), so a drag gesture fired while
    // browsing another day must never be allowed to persist under that one slot's key. Forcing
    // BY_TIME here (rather than threading a separate "can drag" flag into rememberDragReorder)
    // reuses the existing takeIf { orderMode == MANUAL } gate that already disables the drag
    // controller outright for BY_TIME.
    val effectiveOrderMode = if (viewedDate == today) orderMode else TodayOrderMode.BY_TIME
    val dragReorder = rememberDragReorder(standalone, effectiveOrderMode, onDragReordered, lazyListState)
    val displayedStandalone = dragReorder.displayedItems

    // Chips and empty content share a scroll container even when the remaining viewport
    // below the header is shorter than one line plus the standard empty-state padding.
    LazyColumn(
        state = lazyListState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = StepwiseSpacing.medium, vertical = StepwiseSpacing.small),
    ) {
        progressIndicator(agenda)
        agenda.focus?.takeUnless { it.toCompletionTarget() in routineTargets }?.let { focus ->
            item { FocusCard(focus, agenda.focusGoalId?.value, onOpenGoal) }
        }
        item { InboxLink(agenda.inboxCount, onInbox, onWeeklyReview) }
        emptyAgendaState(agenda, routineRows, viewedDate == today)
        val actions = AgendaActions(onCycleMark, onChecklistMark, today, onOpenTask, onOpenActivity, onOpenHabit)
        if (agenda.overdue.isNotEmpty()) {
            item { AgendaLabel(R.string.today_overdue_header) }
            agendaItems(agenda.overdue, pendingItemKeys, actions, onReschedule)
        }
        if (standalone.isNotEmpty() || routineRows != null) {
            item {
                AgendaTodayLabel(
                    isToday = viewedDate == today,
                    canReorder = standalone.size > 1 && viewedDate == today,
                    isEditingOrder = isEditingOrder,
                    onToggleEditOrder = onToggleEditOrder,
                    orderMode = effectiveOrderMode,
                    onOrderModeSelected = onOrderModeSelected,
                )
            }
        }
        routineRows?.let { rows -> item { rows() } }
        val reorder =
            ReorderActions(
                onMoveUp = { onMoveItemUp(it, displayedStandalone) },
                onMoveDown = { onMoveItemDown(it, displayedStandalone) },
            ).takeIf { isEditingOrder && effectiveOrderMode == TodayOrderMode.MANUAL && displayedStandalone.size > 1 }
        val controls = ManualOrderControls(reorder, dragReorder.controller)
        agendaItems(displayedStandalone, pendingItemKeys, actions, null, controls)
    }
}

/**
 * The standalone-list-only extras a row can get: Up/Down buttons and/or the drag handle - both
 * optional, both absent for Overdue rows.
 */
private class ManualOrderControls(
    val reorder: ReorderActions?,
    val drag: DragController?,
)

private class AgendaActions(
    val done: (TodayItem) -> Unit,
    val markStep: (TodayItem, String, Boolean) -> Unit,
    val today: LocalDate,
    val task: ((String) -> Unit)?,
    val activity: ((String) -> Unit)?,
    val habit: ((String) -> Unit)?,
)

/** The two manual-order actions a row in "Edit order" mode exposes (ERR-007, `ERROR_REGISTER.md`). */
private class ReorderActions(
    val onMoveUp: (TodayItem) -> Unit,
    val onMoveDown: (TodayItem) -> Unit,
)

/** [ReorderActions] plus whether this particular row sits at either end of the visible list. */
private class RowReorder(
    val actions: ReorderActions,
    val canMoveUp: Boolean,
    val canMoveDown: Boolean,
)

private fun LazyListScope.progressIndicator(agenda: TodayAgenda) {
    if (agenda.totalCount == 0) return
    item {
        StepwiseLinearProgressIndicator(
            progress = agenda.completedCount.toFloat() / agenda.totalCount,
            color = StepwiseStatusColors.success,
            modifier = Modifier.padding(bottom = StepwiseSpacing.medium).height(StepwiseSpacing.small),
        )
    }
}

private fun LazyListScope.emptyAgendaState(
    agenda: TodayAgenda,
    routineRows: (@Composable () -> Unit)?,
    isToday: Boolean,
) {
    if (agenda.items.isNotEmpty() || agenda.overdue.isNotEmpty() || routineRows != null) return
    item {
        val emptyLabel = if (isToday) R.string.today_empty else R.string.today_empty_other_day
        Text(
            text = stringResource(emptyLabel),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = StepwiseSpacing.small),
        )
    }
}

private fun LazyListScope.agendaItems(
    rows: List<TodayItem>,
    pending: Set<String>,
    actions: AgendaActions,
    move: ((TodayItem) -> Unit)?,
    controls: ManualOrderControls? = null,
) {
    val drag = controls?.drag
    itemsIndexed(rows, key = { _, row -> row.stableKey() }) { index, row ->
        val rowReorder =
            controls?.reorder?.let { RowReorder(it, canMoveUp = index > 0, canMoveDown = index < rows.lastIndex) }
        val rowModifier =
            Modifier
                .let { base ->
                    if (drag == null) {
                        base
                    } else {
                        base.onSizeChanged { drag.dragState.rowHeights[row.stableKey()] = it.height }
                    }
                }.let { base ->
                    if (drag != null && drag.dragState.draggedKey == row.stableKey()) {
                        base.graphicsLayer { translationY = drag.dragState.offsetY }
                    } else {
                        base
                    }
                }
        StepwisePanelRow(first = index == 0, last = index == rows.lastIndex, modifier = rowModifier) {
            val dragHandle: (@Composable () -> Unit)? = drag?.let { controller -> { DragHandleGlyph(row, controller) } }
            TodayItemRow(row, row.stableKey() in pending, actions, move, rowReorder, dragHandle)
        }
    }
}

@Composable
private fun TodayItemRow(
    item: TodayItem,
    isPending: Boolean,
    actions: AgendaActions,
    onReschedule: ((TodayItem) -> Unit)? = null,
    reorder: RowReorder? = null,
    dragHandle: (@Composable () -> Unit)? = null,
) {
    // Every ExecutableKind gets a tap target now - previously only TASK did, which left
    // Activities/Habits with zero way to reach their own detail screen from Today (confirmed
    // HIGH finding, 2026-12-11 design-alignment review).
    val open =
        when (item.sourceType) {
            ExecutableKind.TASK -> actions.task
            ExecutableKind.ACTIVITY -> actions.activity
            ExecutableKind.HABIT -> actions.habit
        }
    val titleClick = if (open == null) Modifier else Modifier.clickable { open(item.sourceId) }
    var expanded by rememberSaveable(item.stableKey()) { mutableStateOf(false) }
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
            if (item.hasChecklist) {
                StepwiseChecklistToggle(item.title, expanded) { expanded = !expanded }
            } else if (onReschedule == null) {
                TodayCheck(item, isPending, actions.done)
            }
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
            if (item.canStartActivity(isPending) && actions.activity != null) {
                IconButton(onClick = { actions.activity.invoke(item.sourceId) }) {
                    Icon(
                        Icons.Filled.PlayArrow,
                        contentDescription = stringResource(R.string.today_open_activity),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            reorder?.let { ReorderButtons(item, it) }
            dragHandle?.invoke()
        }
        if (expanded) TodayChecklist(item, isPending, actions)
        if (onReschedule != null) {
            OverdueActions(item, isPending, open, actions.done, onReschedule)
        }
    }
}

@Composable
private fun ReorderButtons(
    item: TodayItem,
    reorder: RowReorder,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall)) {
        IconButton(onClick = { reorder.actions.onMoveUp(item) }, enabled = reorder.canMoveUp) {
            Icon(Icons.Filled.KeyboardArrowUp, contentDescription = stringResource(R.string.today_reorder_move_up))
        }
        IconButton(onClick = { reorder.actions.onMoveDown(item) }, enabled = reorder.canMoveDown) {
            Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(R.string.today_reorder_move_down))
        }
    }
}

@Composable
private fun TodayChecklist(
    item: TodayItem,
    isPending: Boolean,
    actions: AgendaActions,
) {
    val enabled = !isPending && item.canCheckInline(actions.today)
    for (step in item.checklistSteps) {
        key(step.id) {
            StepwiseChecklistMark(step.title, step.checked, enabled) { actions.markStep(item, step.id, it) }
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
        when (item.markStatus) {
            TaskStatus.DONE -> DesignSystemR.string.action_status_done
            TaskStatus.PARTIAL -> DesignSystemR.string.action_status_partial
            TaskStatus.NOT_DONE -> DesignSystemR.string.action_status_not_done
        }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
        item.time?.let {
            Text(
                it.formatted(),
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
        if (item.taskStatus != null || item.isCompleted) {
            Text(stringResource(label), style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun TodayCheck(
    item: TodayItem,
    isPending: Boolean,
    onCycleMark: (TodayItem) -> Unit,
) {
    if (isPending) {
        CircularProgressIndicator(modifier = Modifier.size(PendingIndicatorSize))
    } else {
        val state = item.checkState()
        // Always enabled - a recorded result must stay correctable with one more tap (ERR-004,
        // `ERROR_REGISTER.md`), not lock the circle the way it did before this fix.
        StepwiseCheckCircle(
            state = state,
            onClick = { onCycleMark(item) },
            enabled = true,
            contentDescription =
                stringResource(
                    item.checkDescription(),
                ),
        )
    }
}

private fun LocalTime.formatted(): String = "%02d:%02d".format(hour, minute)
