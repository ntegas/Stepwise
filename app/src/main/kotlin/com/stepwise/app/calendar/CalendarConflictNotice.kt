package com.stepwise.app.calendar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.stepwise.app.R
import com.stepwise.core.designsystem.component.StepwiseDialog
import com.stepwise.core.model.TaskId

@Composable
internal fun CalendarConflictNotice(
    conflicts: Set<TaskId>,
    onTab: Boolean,
    onOpenCalendar: () -> Unit,
) {
    var dismissed by remember(conflicts) { mutableStateOf(false) }
    if (conflicts.isEmpty() || !onTab || dismissed) return
    StepwiseDialog(
        title = stringResource(R.string.phone_calendar_conflict),
        text = stringResource(R.string.phone_calendar_conflict_explanation),
        confirmLabel = stringResource(R.string.phone_calendar_title),
        onConfirm = onOpenCalendar,
        dismissLabel = stringResource(R.string.phone_calendar_later),
        onDismiss = { dismissed = true },
    )
}
