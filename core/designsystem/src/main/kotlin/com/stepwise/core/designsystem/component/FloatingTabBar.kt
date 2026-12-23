package com.stepwise.core.designsystem.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.stepwise.core.designsystem.theme.StepwiseDesign
import com.stepwise.core.designsystem.theme.StepwiseElevation
import com.stepwise.core.designsystem.theme.StepwiseSpacing

/**
 * DESIGN_HANDOFF.md §3's floating capsule tab bar, replacing the former `StepwiseBottomNavigation`
 * (removed, zero callers once this replaced it) + a screen-hidden FAB (owner-approved redesign,
 * 2026-12-11, §7.1/§7.3): the ＋ button now renders beside the tab capsule on every tab, including
 * Goals — no caller filters it out per route the way `StepwiseNavHost.kt`'s old
 * `QUICK_ADD_FAB_ROUTES` did.
 *
 * [quickAdd] is a single [StepwiseTopBarAction] rather than a raw `onClick`, for the same
 * compile-time content-description guarantee that type already gives [StepwiseTopBar].
 */
@Composable
fun StepwiseFloatingTabBar(
    items: List<StepwiseNavigationItem>,
    quickAdd: StepwiseTopBarAction,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.navigationBarsPadding()) {
        val compact = maxWidth < 320.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)
        val spacing = if (compact) StepwiseSpacing.extraSmall else StepwiseSpacing.small
        val design = StepwiseDesign.current
        Row(
            modifier = Modifier.padding(vertical = spacing, horizontal = if (compact) spacing else design.gutter),
            horizontalArrangement = Arrangement.spacedBy(if (compact) spacing else design.gap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                modifier = Modifier.weight(1f),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface,
                shadowElevation = StepwiseElevation.level2,
            ) {
                Row(Modifier.selectableGroup().padding(StepwiseSpacing.extraSmall)) {
                    items.forEach { item -> Tab(item, Modifier.weight(1f), compact) }
                }
            }
            FloatingActionButton(
                onClick = quickAdd.onClick,
                modifier = Modifier.size(if (compact) StepwiseSpacing.extraExtraLarge else BarSize),
                shape = CircleShape,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
            ) {
                Icon(quickAdd.icon, contentDescription = quickAdd.contentDescription, modifier = Modifier.size(28.dp))
            }
        }
    }
}

private val BarSize
    @Composable get() = StepwiseDesign.current.rhythm.tabHeight

@Composable
private fun Tab(
    item: StepwiseNavigationItem,
    modifier: Modifier,
    compact: Boolean,
) {
    val colors = MaterialTheme.colorScheme
    val ink = if (item.selected) colors.primary else colors.onSurfaceVariant
    Column(
        modifier =
            modifier
                .clip(CircleShape)
                .background(if (item.selected) ink.copy(alpha = 0.1f) else colors.surface)
                .selectable(selected = item.selected, role = Role.Tab, onClick = item.onClick)
                .heightIn(min = if (compact) StepwiseSpacing.extraExtraLarge else BarSize - StepwiseSpacing.small),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(item.icon, contentDescription = if (compact) item.iconContentDescription else null, tint = ink)
        if (!compact) {
            Text(
                text = item.label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                fontSize = 11.sp,
                letterSpacing = 0.sp,
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
