package com.stepwise.core.designsystem.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color

// DESIGN_HANDOFF.md §2 palette (owner-approved 2026-12-11 redesign) replaces the previous
// provisional indigo/teal placeholder for the LIGHT scheme. The DARK scheme is NOT designed by
// that handoff (its own §7.6 says so explicitly) - dark values below are a reasonable derived
// continuation of the previous placeholder's structure, not a real design pass; revisit once
// dark mode gets its own mockup.

// internal, not private, on these four only: WidgetColorTokens.kt (DEV-028) is the one other
// file in this module that needs to compute real ARGB Ints from them - every other color stop
// in this palette stays private, referenced only from the two ColorSchemes below.
internal val Indigo40 = Color(0xFF0B63E5) // accent, DESIGN_HANDOFF.md §2
internal val Indigo80 = Color(0xFF9EC5FF) // derived dark-theme primary, not in the handoff
internal val Indigo20 = Color(0xFF00205C)
private val Indigo90 = Color(0xFFD9E7FF)

private val Teal40 = Color(0xFF007F8A) // DESIGN_HANDOFF.md §2's "Lifestyle" life-area colour
private val Teal80 = Color(0xFF4FD8C4)
private val Teal20 = Color(0xFF00201B)
private val Teal90 = Color(0xFFA6F2E4)

private val Amber40 = Color(0xFFE08A00) // "partial" status colour, DESIGN_HANDOFF.md §2
private val Amber80 = Color(0xFFFFB870)
private val Amber20 = Color(0xFF2E1500)
private val Amber90 = Color(0xFFFFDDB8)

private val Red40 = Color(0xFFB3261E) // "danger / behind" status colour, DESIGN_HANDOFF.md §2
private val Red80 = Color(0xFFFFB4AB)
private val Red20 = Color(0xFF690005)
private val Red90 = Color(0xFFFFDAD6)

// Neutral10/90/99 are internal for the same WidgetColorTokens.kt reason as Indigo40/80/20 above.
internal val Neutral10 = Color(0xFF111114) // "label" (primary text), DESIGN_HANDOFF.md §2
private val Neutral20 = Color(0xFF303034)
internal val Neutral90 = Color(0xFFE4E2E6)
private val Neutral95 = Color(0xFFE7E7ED)
internal val Neutral99 = Color(0xFFF2F2F7) // "background (grouped)", DESIGN_HANDOFF.md §2

// New stops the previous palette had no equivalent for - light scheme only (DESIGN_HANDOFF.md
// §2's "surface"/"label secondary"/"separator"), since background and surface are now two
// different tones (grouped-list style) rather than the same Neutral99 serving both roles.
private val SurfaceLight = Color(0xFFFFFFFF)
private val LabelSecondaryLight = Color(0xFF6A6A70)
private val SeparatorLight = Color(0xFFEBEBF0)

/**
 * Status/semantic colours DESIGN_HANDOFF.md §2 names separately from the Material3 role
 * colours above (principle §1.5: "colour carries meaning" - blue=action, green=ahead,
 * orange=partial, red=risk). `danger` intentionally matches [StepwiseLightColorScheme]'s
 * `error`/[Red40] rather than duplicating a second red, since "risk/overdue" and M3's own
 * `error` role are the same concept here. Dark-mode variants are not designed yet (§7.6).
 */
object StepwiseStatusColors {
    val success = Color(0xFF197A32)
    val partial = Amber40
    val danger = Red40
}

/**
 * The example Life Areas DESIGN_HANDOFF.md §2 names a colour for (Health/Finance/Career/
 * Development/Relationships/Lifestyle). Stepwise's own `LifeArea` domain model has no colour
 * field (areas are user-created, not a fixed set) - these are offered as a rotating palette a
 * screen can index into by position, not a per-named-area lookup; adding a persisted colour
 * choice to `LifeArea` itself is a data-model decision this token file does not make.
 */
val StepwiseLifeAreaColors =
    listOf(
        Color(0xFF197A32), // Health
        Color(0xFFB25000), // Finance
        Color(0xFF0B63E5), // Career
        Color(0xFF8944AB), // Development
        Color(0xFFD30F45), // Relationships
        Color(0xFF007F8A), // Lifestyle
    )

// Dark-scheme-only "container" tones one step darker than their Neutral40
// equivalent would be — Material3's tonal system has no single named stop for
// these, so they're their own named constants rather than inline literals.
private val IndigoContainerDark = Color(0xFF1A3AA8)
private val TealContainerDark = Color(0xFF00504A)
private val AmberContainerDark = Color(0xFF6B3C00)
private val RedContainerDark = Color(0xFF93000A)

internal val StepwiseLightColorScheme =
    lightColorScheme(
        primary = Indigo40,
        onPrimary = Color.White,
        primaryContainer = Indigo90,
        onPrimaryContainer = Indigo20,
        secondary = Teal40,
        onSecondary = Color.White,
        secondaryContainer = Teal90,
        onSecondaryContainer = Teal20,
        tertiary = Amber40,
        onTertiary = Color.White,
        tertiaryContainer = Amber90,
        onTertiaryContainer = Amber20,
        error = Red40,
        onError = Color.White,
        errorContainer = Red90,
        onErrorContainer = Red20,
        background = Neutral99,
        onBackground = Neutral10,
        surface = SurfaceLight,
        surfaceContainerLow = SurfaceLight,
        onSurface = Neutral10,
        surfaceVariant = Neutral95,
        onSurfaceVariant = LabelSecondaryLight,
        outlineVariant = SeparatorLight,
    )

internal val StepwiseDarkColorScheme =
    darkColorScheme(
        primary = Indigo80,
        onPrimary = Indigo20,
        primaryContainer = IndigoContainerDark,
        onPrimaryContainer = Indigo90,
        secondary = Teal80,
        onSecondary = Teal20,
        secondaryContainer = TealContainerDark,
        onSecondaryContainer = Teal90,
        tertiary = Amber80,
        onTertiary = Amber20,
        tertiaryContainer = AmberContainerDark,
        onTertiaryContainer = Amber90,
        error = Red80,
        onError = Red20,
        errorContainer = RedContainerDark,
        onErrorContainer = Red90,
        background = Neutral10,
        onBackground = Neutral90,
        surface = Neutral10,
        surfaceContainerLow = Neutral20,
        onSurface = Neutral90,
        surfaceVariant = Neutral20,
        onSurfaceVariant = Neutral90,
    )
