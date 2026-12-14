package com.stepwise.core.designsystem.component

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** TabBar.dc.html paths with explicit SVG arc flag separators for Android. */
object StepwiseTabIcons {
    private const val SIZE = 24f
    private const val RING = "M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0 -18z"
    val today = outline("Today", RING + "M8 12.5l3 3 5-6")
    val goals = outline("Goals", RING + "M12 8a4 4 0 1 0 0 8 4 4 0 0 0 0 -8z")
    val plan =
        outline(
            "Plan",
            "M5 6h14a1 1 0 0 1 1 1v12a1 1 0 0 1 -1 1H5a1 1 0 0 1 -1 -1V7a1 1 0 0 1 1 -1zM4 10h16M9 3v4M15 3v4",
        )
    val progress = outline("Progress", "M5 20v-6M12 20V6M19 20V10")
    val add = outline("Add", "M12 5v14M5 12h14", 2.2f)

    private fun outline(
        name: String,
        data: String,
        stroke: Float = 1.9f,
    ): ImageVector =
        ImageVector
            .Builder(name, 24.dp, 24.dp, SIZE, SIZE)
            .addPath(
                pathData = addPathNodes(data),
                stroke = SolidColor(Color.Black),
                strokeLineWidth = stroke,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ).build()
}
