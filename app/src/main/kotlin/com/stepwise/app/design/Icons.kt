package com.stepwise.app.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The icons of the design, drawn on a 24 by 24 field. The path is SVG path data. */
enum class Icon(
    val path: String,
    val filled: Boolean = false,
) {
    Back(
        "M19 12H5M11 6l-6 6 6 6",
    ),
    Bell(
        "M6 16.5V11a6 6 0 0 1 12 0v5.5l1.5 1.5h-15zM10 20.5h4",
    ),
    Book(
        "M12 6.5C9.5 5 7 4.8 4 5v13c3-.2 5.5 0 8 1.5 2.5-1.5 5-1.7 8-1.5V5c-3-.2-5.5 0-8 1.5zM12 " +
            "6.5v13",
    ),
    Box(
        "M4 5h16v4H4zM5.5 9v11h13V9M10 13h4",
    ),
    Calendar(
        "M6.5 5.5h11a2.5 2.5 0 0 1 2.5 2.5v9.5a2.5 2.5 0 0 1 -2.5 2.5h-11a2.5 2.5 0 0 1 -2.5 -2.5" +
            "v-9.5a2.5 2.5 0 0 1 2.5 -2.5z M4 10.5h16M8.5 3v4M15.5 3v4",
    ),
    Check(
        "M5 12.5l4.5 4.5L19 7.5",
    ),
    Clock(
        "M3.5 12a8.5 8.5 0 1 0 17 0a8.5 8.5 0 1 0 -17 0z M12 7.5V12l3 2",
    ),
    Close(
        "M6 6l12 12M18 6L6 18",
    ),
    Cloud(
        "M7 18a4 4 0 0 1 0 -8 5.5 5.5 0 0 1 10.5 1.5A3.3 3.3 0 0 1 17 18zM4 4l16 16",
    ),
    Copy(
        "M10 8h8a2 2 0 0 1 2 2v8a2 2 0 0 1 -2 2h-8a2 2 0 0 1 -2 -2v-8a2 2 0 0 1 2 -2z M16 8V4H4v1" +
            "2h4",
    ),
    Down(
        "M5 9l7 7 7-7",
    ),
    Drag(
        "M6 9h12M6 15h12",
    ),
    Edit(
        "M5 19l1-4L16 5l3 3L9 18z",
    ),
    Flag(
        "M6 21V4h11l-2.5 4L17 12H6",
    ),
    Gear(
        "M8.8 12a3.2 3.2 0 1 0 6.4 0a3.2 3.2 0 1 0 -6.4 0z M12 3v3M12 18v3M3 12h3M18 12h3M5.6 5.6" +
            "l2.2 2.2M16.2 16.2l2.2 2.2M18.4 5.6l-2.2 2.2M7.8 16.2l-2.2 2.2",
    ),
    Goal(
        "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0z M7.8 12a4.2 4.2 0 1 0 8.4 0a4.2 4.2 0 1 0 -8.4 0z",
    ),
    Grow(
        "M12 20v-9M12 11c0-4 2.5-6 7-6 0 4-2.5 6-7 6zM12 14c0-3-2-5-6.5-5 0 3.5 2.5 5 6.5 5z",
    ),
    Health(
        "M12 20C6 15.5 3.5 12.5 3.5 9A4.3 4.3 0 0 1 12 7.5 4.3 4.3 0 0 1 20.5 9c0 3.5-2.5 6.5-8.5" +
            " 11z",
    ),
    Home(
        "M4 11.5L12 5l8 6.5V20H4zM10 20v-5h4v5",
    ),
    Info(
        "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0z M12 11v5.5M12 7.6v.2",
    ),
    List(
        "M9.5 6.5H20M9.5 12H20M9.5 17.5H20 M3.8 6.5a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0z M3." +
            "8 12a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0z M3.8 17.5a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1" +
            " 0 -2.4 0z",
    ),
    Money(
        "M6 6.5h12a2.5 2.5 0 0 1 2.5 2.5v7a2.5 2.5 0 0 1 -2.5 2.5h-12a2.5 2.5 0 0 1 -2.5 -2.5v-7a" +
            "2.5 2.5 0 0 1 2.5 -2.5z M15 12.5h2M3.5 10h17",
    ),
    More(
        "M10.8 5.5a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0z M10.8 12a1.2 1.2 0 1 0 2.4 0a1.2 1.2" +
            " 0 1 0 -2.4 0z M10.8 18.5a1.2 1.2 0 1 0 2.4 0a1.2 1.2 0 1 0 -2.4 0z",
    ),
    Next(
        "M9 5l7 7-7 7",
    ),
    Note(
        "M6 3.5h9l4 4v13H6zM9.5 11h6M9.5 14.5h6M9.5 18h3.5",
    ),
    Pause(
        "M8.5 6v12M15.5 6v12",
    ),
    People(
        "M5.5 9a3 3 0 1 0 6 0a3 3 0 1 0 -6 0z M13.5 10a2.5 2.5 0 1 0 5 0a2.5 2.5 0 1 0 -5 0z M3 1" +
            "9c0-3.5 2.5-5.5 5.5-5.5S14 15.5 14 19M15.5 14.5c3 0 5 1.5 5 4.5",
    ),
    Play(
        "M8 5.5v13l10.5-6.5z",
        filled = true,
    ),
    Plus(
        "M12 5v14M5 12h14",
    ),
    Prev(
        "M15 5l-7 7 7 7",
    ),
    Repeat(
        "M5 11V9.5A3.5 3.5 0 0 1 8.5 6H19M16 3l3 3-3 3M19 13v1.5A3.5 3.5 0 0 1 15.5 18H5M8 21l-3-" +
            "3 3-3",
    ),
    Search(
        "M4.5 11a6.5 6.5 0 1 0 13 0a6.5 6.5 0 1 0 -13 0z M16 16l4.5 4.5",
    ),
    Skip(
        "M6 6l8 6-8 6zM18 6v12",
    ),
    Star(
        "M12 3.6l2.6 5.3 5.8.8-4.2 4.1 1 5.8L12 16.9l-5.2 2.7 1-5.8-4.2-4.1 5.8-.8z",
    ),
    Stats(
        "M5 20V11M12 20V4M19 20v-6",
    ),
    Steps(
        "M4 19h5v-5h5V9h6",
    ),
    Stop(
        "M8.5 7h7a1.5 1.5 0 0 1 1.5 1.5v7a1.5 1.5 0 0 1 -1.5 1.5h-7a1.5 1.5 0 0 1 -1.5 -1.5v-7a1." +
            "5 1.5 0 0 1 1.5 -1.5z",
        filled = true,
    ),
    Sun(
        "M8 12a4 4 0 1 0 8 0a4 4 0 1 0 -8 0z M12 3v2.5M12 18.5V21M3 12h2.5M18.5 12H21M5.6 5.6l1.8" +
            " 1.8M16.6 16.6l1.8 1.8M18.4 5.6l-1.8 1.8M7.4 16.6l-1.8 1.8",
    ),
    Today(
        "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0z M8 12.3l2.8 2.8L16 9.6",
    ),
    Trash(
        "M5 7h14M9.5 7V4.5h5V7M7 7l1 13h8l1-13",
    ),
    Up(
        "M5 15l7-7 7 7",
    ),
    UpDown(
        "M12 4v16M7.5 8.5L12 4l4.5 4.5M7.5 15.5L12 20l4.5-4.5",
    ),
    Wheel(
        "M3 12a9 9 0 1 0 18 0a9 9 0 1 0 -18 0z M12 3v18M3 12h18",
    ),
    Work(
        "M5.5 8h13a2 2 0 0 1 2 2v7.5a2 2 0 0 1 -2 2h-13a2 2 0 0 1 -2 -2v-7.5a2 2 0 0 1 2 -2z M9 8" +
            "V5h6v3M3.5 13h17",
    ),
}

private const val FIELD = 24f

@Composable
fun Icon(
    icon: Icon,
    modifier: Modifier = Modifier,
    size: Dp = 22.dp,
    color: Color = colors.ink,
    weight: Float = 1.9f,
) {
    val path = remember(icon) { PathParser().parsePathString(icon.path).toPath() }
    Canvas(modifier.size(size)) {
        scale(this.size.width / FIELD, pivot = Offset.Zero) {
            drawPath(path, color, style = Stroke(weight, cap = StrokeCap.Round, join = StrokeJoin.Round))
            if (icon.filled) drawPath(path, color, style = Fill)
        }
    }
}
