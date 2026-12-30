package com.stepwise.core.designsystem.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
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
 *
 * [actionLabel]/[onAction] add an optional action (e.g. "Open Today") for a confirmation that can
 * also offer a next step - this is the app's one component for that transient-confirmation slot,
 * on the app's own [StepwiseCard]/token stack, so a caller never needs to reach for a raw
 * Material3 `Snackbar` (whose default color roles and duration this theme never configures) for
 * the same purpose. Tapping the action dismisses the toast immediately rather than waiting for
 * the auto-dismiss timer; an actionable toast auto-dismisses after the longer
 * [StepwiseMotion.ACTIONABLE_TOAST_AUTO_DISMISS_MS] rather than the plain one, since reading the
 * message, deciding, and reaching the action takes more time than just reading a confirmation.
 */
@Composable
fun StepwiseToast(
    message: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    LaunchedEffect(message) {
        if (message != null) {
            val autoDismissMs =
                if (actionLabel != null && onAction != null) {
                    StepwiseMotion.ACTIONABLE_TOAST_AUTO_DISMISS_MS
                } else {
                    StepwiseMotion.TOAST_AUTO_DISMISS_MS
                }
            delay(autoDismissMs.toLong())
            onDismiss()
        }
    }
    AnimatedVisibility(visible = message != null, enter = fadeIn(), exit = fadeOut(), modifier = modifier) {
        if (message != null) {
            StepwiseCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(StepwiseSpacing.extraSmall).weight(1f, fill = false),
                    )
                    if (actionLabel != null && onAction != null) {
                        StepwiseTextButton(text = actionLabel, onClick = {
                            onAction()
                            onDismiss()
                        })
                    }
                }
            }
        }
    }
}
