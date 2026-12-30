package com.stepwise.core.designsystem.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing

/**
 * Centralized animation timing (DESIGN_SYSTEM.md's "Animation" token category).
 * Compose animations respect the system animation duration scale.
 */
object StepwiseMotion {
    const val DURATION_SHORT_MS = 100
    const val DURATION_MEDIUM_MS = 300
    const val DURATION_LONG_MS = 500

    // Named per the DESIGN_HANDOFF.md §2 interactions they back, rather than reused from the
    // generic short/medium/long above - each of these is a specific, named product interaction
    // (check-circle fill, progress-bar growth, a cascade toast's auto-dismiss), not a generic tier.
    const val CHECK_RING_FILL_MS = 200
    const val PROGRESS_BAR_MS = 400
    const val TOAST_AUTO_DISMISS_MS = 3600

    // A toast carrying a tappable action needs longer than a read-only one - reading the message,
    // deciding, and reaching the action button takes more time than just reading a confirmation.
    const val ACTIONABLE_TOAST_AUTO_DISMISS_MS = 7000

    val StandardEasing: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EmphasizedEasing: Easing = CubicBezierEasing(0.2f, 0f, 0f, 1f)
}
