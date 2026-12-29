package com.stepwise.app.routine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.stepwise.app.R
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseDialog
import com.stepwise.core.designsystem.component.StepwiseFilterChip
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.theme.StepwiseSpacing

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RoutineCycleSettings(
    state: RoutineEditorState,
    viewModel: RoutineEditorViewModel,
) {
    var copying by rememberSaveable { mutableStateOf(false) }
    StepwiseCard(Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.routine_cycle_length, state.cycleLength))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall)) {
            for (length in MIN_CYCLE_LENGTH..MAX_CYCLE_LENGTH) {
                StepwiseFilterChip(
                    label = length.toString(),
                    selected = length == state.cycleLength,
                    onSelectedChange = { viewModel.setCycleLength(length) },
                )
            }
        }
        StepwiseTextButton(text = stringResource(R.string.routine_copy_day), onClick = { copying = true })
    }
    if (copying) {
        CopyCycleDayDialog(
            cycleLength = state.cycleLength,
            availableDays = state.cycleDayOffsets.values.toSet(),
            onDismiss = { copying = false },
            onCopy = viewModel::copyCycleDay,
        )
    }
}

@Composable
private fun CopyCycleDayDialog(
    cycleLength: Int,
    availableDays: Set<Int>,
    onDismiss: () -> Unit,
    onCopy: (Int, Int) -> Unit,
) {
    var source by rememberSaveable { mutableStateOf(availableDays.minOrNull() ?: 0) }
    // The first nonempty day need not be the first day of the cycle.
    var target by rememberSaveable { mutableStateOf((source + 1) % cycleLength) }
    StepwiseDialog(
        title = stringResource(R.string.routine_copy_day_title),
        onDismiss = onDismiss,
        confirmLabel = stringResource(R.string.routine_copy_day_confirm),
        onConfirm = {
            onCopy(source, target)
            onDismiss()
        },
        confirmEnabled = source != target && source in availableDays,
        dismissLabel = stringResource(R.string.routine_shift_cancel),
        content = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(stringResource(R.string.routine_copy_day_from))
                RoutineDayPicker(cycleLength, source) { source = it }
                if (source !in availableDays) Text(stringResource(R.string.routine_empty_day))
                Text(stringResource(R.string.routine_copy_day_to))
                RoutineDayPicker(cycleLength, target) { target = it }
            }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun RoutineDayPicker(
    cycleLength: Int,
    selectedDay: Int,
    onSelected: (Int) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall)) {
        for (day in 0 until cycleLength) {
            StepwiseFilterChip(
                label = stringResource(R.string.routine_cycle_day, day + 1),
                selected = day == selectedDay,
                onSelectedChange = { onSelected(day) },
            )
        }
    }
}
