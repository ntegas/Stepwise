package com.stepwise.core.designsystem.theme

import androidx.compose.ui.graphics.toArgb

/**
 * The minimal, framework-agnostic subset of this module's own color tokens a Glance-based
 * consumer (`:feature:widget`, DEV-028) can actually use — raw ARGB `Int`s, not
 * `androidx.compose.ui.graphics.Color` or a Material3 `ColorScheme`, since Glance cannot render
 * full Compose Material3 components (`ARCHITECTURE.md` §19.1–19.2) and `:feature:widget` must
 * not depend on this module's own Compose-only internals just to read a handful of color values.
 *
 * Computed from [Indigo40]/[Indigo80]/[Neutral10]/[Neutral90]/[Neutral99] — the exact same
 * stops [StepwiseLightColorScheme]/[StepwiseDarkColorScheme] already use — so this object can
 * never silently drift from the real theme; changing the palette there changes these values in
 * the same commit, not independently. Only the three roles `:feature:widget` actually renders
 * with (primary/background/onBackground) are exposed - DEV-028 review (design, LOW) found the
 * original draft also exposed `lightOnPrimary`/`darkOnPrimary` with zero consumer; dropped
 * rather than kept speculatively, per this project's own "don't build ahead of a real need"
 * convention - add them back if/when a filled-button-style action chip actually needs one.
 */
object WidgetColorTokens {
    val lightPrimary: Int = Indigo40.toArgb()
    val lightBackground: Int = Neutral99.toArgb()
    val lightOnBackground: Int = Neutral10.toArgb()

    val darkPrimary: Int = Indigo80.toArgb()
    val darkBackground: Int = Neutral10.toArgb()
    val darkOnBackground: Int = Neutral90.toArgb()
}
