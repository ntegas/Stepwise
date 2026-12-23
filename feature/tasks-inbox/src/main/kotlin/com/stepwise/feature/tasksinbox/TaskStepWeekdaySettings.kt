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
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.stepwise.core.designsystem.component.StepwiseFilterChip
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import kotlinx.datetime.DayOfWeek

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TaskStepWeekdaySettings(
    state: TaskFormUiState,
    onChanged: (Map<String, Set<DayOfWeek>>) -> Unit,
) {
    val steps = if (state.hasRepeatRule) state.stepTemplates else state.steps
    if (!state.canSetStepWeekdays || state.archived || steps.isEmpty()) return
    var expanded by rememberSaveable { mutableStateOf(false) }
    val heading = if (expanded) R.string.action_step_weekdays_hide else R.string.task_repeat_step_schedule
    StepwiseTextButton(text = stringResource(heading), onClick = { expanded = !expanded })
    if (expanded) {
        Text(stringResource(R.string.action_step_weekdays_hint), style = MaterialTheme.typography.bodySmall)
        val fallback = state.repeatDays.ifEmpty { DayOfWeek.values().toSet() }
        val selections = state.stepWeekdays ?: steps.associate { it.id to fallback }
        for (step in steps) {
            val current = selections[step.id] ?: fallback
            Text(step.title, style = MaterialTheme.typography.labelLarge)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall)) {
                DayOfWeek.values().forEach { day ->
                    val selected = day in current
                    val label = stringResource(day.repeatLabel())
                    val description = stringResource(R.string.action_step_weekday_control, step.title, label)
                    StepwiseFilterChip(
                        label = label,
                        modifier = Modifier.semantics { contentDescription = description },
                        selected = selected,
                        enabled = !state.isSubmitting && (!selected || current.size > 1),
                        onSelectedChange = { check ->
                            val days = if (check) current + day else current - day
                            onChanged(selections + (step.id to days))
                        },
                    )
                }
            }
        }
    }
}
