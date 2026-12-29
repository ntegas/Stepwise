package com.stepwise.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.stepwise.core.designsystem.theme.StepwiseDesign

@Composable
fun StepwisePageHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: StepwiseTopBarAction? = null,
    actions: List<StepwiseTopBarAction> = emptyList(),
    aside: (@Composable () -> Unit)? = null,
    // Anchored to the actions row alone (not the whole header) so a caller's own DropdownMenu
    // or similar popup, passed here, visually originates from the icon the user actually
    // touched rather than from the header's outer bounds.
    actionsOverlay: (@Composable () -> Unit)? = null,
) {
    val design = StepwiseDesign.current
    Column(modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = design.gutter, vertical = design.gap)) {
        if (title.isBlank() && subtitle == null) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (leading != null) StepwiseRoundAction(leading)
                Spacer(Modifier.weight(1f))
                actions.forEach { StepwiseRoundAction(it) }
                aside?.invoke()
            }
            return@Column
        }
        if (leading != null || actions.isNotEmpty()) {
            Box {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (leading != null) StepwiseRoundAction(leading)
                    Spacer(Modifier.weight(1f))
                    actions.forEach { StepwiseRoundAction(it) }
                }
                actionsOverlay?.invoke()
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                // Native long-press text selection, the same as any other on-screen text - this
                // is the one, universal way into copying part or all of a title, so no caller
                // wires its own long-press action on the title anymore (see TaskListsScreen's
                // own history for the conflict that created).
                SelectionContainer {
                    Text(
                        title,
                        style = MaterialTheme.typography.headlineLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (subtitle != null) {
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            aside?.invoke()
        }
    }
}

@Composable
fun StepwiseRoundAction(
    action: StepwiseTopBarAction,
    modifier: Modifier = Modifier,
) {
    IconButton(onClick = action.onClick, modifier = modifier.size(StepwiseDesign.current.rhythm.touchTarget)) {
        Surface(
            modifier = Modifier.size(StepwiseDesign.current.rhythm.control),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(action.icon, action.contentDescription, tint = MaterialTheme.colorScheme.primary)
            }
        }
    }
}
