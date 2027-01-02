package com.stepwise.app.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.stepwise.app.R
import com.stepwise.app.design.Bar
import com.stepwise.app.design.BarOf
import com.stepwise.app.design.Card
import com.stepwise.app.design.CardBars
import com.stepwise.app.design.Divider
import com.stepwise.app.design.Legend
import com.stepwise.app.design.Note
import com.stepwise.app.design.Section
import com.stepwise.app.design.TABULAR
import com.stepwise.app.design.Txt
import com.stepwise.app.design.W600
import com.stepwise.app.design.W700
import com.stepwise.app.design.colors
import com.stepwise.app.design.tap
import com.stepwise.app.ui.Route
import com.stepwise.app.ui.form.SettingKey
import com.stepwise.app.ui.lists.More
import com.stepwise.app.ui.scene
import com.stepwise.domain.engine.DeedDays
import com.stepwise.domain.engine.Period
import com.stepwise.domain.engine.Stats
import com.stepwise.domain.engine.daysFrom
import com.stepwise.domain.engine.plusDays
import com.stepwise.domain.engine.weekStart
import com.stepwise.domain.model.Area
import com.stepwise.domain.model.MarkState
import kotlinx.datetime.LocalDate
import com.stepwise.domain.engine.Bar as DayBar

private const val WEEK = 7
private const val HALF = 0.5f

private val DayBar.share: Float get() = if (total == 0) 0f else done.toFloat() / total

/** How much was done of what was planned, day by day. A tap on a day opens that day. */
@Composable
internal fun Days(stats: Stats) {
    val scene = scene
    Card(padding = PaddingValues(16.dp)) {
        Txt(scene.text(R.string.stats_of, stats.done, stats.total), size = 26, weight = W700, line = 1.15f)
        Note(scene.words.range(stats.from, scene.moment.today, scene.moment.today), Modifier.padding(top = 2.dp))
        Spacer(Modifier.height(12.dp))
        when (stats.period) {
            Period.WEEK -> WeekBars(stats.bars)
            Period.MONTH -> MonthSquares(stats.bars)
            Period.YEAR -> YearBars(stats)
        }
    }
}

@Composable
private fun dayLabel(bar: DayBar): String =
    scene.text(R.string.stats_day, scene.words.dayAndDate(bar.from, scene.moment.today), bar.done, bar.total)

@Composable
private fun WeekBars(bars: List<DayBar>) =
    Row(Modifier.fillMaxWidth()) {
        val scene = scene
        bars.forEach { bar ->
            val label = dayLabel(bar)
            Column(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .tap { scene.go.day(bar.from, scene.moment.today) }
                    .padding(vertical = 4.dp)
                    .clearAndSetSemantics { contentDescription = label },
                Arrangement.spacedBy(5.dp),
                Alignment.CenterHorizontally,
            ) {
                Txt(scene.words.weekdayShort(bar.from.dayOfWeek), size = 13, color = colors.second)
                Box(
                    Modifier
                        .size(26.dp, 76.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.track),
                ) { Level(bar.share, colors.accent) }
                Txt("${bar.done}/${bar.total}", size = 15, weight = W600, maxLines = 1, features = TABULAR)
                Txt(bar.from.day.toString(), size = 13, color = colors.second)
            }
        }
    }

@Composable
private fun BoxScope.Level(
    share: Float,
    color: Color,
) = Box(
    Modifier
        .align(Alignment.BottomCenter)
        .fillMaxWidth()
        .fillMaxHeight(share)
        .background(color),
)

@Composable
private fun MonthSquares(bars: List<DayBar>) {
    val scene = scene
    val first = bars.first().from
    val start = first.weekStart(scene.data.settings.firstDayOfWeek)
    val byDay = bars.associateBy { it.from }
    val days = daysFrom(start, bars.last().to).toList()
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            days.take(WEEK).forEach {
                Txt(
                    scene.words.weekdayShort(it.dayOfWeek),
                    Modifier.weight(1f),
                    13,
                    color = colors.second,
                    align = TextAlign.Center,
                )
            }
        }
        days.chunked(WEEK).forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                week.forEach { day ->
                    val bar = byDay[day]
                    if (bar == null) Spacer(Modifier.weight(1f)) else DaySquare(bar, Modifier.weight(1f))
                }
                repeat(WEEK - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Note(scene.text(R.string.stats_darker), Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun DaySquare(
    bar: DayBar,
    modifier: Modifier,
) {
    val scene = scene
    val label = dayLabel(bar)
    val isFull = bar.total > 0 && bar.done == bar.total
    val color =
        if (isFull) {
            colors.accent
        } else if (bar.share >= HALF) {
            colors.barLight
        } else if (bar.done > 0) {
            colors.soft
        } else {
            colors.track
        }
    Box(
        modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(color)
            .tap { scene.go.day(bar.from, scene.moment.today) }
            .clearAndSetSemantics { contentDescription = label },
        Alignment.Center,
    ) { Txt(bar.from.day.toString(), size = 15, weight = W600, color = if (isFull) colors.onAccent else colors.ink) }
}

@Composable
private fun YearBars(stats: Stats) {
    val scene = scene
    val bars =
        stats.bars.map { bar ->
            val name = scene.words.monthShort(bar.from)
            val spoken = scene.text(R.string.chart_partly, name, bar.done, bar.partial)
            BarOf(name, "${bar.done + bar.partial}", bar.done.toDouble(), bar.partial.toDouble(), spoken)
        }
    Row(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(18.dp)) {
        Legend(scene.text(R.string.goal_done), stats.done.toString())
        Legend(scene.text(R.string.stats_partly), stats.partial.toString(), isLight = true)
    }
    CardBars(bars)
}

private const val ROWS = 6

/** Every deed under the sphere it belongs to: on which days it was done and how many times of how many. */
@Composable
internal fun DeedsByArea(stats: Stats) {
    val scene = scene
    Section(scene.text(R.string.stats_what))
    (Area.entries + null).forEach { area ->
        val deeds = stats.deeds.filter { it.area == area }
        if (deeds.isNotEmpty()) AreaDeeds(area, deeds, stats)
    }
    if (stats.period == Period.WEEK) Note(scene.text(R.string.stats_cells), Modifier.padding(4.dp, 10.dp, 4.dp, 0.dp))
}

@Composable
private fun AreaDeeds(
    area: Area?,
    deeds: List<DeedDays>,
    stats: Stats,
) {
    val scene = scene
    var limit by rememberSaveable { mutableIntStateOf(ROWS) }
    Row(
        Modifier.padding(start = 4.dp, top = 14.dp, bottom = 8.dp),
        Arrangement.spacedBy(8.dp),
        Alignment.CenterVertically,
    ) {
        val dot = if (area == null) colors.outline else colors.of(area)
        Spacer(Modifier.size(11.dp).clip(RoundedCornerShape(4.dp)).background(dot))
        Txt(if (area == null) scene.text(R.string.no_area) else scene.words.area(area), weight = W600)
    }
    Card {
        deeds.take(limit).forEachIndexed { at, deed ->
            if (at > 0) Divider()
            Deed(deed, stats)
        }
    }
    More(deeds.size - limit) { limit = Int.MAX_VALUE }
}

@Composable
private fun Deed(
    deed: DeedDays,
    stats: Stats,
) {
    val scene = scene
    val item = deed.item
    val goal = item.goalId?.let(scene.data.goals::get)?.takeIf { it.isLive }
    val isList = item.isList
    val under =
        when {
            goal != null -> scene.text(R.string.stats_goal, goal.title)
            isList -> scene.text(R.string.stats_list)
            else -> scene.words.capital(scene.words.repeat(item))
        }
    Column(Modifier.fillMaxWidth().tap { scene.go.history(item) }.padding(horizontal = 14.dp, vertical = 11.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Txt(item.title, Modifier.weight(1f), weight = W600)
            Txt(scene.text(R.string.of_count, deed.done, deed.total), weight = W600, features = TABULAR)
        }
        if (under.isNotEmpty()) Note(under, Modifier.padding(top = 1.dp))
        if (stats.period == Period.WEEK) {
            WeekCells(deed, stats.from)
        } else {
            Bar(deed.done.toDouble() / deed.total, Modifier.padding(top = 8.dp))
        }
        if (deed.area == null) {
            Box(
                Modifier.heightIn(min = 44.dp).tap { scene.go.to(Route.Edit(item.id, SettingKey.AREA.name)) },
                Alignment.CenterStart,
            ) { Txt(scene.text(R.string.stats_pick_area), size = 15, weight = W600, color = colors.accent) }
        }
    }
}

/** Full is done, half is partly done, an outline is not done, a dash is a day without this deed. */
@Composable
private fun WeekCells(
    deed: DeedDays,
    from: LocalDate,
) {
    val today = scene.moment.today
    Row(Modifier.fillMaxWidth().padding(top = 8.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
        for (shift in 0 until WEEK) {
            val day = from.plusDays(shift)
            val shape = RoundedCornerShape(4.dp)
            val cell = Modifier.weight(1f).height(14.dp).clip(shape)
            val state = deed.days[day]
            when {
                day !in deed.days ->
                    Box(cell, Alignment.Center) { Spacer(Modifier.size(8.dp, 2.dp).background(colors.outline)) }
                state == MarkState.DONE -> Spacer(cell.background(colors.accent))
                state == MarkState.PARTIAL ->
                    Box(cell.border(1.5.dp, colors.accent, shape)) { Level(HALF, colors.accent) }
                day == today -> Spacer(cell.background(colors.track))
                else -> Spacer(cell.border(1.5.dp, colors.outline, shape))
            }
        }
    }
}
