package com.stepwise.core.designsystem.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.dp
import com.stepwise.core.designsystem.theme.StepwiseDesign
import com.stepwise.core.designsystem.theme.StepwiseStatusColors

/** The three states [StepwiseCheckCircle] renders - DESIGN_HANDOFF.md §3's check circle. */
enum class StepwiseCheckState { IDLE, DONE, PARTIAL }

private val RingWidth = 2.dp
private const val HALF = 0.5f

/**
 * DESIGN_HANDOFF.md §3's tap target for the primary "mark done" action (Today's row, Habits'
 * row): a ring that's empty when [state] is [StepwiseCheckState.IDLE], filled green with a
 * checkmark when [StepwiseCheckState.DONE], and half filled for [StepwiseCheckState.PARTIAL].
 */
@Composable
fun StepwiseCheckCircle(
    state: StepwiseCheckState,
    onClick: () -> Unit,
    contentDescription: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val outline =
        when (state) {
            StepwiseCheckState.IDLE -> MaterialTheme.colorScheme.outline
            StepwiseCheckState.DONE -> StepwiseStatusColors.success
            StepwiseCheckState.PARTIAL -> StepwiseStatusColors.partial
        }
    Box(
        modifier =
            modifier
                .size(StepwiseDesign.current.rhythm.touchTarget)
                .clickable(enabled = enabled, onClick = onClick)
                .padding(12.dp)
                .clip(CircleShape)
                .border(BorderStroke(RingWidth, outline), CircleShape)
                // Two prior attempts at this same fix (mergeDescendants after, then before,
                // .clickable()) produced a byte-identical exported tree both times, confirmed on
                // two separate real CI emulator dumps - mergeDescendants does not flatten this
                // subtree the way assumed. clearAndSetSemantics is different in kind, not degree:
                // it replaces this node's entire semantics subtree outright, discarding the DONE
                // state's extra children (the fill Box, the check Icon) rather than merging them,
                // guaranteeing one flat node carrying only contentDescription/role. check-offline-
                // launch.sh's tap_label() taps by raw screen coordinates (adb shell input tap),
                // not an accessibility click action, so discarding .clickable()'s own semantics
                // action here does not affect the actual tap.
                .clearAndSetSemantics {
                    this.contentDescription = contentDescription
                    this.role = Role.Button
                },
        contentAlignment = Alignment.Center,
    ) {
        if (state != StepwiseCheckState.IDLE) {
            val fraction = if (state == StepwiseCheckState.DONE) 1f else HALF
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(fraction)
                    .background(outline),
            )
        }
        if (state == StepwiseCheckState.DONE) {
            Icon(Icons.Filled.Check, null, modifier = Modifier.padding(3.dp), tint = Color.White)
        }
    }
}
