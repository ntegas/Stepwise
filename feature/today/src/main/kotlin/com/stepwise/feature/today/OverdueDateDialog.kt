package com.stepwise.feature.today
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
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

@Composable
internal fun OverdueActions(
    item: TodayItem,
    pending: Boolean,
    open: ((String) -> Unit)?,
    onQuickDone: (TodayItem) -> Unit,
    onReschedule: (TodayItem) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
        if (item.hasChecklist || item.isCompleted) {
            open?.let {
                OverdueButton(
                    modifier = Modifier.weight(1f),
                    text =
                        stringResource(
                            if (item.hasChecklist) R.string.today_open_steps else R.string.today_open_action,
                        ),
                    onClick = { it(item.sourceId) },
                    enabled = !pending,
                )
            }
        } else {
            OverdueButton(
                modifier = Modifier.weight(1f),
                text = stringResource(R.string.today_overdue_done),
                onClick = { onQuickDone(item) },
                enabled = !pending,
            )
        }
        OverdueButton(
            modifier = Modifier.weight(1f),
            text = stringResource(R.string.today_reschedule),
            enabled = !pending,
            onClick = { onReschedule(item) },
        )
    }
}

@Composable
private fun OverdueButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    Surface(
        modifier = modifier,
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.background,
        contentColor = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
    ) {
        Box(
            modifier = Modifier.heightIn(min = StepwiseSpacing.extraExtraLarge).padding(StepwiseSpacing.small),
            contentAlignment = Alignment.Center,
        ) {
            Text(text, style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center)
        }
    }
}
