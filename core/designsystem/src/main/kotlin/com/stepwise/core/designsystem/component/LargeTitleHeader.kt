package com.stepwise.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.stepwise.core.designsystem.theme.StepwiseSpacing

/**
 * DESIGN_HANDOFF.md §3's large-title header: a row of round icon buttons (search, an
 * avatar that opens Settings, etc.) above a large bold title — replaces [StepwiseTopBar]
 * on the four primary tabs, which need more than [StepwiseTopBar]'s single trailing
 * [StepwiseTopBarAction] slot (owner-approved redesign, 2026-12-11).
 *
 * [leadingAction] and [trailingActions] both reuse [StepwiseTopBarAction] for the same
 * compile-time content-description guarantee [StepwiseTopBar] already relies on.
 */
@Composable
fun StepwiseLargeTitleHeader(
    title: String,
    modifier: Modifier = Modifier,
    leadingAction: StepwiseTopBarAction? = null,
    trailingActions: List<StepwiseTopBarAction> = emptyList(),
) {
    Column(modifier = modifier.fillMaxWidth().padding(StepwiseSpacing.medium)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leadingAction != null) {
                RoundHeaderIconButton(leadingAction)
            } else {
                Spacer(Modifier.size(StepwiseSpacing.extraLarge))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
                trailingActions.forEach { action -> RoundHeaderIconButton(action) }
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.padding(top = StepwiseSpacing.small),
        )
    }
}

@Composable
private fun RoundHeaderIconButton(action: StepwiseTopBarAction) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
    ) {
        IconButton(onClick = action.onClick, modifier = Modifier.size(StepwiseSpacing.extraLarge)) {
            Icon(action.icon, contentDescription = action.contentDescription)
        }
    }
}
