package com.stepwise.core.designsystem.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.progressSemantics
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.stepwise.core.designsystem.theme.StepwiseDesign
import com.stepwise.core.designsystem.theme.StepwiseMotion

/**
 * Determinate progress display — the visual read of a Goal/Task's computed
 * completion, never itself a place progress is stored (`/DATA_MODEL.md`'s
 * "Goal progress is a view, not a column" rule applies equally on the UI side:
 * this composable only renders a `progress` value it's given).
 *
 * [color] defaults to the M3 primary (this component's original behaviour); DESIGN_HANDOFF.md
 * §1.5 "colour carries meaning" callers pass
 * [com.stepwise.core.designsystem.theme.StepwiseStatusColors] instead once a Goal/Activity row
 * knows its own ahead/behind/partial status.
 */
@Composable
fun StepwiseLinearProgressIndicator(
    progress: Float,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    color: Color = MaterialTheme.colorScheme.primary,
) {
    val value = progress.coerceIn(0f, 1f)
    val fill by animateFloatAsState(
        targetValue = value,
        animationSpec = tween(StepwiseMotion.PROGRESS_BAR_MS, easing = StepwiseMotion.StandardEasing),
        label = "Progress",
    )
    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(StepwiseDesign.current.rhythm.progressHeight)
                .withOptionalDescription(contentDescription)
                .progressSemantics(value)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f), CircleShape),
    ) {
        Box(Modifier.fillMaxWidth(fill).fillMaxHeight().background(color, CircleShape))
    }
}

@Composable
fun StepwiseCircularProgressIndicator(
    progress: Float,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    CircularProgressIndicator(
        progress = { progress.coerceIn(0f, 1f) },
        modifier = modifier.withOptionalDescription(contentDescription),
    )
}

private fun Modifier.withOptionalDescription(description: String?): Modifier =
    if (description != null) semantics { contentDescription = description } else this
