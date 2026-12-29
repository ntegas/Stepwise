package com.stepwise.core.designsystem.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Replace the visual preset at the app root. Layout components consume the same roles as Material. */
data class StepwiseDesign(
    val light: ColorScheme = StepwiseLightColorScheme,
    val dark: ColorScheme = StepwiseDarkColorScheme,
    val type: Typography = StepwiseTypography,
    val shapes: Shapes = StepwiseShapes,
    val palette: DesignPalette = DesignPalette(),
    val rhythm: DesignRhythm = DesignRhythm(),
) {
    val navy get() = palette.navy
    val onNavy get() = palette.onNavy
    val ink get() = palette.ink
    val onInk get() = palette.onInk
    val gutter get() = rhythm.gutter
    val gap get() = rhythm.gap
    val rowPadding get() = rhythm.rowPadding

    companion object {
        val standard = StepwiseDesign()
        internal val local = staticCompositionLocalOf { standard }
        val current: StepwiseDesign
            @Composable get() = local.current
    }
}

private const val NIGHT_BLUE = 0xFF14213D
private const val GOAL_AMBER = 0xFFB25000

data class DesignPalette(
    val navy: Color = Color(NIGHT_BLUE),
    val onNavy: Color = Color.White,
    val ink: Color = Neutral10,
    val onInk: Color = Color.White,
    val goal: Color = Color(GOAL_AMBER),
)

data class DesignRhythm(
    val gutter: Dp = 16.dp,
    val gap: Dp = 12.dp,
    val rowPadding: Dp = 12.dp,
    val tile: Dp = 40.dp,
    val control: Dp = 44.dp,
    val field: Dp = 56.dp,
    val tabHeight: Dp = 64.dp,
    val segment: Dp = 38.dp,
    val touchTarget: Dp = 48.dp,
    val actionHeight: Dp = 54.dp,
    val progressHeight: Dp = 6.dp,
)
