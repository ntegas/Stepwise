package com.stepwise.core.designsystem.component

import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector

/**
 * An icon-only [StepwiseTopBar] affordance. Bundling the icon, its content description, and its
 * `onClick` into one value (DEV-033 review, a11y audit) replaces three independently-nullable
 * parameters that could, in principle, disagree (an icon supplied with no content description) —
 * DESIGN_SYSTEM.md's own accessibility requirement ("every icon-only control gets a real content
 * description") is now a compile-time guarantee instead of a comment next to a nullable default.
 */
data class StepwiseTopBarAction(
    val icon: ImageVector,
    val contentDescription: String,
    val onClick: () -> Unit,
)

/**
 * The one top bar every screen uses (DEVELOPMENT_PROTOCOL.md rule 20) — a
 * screen never assembles its own `TopAppBar` with ad hoc styling.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StepwiseTopBar(
    title: String,
    modifier: Modifier = Modifier,
    navigationAction: StepwiseTopBarAction? = null,
    action: StepwiseTopBarAction? = null,
    scrollBehavior: TopAppBarScrollBehavior? = null,
) {
    CenterAlignedTopAppBar(
        title = { Text(title) },
        modifier = modifier,
        navigationIcon = {
            navigationAction?.let { nav ->
                IconButton(onClick = nav.onClick) {
                    Icon(imageVector = nav.icon, contentDescription = nav.contentDescription)
                }
            }
        },
        actions = {
            // A single generic trailing action slot (DEV-030's own first caller: a Settings
            // entry point from the Today screen) - not Settings-specific, so any future screen
            // needing one trailing icon reuses this instead of assembling its own TopAppBar
            // (this file's own "the one top bar every screen uses" rule).
            action?.let { act ->
                IconButton(onClick = act.onClick) {
                    Icon(imageVector = act.icon, contentDescription = act.contentDescription)
                }
            }
        },
        scrollBehavior = scrollBehavior,
    )
}
