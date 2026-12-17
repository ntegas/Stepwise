package com.stepwise.feature.activities

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Icon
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.stepwise.core.common.formatElapsedTimer
import com.stepwise.core.designsystem.component.StepwiseButton
import com.stepwise.core.designsystem.component.StepwisePanel
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.designsystem.theme.StepwiseStatusColors
import com.stepwise.core.model.ActiveTimer
import kotlinx.coroutines.delay
import kotlin.time.Duration
import kotlin.time.ExperimentalTime
import kotlin.time.Clock as SystemClock

private const val TICK_INTERVAL_MS = 1_000L
private const val DIAL_WIDTH = 0.74f
private const val MAX_DIAL_UNITS = 8
private const val CLOCK_EMS = 5.2f
private const val CLOCK_LENGTH = 8

@Composable
internal fun TimerSection(
    state: ActivityDetailUiState.Content,
    onAction: (TimerAction) -> Unit,
    onLogSession: () -> Unit,
) {
    val timer = state.activeTimer
    val logAction =
        if (state.trackRoutineTime) R.string.routine_enter_time_action else R.string.detail_log_session_action
    var minimized by rememberSaveable(timer?.sessionId?.value) { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
        if (timer != null || !state.hasRoutineSessionToday) {
            StepwiseButton(
                text = stringResource(if (timer == null) R.string.timer_start else R.string.timer_open),
                onClick = { if (timer == null) onAction(TimerAction.Start) else minimized = false },
                modifier = Modifier.weight(1f),
                enabled = !state.timerSubmitting,
            )
        }
        Surface(
            onClick = onLogSession,
            modifier = Modifier.weight(1f).heightIn(min = StepwiseSpacing.extraExtraLarge),
            shape = CircleShape,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(logAction),
                    modifier = Modifier.padding(StepwiseSpacing.small),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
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
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = maxHeight)
                        .padding(StepwiseSpacing.medium),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.SpaceBetween,
                ) {
                    TimerToolbar(onMinimize)
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = StepwiseSpacing.large),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.large),
                    ) {
                        Text(
                            state.activity.title,
                            style = MaterialTheme.typography.headlineLarge,
                            textAlign = TextAlign.Center,
                        )
                        TimerDial(timer)
                        TimerHint(timer.isPaused)
                        if (state.timerError) TimerError()
                    }
                    TimerControls(timer.isPaused, state.timerSubmitting, onAction)
                }
            }
        }
    }
}

@Composable
private fun TimerToolbar(minimize: () -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(onClick = minimize, shape = CircleShape) {
            Icon(
                Icons.Filled.KeyboardArrowDown,
                stringResource(R.string.timer_minimize),
                Modifier.size(StepwiseSpacing.extraExtraLarge).padding(StepwiseSpacing.small),
            )
        }
        Surface(shape = CircleShape) {
            Text(
                stringResource(R.string.timer_offline),
                modifier = Modifier.padding(horizontal = StepwiseSpacing.medium, vertical = StepwiseSpacing.small),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun TimerHint(paused: Boolean) {
    StepwisePanel {
        Text(
            stringResource(if (paused) R.string.timer_review_hint else R.string.timer_stop_hint),
            modifier = Modifier.fillMaxWidth().padding(StepwiseSpacing.medium),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun TimerError() {
    Text(stringResource(R.string.activity_detail_action_error), color = MaterialTheme.colorScheme.error)
}

@Composable
private fun TimerDial(timer: ActiveTimer) {
    val tint = if (timer.isPaused) StepwiseStatusColors.partial else MaterialTheme.colorScheme.primary
    BoxWithConstraints(
        modifier =
            Modifier
                .widthIn(max = StepwiseSpacing.extraExtraLarge * MAX_DIAL_UNITS)
                .fillMaxWidth(DIAL_WIDTH)
                .aspectRatio(1f)
                .border(StepwiseSpacing.small + StepwiseSpacing.extraSmall, tint, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        val clock = formatElapsedTimer(rememberElapsed(timer))
        val scale = CLOCK_EMS * clock.length / CLOCK_LENGTH
        val digitSize = maxWidth / scale
        val font = with(LocalDensity.current) { digitSize.toSp() }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        ) {
            Text(
                text = clock,
                style =
                    MaterialTheme.typography.displaySmall.copy(
                        fontFeatureSettings = "tnum",
                        fontSize = font,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = font,
                    ),
                textAlign = TextAlign.Center,
            )
            Text(
                stringResource(if (timer.isPaused) R.string.timer_paused else R.string.timer_running),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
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
