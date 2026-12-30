package com.stepwise.app.ui.past

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.stepwise.app.R
import com.stepwise.app.design.Card
import com.stepwise.app.design.Divider
import com.stepwise.app.design.Head
import com.stepwise.app.design.Hero
import com.stepwise.app.design.Icon
import com.stepwise.app.design.Note
import com.stepwise.app.design.Section
import com.stepwise.app.design.SettingRow
import com.stepwise.app.design.Title
import com.stepwise.app.design.Txt
import com.stepwise.app.design.colors
import com.stepwise.app.ui.Page
import com.stepwise.app.ui.Route
import com.stepwise.app.ui.form.Gone
import com.stepwise.app.ui.scene
import com.stepwise.domain.engine.GoalProgress
import com.stepwise.domain.engine.Past
import com.stepwise.domain.engine.Progress
import com.stepwise.domain.engine.Way
import com.stepwise.domain.engine.firstOfMonth
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Measure
import com.stepwise.domain.model.Metric

/** "История" of a deed or of a goal: the way the person has come. */
@Composable
fun HistoryPage(route: Route.History) {
    val scene = scene
    val goal = route.goalId?.let(scene.data.goals::get)
    val item = route.itemId?.let(scene.data.items::get)
    val title = goal?.title ?: item?.title ?: return Gone()
    Page {
        Head(scene.text(R.string.history), { scene.go.back() }, scene.text(R.string.back))
        Title(title, Modifier.padding(top = 2.dp, bottom = 14.dp))
        if (goal != null) {
            GoalHistory(goal)
        } else if (item != null) {
            DeedHistory(item)
        }
    }
}

@Composable
private fun DeedHistory(item: Item) {
    val scene = scene
    val past = remember(scene, item.id) { Past(scene.data, item) }
    if (past.gains.isEmpty() &&
        past.marks.isEmpty()
    ) {
        return Note(scene.text(R.string.way_empty), Modifier.padding(4.dp))
    }
    if (past.gains.isNotEmpty()) {
        val first = scene.data.settings.firstDayOfWeek
        val way = remember(past) { Way(past.gains, null, scene.moment.today, first, past.measure) }
        WayParts(way, past.measure)
    }
    AllRecords { MarkRows(past.marks) }
}

/** Every entry, folded: the way is what matters, the list is for correcting. */
@Composable
private fun AllRecords(rows: @Composable () -> Unit) {
    val scene = scene
    var isOpen by rememberSaveable { mutableStateOf(false) }
    Card(Modifier.padding(top = 12.dp)) {
        SettingRow(
            Icon.Clock,
            scene.text(R.string.all_records),
            "",
            isOpen,
            first = true,
            onTap = { isOpen = !isOpen },
        ) {
            Column {
                rows()
                Note(scene.text(R.string.all_records_note), Modifier.padding(top = 10.dp))
            }
        }
    }
}

@Composable
private fun GoalHistory(goal: Goal) {
    val scene = scene
    val progress = remember(scene, goal.id) { Progress(scene.data).of(goal) }
    if (progress.gains.isEmpty()) return Note(scene.text(R.string.way_empty), Modifier.padding(4.dp))
    val first = scene.data.settings.firstDayOfWeek
    val way = remember(progress) { Way(progress.gains, progress.target, scene.moment.today, first, goal.measure) }
    when (goal.metric) {
        Metric.STAGES -> StagesHistory(progress, way)
        Metric.NONE -> PlainHistory(progress, way)
        else -> WayParts(way, goal.measure)
    }
    if (goal.metric == Metric.NONE) {
        Section(scene.text(R.string.already_done))
        GainRows(progress.gains, goal.measure)
    } else {
        AllRecords { GainRows(progress.gains, goal.measure) }
    }
}

@Composable
private fun StagesHistory(
    progress: GoalProgress,
    way: Way,
) {
    val scene = scene
    val words = scene.wayWords
    val measure = progress.goal.measure
    val total = progress.target ?: 0.0
    val before = scene.text(R.string.of_plain, scene.words.number(total))
    val fact =
        if (progress.share >
            HALF
        ) {
            scene.text(R.string.more_than_half)
        } else {
            words.fact(way, measure, "").takeIf { way.isBeginning }
        }
    Hero(words.title(measure, way.value), words.since(way, before), fact.orEmpty())
    Section(scene.text(R.string.stages_passed))
    val names = scene.data.items
    val done = progress.gains.sortedByDescending { it.day }
    val next = Progress(scene.data).stages(progress.goal).firstOrNull { stage -> done.none { it.itemId == stage.id } }
    Card {
        done.forEachIndexed { at, gain ->
            StoneRow(names[gain.itemId]?.title.orEmpty(), scene.words.date(gain.day, scene.moment.today), at == 0)
        }
        if (next != null) {
            Divider()
            NextStone(next.title, scene.words.long(measure, total - way.value), progress.share)
        }
    }
    val (deeds, seconds) = remember(progress) { Progress(scene.data).helped(progress.goal) }
    val rows =
        listOfNotNull(
            (Icon.Check to scene.words.count(R.plurals.helped_deeds, deeds)).takeIf { deeds > 0 },
            (Icon.Clock to scene.text(R.string.helped_time, scene.words.duration(seconds))).takeIf { seconds > 0 },
        )
    if (rows.isNotEmpty()) {
        Section(scene.text(R.string.what_helped))
        com.stepwise.app.design
            .Facts(rows)
    }
}

private const val HALF = 0.5

/** A goal without a count: the deeds themselves are the way. */
@Composable
private fun PlainHistory(
    progress: GoalProgress,
    way: Way,
) {
    val scene = scene
    val measure = Measure(Metric.NONE)
    val seconds = remember(progress) { Progress(scene.data).helped(progress.goal).second }
    val week = way.bestWeek?.takeIf { way.isLong }
    val fact =
        listOfNotNull(
            scene.text(R.string.way_begun).takeIf { way.isBeginning },
            scene.text(R.string.plain_time, scene.words.duration(seconds)).takeIf { seconds > 0 },
            week?.let { scene.text(R.string.plain_week, scene.words.long(measure, it.value)) },
        ).joinToString(" ")
    Hero(scene.words.long(measure, way.value), scene.wayWords.since(way), fact)
    Milestones(way.milestones, measure, way.value)
}

/** What has been done with a list or all days of a circle, on their own pages. */
@Composable
fun HistoryView(item: Item) {
    val scene = scene
    val past = remember(scene, item.id) { Past(scene.data, item) }
    if (past.marks.isEmpty()) return Note(scene.text(R.string.past_empty), Modifier.padding(4.dp))
    val first = scene.data.settings.firstDayOfWeek
    val way = remember(past) { Way(past.gains, null, scene.moment.today, first, past.measure) }
    val words = scene.wayWords
    Hero(words.title(past.measure, way.value), words.since(way), words.trainings(past))
    CircleStones(way, past)
    if (item.isList) {
        past.marks.groupBy { it.day.firstOfMonth() }.forEach { (month, marks) ->
            val isNow = month.year == scene.moment.today.year
            Section(if (isNow) scene.words.monthName(month) else scene.words.month(month))
            MarkRows(marks)
        }
        LineTimes(past)
    } else {
        Section(scene.text(R.string.all_records))
        MarkRows(past.marks, withName = true)
    }
}

/** For a circle the first milestone is having gone round it once. */
@Composable
private fun CircleStones(
    way: Way,
    past: Past,
) {
    val scene = scene
    val circle = past.fullCircle ?: return Milestones(way.milestones, past.measure, way.value)
    val words = scene.wayWords
    val stones =
        way.milestones
            .mapNotNull { stone ->
                stone.reachedOn?.takeIf { stone.value > 1 }?.let {
                    it to
                        words.title(past.measure, stone.value)
                }
            }.plus(circle to scene.text(R.string.milestone_circle))
            .sortedByDescending { it.first }
    Section(scene.text(R.string.milestones))
    Card {
        stones.forEachIndexed { at, (day, name) -> StoneRow(name, scene.words.date(day, scene.moment.today), at == 0) }
        way.milestones.firstOrNull { it.reachedOn == null }?.let { next ->
            Divider()
            NextStone(
                words.title(past.measure, next.value),
                scene.words.number(next.value - way.value),
                way.value / next.value,
            )
        }
    }
}

@Composable
private fun LineTimes(past: Past) {
    val scene = scene
    val lines = past.byLine()
    if (lines.isEmpty()) return
    Section(scene.text(R.string.lines_times))
    Card {
        lines.forEachIndexed { at, (line, times) ->
            if (at > 0) Divider()
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 4.dp),
                Arrangement.spacedBy(12.dp),
                Alignment.CenterVertically,
            ) {
                Txt(line.title, Modifier.weight(1f))
                Txt(scene.words.count(R.plurals.sessions_done, times), size = 15, color = colors.second)
            }
        }
    }
}
