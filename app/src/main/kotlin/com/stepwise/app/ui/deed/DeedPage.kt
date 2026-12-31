package com.stepwise.app.ui.deed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.app.Moment
import com.stepwise.app.R
import com.stepwise.app.RowRef
import com.stepwise.app.design.Button
import com.stepwise.app.design.ButtonKind
import com.stepwise.app.design.Card
import com.stepwise.app.design.Divider
import com.stepwise.app.design.Facts
import com.stepwise.app.design.Fold
import com.stepwise.app.design.Head
import com.stepwise.app.design.Icon
import com.stepwise.app.design.IconButton
import com.stepwise.app.design.LinkRow
import com.stepwise.app.design.Note
import com.stepwise.app.design.Ring
import com.stepwise.app.design.Section
import com.stepwise.app.design.SectionLink
import com.stepwise.app.design.Title
import com.stepwise.app.design.Toggle
import com.stepwise.app.design.Txt
import com.stepwise.app.design.W500
import com.stepwise.app.design.W600
import com.stepwise.app.design.colors
import com.stepwise.app.text.FormWords
import com.stepwise.app.text.Under
import com.stepwise.app.ui.Page
import com.stepwise.app.ui.Route
import com.stepwise.app.ui.Scene
import com.stepwise.app.ui.form.Gone
import com.stepwise.app.ui.form.SettingKey
import com.stepwise.app.ui.parts.CheerPanel
import com.stepwise.app.ui.parts.DeedRow
import com.stepwise.app.ui.parts.DragList
import com.stepwise.app.ui.parts.MarkButtons
import com.stepwise.app.ui.parts.RowMode
import com.stepwise.app.ui.parts.RowName
import com.stepwise.app.ui.parts.RowsState
import com.stepwise.app.ui.parts.rememberRows
import com.stepwise.app.ui.scene
import com.stepwise.domain.engine.Cheer
import com.stepwise.domain.engine.Line
import com.stepwise.domain.engine.LineKind
import com.stepwise.domain.engine.TimeSpent
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Keys
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Metric
import com.stepwise.domain.model.TimerSpec
import kotlinx.datetime.LocalDate

/** Everything about one deed: when it comes, its timer, its steps today and what has been done. */
@Composable
fun DeedPage(route: Route.Deed) {
    val scene = scene
    val item = scene.data.items[route.itemId]
    if (item == null || item.deletedOn != null) return Gone()
    // After the repeat has been changed the old occurrence may not exist any more.
    val at =
        remember(item.schedule, item.parentId) {
            route.ref()?.takeIf { isAlive(scene, it) } ?: scene.actions.refOf(scene.moment, item)
        }
    val root = scene.moment.root(at)
    val line = root?.find(at.lineId)
    if (root == null || line == null) return Gone()
    val rows = rememberRows()
    Page {
        DeedHead(item)
        Title(item.title, Modifier.padding(top = 2.dp, bottom = 14.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SlotCard(line, at)
            Facts(facts(scene, line))
            GoalCard(line)
            if (item.timer is TimerSpec.Down) {
                Countdown(line, at)
            } else if (item.timer != null) {
                CountUp(line, at)
            }
            Extras(line, at, route.isTime)
            if (isPlain(item, line)) SettingChips(item)
            if (line.steps.isEmpty() && item.archivedOn == null) {
                MarkButtons(line.state) { scene.actions.set(at, it) }
                Cheered(line)
            }
            DoToday(line, at)
        }
        StepsToday(root, line, at, rows)
        DeedPast(item)
    }
}

private fun isAlive(
    scene: Scene,
    at: RowRef,
): Boolean {
    val root = scene.data.items[at.rootId] ?: return false
    return scene.moment.planner.isKeyOf(root, at.rootKey) && scene.moment.root(at)?.find(at.lineId) != null
}

/** The row the page was opened from; without one the page answers for the nearest day. */
private fun Route.Deed.ref(): RowRef? {
    if (rootId == null || rootKey == null) return null
    return if (key == null || day == null) null else RowRef(rootId, rootKey, key, LocalDate.parse(day))
}

@Composable
private fun DeedHead(item: Item) {
    val scene = scene
    var isOpen by rememberSaveable { mutableStateOf(false) }
    Head("", { scene.go.back() }, scene.text(R.string.back)) {
        IconButton(Icon.Edit, scene.text(R.string.act_edit)) { scene.go.to(Route.Edit(item.id)) }
        IconButton(Icon.More, scene.text(R.string.more), color = colors.second) { isOpen = !isOpen }
    }
    Fold(isOpen) {
        Card(Modifier.padding(top = 2.dp, bottom = 14.dp)) {
            LinkRow(Icon.Copy, scene.text(R.string.make_copy), first = true, arrow = false) {
                isOpen = false
                val copy = scene.moment.editing.copy(item, scene.text(R.string.copy_name, item.title))
                scene.actions.save(copy)
                scene.go.back()
                scene.go.to(Route.Edit(copy.first().id))
            }
            if (item.schedule.repeat != null) {
                val today = scene.moment.today
                Toggle(
                    scene.text(R.string.pause_repeat),
                    item.pausedOn != null,
                    icon = Icon.Pause,
                    line = true,
                    side = 14.dp,
                ) { on ->
                    scene.actions.change(item.id) { copy(pausedOn = today.takeIf { on }) }
                }
            }
            if (item.archivedOn == null) {
                LinkRow(Icon.Box, scene.text(R.string.to_archive), arrow = false) {
                    scene.actions.archive(item)
                    scene.go.back()
                }
            } else {
                LinkRow(Icon.Box, scene.text(R.string.to_restore), arrow = false) {
                    scene.actions.restore(item)
                }
            }
            LinkRow(Icon.Trash, scene.text(R.string.act_delete), color = colors.warn, arrow = false) {
                scene.actions.delete(item)
                scene.go.back()
            }
        }
    }
}

private fun facts(
    scene: Scene,
    line: Line,
): List<Pair<Icon, String>> {
    val item = line.item
    val schedule = item.schedule
    val words = FormWords(scene.words, scene.moment.today)
    val holder = scene.data.parent(item)
    val goal = item.goalId?.let(scene.data.goals::get)?.takeIf { it.target == null || it.metric == Metric.NONE }
    val isStep = holder != null && !holder.isList
    return dayFacts(scene, line, words, isStep) +
        listOfNotNull(
            scene.words
                .repeat(item)
                .takeIf { it.isNotEmpty() }
                ?.let { Icon.Repeat to scene.words.capital(it) },
            schedule.time?.let { Icon.Clock to words.slot(it) },
            schedule.remind?.let { Icon.Bell to words.remind(it) },
            holder?.let {
                Icon.Steps.takeIf { isStep }?.to(scene.text(R.string.fact_step, it.title))
                    ?: (Icon.List to scene.text(R.string.fact_list, it.title))
            },
            goal?.let { Icon.Goal to it.title },
        )
}

/** Its deadline or its day. */
private fun dayFacts(
    scene: Scene,
    line: Line,
    words: FormWords,
    isStep: Boolean,
): List<Pair<Icon, String>> {
    val schedule = line.item.schedule
    val planned = line.planned
    return when {
        schedule.due != null -> {
            val due = planned ?: schedule.due ?: return emptyList()
            listOf(Icon.Flag to words.due(due), Icon.Today to words.showBefore(schedule.showBefore))
        }
        planned == null || schedule.repeat != null || line.key != Keys.ONCE || isStep -> emptyList()
        else -> listOf(Icon.Calendar to scene.words.capital(scene.words.near(planned, scene.moment.today)))
    }
}

/** A deed with nothing set yet offers its settings right here. */
private fun isPlain(
    item: Item,
    line: Line,
): Boolean =
    line.steps.isEmpty() &&
        line.kind == LineKind.DEED &&
        item.timer == null &&
        item.goalId == null &&
        item.archivedOn == null &&
        item.schedule.let { it.repeat == null && it.time == null && it.remind == null }

@Composable
private fun SettingChips(item: Item) {
    val scene = scene
    val chips =
        listOf(
            Triple(Icon.Clock, R.string.row_time, SettingKey.TIME),
            Triple(Icon.Repeat, R.string.row_repeat, SettingKey.REPEAT),
            Triple(Icon.Steps, R.string.chip_steps, SettingKey.ATTACH),
            Triple(Icon.Play, R.string.row_timer, SettingKey.TIMER),
            Triple(Icon.Goal, R.string.chip_goal, SettingKey.GOAL),
            Triple(Icon.Bell, R.string.row_remind, SettingKey.REMIND),
        )
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        chips.forEach { (icon, name, key) ->
            Button(scene.text(name), kind = ButtonKind.PLAIN, icon = icon, height = 44.dp) {
                scene.go.to(Route.Edit(item.id, key.name))
            }
        }
    }
}

@Composable
private fun Cheered(line: Line) {
    val scene = scene
    val last by scene.model.cheered.collectAsStateWithLifecycle()
    val cheer = if (last == line.id) Cheer.of(scene.data, line, scene.moment.today) else null
    if (cheer != null) CheerPanel(cheer, isInset = false)
}

/** A deed waiting for its day or without one can be taken into today. */
@Composable
private fun DoToday(
    line: Line,
    at: RowRef,
) {
    val scene = scene
    val today = scene.moment.today
    val planned = line.planned
    val isWaiting = planned == null || planned > today
    val canMove = line.item.schedule.repeat == null || line.item.schedule.due != null
    val isOpen = line.state == null && line.kind == LineKind.DEED && line.item.archivedOn == null
    if (!isWaiting || !canMove || !isOpen) return
    if (scene.data.parent(line.item)?.isList == false) return
    Button(scene.text(R.string.do_today), Modifier.fillMaxWidth(), ButtonKind.SOFT, Icon.Today) {
        scene.actions.move(at, today)
    }
}

@Composable
private fun StepsToday(
    root: Line,
    line: Line,
    at: RowRef,
    rows: RowsState,
) {
    val scene = scene
    if (line.steps.isEmpty()) return
    val isToday = at.day == scene.moment.today
    Section(scene.text(if (isToday) R.string.steps_today else R.string.steps)) {
        Txt(
            scene.text(R.string.of_count, line.stepsDone, line.steps.size),
            size = 15,
            weight = W500,
            color = colors.second,
        )
    }
    Card {
        DragList(line.steps, {
            it.id
        }, { ids -> scene.actions.arrange(ids.mapNotNull { root.find(it)?.item?.id }) }) { step, isFirst ->
            DeedRow(root, step, at.day, rows, isFirst, mode = RowMode.TOP_STEP)
        }
    }
    Note(scene.text(R.string.steps_rule, line.item.title), Modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp))
    val shown = line.steps.map { it.item.id }.toSet()
    val others = scene.data.children(line.item.id).filter { it.id !in shown }
    if (others.isNotEmpty()) {
        val words = FormWords(scene.words, scene.moment.today)
        Section(scene.text(if (isToday) R.string.steps_other else R.string.steps_other_day))
        Card {
            others.forEachIndexed { index, step ->
                if (index > 0) Divider()
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RowName(step.title, Under(words.step(step)), isStep = false, isDone = false, Modifier.weight(1f)) {
                        scene.go.deed(step.id)
                    }
                }
            }
        }
    }
    if (!line.isDone) {
        Button(scene.text(R.string.mark_all), Modifier.fillMaxWidth().padding(top = 14.dp), icon = Icon.Check) {
            scene.actions.set(at, MarkState.DONE)
        }
    }
}

private const val SHOWN = 3

/** Only what was done: the days without a mark are not listed. */
@Composable
private fun DeedPast(item: Item) {
    val scene = scene
    val marks = remember(scene.data, item.id) { scene.data.marksOf(item.id).sortedByDescending { it.day } }
    if (marks.isEmpty()) return
    val seconds = remember(scene.data, item.id) { secondsByMark(scene.moment, item) }
    val total = seconds.values.sum()
    val month =
        marks.filter { it.day.month == scene.moment.today.month && it.day.year == scene.moment.today.year }.sumOf {
            seconds[it.id]
                ?: 0
        }
    Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp)) {
        if (total > 0) {
            Stat(scene.words.hoursOrMinutes(month), scene.text(R.string.stat_month), Modifier.weight(1f))
            Stat(scene.words.hoursOrMinutes(total), scene.text(R.string.stat_total), Modifier.weight(1f))
        }
        Stat(marks.size.toString(), scene.words.count(R.plurals.stat_marks, marks.size), Modifier.weight(1f))
    }
    Section(scene.text(R.string.history)) {
        SectionLink(scene.text(R.string.history_all)) { scene.go.history(item) }
    }
    Card {
        marks.take(SHOWN).forEachIndexed { index, mark ->
            if (index > 0) Divider()
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 4.dp),
                Arrangement.spacedBy(12.dp),
                Alignment.CenterVertically,
            ) {
                Ring(mark.state, 22.dp)
                Txt(scene.words.dayAndDate(mark.day, scene.moment.today), Modifier.weight(1f))
                seconds[mark.id]?.takeIf { it > 0 }?.let {
                    Txt(
                        scene.words.duration(it),
                        size = 15,
                        color = colors.second,
                    )
                }
            }
        }
    }
}

/** Time of every answered occurrence, with the time of its steps. */
fun secondsByMark(
    moment: Moment,
    item: Item,
): Map<String, Long> {
    val spent = TimeSpent(moment.data)
    return moment.data.marksOf(item.id).associate { mark ->
        mark.id to
            spent.ofLine(moment.planner.line(item, mark.key, mark.day))
    }
}

@Composable
fun Stat(
    value: String,
    name: String,
    modifier: Modifier = Modifier,
) = Card(modifier, PaddingValues(12.dp)) {
    Txt(value, size = 20, weight = W600)
    Note(name, Modifier.padding(top = 2.dp))
}
