package com.stepwise.core.designsystem.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    Row(
        modifier = modifier.padding(horizontal = StepwiseSpacing.medium, vertical = StepwiseSpacing.small),
        horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Surface(
            modifier = Modifier.weight(1f),
            shape = MaterialTheme.shapes.extraLarge,
            tonalElevation = StepwiseElevation.level2,
        ) {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                items.forEach { item ->
                    NavigationBarItem(
                        selected = item.selected,
                        onClick = item.onClick,
                        icon = { Icon(item.icon, contentDescription = item.iconContentDescription) },
                        label = { Text(item.label) },
                    )
                }
            }
        }
        FloatingActionButton(
            onClick = quickAdd.onClick,
            modifier = Modifier.size(StepwiseSpacing.extraExtraLarge),
            shape = MaterialTheme.shapes.extraLarge,
        ) {
            Icon(quickAdd.icon, contentDescription = quickAdd.contentDescription)
        }
    }
}
