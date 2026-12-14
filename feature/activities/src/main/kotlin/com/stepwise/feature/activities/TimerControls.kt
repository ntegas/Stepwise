package com.stepwise.feature.activities

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.stepwise.core.designsystem.theme.StepwiseSpacing

@Composable
internal fun TimerControls(
    paused: Boolean,
    busy: Boolean,
    onAction: (TimerAction) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = StepwiseSpacing.medium),
        horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.medium, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TimerControl(stringResource(R.string.timer_cancel), busy, { onAction(TimerAction.Cancel) }) {
            Icon(Icons.Filled.Close, null, tint = MaterialTheme.colorScheme.error)
        }
        TimerControl(
            label = stringResource(if (paused) R.string.timer_resume else R.string.timer_pause),
            busy = busy,
            click = { onAction(if (paused) TimerAction.Resume else TimerAction.Pause) },
            primary = true,
        ) {
            if (paused) {
                Icon(Icons.Filled.PlayArrow, null, Modifier.size(StepwiseSpacing.extraLarge))
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall)) {
                    repeat(2) {
                        Box(
                            Modifier
                                .width(StepwiseSpacing.small)
                                .height(StepwiseSpacing.large)
                                .background(MaterialTheme.colorScheme.onTertiary, CircleShape),
                        )
                    }
                }
            }
        }
        TimerControl(
            label = stringResource(if (paused) R.string.timer_save else R.string.timer_stop),
            busy = busy,
            click = { onAction(if (paused) TimerAction.Save else TimerAction.Stop) },
        ) {
            if (paused) {
                Icon(Icons.Filled.Check, null)
            } else {
                Box(Modifier.size(StepwiseSpacing.medium).background(MaterialTheme.colorScheme.primary))
            }
        }
    }
}

@Composable
private fun TimerControl(
    label: String,
    busy: Boolean,
    click: () -> Unit,
    primary: Boolean = false,
    content: @Composable () -> Unit,
) {
    val size =
        if (primary) {
            StepwiseSpacing.extraExtraLarge + StepwiseSpacing.extraLarge
        } else {
            StepwiseSpacing.extraExtraLarge
        }
    Surface(
        modifier =
            Modifier.size(size).semantics {
                contentDescription = label
                role = Role.Button
            },
        onClick = click,
        enabled = !busy,
        shape = CircleShape,
        color = if (primary) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.surface,
        contentColor = if (primary) MaterialTheme.colorScheme.onTertiary else MaterialTheme.colorScheme.primary,
        shadowElevation = if (primary) StepwiseSpacing.small else StepwiseSpacing.none,
    ) {
        Box(contentAlignment = Alignment.Center) { content() }
    }
}
