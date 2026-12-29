package com.stepwise.app.routine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import com.stepwise.app.R
import com.stepwise.core.designsystem.component.StepwiseFilterChip
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTextField
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.RoutineTimeTracking

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RoutineStepTimeOptions(
    stepTitle: String,
    tracking: RoutineStepTimeDraft,
    onChanged: (RoutineStepTimeDraft) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val heading =
        if (tracking.mode == RoutineTimeTracking.NONE) {
            stringResource(R.string.routine_time_options)
        } else {
            stringResource(R.string.routine_time_options_selected, stringResource(tracking.mode.label()))
        }
    val label = stringResource(R.string.routine_time_for_step, stepTitle, heading)
    StepwiseTextButton(
        text = heading,
        onClick = { expanded = !expanded },
        modifier = Modifier.semantics { contentDescription = label },
    )
    if (!expanded) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall)) {
        for (mode in RoutineTimeTracking.entries) {
            StepwiseFilterChip(
                label = stringResource(mode.label()),
                selected = mode == tracking.mode,
                onSelectedChange = { onChanged(tracking.copy(mode = mode)) },
            )
        }
    }
    if (tracking.mode == RoutineTimeTracking.PLANNED) {
        StepwiseTextField(
            value = tracking.minutes,
            onValueChange = { onChanged(tracking.copy(minutes = it)) },
            label = stringResource(R.string.routine_planned_minutes),
            keyboardType = KeyboardType.Number,
            isError = tracking.minutes.isNotEmpty() && tracking.invalid,
        )
    }
}

private fun RoutineTimeTracking.label(): Int =
    when (this) {
        RoutineTimeTracking.NONE -> R.string.routine_time_none
        RoutineTimeTracking.ACTUAL -> R.string.routine_time_actual
        RoutineTimeTracking.PLANNED -> R.string.routine_time_planned
    }
