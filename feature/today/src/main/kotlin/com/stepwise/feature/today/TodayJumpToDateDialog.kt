package com.stepwise.feature.today

import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.stepwise.core.designsystem.component.StepwiseTextButton
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toKotlinLocalDate
import java.time.Instant
import java.time.ZoneOffset

/** Block 1.1's "arbitrary date" picker, opened by tapping the date in [TodayDateNav]. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TodayJumpToDateDialog(
    viewedDate: LocalDate,
    onDismiss: () -> Unit,
    onDateSelected: (LocalDate) -> Unit,
) {
    val picker =
        rememberDatePickerState(
            initialSelectedDateMillis =
                viewedDate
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
        DatePicker(state = picker)
    }
}
