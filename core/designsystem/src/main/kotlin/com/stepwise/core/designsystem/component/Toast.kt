package com.stepwise.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.stepwise.core.designsystem.theme.StepwiseMotion
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import kotlinx.coroutines.delay

/**
 * DESIGN_HANDOFF.md §3's cascade toast - a transient confirmation ("«Бокс» ✓ · +1 ч → цель
 * 73/100 ч · прогноз и баланс обновлены") that names what just recomputed downstream of a
 * single tap, then dismisses itself. [message] drives both visibility (non-null = shown) and
 * the auto-dismiss timer, so a caller only tracks "what message, if any" rather than a separate
 * boolean - restarting the timer on every new message rather than extending a stale one.
 */
@Composable
fun StepwiseToast(
    message: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(message) {
        if (message != null) {
            delay(StepwiseMotion.TOAST_AUTO_DISMISS_MS.toLong())
            onDismiss()
        }
    }
    AnimatedVisibility(visible = message != null, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        if (message != null) {
            StepwiseCard {
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(StepwiseSpacing.extraSmall),
                )
            }
        }
    }
}
