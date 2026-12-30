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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
                // mergeDescendants = true must wrap .clickable(), not follow it - a mergeDescendants
                // semantics node only absorbs what's INSIDE it in the modifier chain. Chaining it
                // after .clickable() (as an earlier, now-confirmed-ineffective attempt at this same
                // fix did) leaves .clickable()'s own node outside/above the merge, still exported
                // separately with no text of its own - confirmed unchanged on a second real CI
                // emulator dump after that attempt. With the merge outermost here, it absorbs
                // .clickable()'s own role/click-action node and the DONE state's extra children
                // (the fill Box, the check Icon) into one flat node carrying contentDescription
                // directly - the shape every caller, including check-offline-launch.sh, needs.
                .semantics(mergeDescendants = true) { this.contentDescription = contentDescription }
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
                .padding(12.dp)
                .clip(CircleShape)
                .border(BorderStroke(RingWidth, outline), CircleShape),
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
