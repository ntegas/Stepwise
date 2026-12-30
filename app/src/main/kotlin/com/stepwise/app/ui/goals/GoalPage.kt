package com.stepwise.app.ui.goals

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.stepwise.app.Notice
import com.stepwise.app.R
import com.stepwise.app.design.Bar
import com.stepwise.app.design.BarOf
import com.stepwise.app.design.Button
import com.stepwise.app.design.ButtonKind
import com.stepwise.app.design.Card
import com.stepwise.app.design.CardBars
import com.stepwise.app.design.Divider
import com.stepwise.app.design.Empty
import com.stepwise.app.design.Fold
import com.stepwise.app.design.Head
import com.stepwise.app.design.Icon
import com.stepwise.app.design.IconButton
import com.stepwise.app.design.LinkRow
import com.stepwise.app.design.Note
import com.stepwise.app.design.Option
import com.stepwise.app.design.Ring
import com.stepwise.app.design.Section
import com.stepwise.app.design.SectionLink
import com.stepwise.app.design.SettingRow
import com.stepwise.app.design.Title
import com.stepwise.app.design.Txt
import com.stepwise.app.design.W500
import com.stepwise.app.design.W600
import com.stepwise.app.design.W700
import com.stepwise.app.design.colors
import com.stepwise.app.design.icon
import com.stepwise.app.design.textStyle
import com.stepwise.app.text.Under
import com.stepwise.app.ui.Page
import com.stepwise.app.ui.Route
import com.stepwise.app.ui.Scene
import com.stepwise.app.ui.form.Gone
import com.stepwise.app.ui.lists.BigRow
import com.stepwise.app.ui.lists.More
import com.stepwise.app.ui.lists.PORTION
import com.stepwise.app.ui.lists.listNote
import com.stepwise.app.ui.lists.topDeeds
import com.stepwise.app.ui.parts.DeedRow
import com.stepwise.app.ui.parts.RowMode
import com.stepwise.app.ui.parts.parseNumber
import com.stepwise.app.ui.parts.rememberRows
import com.stepwise.app.ui.past.GainRows
import com.stepwise.app.ui.past.Milestones
import com.stepwise.app.ui.past.wayWords
import com.stepwise.app.ui.scene
import com.stepwise.domain.engine.GoalProgress
import com.stepwise.domain.engine.Progress
import com.stepwise.domain.engine.plusDays
import com.stepwise.domain.engine.weekStart
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Metric

private const val LATEST = 3
private const val STONES = 2
private const val WEEKS = 5
private const val WEEK = 7

/** One goal: how far it is, what moves it and what was added last. */
@Composable
fun GoalPage(route: Route.GoalPage) {
    val scene = scene
    val goal = scene.data.goals[route.goalId]
    if (goal == null || goal.deletedOn != null) return Gone()
    val engine = remember(scene) { Progress(scene.data) }
    val progress = remember(scene, goal) { engine.of(goal) }
    val helpers = remember(scene, goal) { engine.helpers(goal) }
    // Words learnt from a list are counted by its marks alone.
    val isTyped = goal.metric == Metric.MONEY || (goal.metric == Metric.AMOUNT && helpers.none { it.isList })
    val canAdd = isTyped && goal.pausedOn == null
    var isLinking by rememberSaveable { mutableStateOf(false) }
    Page {
        GoalHead(goal, progress)
        if (progress.reachedOn != null) {
            Reached(progress, helpers)
            return@Page
        }
        goal.area?.let { area ->
            Row(
                Modifier.padding(bottom = 6.dp),
                Arrangement.spacedBy(7.dp),
                Alignment.CenterVertically,
            ) {
                Icon(area.icon, size = 20.dp, color = colors.of(area))
                Txt(scene.words.area(area), size = 15, weight = W600, color = colors.of(area))
            }
        }
        Title(goal.title, Modifier.padding(bottom = 16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (goal.pausedOn != null) Paused(goal)
            if (goal.metric == Metric.NONE) NotYet(goal) else Counted(progress, canAdd)
            if (goal.metric == Metric.TIMES && progress.partial > 0) Parts(progress)
        }
        if (goal.metric == Metric.MONEY) {
            Note(scene.text(R.string.goal_minus), Modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp))
        }
        if (goal.metric == Metric.AMOUNT) Weeks(progress)
        when {
            goal.metric == Metric.STAGES -> Stages(goal, engine)
            helpers.isEmpty() && !isLinking -> {
                Empty(
                    Icon.Steps,
                    scene.text(R.string.goal_no_deeds),
                    scene.text(R.string.goal_no_deeds_text),
                    top = 36,
                ) {
                    Button(scene.text(R.string.new_deed), Modifier.width(260.dp)) {
                        scene.go.to(Route.Create(goalId = goal.id))
                    }
                    Button(scene.text(R.string.goal_pick), Modifier.width(260.dp), ButtonKind.SOFT) { isLinking = true }
                }
            }
            else -> {
                Helpers(progress, helpers)
                if (goal.metric == Metric.TIME) {
                    Milestones(
                        Progress.milestones(progress.gains, progress.target, goal.measure),
                        goal.measure,
                        progress.value,
                        STONES,
                    )
                }
                Links(goal, isLinking) { isLinking = !isLinking }
            }
        }
        Latest(progress)
    }
}

@Composable
private fun GoalHead(
    goal: Goal,
    progress: GoalProgress,
) {
    val scene = scene
    val today = scene.moment.today
    var isOpen by rememberSaveable { mutableStateOf(false) }
    Head("", { scene.go.back() }, scene.text(R.string.back)) {
        IconButton(Icon.Edit, scene.text(R.string.act_edit)) { scene.go.to(Route.EditGoal(goal.id)) }
        IconButton(Icon.More, scene.text(R.string.more), color = colors.second) { isOpen = !isOpen }
    }
    val row = @Composable { icon: Icon, name: Int, isFirst: Boolean, onTap: () -> Unit ->
        LinkRow(icon, scene.text(name), first = isFirst, arrow = false) {
            isOpen = false
            onTap()
        }
    }
    Fold(isOpen) {
        Card(Modifier.padding(top = 2.dp, bottom = 14.dp)) {
            if (goal.reachedOn != null) {
                row(
                    Icon.Goal,
                    R.string.goal_mark_open,
                    true,
                ) { scene.actions.changeGoal(goal.id) { copy(reachedOn = null) } }
            } else if (progress.reachedOn == null) {
                val isPaused = goal.pausedOn != null
                row(
                    if (isPaused) Icon.Play else Icon.Pause,
                    if (isPaused) R.string.resume else R.string.goal_pause,
                    true,
                ) {
                    scene.actions.changeGoal(goal.id) { copy(pausedOn = today.takeIf { !isPaused }) }
                }
                row(Icon.Check, R.string.goal_mark_reached, false) { reach(scene, goal) }
            }
            val isAlone = goal.reachedOn == null && progress.reachedOn != null
            if (goal.archivedOn == null) {
                row(Icon.Box, R.string.to_archive, isAlone) {
                    scene.actions.changeGoal(
                        goal.id,
                        Notice(R.string.notice_archived, goal.title),
                    ) { copy(archivedOn = today) }
                    scene.go.back()
                }
            } else {
                row(
                    Icon.Box,
                    R.string.to_restore,
                    isAlone,
                ) { scene.actions.changeGoal(goal.id) { copy(archivedOn = null) } }
            }
            LinkRow(Icon.Trash, scene.text(R.string.act_delete), color = colors.warn, arrow = false) {
                scene.actions.deleteGoal(goal)
                scene.go.back()
            }
        }
    }
}

private fun reach(
    scene: Scene,
    goal: Goal,
) = scene.actions.changeGoal(goal.id, Notice(R.string.notice_reached, goal.title)) {
    copy(reachedOn = scene.moment.today)
}

@Composable
private fun Paused(goal: Goal) {
    val scene = scene
    val day = goal.pausedOn ?: return
    Card(padding = PaddingValues(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icon.Pause, size = 24.dp, color = colors.warn)
            Txt(scene.text(R.string.goal_paused, scene.words.date(day, scene.moment.today)), size = 17, weight = W500)
        }
        Txt(
            scene.text(R.string.goal_paused_text),
            Modifier.padding(top = 6.dp, bottom = 12.dp),
            15,
            color = colors.second,
        )
        Button(scene.text(R.string.resume), Modifier.fillMaxWidth(), ButtonKind.SOFT, height = 44.dp) {
            scene.actions.changeGoal(goal.id) { copy(pausedOn = null) }
        }
    }
}

@Composable
private fun NotYet(goal: Goal) =
    Card(padding = PaddingValues(16.dp)) {
        val scene = scene
        Txt(scene.text(R.string.goal_not_yet), size = 19, weight = W600)
        val note = deadline(scene, goal)
        Txt(scene.words.capital(note), Modifier.padding(top = 4.dp, bottom = 14.dp), 15, color = colors.second)
        Button(scene.text(R.string.goal_is_reached), Modifier.fillMaxWidth(), icon = Icon.Check) { reach(scene, goal) }
    }

private fun deadline(
    scene: Scene,
    goal: Goal,
): String =
    goal.deadline?.let { scene.text(R.string.goal_deadline, scene.words.date(it, scene.moment.today)) }
        ?: scene.text(R.string.goal_no_deadline)

/** "72 ч из 100", the bar and what is left. */
@Composable
private fun Counted(
    progress: GoalProgress,
    canAdd: Boolean,
) {
    val scene = scene
    val goal = progress.goal
    val measure = goal.measure
    val target = progress.target
    val (value, whole) =
        if (target == null) {
            scene.words.value(measure, progress.value) to ""
        } else {
            scene.words.numberAndTarget(goal, progress.value, target)
        }
    Card(padding = PaddingValues(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Txt(
                value,
                Modifier.alignByBaseline(),
                42,
                W700,
                line = 1.05f,
            )
            if (target != null) {
                Txt(scene.text(R.string.of_plain, whole), Modifier.alignByBaseline(), 17, color = colors.second)
            }
        }
        if (target != null) Bar(progress.share, Modifier.padding(top = 12.dp), height = 12.dp)
        val left =
            progress.left
                ?.takeIf { goal.metric != Metric.STAGES }
                ?.let { scene.text(R.string.goal_left, scene.words.left(measure, it)) }
        val note = listOfNotNull(left, deadline(scene, goal)).joinToString(" · ")
        Txt(scene.words.capital(note), Modifier.padding(top = 10.dp), 15, color = colors.second)
        if (canAdd) AddNumber(goal)
    }
}

/** A number typed straight into the goal: money put aside, kilometres run without a deed. */
@Composable
private fun AddNumber(goal: Goal) {
    val scene = scene
    val focus = LocalFocusManager.current
    var text by rememberSaveable { mutableStateOf("") }
    val isMoney = goal.metric == Metric.MONEY
    val unit = if (isMoney) scene.data.settings.currency else goal.unit
    val label = if (unit.isBlank()) scene.text(R.string.goal_add) else scene.text(R.string.goal_add_unit, unit)
    Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(8.dp)) {
        BasicTextField(
            text,
            { next -> text = next.filter { it.isDigit() || it in ",.-−" }.take(MAX_DIGITS) },
            Modifier.weight(1f).semantics { contentDescription = label },
            textStyle = textStyle(19, W600, align = TextAlign.End),
            cursorBrush = SolidColor(colors.accent),
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = if (isMoney) KeyboardType.Text else KeyboardType.Decimal),
            decorationBox = { field ->
                Row(
                    Modifier
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(colors.back)
                        .padding(horizontal = 14.dp),
                    Arrangement.spacedBy(6.dp),
                    Alignment.CenterVertically,
                ) {
                    Txt(label, size = 15, color = colors.second, maxLines = 1)
                    Box(Modifier.weight(1f), Alignment.CenterEnd) {
                        if (text.isEmpty()) Txt("0", size = 19, weight = W600, color = colors.second)
                        field()
                    }
                }
            },
        )
        Button(scene.text(R.string.goal_write), height = 48.dp) {
            parseNumber(text)?.let {
                scene.actions.goalAmount(goal, it, notice = Notice(R.string.notice_added, ""))
                text = ""
                focus.clearFocus()
            }
        }
    }
}

private const val MAX_DIGITS = 12

@Composable
private fun Parts(progress: GoalProgress) =
    Card {
        val scene = scene
        val rows =
            listOf(
                Triple(com.stepwise.domain.model.MarkState.DONE, R.string.goal_done, progress.value),
                Triple(com.stepwise.domain.model.MarkState.PARTIAL, R.string.goal_partly, progress.partial.toDouble()),
            )
        rows.forEachIndexed { at, (state, name, count) ->
            if (at > 0) Divider()
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 4.dp),
                Arrangement.spacedBy(12.dp),
                Alignment.CenterVertically,
            ) {
                Ring(state, 22.dp)
                Txt(scene.text(name), Modifier.weight(1f))
                Txt(scene.words.number(count), size = 15, color = colors.second)
            }
        }
    }

@Composable
private fun Weeks(progress: GoalProgress) {
    val scene = scene
    val goal = progress.goal
    val gains = progress.gains.filter { !it.isStart }
    val last = scene.moment.today.weekStart(scene.data.settings.firstDayOfWeek)
    val bars =
        List(WEEKS) { last.plusDays((it - WEEKS + 1) * WEEK) }.map { week ->
            val sum = gains.filter { it.day >= week && it.day < week.plusDays(WEEK) }.sumOf { it.value }
            BarOf("${week.day} ${scene.words.monthShort(week)}", scene.wayWords.bar(sum), sum.coerceAtLeast(0.0))
        }
    // One bar alone compares nothing.
    if (bars.count { it.value > 0 } < 2) return
    Section(if (goal.unit.isBlank()) scene.text(R.string.by_weeks) else scene.text(R.string.by_weeks_unit, goal.unit))
    Card(padding = PaddingValues(horizontal = 14.dp, vertical = 12.dp)) { CardBars(bars) }
}

/** The deeds of the goal with what each of them has given or gives. */
@Composable
private fun Helpers(
    progress: GoalProgress,
    helpers: List<Item>,
) {
    val scene = scene
    val rows = rememberRows()
    val (lists, deeds) = helpers.partition { it.isList }
    if (lists.isNotEmpty()) {
        Section(scene.text(R.string.goal_source))
        Card {
            lists.forEachIndexed { at, list ->
                BigRow(Icon.List, list.title, listNote(scene, list), at == 0) { scene.go.to(Route.ItemList(list.id)) }
            }
        }
        if (progress.goal.metric == Metric.TIMES || progress.goal.metric == Metric.AMOUNT) {
            Note(scene.text(R.string.goal_source_note), Modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp))
        }
    }
    if (deeds.isEmpty()) return
    Section(scene.text(R.string.goal_deeds))
    Card { deeds.forEachIndexed { at, item -> HelperRow(progress, item, at == 0, rows) } }
    if (progress.goal.metric == Metric.TIMES && progress.partial > 0) {
        Note(scene.text(R.string.goal_times_note), Modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp))
    }
}

@Composable
private fun HelperRow(
    progress: GoalProgress,
    item: Item,
    isFirst: Boolean,
    rows: com.stepwise.app.ui.parts.RowsState,
) {
    val scene = scene
    val goal = progress.goal
    val circle =
        scene.data
            .children(item.id)
            .map { it.id }
            .toSet()
    val gains = progress.gains.filter { it.itemId == item.id || it.itemId in circle }
    val sum = gains.sumOf { it.value }
    val partial = gains.sumOf { it.partial }
    val given =
        when (goal.metric) {
            Metric.TIME, Metric.TIMES -> scene.words.value(goal.measure, sum)
            Metric.AMOUNT, Metric.MONEY -> item.goalAmount?.let { scene.words.gain(goal.measure, it) }.orEmpty()
            else -> ""
        }
    val planner = scene.moment.planner
    val plain = scene.lineWords.inList(item, planner)
    val more = scene.text(R.string.goal_partly_more, partial).takeIf { partial > 0 && goal.metric == Metric.TIMES }
    val text = listOfNotNull(plain.text.ifEmpty { scene.text(R.string.without_date) }, more).joinToString(" · ")
    val root = planner.rootOf(item)
    val line = root.findItem(item.id) ?: root
    if (line.item.id != item.id || item.schedule.repeat is com.stepwise.domain.model.Repeat.Circle) {
        BigRow(Icon.List, item.title, text, isFirst) { scene.go.open(scene.data, item) }
        return
    }
    val under = Under(text, isWarning = plain.isWarning)
    DeedRow(
        root,
        line,
        scene.moment.today,
        rows,
        isFirst,
        mode = RowMode.PLAIN,
        under = under,
        given =
            given.takeIf {
                it.isNotEmpty()
            },
    )
}

@Composable
private fun Links(
    goal: Goal,
    isOpen: Boolean,
    onTurn: () -> Unit,
) = Card(Modifier.padding(top = 12.dp)) {
    val scene = scene
    LinkRow(Icon.Plus, scene.text(R.string.goal_new_deed), first = true, color = colors.accent, arrow = false) {
        scene.go.to(Route.Create(goalId = goal.id))
    }
    val linked =
        scene.data.items.values
            .filter { it.goalId == goal.id && it.isLive }
            .map { it.id }
            .toSet()
    val count = if (linked.isEmpty()) "" else linked.size.toString()
    SettingRow(Icon.Steps, scene.text(R.string.goal_link), count, isOpen, onTap = onTurn) {
        Linker(goal.id, linked) { id, isOn -> scene.actions.link(setOf(id), goal.id.takeIf { isOn }) }
    }
}

/** Ready deeds and lists with a tick; one that helps another goal says so. */
@Composable
fun Linker(
    goalId: String,
    linked: Set<String>,
    onTurn: (String, Boolean) -> Unit,
) = Column {
    val scene = scene
    var limit by rememberSaveable { mutableIntStateOf(PORTION) }
    // What is linked already stands first, and nothing jumps while it is being ticked.
    val first = rememberSaveable { linked.toList() }
    val all =
        remember(scene) {
            val lists = scene.data.children(null).filter { it.isList && scene.data.isActive(it) }
            (lists + topDeeds(scene)).sortedBy { it.id !in first }
        }
    if (all.isEmpty()) Note(scene.text(R.string.goal_link_empty))
    all.take(limit).forEachIndexed { at, item ->
        val isOn = item.id in linked
        val other = item.goalId?.takeIf { it != goalId }?.let(scene.data.goals::get)
        val note =
            when {
                other != null -> scene.text(R.string.goal_in_other, other.title)
                item.isList -> listNote(scene, item)
                else -> scene.lineWords.inList(item, scene.moment.planner).text
            }
        Option(item.title, isOn, at == 0, note, box = true, onTap = { onTurn(item.id, !isOn) })
    }
    More(all.size - limit) { limit += PORTION }
}

@Composable
private fun Stages(
    goal: Goal,
    engine: Progress,
) {
    val scene = scene
    val rows = rememberRows()
    val stages = engine.stages(goal)
    val planner = scene.moment.planner
    Section(scene.text(R.string.stages))
    Card {
        stages.forEachIndexed { at, item ->
            val root = planner.rootOf(item)
            val line = root.findItem(item.id) ?: root
            val done =
                scene.data
                    .marksOf(item.id)
                    .firstOrNull { line.isDone }
                    ?.day
            val text =
                done?.let { scene.text(R.string.stage_done_on, scene.words.near(it, scene.moment.today)) }
                    ?: scene.lineWords
                        .inList(item, planner)
                        .text
                        .ifEmpty { scene.text(R.string.without_date) }
            DeedRow(root, line, scene.moment.today, rows, at == 0, mode = RowMode.PLAIN, under = Under(text))
        }
        LinkRow(
            Icon.Plus,
            scene.text(R.string.add_stage),
            first = stages.isEmpty(),
            color = colors.accent,
            arrow = false,
        ) {
            scene.go.to(Route.Create(goalId = goal.id, day = Route.NO_DAY))
        }
    }
    Note(scene.text(R.string.stages_note), Modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp))
}

@Composable
private fun Latest(progress: GoalProgress) {
    val scene = scene
    if (progress.gains.isEmpty()) return
    Section(scene.text(R.string.latest)) {
        SectionLink(scene.text(R.string.whole_history)) { scene.go.to(Route.History(goalId = progress.goal.id)) }
    }
    GainRows(progress.gains, progress.goal.measure, LATEST)
}

/** The goal is reached: what it took and what can come next. */
@Composable
private fun Reached(
    progress: GoalProgress,
    helpers: List<Item>,
) = Column(Modifier.padding(top = 44.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
    val scene = scene
    val goal = progress.goal
    Box(Modifier.size(112.dp).clip(CircleShape).background(colors.accent), Alignment.Center) {
        Icon(Icon.Check, size = 60.dp, color = colors.onAccent, weight = 2.4f)
    }
    Txt(scene.text(R.string.goal_is_reached), size = 17, weight = W600, color = colors.accent)
    Txt(goal.title, size = 30, weight = W700, align = TextAlign.Center, line = 1.15f)
    Txt(summary(scene, progress), Modifier.widthIn(max = 290.dp), color = colors.second, align = TextAlign.Center)
    Column(Modifier.fillMaxWidth().padding(top = 28.dp), Arrangement.spacedBy(8.dp)) {
        Button(
            scene.text(R.string.goal_next),
            Modifier.fillMaxWidth(),
        ) { scene.go.to(Route.Create(2, area = goal.area?.name)) }
        val linked = helpers.filter { !scene.data.isClosed(it) }
        if (linked.isNotEmpty() && goal.metric != Metric.STAGES) {
            val text =
                linked.singleOrNull()?.let { scene.text(R.string.goal_free_one, it.title) }
                    ?: scene.text(R.string.goal_free_all)
            Button(
                text,
                Modifier.fillMaxWidth(),
                ButtonKind.PLAIN,
            ) { scene.actions.link(linked.map { it.id }.toSet(), null) }
        }
        if (progress.gains.isNotEmpty()) {
            Button(scene.text(R.string.whole_history), Modifier.fillMaxWidth(), ButtonKind.GHOST) {
                scene.go.to(Route.History(goalId = goal.id))
            }
        }
        Txt(
            scene.text(R.string.goal_free_note),
            Modifier.fillMaxWidth(),
            15,
            color = colors.second,
            align = TextAlign.Center,
        )
    }
}

/** "100 ч за 94 раза, с 14 апреля по 9 марта" */
private fun summary(
    scene: Scene,
    progress: GoalProgress,
): String {
    val goal = progress.goal
    val today = scene.moment.today
    val end = progress.reachedOn ?: today
    val gains = progress.gains.filter { !it.isStart }
    val times = gains.count { it.value > 0 }
    val value = scene.words.long(goal.measure, progress.value)
    val isCounted = goal.metric == Metric.TIME || goal.metric == Metric.AMOUNT || goal.metric == Metric.MONEY
    val what =
        when {
            times == 0 -> null
            isCounted ->
                scene.text(
                    R.string.reached_times,
                    value,
                    scene.words.count(R.plurals.times, times, times.toString()),
                )
            else -> value
        }
    val start = gains.minOfOrNull { it.day } ?: goal.createdOn
    val dates =
        if (start < end) {
            scene.text(R.string.reached_dates, scene.words.date(start, today), scene.words.date(end, today))
        } else {
            scene.words.date(end, today)
        }
    return listOfNotNull(what, dates).joinToString(", ")
}
