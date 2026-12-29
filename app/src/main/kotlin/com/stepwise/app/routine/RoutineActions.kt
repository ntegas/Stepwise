package com.stepwise.app.routine

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.stepwise.app.R
import com.stepwise.core.common.buildListCopyText
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseDialog
import com.stepwise.core.designsystem.component.rememberClipboardCopy
import com.stepwise.core.designsystem.theme.StepwiseDesign
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.domain.usecase.CompletionTarget
import com.stepwise.domain.usecase.RoutineDay
import com.stepwise.domain.usecase.RoutineShiftPreview
import kotlinx.coroutines.delay

@Composable
internal fun RoutineActions(
    row: RoutineDay,
    canMark: Boolean,
    state: RoutineAgendaState,
    model: RoutineAgendaViewModel,
    links: RoutineRowLinks,
) {
    val id = row.day.compositionId
    val preview = row.shiftPreview.takeIf { canMark }
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    var shiftOpen by rememberSaveable { mutableStateOf(false) }
    var scheduleAction by rememberSaveable { mutableStateOf<RoutineScheduleAction?>(null) }
    val canManage = row.day.date >= model.today()
    val unmarkedDay = row.canRelocate
    var includeToday by rememberSaveable { mutableStateOf(false) }
    val close = { menuOpen = false }
    Box {
        IconButton(onClick = { menuOpen = true }) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = stringResource(R.string.routine_actions, row.day.title),
            )
        }
        DropdownMenu(expanded = menuOpen, onDismissRequest = close) {
            if (canMark && row.children.any { it.status == null }) {
                RoutineActionItem(R.string.routine_bulk_done, close, enabled = !state.busy) {
                    model.completeAll(id, row.day.date)
                }
            }
            if (canMark && state.undo?.first == id) {
                RoutineActionItem(R.string.routine_undo, close, enabled = !state.busy) { model.undoAll(id) }
            }
            RoutineActionItem(R.string.routine_edit, close) { links.edit(id) }
            RoutineCopyTextItem(row, state, close)
            RoutineActionItem(R.string.composition_history_title, close) { links.history(id) }
            RoutineManageMenuItems(canManage, unmarkedDay, !state.busy, close) { scheduleAction = it }
            if (preview != null) {
                RoutineShiftMenu(unmarkedDay, !state.busy, close) { fromToday ->
                    includeToday = fromToday
                    shiftOpen = true
                }
            }
        }
    }
    scheduleAction?.let { action ->
        RoutineScheduleDialog(row, model, action) { scheduleAction = null }
    }
    if (shiftOpen && preview != null) {
        RoutineShiftConfirmation(preview, includeToday, onDismiss = { shiftOpen = false }) {
            shiftOpen = false
            model.shiftRemaining(id, preview, includeToday)
        }
    }
}

@Composable
private fun RoutineManageMenuItems(
    canManage: Boolean,
    unmarkedDay: Boolean,
    enabled: Boolean,
    close: () -> Unit,
    onSchedule: (RoutineScheduleAction) -> Unit,
) {
    if (canManage && unmarkedDay) {
        RoutineActionItem(R.string.routine_move_day, close, enabled) { onSchedule(RoutineScheduleAction.MOVE) }
        RoutineActionItem(R.string.routine_replace_day, close, enabled) { onSchedule(RoutineScheduleAction.REPLACE) }
    }
    if (canManage) {
        RoutineActionItem(R.string.routine_archive, close, enabled) { onSchedule(RoutineScheduleAction.ARCHIVE) }
    }
}

@Composable
private fun RoutineShiftMenu(
    showToday: Boolean,
    enabled: Boolean,
    close: () -> Unit,
    select: (Boolean) -> Unit,
) {
    RoutineActionItem(R.string.routine_shift_remaining, close, enabled) { select(false) }
    if (showToday) RoutineActionItem(R.string.routine_shift_cycle_today, close, enabled) { select(true) }
}

/**
 * This row's own children and date, never "today's" steps or another date's - the exact date
 * this card is already showing (see RoutineRow's own step rendering for the same resolution).
 */
@Composable
private fun RoutineCopyTextItem(
    row: RoutineDay,
    state: RoutineAgendaState,
    close: () -> Unit,
) {
    val copyLabel = stringResource(R.string.routine_copy_text)
    val copy = rememberClipboardCopy(stringResource(R.string.routine_copied))
    RoutineActionItem(R.string.routine_copy_text, close) { copy(copyLabel, routineCopyText(row, state.titles)) }
}

/**
 * [row]'s own title and its own children's titles, in execution order, for [row]'s own date -
 * never "today's" steps or another date's (pure so this can be proven directly, the same
 * discipline as [buildListCopyText] itself).
 */
internal fun routineCopyText(
    row: RoutineDay,
    titles: Map<CompletionTarget, String>,
): String {
    val stepTitles = row.children.mapNotNull { titles[it.child.target] }
    return buildListCopyText(row.day.title, stepTitles)
}

@Composable
private fun RoutineActionItem(
    label: Int,
    close: () -> Unit,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    DropdownMenuItem(
        text = { Text(stringResource(label)) },
        enabled = enabled,
        onClick = {
            close()
            onClick()
        },
    )
}

@Composable
private fun RoutineShiftConfirmation(
    preview: RoutineShiftPreview,
    includeToday: Boolean,
    onDismiss: () -> Unit,
    confirm: () -> Unit,
) {
    StepwiseDialog(
        title = stringResource(R.string.routine_shift_confirm_title),
        text =
            if (includeToday) {
                stringResource(R.string.routine_shift_cycle_today_message)
            } else {
                stringResource(
                    R.string.routine_shift_preview,
                    preview.firstDate.toDisplayString(),
                    preview.shiftedDate.toDisplayString(),
                )
            },
        confirmLabel = stringResource(R.string.routine_shift_confirm),
        onConfirm = confirm,
        onDismiss = onDismiss,
        dismissLabel = stringResource(R.string.routine_shift_cancel),
    )
}

@Composable
internal fun RoutineShiftFeedback(
    result: Boolean,
    onDismiss: () -> Unit,
) {
    Text(
        text = stringResource(if (result) R.string.routine_shift_done else R.string.routine_shift_failed),
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(horizontal = StepwiseDesign.current.gutter, vertical = StepwiseSpacing.small),
    )
    LaunchedEffect(result) {
        delay(SHIFT_RESULT_VISIBLE_MS)
        onDismiss()
    }
}

private const val SHIFT_RESULT_VISIBLE_MS = 4000L

internal val RoutineDay.canRelocate: Boolean
    get() {
        val movable = !day.scheduleAdjusted || day.canMoveAgain
        return movable && children.isNotEmpty() && children.all { it.status == null }
    }
