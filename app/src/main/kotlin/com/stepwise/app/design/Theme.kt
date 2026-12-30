package com.stepwise.app.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.stepwise.app.R
import com.stepwise.domain.model.Area
import com.stepwise.domain.model.ThemeMode

/** Colors of the approved design. A screen never writes a color of its own. */
@Immutable
data class Palette(
    val ink: Color,
    val second: Color,
    val line: Color,
    val back: Color,
    val card: Color,
    val accent: Color,
    val onAccent: Color,
    val soft: Color,
    val warn: Color,
    val warnSoft: Color,
    /** The outline of an empty circle or field. */
    val outline: Color,
    val track: Color,
    val isDark: Boolean,
) {
    /** The dark panel for the big number that only grows, the timer line and "Вернуть". The same in both themes. */
    val hero = Color(0xFF0B4F41)
    val heroLight = Color(0xFF8FE0CC)
    val heroSecond = Color(0xFFCFE6DF)
    val heroBar = Color(0xFF3F8573)
    val heroSome = Color(0xFF5FAF9B)
    val heroEmpty = Color(0xFF1B6353)

    /** "Частично" next to the accent in a chart. */
    val barLight = if (isDark) Color(0xFF35695D) else Color(0xFF8CC4B5)
    val strip = if (isDark) Color(0xFF2F2F31) else Color(0xFF15211C)
    val onStrip = Color(0xFFFFFFFE)
    val stripAccent = Color(0xFF5CC7AE)

    fun of(area: Area): Color = if (isDark) DARK_AREAS.getValue(area) else LIGHT_AREAS.getValue(area)
}

val LightPalette =
    Palette(
        ink = Color(0xFF15211D),
        second = Color(0xFF53605B),
        line = Color(0xFFE1E6E3),
        back = Color(0xFFEEF1EF),
        card = Color(0xFFFFFFFF),
        accent = Color(0xFF0B6B57),
        onAccent = Color(0xFFFFFFFF),
        soft = Color(0xFFDCEBE6),
        warn = Color(0xFFA13F0C),
        warnSoft = Color(0xFFFBE8DC),
        outline = Color(0xFF7C8984),
        track = Color(0xFFDDE3E0),
        isDark = false,
    )

val DarkPalette =
    Palette(
        ink = Color(0xFFF1F1F1),
        second = Color(0xFFB0B0B3),
        line = Color(0xFF383839),
        back = Color(0xFF121212),
        card = Color(0xFF1E1E1F),
        accent = Color(0xFF5CC7AE),
        onAccent = Color(0xFF121212),
        soft = Color(0xFF23332F),
        warn = Color(0xFFF2A477),
        warnSoft = Color(0xFF3A241A),
        outline = Color(0xFF8A8A8D),
        track = Color(0xFF2A2A2B),
        isDark = true,
    )

private val LIGHT_AREAS =
    mapOf(
        Area.HEALTH to Color(0xFFB3261E),
        Area.MONEY to Color(0xFF7A5A00),
        Area.CAREER to Color(0xFF1F55B5),
        Area.RELATIONSHIPS to Color(0xFFA32A6B),
        Area.FAMILY to Color(0xFF8A4510),
        Area.EDUCATION to Color(0xFF5B3FB0),
        Area.GROWTH to Color(0xFF2F6B1E),
        Area.LIFESTYLE to Color(0xFF00697A),
    )

private val DARK_AREAS =
    mapOf(
        Area.HEALTH to Color(0xFFF2938C),
        Area.MONEY to Color(0xFFE0BC55),
        Area.CAREER to Color(0xFF8FB4F5),
        Area.RELATIONSHIPS to Color(0xFFEE94C3),
        Area.FAMILY to Color(0xFFE3A673),
        Area.EDUCATION to Color(0xFFB9A4F2),
        Area.GROWTH to Color(0xFF93CB80),
        Area.LIFESTYLE to Color(0xFF6CC8D8),
    )

val Area.icon: Icon
    get() =
        when (this) {
            Area.HEALTH -> Icon.Health
            Area.MONEY -> Icon.Money
            Area.CAREER -> Icon.Work
            Area.RELATIONSHIPS -> Icon.People
            Area.FAMILY -> Icon.Home
            Area.EDUCATION -> Icon.Book
            Area.GROWTH -> Icon.Grow
            Area.LIFESTYLE -> Icon.Sun
        }

private fun golos(weight: FontWeight) =
    Font(R.font.golos_text, weight, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

val Golos =
    FontFamily(golos(FontWeight.Normal), golos(FontWeight.Medium), golos(FontWeight.SemiBold), golos(FontWeight.Bold))

private val LocalPalette = staticCompositionLocalOf { LightPalette }

val colors: Palette
    @Composable
    @ReadOnlyComposable
    get() = LocalPalette.current

@Composable
fun StepwiseTheme(
    mode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val isDark =
        when (mode) {
            ThemeMode.SYSTEM -> isSystemInDarkTheme()
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }
    CompositionLocalProvider(LocalPalette provides if (isDark) DarkPalette else LightPalette, content = content)
}
