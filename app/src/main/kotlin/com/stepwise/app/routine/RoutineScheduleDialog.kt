package com.stepwise.app.routine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.stepwise.app.R
import com.stepwise.core.common.plusDays
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseDatePickerField
import com.stepwise.core.designsystem.component.StepwiseDialog
import com.stepwise.core.designsystem.component.StepwiseFilterChip
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.domain.usecase.RoutineDay
import com.stepwise.domain.usecase.RoutineDayRelocation
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

@Composable
internal fun RoutineScheduleDialog(
    day: RoutineDay,
    model: RoutineAgendaViewModel,
    action: RoutineScheduleAction,
    dismiss: () -> Unit,
) {
    val cancel = stringResource(R.string.routine_shift_cancel)
    if (action == RoutineScheduleAction.ARCHIVE) {
        StepwiseDialog(
            title = stringResource(R.string.routine_archive),
            text = stringResource(R.string.routine_archive_message, day.day.title),
            confirmLabel = stringResource(R.string.routine_archive_confirm),
            dismissLabel = cancel,
            onDismiss = dismiss,
            onConfirm = {
                model.archive(day.day.compositionId)
                dismiss()
            },
        )
    } else {
        MoveRoutineDialog(day, model, action == RoutineScheduleAction.REPLACE, dismiss)
    }
}

@Composable
private fun MoveRoutineDialog(
    row: RoutineDay,
    model: RoutineAgendaViewModel,
    replace: Boolean,
    dismiss: () -> Unit,
) {
    val day = row.day
    val today = model.today()
    val tomorrow = maxOf(day.date, today).plusDays(1).toString()
    var targetDateText by rememberSaveable { mutableStateOf(tomorrow) }
    var replacementDateText by rememberSaveable { mutableStateOf(tomorrow) }
    var replacementId by rememberSaveable { mutableStateOf<String?>(null) }
    var candidates by remember { mutableStateOf(emptyList<RoutineDay>()) }
    var submitting by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val source = day.date
    val target = parseDate(targetDateText)?.takeIf { it >= today && it != source }
    val replacementDate = parseDate(replacementDateText)?.takeIf { it >= today && it != source }
    val replacement = candidates.firstOrNull { it.day.compositionId == replacementId && it.day.date == replacementDate }
    LaunchedEffect(replace, replacementDate) {
        candidates = if (replace && replacementDate != null) model.replacementOptions(replacementDate) else emptyList()
    }
    val title = if (replace) R.string.routine_replace_day else R.string.routine_move_day
    StepwiseDialog(
        title = stringResource(title),
        confirmLabel = stringResource(R.string.routine_save),
        dismissLabel = stringResource(R.string.routine_shift_cancel),
        confirmEnabled = target != null && (!replace || replacement != null) && !submitting,
        dismissEnabled = !submitting,
        onDismiss = { if (!submitting) dismiss() },
        onConfirm = {
            val destination = checkNotNull(target)
            val displaced = RoutineDayRelocation(day.compositionId, source, destination)
            val incoming = replacement?.day?.let { RoutineDayRelocation(it.compositionId, it.date, source) }
            submitting = true
            failed = false
            scope.launch {
                val moved = model.move(listOfNotNull(displaced, incoming))
                submitting = false
                failed = !moved
                if (moved) dismiss()
            }
        },
        content = {
            MoveRoutineFields(
                day = row,
                replace = replace,
                replacementDate = replacementDateText,
                setReplacementDate = {
                    replacementId = null
                    replacementDateText = it
                },
                candidates = candidates,
                selected = replacementId,
                select = { replacementId = it },
                target = targetDateText,
                setTarget = { targetDateText = it },
                failed = failed,
            )
        },
    )
}

@Composable
private fun MoveRoutineFields(
    day: RoutineDay,
    replace: Boolean,
    replacementDate: String,
    setReplacementDate: (String) -> Unit,
    candidates: List<RoutineDay>,
    selected: String?,
    select: (String) -> Unit,
    target: String,
    setTarget: (String) -> Unit,
    failed: Boolean,
) {
    Column(
        Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
    ) {
        Text(stringResource(R.string.routine_schedule_source, day.day.title, day.day.date.toDisplayString()))
        if (replace) {
            ScheduleDateField(R.string.routine_replacement_source_date, replacementDate, setReplacementDate)
            ReplacementOptions(candidates, selected, select)
        }
        ScheduleDateField(R.string.routine_displaced_target_date, target, setTarget)
        if (failed) Text(stringResource(R.string.routine_schedule_conflict), color = MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun ScheduleDateField(
    label: Int,
    value: String,
    onValueChange: (String) -> Unit,
) {
    val text = stringResource(label)
    StepwiseDatePickerField(
        value,
        onValueChange,
        text,
        stringResource(R.string.routine_date_confirm),
        stringResource(R.string.routine_shift_cancel),
        text,
    )
}

@Composable
private fun ReplacementOptions(
    options: List<RoutineDay>,
    selected: String?,
    select: (String) -> Unit,
) {
    if (options.isEmpty()) Text(stringResource(R.string.routine_no_replacement))
    for (option in options) {
        val id = option.day.compositionId
        StepwiseFilterChip(
            label = option.day.title,
            selected = id == selected,
            onSelectedChange = { select(id) },
        )
    }
}

private fun parseDate(text: String): LocalDate? = runCatching { LocalDate.parse(text.trim()) }.getOrNull()
