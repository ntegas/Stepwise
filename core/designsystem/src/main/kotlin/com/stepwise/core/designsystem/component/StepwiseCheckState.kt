package com.stepwise.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.stepwise.core.designsystem.theme.StepwiseStatusColors

/** The three states [StepwiseCheckCircle] renders - DESIGN_HANDOFF.md §3's check circle. */
enum class StepwiseCheckState { IDLE, DONE, PARTIAL }

// Matches StepwiseButton-family's own MinTouchTarget (Button.kt) - DESIGN_HANDOFF.md §2 asks
// for >=44dp, already satisfied by this module's existing 48dp convention.
private val TouchTarget = 48.dp
private val RingWidth = 2.dp

/**
 * DESIGN_HANDOFF.md §3's tap target for the primary "mark done" action (Today's row, Habits'
 * row): a ring that's empty when [state] is [StepwiseCheckState.IDLE], filled green with a
 * checkmark when [StepwiseCheckState.DONE], and filled orange (no checkmark - a partial isn't
 * "done") when [StepwiseCheckState.PARTIAL].
 */
@Composable
fun StepwiseCheckCircle(
    state: StepwiseCheckState,
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val fillColor =
        when (state) {
            StepwiseCheckState.IDLE -> null
            StepwiseCheckState.DONE -> StepwiseStatusColors.success
            StepwiseCheckState.PARTIAL -> StepwiseStatusColors.partial
        }
    val shapedModifier =
        if (fillColor != null) {
            Modifier.background(fillColor, CircleShape)
        } else {
            Modifier.border(BorderStroke(RingWidth, MaterialTheme.colorScheme.outlineVariant), CircleShape)
        }
    Box(
        modifier =
            modifier
                .size(TouchTarget)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .semantics { this.contentDescription = contentDescription }
                .padding(12.dp)
                .then(shapedModifier),
        contentAlignment = Alignment.Center,
    ) {
        if (state == StepwiseCheckState.DONE) {
            Icon(imageVector = Icons.Filled.Check, contentDescription = null, tint = Color.White)
        }
    }
}
