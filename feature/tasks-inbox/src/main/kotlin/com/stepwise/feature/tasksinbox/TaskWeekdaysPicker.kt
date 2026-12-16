package com.stepwise.feature.tasksinbox

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import com.stepwise.core.designsystem.component.StepwiseFilterChip
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import kotlinx.datetime.DayOfWeek

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TaskWeekdaysPicker(
    state: TaskFormUiState,
    onDaySelected: (DayOfWeek, Boolean) -> Unit,
    onScheduleSteps: (() -> Unit)?,
) {
    if (!state.canEditRepeat || (!state.hasRepeatRule && state.steps.any { it.checked })) return
    var expanded by rememberSaveable { mutableStateOf(false) }
    if (state.stepWeekdays != null) {
        Text(stringResource(R.string.action_step_weekdays))
    } else if (!expanded && !state.hasRepeatRule) {
        StepwiseTextButton(
            text = stringResource(R.string.task_repeat_days),
            onClick = { expanded = true },
        )
    } else {
        Text(stringResource(R.string.task_repeat_days), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall)) {
            StepwiseFilterChip(
                label = stringResource(R.string.task_repeat_daily),
                selected = state.repeatDays.size == DayOfWeek.values().size,
                onSelectedChange = { selected -> DayOfWeek.values().forEach { onDaySelected(it, selected) } },
            )
            DayOfWeek.values().forEach { day ->
                StepwiseFilterChip(
                    label = stringResource(day.repeatLabel()),
                    selected = day in state.repeatDays,
                    onSelectedChange = { onDaySelected(day, it) },
                )
            }
        }
        if (state.repeatError) {
            Text(stringResource(R.string.task_repeat_one_day), color = MaterialTheme.colorScheme.error)
        } else if (state.hasRepeatRule) {
            Text(stringResource(R.string.task_repeat_preserve_today), style = MaterialTheme.typography.bodySmall)
        }
    }
    StepScheduleLink(state, onScheduleSteps)
}

@Composable
private fun StepScheduleLink(
    state: TaskFormUiState,
    onScheduleSteps: (() -> Unit)?,
) {
    if (onScheduleSteps != null && state.mode is TaskFormMode.Create) {
        StepwiseTextButton(
            text = stringResource(R.string.task_repeat_step_schedule),
            onClick = onScheduleSteps,
            enabled = state.canStartStepSchedule(),
        )
        when {
            state.hasActionOptions -> Text(stringResource(R.string.action_schedule_options))
            state.steps.any { it.title.isBlank() } -> Text(stringResource(R.string.task_form_step_required))
        }
    }
}

internal val TaskFormUiState.hasActionOptions: Boolean
    get() = reminderMinutesBefore != null || goalId != null || projectId != null || priority.isNotBlank()

internal fun TaskFormUiState.canStartStepSchedule(): Boolean =
    mode is TaskFormMode.Create &&
        !isSubmitting &&
        !saved &&
        steps.all { it.title.isNotBlank() && !it.checked } &&
        !hasActionOptions

internal fun DayOfWeek.repeatLabel(): Int =
    when (this) {
        DayOfWeek.MONDAY -> R.string.task_repeat_monday
        DayOfWeek.TUESDAY -> R.string.task_repeat_tuesday
        DayOfWeek.WEDNESDAY -> R.string.task_repeat_wednesday
        DayOfWeek.THURSDAY -> R.string.task_repeat_thursday
        DayOfWeek.FRIDAY -> R.string.task_repeat_friday
        DayOfWeek.SATURDAY -> R.string.task_repeat_saturday
        DayOfWeek.SUNDAY -> R.string.task_repeat_sunday
    }
