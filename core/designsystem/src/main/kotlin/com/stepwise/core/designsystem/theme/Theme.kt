package com.stepwise.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider

/**
 * The single entry point for Stepwise's visual identity (DEVELOPMENT_PROTOCOL.md
 * rule 20). Every screen wraps its content in this, never in a bare `MaterialTheme`
 * with inline colors/typography/shapes — that's exactly the per-screen drift this
 * module exists to prevent.
 */
@Composable
fun StepwiseTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    design: StepwiseDesign = StepwiseDesign.standard,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(StepwiseDesign.local provides design) {
        MaterialTheme(
            colorScheme = if (darkTheme) design.dark else design.light,
            typography = design.type,
            shapes = design.shapes,
            content = content,
        )
    }
}
