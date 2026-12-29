package com.stepwise.core.designsystem.component

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
@OptIn(ExperimentalFoundationApi::class)
fun StepwisePageHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    leading: StepwiseTopBarAction? = null,
    actions: List<StepwiseTopBarAction> = emptyList(),
    aside: (@Composable () -> Unit)? = null,
    // A second, title-scoped way into the same action a visible icon in `actions` already
    // offers (e.g. Lists' "copy list") - lets a screen also trigger it straight from the
    // subject itself, without adding a permanent icon every other StepwisePageHeader caller
    // would otherwise inherit. `onTitleLongClickLabel` names that action for TalkBack, since
    // this component has no string resource of its own to describe what the caller's lambda does.
    onTitleLongClick: (() -> Unit)? = null,
    onTitleLongClickLabel: String? = null,
    // Anchored to the title block alone (not the whole header) so a caller's own DropdownMenu
    // or similar popup, passed here, visually originates from the element the user actually
    // touched rather than from the header's outer bounds.
    titleOverlay: (@Composable () -> Unit)? = null,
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
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (leading != null) StepwiseRoundAction(leading)
                Spacer(Modifier.weight(1f))
                actions.forEach { StepwiseRoundAction(it) }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                Column {
                    val titleModifier =
                        if (onTitleLongClick == null) {
                            Modifier
                        } else {
                            // A tap also triggers the same action as the long press: the title
                            // carries a ripple either way (combinedClickable's own indication, not
                            // something we chose to add separately), so a tap-only user still finds
                            // the action instead of hitting a ripple that resolves to nothing.
                            Modifier.combinedClickable(
                                onClick = onTitleLongClick,
                                onClickLabel = onTitleLongClickLabel,
                                onLongClick = onTitleLongClick,
                                onLongClickLabel = onTitleLongClickLabel,
                            )
                        }
                    Text(
                        title,
                        modifier = titleModifier,
                        style = MaterialTheme.typography.headlineLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (subtitle != null) {
                        Text(
                            subtitle,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                titleOverlay?.invoke()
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
