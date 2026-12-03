package com.stepwise.feature.widget

import android.content.res.Configuration
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.glance.LocalContext
import androidx.glance.unit.ColorProvider
import com.stepwise.core.designsystem.theme.WidgetColorTokens

// Split out of StepwiseGlanceWidget.kt (detekt TooManyFunctions, DEV-028 CI) - the file-split
// precedent GoalReadUseCaseModule/GoalWriteUseCaseModule already established for the same rule.
//
// WidgetColorTokens.kt (:core:designsystem) is the one source of truth these read from - see
// that file's own KDoc for why a Glance consumer reads raw ARGB Ints, never a Compose ColorScheme
// directly. Glance 1.2.0's androidx.glance.unit.ColorProvider factory only takes a single Color
// (no day/night overload exists at this version, confirmed live against developer.android.com) -
// so day/night switching is done by hand via Configuration.UI_MODE_NIGHT_MASK, the same signal
// Compose's own isSystemInDarkTheme() reads from, rather than a Glance-provided shortcut.
@Composable
private fun dayNightColor(
    day: Color,
    night: Color,
): ColorProvider {
    val nightModeFlags = LocalContext.current.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    val isDark = nightModeFlags == Configuration.UI_MODE_NIGHT_YES
    return ColorProvider(if (isDark) night else day)
}

@Composable
internal fun widgetBackground(): ColorProvider =
    dayNightColor(Color(WidgetColorTokens.lightBackground), Color(WidgetColorTokens.darkBackground))

@Composable
internal fun widgetOnBackground(): ColorProvider =
    dayNightColor(Color(WidgetColorTokens.lightOnBackground), Color(WidgetColorTokens.darkOnBackground))

@Composable
internal fun widgetPrimary(): ColorProvider =
    dayNightColor(Color(WidgetColorTokens.lightPrimary), Color(WidgetColorTokens.darkPrimary))
