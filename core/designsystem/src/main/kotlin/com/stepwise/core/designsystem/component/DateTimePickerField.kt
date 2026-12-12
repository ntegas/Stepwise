@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.window.Dialog
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/**
 * A text field with a calendar-icon affordance that opens a native date picker, writing back a
 * plain `yyyy-MM-dd` string (`java.time.LocalDate.toString()`'s own format, the convention every
 * caller's own date field already parses). Free-text input stays the fallback (so an
 * already-valid value pasted in or loaded from Edit mode still works) - the DEV-016 user-flow fix
 * GoalFormScreen's own (now-removed) private `DeadlineField` first established, extracted here
 * once TaskFormScreen needed the identical PROJECT_STATE.md-disclosed gap closed
 * (DEVELOPMENT_PROTOCOL.md rule 20 - extract once a second consumer needs it).
 */
@Composable
@Suppress("LongParameterList") // Caller-supplied text only (rule 25) - one param per label/button/description.
fun StepwiseDatePickerField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    confirmLabel: String,
    cancelLabel: String,
    pickerContentDescription: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    supportingText: String? = null,
) {
    var pickerVisible by remember { mutableStateOf(false) }
    PickerFieldRow(
        value = value,
        onValueChange = onValueChange,
        label = label,
        isError = isError,
        supportingText = supportingText,
        icon = Icons.Filled.DateRange,
        pickerContentDescription = pickerContentDescription,
        onIconClick = { pickerVisible = true },
        modifier = modifier,
    )
    if (pickerVisible) {
        // Seeded from the field's current value (mirrors StepwiseTimePickerField below) - without
        // this the dialog always opened on today's month with nothing selected, even when editing
        // an existing date (design review finding, HIGH).
        val initialMillis =
            runCatching {
                val startOfDay = LocalDate.parse(value.trim()).atStartOfDay(ZoneOffset.UTC)
                startOfDay.toInstant().toEpochMilli()
            }.getOrNull()
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { pickerVisible = false },
            confirmButton = {
                StepwiseTextButton(
                    text = confirmLabel,
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val localDate = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                            onValueChange(localDate.toString())
                        }
                        pickerVisible = false
                    },
                )
            },
            dismissButton = {
                StepwiseTextButton(text = cancelLabel, onClick = { pickerVisible = false })
            },
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

/**
 * Same shape as [StepwiseDatePickerField], for a plain `HH:mm` time field (`LocalTime.toString()`'s
 * own format when seconds are zero, matching every caller's own `LocalTime.parse` convention).
 * Material3 ships `DatePickerDialog` but no `TimePickerDialog` counterpart, so this wraps
 * `TimePicker` in a plain `Dialog` with the same confirm/dismiss row shape.
 */
@Composable
@Suppress("LongParameterList") // Same shape/reason as StepwiseDatePickerField above.
fun StepwiseTimePickerField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    confirmLabel: String,
    cancelLabel: String,
    pickerContentDescription: String,
    modifier: Modifier = Modifier,
    isError: Boolean = false,
    supportingText: String? = null,
) {
    var pickerVisible by remember { mutableStateOf(false) }
    PickerFieldRow(
        value = value,
        onValueChange = onValueChange,
        label = label,
        isError = isError,
        supportingText = supportingText,
        // Icons.Filled.AccessTime/Schedule are not in material-icons-core's small curated
        // subset (android-kotlin-compose-pitfalls skill) - reusing DateRange rather than
        // pulling in material-icons-extended for one glyph; the field's own label/content
        // description still say "time," not "date."
        icon = Icons.Filled.DateRange,
        pickerContentDescription = pickerContentDescription,
        onIconClick = { pickerVisible = true },
        modifier = modifier,
    )
    if (pickerVisible) {
        val initial = runCatching { LocalTime.parse(value.trim()) }.getOrNull()
        val timePickerState =
            rememberTimePickerState(
                initialHour = initial?.hour ?: DEFAULT_PICKER_HOUR,
                initialMinute = initial?.minute ?: 0,
            )
        Dialog(onDismissRequest = { pickerVisible = false }) {
            StepwiseCard {
                TimePicker(state = timePickerState)
                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                    StepwiseTextButton(text = cancelLabel, onClick = { pickerVisible = false })
                    StepwiseTextButton(
                        text = confirmLabel,
                        onClick = {
                            onValueChange(LocalTime.of(timePickerState.hour, timePickerState.minute).toString())
                            pickerVisible = false
                        },
                    )
                }
            }
        }
    }
}

private const val DEFAULT_PICKER_HOUR = 9

@Composable
@Suppress("LongParameterList") // Shared by both pickers above - the text field + icon-button row they both render.
private fun PickerFieldRow(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    isError: Boolean,
    supportingText: String?,
    icon: ImageVector,
    pickerContentDescription: String,
    onIconClick: () -> Unit,
    modifier: Modifier,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = modifier) {
        StepwiseTextField(
            value = value,
            onValueChange = onValueChange,
            label = label,
            isError = isError,
            supportingText = supportingText,
            modifier = Modifier.weight(1f),
        )
        IconButton(onClick = onIconClick) {
            Icon(imageVector = icon, contentDescription = pickerContentDescription)
        }
    }
}
