package com.stepwise.app.design

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.stepwise.domain.model.Area
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private const val LONG_TITLE = 11

/** The main thing a person has achieved: one large number that only grows. */
@Composable
fun Hero(
    title: String,
    under: String,
    fact: String = "",
    picture: (@Composable ColumnScope.() -> Unit)? = null,
) = Column(
    Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(24.dp))
        .background(colors.hero)
        .padding(start = 18.dp, end = 18.dp, top = 20.dp, bottom = 18.dp),
) {
    Txt(title, size = if (title.length < LONG_TITLE) 54 else 40, weight = W700, color = colors.onStrip, line = 1.05f)
    if (under.isNotEmpty()) Txt(under, Modifier.padding(top = 6.dp), 18, W500, colors.onStrip)
    if (fact.isNotEmpty()) Txt(fact, Modifier.padding(top = 8.dp), 15, color = colors.heroLight, line = 1.4f)
    picture?.let { Column(Modifier.padding(top = 16.dp), content = it) }
}

/** One bar: [value] is the full part, [light] the pale one above it. */
data class BarOf(
    val name: String,
    val label: String,
    val value: Double,
    val light: Double = 0.0,
    val spoken: String = "$name $label",
)

private const val CROWDED = 8

/** Bars that stand on one line; the numbers are above them, the names under them. */
@Composable
private fun Bars(
    bars: List<BarOf>,
    height: Dp,
    text: Color,
    names: Color,
    color: @Composable (Int) -> Color,
    light: Color = Color.Transparent,
) {
    val max = bars.maxOf { it.value + it.light }.coerceAtLeast(Double.MIN_VALUE)
    Row(
        Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = bars.joinToString(", ") { it.spoken } },
        verticalAlignment = Alignment.Bottom,
    ) {
        bars.forEachIndexed { at, bar ->
            Column(Modifier.weight(1f).padding(horizontal = 1.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                val size = if (bars.size > CROWDED) 11 else 13
                Txt(bar.label, size = size, weight = W600, color = text, maxLines = 1)
                val inside = Modifier.widthIn(max = 50.dp).fillMaxWidth().padding(horizontal = 3.dp)
                if (bar.light > 0) {
                    Spacer(
                        inside
                            .padding(top = 4.dp)
                            .height((height * (bar.light / max).toFloat()).coerceAtLeast(4.dp))
                            .clip(RoundedCornerShape(3.dp))
                            .background(light),
                    )
                }
                if (bar.value > 0) {
                    Spacer(
                        inside
                            .padding(top = if (bar.light > 0) 2.dp else 4.dp)
                            .height((height * (bar.value / max).toFloat()).coerceAtLeast(5.dp))
                            .clip(RoundedCornerShape(6.dp))
                            .background(color(at)),
                    )
                }
                Txt(
                    bar.name,
                    Modifier.padding(top = 6.dp),
                    size.coerceAtMost(12),
                    color = names,
                    align = TextAlign.Center,
                    line = 1.15f,
                    maxLines = 2,
                )
            }
        }
    }
}

/** Growth inside [Hero]: the last bar is the brightest. */
@Composable
fun HeroBars(bars: List<BarOf>) =
    Bars(bars, 74.dp, colors.onStrip, colors.heroSecond, {
        if (it ==
            bars.lastIndex
        ) {
            colors.heroLight
        } else {
            colors.heroBar
        }
    })

@Composable
fun CardBars(bars: List<BarOf>) = Bars(bars, 86.dp, colors.ink, colors.second, { colors.accent }, colors.barLight)

@Composable
fun Legend(
    name: String,
    value: String,
    isLight: Boolean = false,
) = Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
    Spacer(
        Modifier.size(12.dp).clip(RoundedCornerShape(4.dp)).background(if (isLight) colors.barLight else colors.accent),
    )
    Txt(name, size = 15, color = colors.second)
    Txt(value, size = 15, weight = W600)
}

private const val WEEK = 7
private const val YEAR_GAP = 0.18f

/**
 * Every day with something done is a filled square; empty days are not pointed out.
 * [levels]: 0 none, 1 some, 2 many.
 */
@Composable
fun DayDots(
    levels: List<Int>,
    label: String,
) {
    val none = colors.heroEmpty
    val some = colors.heroSome
    val many = colors.heroLight
    val weeks = (levels.size + WEEK - 1) / WEEK
    Canvas(
        Modifier
            .fillMaxWidth()
            .aspectRatio(weeks / WEEK.toFloat())
            .clearAndSetSemantics { contentDescription = label },
    ) {
        val step = size.width / weeks
        val side = step * (1 - YEAR_GAP)
        levels.forEachIndexed { at, level ->
            if (level < 0) return@forEachIndexed
            val color =
                if (level == 0) {
                    none
                } else if (level == 1) {
                    some
                } else {
                    many
                }
            val corner = Offset(at / WEEK * step, at % WEEK * step)
            drawRoundRect(color, corner, Size(side, side), CornerRadius(side / 4))
        }
    }
}

private const val FULL = 360f
private const val RINGS = 3
private const val GAP_DEGREES = 2f

/** The further a sector goes from the middle, the more was done in that sphere. No marks and no percents. */
@Composable
fun Wheel(
    counts: List<Int>,
    label: String,
) = Box(Modifier.fillMaxWidth(), Alignment.Center) {
    val fills = Area.entries.mapIndexed { at, area -> if (counts[at] > 0) colors.of(area) else colors.track }
    val line = colors.line
    Box(Modifier.size(260.dp).clearAndSetSemantics { contentDescription = label }) {
        val max = counts.max().coerceAtLeast(1)
        Canvas(Modifier.size(260.dp)) {
            val inner = 16.dp.toPx()
            val start = 22.dp.toPx()
            val outer = 96.dp.toPx()
            for (ring in 1..RINGS) drawCircle(line, start + (outer - start) * ring / RINGS, style = Stroke(1.dp.toPx()))
            val part = FULL / counts.size
            counts.forEachIndexed { at, count ->
                val from = -90f + part * at - part / 2 + GAP_DEGREES
                val far = if (count > 0) start + (outer - start) * sqrt(count / max.toFloat()) else start + 3.dp.toPx()
                val sector =
                    Path().apply {
                        arcTo(Rect(center, far), from, part - 2 * GAP_DEGREES, true)
                        arcTo(Rect(center, inner), from + part - 2 * GAP_DEGREES, -(part - 2 * GAP_DEGREES), false)
                        close()
                    }
                drawPath(sector, fills[at])
            }
        }
        Area.entries.forEachIndexed { at, area ->
            val angle = (-90 + FULL / counts.size * at) * PI / 180
            Icon(
                area.icon,
                Modifier.offset((118 + 115 * cos(angle)).dp, (118 + 115 * sin(angle)).dp),
                24.dp,
                if (counts[at] > 0) colors.of(area) else colors.second,
            )
        }
    }
}
