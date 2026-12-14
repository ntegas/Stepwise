@file:OptIn(ExperimentalLayoutApi::class)

package com.stepwise.feature.activities

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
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
private const val DIAL_WIDTH = 0.85f
private const val LARGE_DIAL_UNITS = 10
private const val MAX_DIAL_UNITS = 8

@Composable
internal fun TimerSection(
    state: ActivityDetailUiState.Content,
    onAction: (TimerAction) -> Unit,
    onLogSession: () -> Unit,
) {
    val timer = state.activeTimer
    var minimized by rememberSaveable(timer?.sessionId?.value) { mutableStateOf(false) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
        StepwiseButton(
            text = stringResource(if (timer == null) R.string.timer_start else R.string.timer_open),
            onClick = { if (timer == null) onAction(TimerAction.Start) else minimized = false },
            enabled = !state.timerSubmitting,
        )
        StepwiseOutlinedButton(stringResource(R.string.detail_log_session_action), onLogSession)
    }
    if (timer != null && !minimized && state.editSessionDialog == null) {
        TimerWindow(state, timer, onAction, onMinimize = { minimized = true })
    } else if (state.timerError) {
        TimerError()
    }
}

@Composable
private fun TimerWindow(
    state: ActivityDetailUiState.Content,
    timer: ActiveTimer,
    onAction: (TimerAction) -> Unit,
    onMinimize: () -> Unit,
) {
    Dialog(onDismissRequest = onMinimize, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier =
                    Modifier
                        .safeDrawingPadding()
                        .verticalScroll(rememberScrollState())
                        .padding(StepwiseSpacing.medium),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.medium, Alignment.CenterVertically),
            ) {
                StepwiseTextButton(stringResource(R.string.timer_minimize), onMinimize)
                Text(
                    state.activity.title,
                    style = MaterialTheme.typography.headlineLarge,
                    textAlign = TextAlign.Center,
                )
                TimerDial(timer)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
                    if (timer.isPaused) {
                        TimerPausedButtons(state.timerSubmitting, onAction)
                    } else {
                        TimerActiveButtons(onAction)
                    }
                }
                if (state.timerError) TimerError()
                Text(
                    stringResource(if (timer.isPaused) R.string.timer_review_hint else R.string.timer_stop_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TimerError() {
    Text(stringResource(R.string.activity_detail_action_error), color = MaterialTheme.colorScheme.error)
}

@Composable
private fun TimerDial(timer: ActiveTimer) {
    val tint = if (timer.isPaused) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
    BoxWithConstraints(
        modifier =
            Modifier
                .widthIn(max = StepwiseSpacing.extraExtraLarge * MAX_DIAL_UNITS)
                .fillMaxWidth(DIAL_WIDTH)
                .aspectRatio(1f)
                .border(StepwiseSpacing.small, tint, CircleShape)
                .background(MaterialTheme.colorScheme.surfaceVariant, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        val wide = maxWidth >= StepwiseSpacing.extraLarge * LARGE_DIAL_UNITS * LocalDensity.current.fontScale
        val type = if (wide) MaterialTheme.typography.displaySmall else MaterialTheme.typography.titleLarge
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        ) {
            Text(
                text = formatElapsedTimer(rememberElapsed(timer)),
                style = type.copy(fontFeatureSettings = "tnum"),
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(if (timer.isPaused) R.string.timer_paused else R.string.timer_running),
                style = MaterialTheme.typography.labelLarge,
                color = tint,
            )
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
