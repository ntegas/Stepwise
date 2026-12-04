package com.stepwise.core.designsystem.component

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
