package com.stepwise.app.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.stepwise.app.R
import com.stepwise.app.design.Bar
import com.stepwise.app.design.BarOf
import com.stepwise.app.design.Button
import com.stepwise.app.design.Card
import com.stepwise.app.design.CardBars
import com.stepwise.app.design.DayDots
import com.stepwise.app.design.Divider
import com.stepwise.app.design.Empty
import com.stepwise.app.design.Head
import com.stepwise.app.design.Hero
import com.stepwise.app.design.Icon
import com.stepwise.app.design.Legend
import com.stepwise.app.design.Note
import com.stepwise.app.design.Section
import com.stepwise.app.design.Segments
import com.stepwise.app.design.Txt
import com.stepwise.app.design.W500
import com.stepwise.app.design.W600
import com.stepwise.app.design.Wheel
import com.stepwise.app.design.colors
import com.stepwise.app.design.tap
import com.stepwise.app.text.StatsWords
import com.stepwise.app.ui.Page
import com.stepwise.app.ui.Route
import com.stepwise.app.ui.Scene
import com.stepwise.app.ui.Tab
import com.stepwise.app.ui.lists.More
import com.stepwise.app.ui.past.wayWords
import com.stepwise.app.ui.scene
import com.stepwise.domain.engine.Period
import com.stepwise.domain.engine.Proud
import com.stepwise.domain.engine.Stats
import com.stepwise.domain.engine.daysFrom
import com.stepwise.domain.engine.weekStart
import com.stepwise.domain.model.Area
import kotlinx.datetime.DayOfWeek

private val Scene.statsWords: StatsWords get() = StatsWords(words, wayWords, moment.today)

private const val ROWS = 6

/** What was done and what it was given to: the last 7 days, 30 days or the year. */
@Composable
fun StatsPage() {
    val scene = scene
    var at by rememberSaveable { mutableIntStateOf(0) }
    val stats = remember(scene, at) { Stats(scene.data, scene.moment.today, Period.entries[at]) }
    Page {
        Head(scene.text(R.string.statistics), { scene.go.back() }, scene.text(R.string.back))
        if (stats.since == null) {
            Empty(Icon.Stats, scene.text(R.string.stats_empty), scene.text(R.string.stats_empty_text), top = 96) {
                Button(scene.text(R.string.open_today), Modifier.width(260.dp)) { scene.go.tab(Tab.TODAY) }
            }
            return@Page
        }
        Segments(scene.words.array(R.array.periods).toList(), at, Modifier.padding(bottom = 14.dp)) { at = it }
        val words = scene.statsWords
        Hero(scene.words.count(R.plurals.deeds, stats.done), words.sub(stats), words.fact(stats)) {
            if (stats.period == Period.YEAR) Year(stats)
        }
        ProudRows(stats)
        Balance(stats)
        Deeds(stats)
        Time(stats)
        Goals(stats)
        Lists(stats)
        Note(scene.text(R.string.stats_note), Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp))
    }
}

private const val MANY = 3
private const val BEFORE = -1

/** A square for each day since the first one; the brighter ones had many deeds. */
@Composable
private fun Year(stats: Stats) {
    val scene = scene
    val since = stats.since ?: return
    val from = maxOf(since, stats.from)
    val start = from.weekStart(DayOfWeek.MONDAY)
    val levels =
        daysFrom(start, scene.moment.today)
            .map { day ->
                val count = stats.days[day] ?: 0
                if (day < from) {
                    BEFORE
                } else if (count == 0) {
                    0
                } else if (count < MANY) {
                    1
                } else {
                    2
                }
            }.toList()
    val label = scene.words.count(R.plurals.stats_days, stats.days.size)
    // A picture of a few weeks would be a row of huge squares.
    if (levels.size > SHORT) DayDots(levels, label)
    Txt(label, Modifier.padding(top = 8.dp), 14, color = colors.heroSecond)
}

private const val SHORT = 100

@Composable
private fun ProudRows(stats: Stats) {
    val scene = scene
    if (stats.proud.isEmpty()) return
    Section(scene.text(R.string.proud_title))
    Card {
        stats.proud.forEachIndexed { at, proud ->
            val (title, text) = scene.statsWords.proud(proud, stats.period)
            if (at > 0) Divider()
            Row(
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = 62.dp)
                    .tap { open(scene, proud) }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
                Arrangement.spacedBy(12.dp),
                Alignment.CenterVertically,
            ) {
                Box(Modifier.size(38.dp).clip(CircleShape).background(colors.soft), Alignment.Center) {
                    Icon(Icon.Star, size = 21.dp, color = colors.accent)
                }
                Column(Modifier.weight(1f)) {
                    Txt(title, size = 17, weight = W600)
                    Note(text, Modifier.padding(top = 2.dp))
                }
                Icon(Icon.Next, size = 16.dp, color = colors.second)
            }
        }
    }
}

private fun open(
    scene: Scene,
    proud: Proud,
) {
    when (proud) {
        is Proud.Reached -> scene.go.to(Route.GoalsReached)
        is Proud.About -> {
            proud.goal?.let { scene.go.to(Route.GoalPage(it.id)) }
            proud.item?.let(scene.go::history)
        }
    }
}

@Composable
private fun Balance(stats: Stats) {
    val scene = scene
    // Before any deed has a sphere there is nothing to compare.
    if (stats.byArea.values.sum() == 0) return
    val counts = Area.entries.map { stats.byArea.getValue(it) }
    Section(scene.text(R.string.balance)) {
        Txt(scene.text(R.string.balance_unit), size = 15, weight = W500, color = colors.second)
    }
    Card(padding = PaddingValues(14.dp)) {
        Wheel(
            counts,
            Area.entries
                .mapIndexed {
                    at,
                    area,
                    ->
                    "${scene.words.area(area)} ${counts[at]}"
                }.joinToString(", "),
        )
        Column(Modifier.padding(top = 12.dp)) {
            Area.entries.chunked(2).forEach { pair ->
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    pair.forEach { AreaCount(it, stats.byArea.getValue(it), Modifier.weight(1f)) }
                }
            }
        }
        Divider()
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), Arrangement.SpaceBetween) {
            Txt(scene.text(R.string.no_area), size = 15, color = colors.second)
            Txt(stats.withoutArea.toString(), size = 15, color = colors.second)
        }
        Txt(scene.statsWords.balance(stats.byArea), Modifier.padding(top = 12.dp), 15, W500, line = 1.4f)
    }
}

@Composable
private fun AreaCount(
    area: Area,
    count: Int,
    modifier: Modifier,
) = Column(modifier) {
    val scene = scene
    Divider()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .tap { scene.go.to(Route.AreaPage(area.name)) }
            .padding(horizontal = 2.dp, vertical = 4.dp),
        Arrangement.spacedBy(9.dp),
        Alignment.CenterVertically,
    ) {
        val dot = if (count > 0) colors.of(area) else colors.track
        Spacer(Modifier.size(10.dp).clip(RoundedCornerShape(4.dp)).background(dot))
        Txt(scene.words.area(area), Modifier.weight(1f), 15, line = 1.2f)
        Txt(count.toString(), weight = W600, color = if (count > 0) colors.ink else colors.second)
    }
}

@Composable
private fun Deeds(stats: Stats) {
    val scene = scene
    val bars =
        stats.bars.map { bar ->
            val name = scene.statsWords.bar(bar, stats.period)
            val spoken = scene.text(R.string.chart_partly, name, bar.done, bar.partial)
            BarOf(name, "${bar.done + bar.partial}", bar.done.toDouble(), bar.partial.toDouble(), spoken)
        }
    if (bars.none { it.value + it.light > 0 }) return
    Section(scene.text(R.string.stats_deeds))
    Card(padding = PaddingValues(14.dp)) {
        Row(Modifier.padding(bottom = 10.dp), Arrangement.spacedBy(18.dp)) {
            Legend(scene.text(R.string.goal_done), stats.done.toString())
            Legend(scene.text(R.string.stats_partly), stats.partial.toString(), isLight = true)
        }
        CardBars(bars)
    }
}

/** A name with its number, and a bar or a note under them; it leads to the whole history. */
@Composable
private fun StatRow(
    name: String,
    value: String,
    isFirst: Boolean,
    share: Double? = null,
    note: String = "",
    onOpen: () -> Unit,
) = Column {
    if (!isFirst) Divider()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .tap(onTap = onOpen)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Txt(name, Modifier.weight(1f))
                Txt(value, weight = W600)
            }
            share?.let { Bar(it, Modifier.padding(top = 7.dp), height = 6.dp) }
            if (note.isNotEmpty()) Note(note, Modifier.padding(top = 2.dp))
        }
        Icon(Icon.Next, size = 16.dp, color = colors.second)
    }
}

@Composable
private fun Time(stats: Stats) {
    val scene = scene
    if (stats.timeByItem.isEmpty()) return
    var limit by rememberSaveable { mutableIntStateOf(ROWS) }
    val short = { seconds: Long -> scene.words.duration(if (seconds >= MINUTE) seconds / MINUTE * MINUTE else seconds) }
    Section(scene.text(R.string.stats_time_title)) { Txt(short(stats.seconds), size = 15, weight = W600) }
    Card {
        val most =
            stats.timeByItem
                .first()
                .second
                .toDouble()
        stats.timeByItem.take(limit).forEachIndexed { at, (item, seconds) ->
            StatRow(item.title, short(seconds), at == 0, seconds / most) { scene.go.history(item) }
        }
    }
    More(stats.timeByItem.size - limit) { limit = Int.MAX_VALUE }
}

private const val MINUTE = 60L

@Composable
private fun Goals(stats: Stats) {
    val scene = scene
    if (stats.goals.isEmpty()) return
    Section(scene.text(R.string.tab_goals))
    Card {
        stats.goals.forEachIndexed { at, (progress, added) ->
            val goal = progress.goal
            val target = progress.target
            val value =
                if (stats.period == Period.YEAR && target != null) {
                    scene.words.ofTarget(goal, progress.value, target)
                } else {
                    scene.words.gain(goal.measure, added)
                }
            StatRow(goal.title, value, at == 0) { scene.go.to(Route.GoalPage(goal.id)) }
        }
    }
}

@Composable
private fun Lists(stats: Stats) {
    val scene = scene
    if (stats.lists.isEmpty()) return
    Section(scene.text(R.string.tab_lists))
    Card {
        stats.lists.forEachIndexed { at, (item, done, partial) ->
            val note = if (partial > 0) scene.text(R.string.goal_partly_more, partial) else ""
            StatRow(item.title, scene.words.count(R.plurals.sessions_done, done), at == 0, note = note) {
                scene.go.history(item)
            }
        }
    }
}
