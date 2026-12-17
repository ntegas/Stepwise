package com.stepwise.app.routine

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import com.stepwise.app.R
import com.stepwise.core.designsystem.component.StepwiseCheckCircle
import com.stepwise.core.designsystem.component.StepwiseCheckState
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.theme.StepwiseDesign
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.RoutineTimeTracking
import com.stepwise.domain.usecase.ScheduledChild

@Composable
internal fun RoutineStepRow(
    title: String,
    scheduled: ScheduledChild,
    status: ExecutionStatus?,
    today: Boolean,
    busy: Boolean,
    failed: Boolean,
    links: RoutineRowLinks,
    mark: (ExecutionStatus) -> Unit,
) {
    val target = scheduled.target
    val current = stringResource(status.label())
    val next = status.nextRoutineMark()
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = StepwiseSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (today && next != null) {
            StepwiseCheckCircle(
                state = status.circle(),
                onClick = { mark(next) },
                contentDescription = stringResource(R.string.routine_mark_step, title, stringResource(next.label())),
                modifier = Modifier.semantics { stateDescription = current },
                enabled = !busy,
            )
        }
        Column(Modifier.weight(1f).padding(vertical = StepwiseDesign.current.rowPadding)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            val time = scheduled.placement.time
            Text(
                text = if (time == null) current else stringResource(R.string.routine_time_status, time, current),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            scheduled.placement.plannedMinutes?.let { minutes ->
                Text(
                    stringResource(R.string.routine_planned_row, minutes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (failed) {
                val activity = target.sourceType == ExecutableKind.ACTIVITY
                Text(
                    stringResource(if (activity) R.string.routine_step_error else R.string.routine_error),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (today &&
            target.sourceType == ExecutableKind.ACTIVITY &&
            scheduled.placement.timeTracking == RoutineTimeTracking.ACTUAL
        ) {
            val label = stringResource(R.string.routine_open_time_for_step, title)
            StepwiseTextButton(
                text = stringResource(R.string.routine_open_time),
                onClick = { links.timedActivityDetail(target.sourceId) },
                modifier = Modifier.semantics { contentDescription = label },
            )
        }
    }
}

// An explicit "Not done" survives Complete all. An untouched child stays null until the first tap.
internal fun ExecutionStatus?.nextRoutineMark(): ExecutionStatus? =
    when (this) {
        null, ExecutionStatus.MISSED -> ExecutionStatus.DONE
        ExecutionStatus.DONE -> ExecutionStatus.PARTIAL
        ExecutionStatus.PARTIAL -> ExecutionStatus.MISSED
        else -> null
    }

private fun ExecutionStatus?.circle(): StepwiseCheckState =
    when (this) {
        ExecutionStatus.DONE -> StepwiseCheckState.DONE
        ExecutionStatus.PARTIAL -> StepwiseCheckState.PARTIAL
        else -> StepwiseCheckState.IDLE
    }

private fun ExecutionStatus?.label(): Int =
    when (this) {
        ExecutionStatus.DONE -> R.string.routine_done
        ExecutionStatus.PARTIAL -> R.string.routine_partial
        ExecutionStatus.IN_PROGRESS -> R.string.routine_running
        else -> R.string.routine_not_done
    }
