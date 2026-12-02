package com.stepwise.feature.activities

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.stepwise.core.common.formatElapsedTimer
import com.stepwise.core.designsystem.component.StepwiseButton
import com.stepwise.core.designsystem.component.StepwiseOutlinedButton
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.ActiveTimer
import kotlinx.coroutines.delay
import kotlin.time.Duration
import kotlin.time.ExperimentalTime
import kotlin.time.Clock as SystemClock

private const val TICK_INTERVAL_MS = 1_000L

/**
 * Timer section (`/ROADMAP.md` DEV-026, `PRODUCT_CANON.md` §34, `ADR-018`) - Start when no
 * Timer is running; otherwise the running/paused controls below. [TimerAction.Stop]/
 * [TimerAction.Save]/[TimerAction.Cancel] are bundled into one callback rather than six separate
 * lambdas (see [TimerAction]'s own KDoc) - this screen's parameter list is already large.
 */
@Composable
internal fun TimerSection(
    activeTimer: ActiveTimer?,
    isSubmitting: Boolean,
    hasError: Boolean,
    onAction: (TimerAction) -> Unit,
) {
    Text(
        text = stringResource(R.string.detail_timer_header),
        style = MaterialTheme.typography.titleMedium,
        modifier = Modifier.padding(top = StepwiseSpacing.large),
    )
    if (activeTimer == null) {
        StepwiseButton(
            text = stringResource(R.string.timer_start),
            onClick = { onAction(TimerAction.Start) },
            modifier = Modifier.padding(top = StepwiseSpacing.small),
        )
    } else {
        TimerRunningControls(activeTimer, isSubmitting, onAction)
    }
    if (hasError) {
        // Reuses this screen's own generic action-failure string (DEV-026 review, design
        // reviewer, LOW) rather than a byte-identical Timer-specific duplicate.
        Text(
            text = stringResource(R.string.activity_detail_action_error),
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(top = StepwiseSpacing.small),
        )
    }
}

@Composable
private fun TimerRunningControls(
    activeTimer: ActiveTimer,
    isSubmitting: Boolean,
    onAction: (TimerAction) -> Unit,
) {
    val elapsed = rememberElapsed(activeTimer)
    Text(
        text = formatElapsedTimer(elapsed),
        style = MaterialTheme.typography.headlineMedium,
        modifier = Modifier.padding(top = StepwiseSpacing.small),
    )
    Row(
        horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        modifier = Modifier.padding(top = StepwiseSpacing.small),
    ) {
        if (activeTimer.isPaused) {
            // Paused (via Pause or via Stop-before-Review, ADR-018) always offers Save - DEV-026
            // review (design reviewer, MEDIUM; user-flow reviewer, HIGH): a paused Timer backed
            // by the exact same domain state (pausedAt != null) regardless of `reviewing`
            // previously only showed Resume/Cancel outside Review, forcing an unnecessary
            // Resume-then-Stop detour, and a Timer reopened paused after a process death during
            // Review had no way to reach Save at all - contradicting this screen's own stated
            // guarantee that Resume/Save/Cancel stay available (ActivityDetailUiState.kt's KDoc).
            TimerPausedButtons(isSubmitting, onAction)
        } else {
            TimerActiveButtons(onAction)
        }
    }
}

@Composable
private fun TimerActiveButtons(onAction: (TimerAction) -> Unit) {
    StepwiseButton(text = stringResource(R.string.timer_pause), onClick = { onAction(TimerAction.Pause) })
    StepwiseOutlinedButton(text = stringResource(R.string.timer_stop), onClick = { onAction(TimerAction.Stop) })
}

@Composable
private fun TimerPausedButtons(
    isSubmitting: Boolean,
    onAction: (TimerAction) -> Unit,
) {
    StepwiseButton(
        text = stringResource(R.string.timer_save),
        onClick = { onAction(TimerAction.Save) },
        enabled = !isSubmitting,
    )
    StepwiseOutlinedButton(
        text = stringResource(R.string.timer_resume),
        onClick = { onAction(TimerAction.Resume) },
        enabled = !isSubmitting,
    )
    StepwiseTextButton(
        text = stringResource(R.string.timer_cancel),
        onClick = { onAction(TimerAction.Cancel) },
        enabled = !isSubmitting,
    )
}

/**
 * Ticks once a second while the Timer is actually running, re-deriving [ActiveTimer.elapsedAt]
 * from the one real source of truth ([ActiveTimer.startedAt]/[ActiveTimer.pausedAt], both
 * server-survivable timestamps, `ADR-018`) rather than accumulating a local counter - this is
 * purely a render refresh (what redraws the screen every second), never the value a Save/Cancel
 * decision is based on, so using wall-clock time directly here (not the injected
 * [com.stepwise.core.common.Clock]) doesn't touch `DEVELOPMENT_PROTOCOL.md` rule 11's
 * domain/calculation/use-case scope. Frozen while paused - no ticking needed once [ActiveTimer.pausedAt]
 * already fixes the elapsed value.
 */
@OptIn(ExperimentalTime::class)
@Composable
private fun rememberElapsed(activeTimer: ActiveTimer): Duration {
    val pausedAt = activeTimer.pausedAt
    if (pausedAt != null) {
        return activeTimer.elapsedAt(pausedAt)
    }
    var now by remember(activeTimer.startedAt) { mutableStateOf(SystemClock.System.now()) }
    LaunchedEffect(activeTimer.startedAt) {
        while (true) {
            delay(TICK_INTERVAL_MS)
            now = SystemClock.System.now()
        }
    }
    return activeTimer.elapsedAt(now)
}
