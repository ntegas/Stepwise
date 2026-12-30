package com.stepwise.app.ui.past

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.stepwise.app.R
import com.stepwise.app.design.Bar
import com.stepwise.app.design.BarOf
import com.stepwise.app.design.Card
import com.stepwise.app.design.Divider
import com.stepwise.app.design.Hero
import com.stepwise.app.design.HeroBars
import com.stepwise.app.design.Icon
import com.stepwise.app.design.Note
import com.stepwise.app.design.Section
import com.stepwise.app.design.Txt
import com.stepwise.app.design.W500
import com.stepwise.app.design.W600
import com.stepwise.app.design.W700
import com.stepwise.app.design.colors
import com.stepwise.app.text.WayWords
import com.stepwise.app.ui.Scene
import com.stepwise.app.ui.lists.More
import com.stepwise.app.ui.scene
import com.stepwise.domain.engine.Milestone
import com.stepwise.domain.engine.Way
import com.stepwise.domain.model.Measure
import com.stepwise.domain.model.Metric

val Scene.wayWords: WayWords get() = WayWords(words, moment.today)

/** The same parts for a goal, a deed and anything a person thinks up: the number, then and now, milestones, records. */
@Composable
fun WayParts(
    way: Way,
    measure: Measure,
) = Column {
    WayHero(way, measure)
    Changed(way, measure)
    Milestones(way.milestones, measure, way.value)
    if (way.isLong) {
        Records(way, measure)
    } else {
        Note(scene.text(R.string.records_later), Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp))
    }
}

@Composable
private fun WayHero(
    way: Way,
    measure: Measure,
) {
    val scene = scene
    val words = scene.wayWords
    val bars =
        way.growth.map {
            BarOf(
                words.span(way, it.from, isShort = true),
                words.bar(it.value),
                it.value.coerceAtLeast(0.0),
            )
        }
    val fact = words.fact(way, measure, scene.data.settings.currency)
    Hero(words.title(measure, way.value), words.since(way, measure.unit), fact) {
        if (bars.size > 1) HeroBars(bars)
    }
}

/** Only when there is more now than at the start. */
@Composable
private fun Changed(
    way: Way,
    measure: Measure,
) {
    val scene = scene
    val words = scene.wayWords
    val (first, last) = way.change ?: return
    Section(scene.text(R.string.was_and_now))
    Card(padding = PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 14.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            listOf(first, last).forEachIndexed { at, span ->
                if (at == 1) Icon(Icon.Next, size = 18.dp, color = colors.second)
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(if (at == 1) colors.soft else colors.back)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                ) {
                    val color = if (at == 1) colors.accent else colors.second
                    Txt(words.span(way, span.from, isShort = false), size = 14, color = color)
                    val value = scene.words.value(measure.copy(unit = ""), span.value)
                    Txt(value, Modifier.padding(top = 2.dp), 25, W700, if (at == 1) colors.accent else colors.ink)
                }
            }
        }
        Txt(
            words.change(measure, first.value, last.value),
            Modifier.padding(start = 2.dp, end = 2.dp, top = 12.dp),
            weight = W500,
        )
    }
}

/** What is behind, the newest first, and the nearest one ahead with how much is left. */
@Composable
fun Milestones(
    all: List<Milestone>,
    measure: Measure,
    value: Double,
    shown: Int = SHOWN,
) {
    val scene = scene
    val words = scene.wayWords
    var limit by rememberSaveable { mutableIntStateOf(shown) }
    val reached = all.filter { it.reachedOn != null }
    val passed = reached.takeLast(limit).asReversed()
    val next = all.firstOrNull { it.reachedOn == null }
    if (passed.isEmpty() && next == null) return
    Section(scene.text(if (passed.isEmpty()) R.string.milestone_first else R.string.milestones))
    Card {
        passed.forEachIndexed { at, stone ->
            val first =
                when (measure.metric) {
                    Metric.TIMES -> R.string.milestone_start
                    Metric.NONE -> R.string.milestone_deed
                    else -> null
                }
            val name =
                first?.takeIf { stone.value == 1.0 }?.let { scene.text(it) } ?: words.title(measure, stone.value)
            StoneRow(name, stone.reachedOn?.let { scene.words.date(it, scene.moment.today) }.orEmpty(), at == 0)
        }
        next?.let {
            if (passed.isNotEmpty()) Divider()
            NextStone(
                words.title(measure, it.value),
                scene.words.exact(measure.copy(unit = ""), it.value - value),
                value / it.value,
            )
        }
    }
    // The page of a goal shows fewer: the rest are in its history.
    if (shown == SHOWN) More(reached.size - limit) { limit = Int.MAX_VALUE }
}

private const val SHOWN = 3

@Composable
fun StoneRow(
    name: String,
    day: String,
    isFirst: Boolean,
) = Column {
    if (!isFirst) Divider()
    Row(
        Modifier.fillMaxWidth().heightIn(min = 54.dp).padding(horizontal = 14.dp, vertical = 6.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Box(Modifier.size(34.dp).clip(CircleShape).background(colors.accent), Alignment.Center) {
            Icon(Icon.Star, size = 19.dp, color = colors.onAccent)
        }
        Txt(name, Modifier.weight(1f), 17, W600)
        Txt(day, size = 15, color = colors.second)
    }
}

@Composable
fun NextStone(
    name: String,
    left: String,
    share: Double,
) = Column(Modifier.padding(start = 14.dp, end = 14.dp, top = 12.dp, bottom = 14.dp)) {
    Row(Modifier.fillMaxWidth().padding(bottom = 9.dp), Arrangement.spacedBy(12.dp)) {
        Txt(scene.text(R.string.milestone_next, name), Modifier.weight(1f))
        Txt(scene.text(R.string.milestone_left, left), weight = W600, color = colors.accent)
    }
    Bar(share)
}

/** The person against themselves: the best month, week and single time. */
@Composable
private fun Records(
    way: Way,
    measure: Measure,
) {
    val scene = scene
    val words = scene.wayWords
    val isMoney = measure.metric == Metric.MONEY
    val show = { value: Double ->
        if (isMoney) scene.words.gain(measure, value) else scene.words.exact(measure.copy(unit = ""), value)
    }
    val withWeek = measure.metric == Metric.TIME || measure.metric == Metric.TIMES
    val once = if (measure.metric == Metric.TIME) R.string.best_longest else R.string.best_most
    val rows =
        listOfNotNull(
            way.bestMonth?.let { Triple(R.string.best_month, words.bestMonth(it), show(it.value)) },
            way.bestWeek?.takeIf { withWeek }?.let { Triple(R.string.best_week, words.bestWeek(it), show(it.value)) },
            way.bestOnce
                ?.takeIf { measure.metric != Metric.TIMES }
                ?.let { Triple(once, scene.words.date(it.from, scene.moment.today), show(it.value)) },
        )
    if (rows.isEmpty()) return
    Section(scene.text(R.string.records))
    Card {
        rows.forEachIndexed { at, (name, day, value) ->
            if (at > 0) Divider()
            Row(
                Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 14.dp, vertical = 7.dp),
                Arrangement.spacedBy(12.dp),
                Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Txt(scene.text(name))
                    Note(day, Modifier.padding(top = 2.dp))
                }
                Txt(value, size = 19, weight = W700, color = colors.accent)
            }
        }
    }
}
