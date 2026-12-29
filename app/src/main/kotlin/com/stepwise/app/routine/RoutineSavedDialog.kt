package com.stepwise.app.routine

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.stepwise.app.R
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseDialog
import kotlinx.datetime.LocalDate

@Composable
internal fun RoutineSavedDialog(
    nextDueDate: LocalDate,
    canOpenCalendar: Boolean,
    onOpenCalendar: () -> Unit,
    onDismiss: () -> Unit,
) {
    val okLabel = stringResource(R.string.routine_saved_ok)
    StepwiseDialog(
        title = stringResource(R.string.routine_saved_title),
        text = stringResource(R.string.routine_saved_next_day, nextDueDate.toDisplayString()),
        confirmLabel = if (canOpenCalendar) stringResource(R.string.routine_saved_open_calendar) else okLabel,
        onConfirm = if (canOpenCalendar) onOpenCalendar else onDismiss,
        onDismiss = onDismiss,
        dismissLabel = okLabel.takeIf { canOpenCalendar },
    )
}
