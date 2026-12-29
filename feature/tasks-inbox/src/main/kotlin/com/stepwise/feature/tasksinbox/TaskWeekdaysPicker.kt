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
}

@Composable
internal fun CreateRoutineLink(
    state: TaskFormUiState,
    onScheduleSteps: (() -> Unit)?,
) {
    if (onScheduleSteps != null && state.mode is TaskFormMode.Create) {
        StepwiseTextButton(
            text = stringResource(R.string.task_form_create_routine),
            onClick = onScheduleSteps,
            enabled = state.canStartStepSchedule(),
        )
        when {
            state.hasUnsupportedRoutineOptions -> Text(stringResource(R.string.action_schedule_options))
            state.steps.any { it.title.isBlank() } -> Text(stringResource(R.string.task_form_step_required))
        }
    }
}

/** Whether the draft has any of the 4 extra options set at all - unrelated to routine creation. */
internal val TaskFormUiState.hasActionOptions: Boolean
    get() = reminderMinutesBefore != null || goalId != null || projectId != null || priority.isNotBlank()

// NAVIGATION_FIX_PROMPTS.md Block 2: goalId/projectId used to block CreateRoutineLink too (via
// hasActionOptions above), but that was a *bigger* bug than the block itself - unblocking the
// button without a place for them to go on the resulting routine would have silently dropped
// the user's goal/list choice (the exact "unblock without threading the data" trap Block 2's own
// prompt calls out). They now have a real destination (RoutineEditorViewModel -> ADR-023's
// display-only Composition shortcut - see its own KDoc), so they no longer block THIS button.
// reminderMinutesBefore/priority still have nowhere to go on a Routine (there's no per-placement
// reminder/priority concept at all), so those two still block it - same reasoning, opposite
// conclusion: never silently drop a field the target has no home for. Deliberately a separate
// predicate from hasActionOptions, not a replacement for it - that one still gates unrelated UI
// (canChooseTracking, the "More options · set" label) where all 4 fields remain equally relevant.
internal val TaskFormUiState.hasUnsupportedRoutineOptions: Boolean
    get() = reminderMinutesBefore != null || priority.isNotBlank()

internal fun TaskFormUiState.canStartStepSchedule(): Boolean =
    mode is TaskFormMode.Create &&
        !isSubmitting &&
        !saved &&
        steps.all { it.title.isNotBlank() && !it.checked } &&
        !hasUnsupportedRoutineOptions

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
