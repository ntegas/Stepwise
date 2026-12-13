package com.stepwise.feature.today
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.stepwise.core.designsystem.component.StepwiseButton
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.TodayItem
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OverdueDateDialog(
    item: TodayItem,
    today: LocalDate,
    onDismiss: () -> Unit,
    onDateSelected: (LocalDate) -> Unit,
) {
    val picker =
        rememberDatePickerState(
            initialSelectedDateMillis =
                today
                    .toJavaLocalDate()
                    .atStartOfDay(ZoneOffset.UTC)
                    .toInstant()
                    .toEpochMilli(),
        )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            StepwiseTextButton(
                text = stringResource(R.string.today_reschedule_save),
                enabled = picker.selectedDateMillis != null,
                onClick = {
                    picker.selectedDateMillis?.let { millis ->
                        val date = Instant.ofEpochMilli(millis).atOffset(ZoneOffset.UTC).toLocalDate()
                        onDateSelected(date.toKotlinLocalDate())
                    }
                },
            )
        },
        dismissButton = {
            StepwiseTextButton(text = stringResource(R.string.today_reschedule_cancel), onClick = onDismiss)
        },
    ) {
        Text(
            text = item.title,
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(horizontal = StepwiseSpacing.medium),
        )
        DatePicker(state = picker)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OverdueActions(
    item: TodayItem,
    pending: Boolean,
    open: ((String) -> Unit)?,
    onQuickDone: (TodayItem) -> Unit,
    onReschedule: (TodayItem) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
        if (item.hasChecklist || item.isCompleted) {
            open?.let {
                StepwiseButton(
                    text =
                        stringResource(
                            if (item.hasChecklist) R.string.today_open_steps else R.string.today_open_action,
                        ),
                    onClick = { it(item.sourceId) },
                    enabled = !pending,
                )
            }
        } else {
            StepwiseButton(
                text = stringResource(R.string.today_overdue_done),
                onClick = { onQuickDone(item) },
                enabled = !pending,
            )
        }
        StepwiseTextButton(
            text = stringResource(R.string.today_reschedule),
            enabled = !pending,
            onClick = { onReschedule(item) },
        )
    }
}
