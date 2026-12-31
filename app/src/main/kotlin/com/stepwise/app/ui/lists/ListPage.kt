package com.stepwise.app.ui.lists

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.stepwise.app.R
import com.stepwise.app.design.Button
import com.stepwise.app.design.ButtonKind
import com.stepwise.app.design.Card
import com.stepwise.app.design.Chips
import com.stepwise.app.design.Divider
import com.stepwise.app.design.Empty
import com.stepwise.app.design.Fold
import com.stepwise.app.design.Head
import com.stepwise.app.design.Icon
import com.stepwise.app.design.IconButton
import com.stepwise.app.design.LinkRow
import com.stepwise.app.design.Option
import com.stepwise.app.design.Section
import com.stepwise.app.design.Segments
import com.stepwise.app.design.Txt
import com.stepwise.app.design.colors
import com.stepwise.app.design.silent
import com.stepwise.app.newId
import com.stepwise.app.text.FormWords
import com.stepwise.app.text.Under
import com.stepwise.app.ui.Page
import com.stepwise.app.ui.Route
import com.stepwise.app.ui.Tab
import com.stepwise.app.ui.form.Draft
import com.stepwise.app.ui.form.Gone
import com.stepwise.app.ui.form.Keep
import com.stepwise.app.ui.form.Unfinished
import com.stepwise.app.ui.form.asOf
import com.stepwise.app.ui.goals.NewGoalForm
import com.stepwise.app.ui.parts.AddBar
import com.stepwise.app.ui.parts.DeedRow
import com.stepwise.app.ui.parts.DragList
import com.stepwise.app.ui.parts.LinesEditor
import com.stepwise.app.ui.parts.MonthPicker
import com.stepwise.app.ui.parts.NameField
import com.stepwise.app.ui.parts.RowMode
import com.stepwise.app.ui.parts.RowName
import com.stepwise.app.ui.parts.Typed
import com.stepwise.app.ui.parts.rememberLines
import com.stepwise.app.ui.parts.rememberRows
import com.stepwise.app.ui.past.HistoryView
import com.stepwise.app.ui.scene
import com.stepwise.domain.engine.Line
import com.stepwise.domain.engine.plusDays
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.ItemKind
import com.stepwise.domain.model.Keys
import com.stepwise.domain.model.ListShow
import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable

@Composable
fun ListPage(route: Route.ItemList) {
    val scene = scene
    val list = scene.data.items[route.listId]
    if (list == null || list.deletedOn != null) return Gone()
    var tab by rememberSaveable { mutableIntStateOf(route.tab) }
    val isAnytime = list.show == ListShow.Anytime
    val bar: @Composable () -> Unit = {
        AddBar({
            scene.actions.addLines(it, list.id)
        }) { scene.go.to(Route.Create(listId = list.id, title = it, day = scene.moment.today.toString())) }
    }
    Page(foot = bar.takeIf { list.archivedOn == null && (!isAnytime || tab == 0) }) {
        ListHead(list)
        if (isAnytime) {
            Segments(
                listOf(scene.text(R.string.tab_list), scene.text(R.string.history)),
                tab,
                Modifier.padding(bottom = 12.dp),
            ) {
                tab =
                    it
            }
        }
        if (isAnytime && tab == 1) HistoryView(list) else Lines(list)
    }
}

@Composable
private fun ListHead(list: Item) {
    val scene = scene
    var isOpen by rememberSaveable { mutableStateOf(false) }
    Head(list.title, { scene.go.back() }, scene.text(R.string.back)) {
        IconButton(Icon.More, scene.text(R.string.more), color = colors.second) { isOpen = !isOpen }
    }
    Fold(isOpen) {
        Card(Modifier.padding(top = 2.dp, bottom = 14.dp)) {
            val rename = { title: String ->
                if (title.isNotBlank()) scene.actions.change(list.id) { copy(title = title.trim()) }
            }
            Typed(list.title, rename) { text, onType ->
                NameField(text, Modifier.padding(14.dp), scene.text(R.string.list_name), onChange = onType)
            }
            if (list.show == ListShow.Hidden) {
                ListSettings(list, first = false, onNewGoal = { scene.go.to(Route.GoalFor(list.id)) }) { next ->
                    scene.actions.change(list.id) {
                        copy(show = next.show, goalId = next.goalId, goalAmount = next.goalAmount)
                    }
                }
                LinkRow(
                    Icon.Today,
                    scene.text(R.string.pick_today),
                    arrow = false,
                ) { scene.go.to(Route.PickDeeds(list.id)) }
            }
            LinkRow(Icon.Copy, scene.text(R.string.make_copy), arrow = false) {
                val copy = scene.moment.editing.copy(list, scene.text(R.string.copy_name, list.title))
                scene.actions.save(copy)
                scene.go.back()
                scene.go.to(Route.ItemList(copy.first().id))
            }
            if (list.archivedOn == null) {
                LinkRow(Icon.Box, scene.text(R.string.to_archive), arrow = false) {
                    scene.actions.archive(list)
                    scene.go.back()
                }
            } else {
                LinkRow(Icon.Box, scene.text(R.string.to_restore), arrow = false) {
                    scene.actions.restore(list)
                }
            }
            listOf(false to R.string.delete_with, true to R.string.delete_keep).forEach { (keep, name) ->
                LinkRow(Icon.Trash, scene.text(name), color = colors.warn, arrow = false) {
                    scene.actions.delete(list, keep)
                    scene.go.back()
                }
            }
        }
    }
}

const val PORTION = 60

@Composable
private fun Lines(list: Item) {
    val scene = scene
    val today = scene.moment.today
    val planner = scene.moment.planner
    val lines = remember(scene, list.id) { scene.data.children(list.id) }
    val (done, open) = lines.partition { scene.data.isClosed(it) }
    val session = remember(scene, list.id) { planner.openSession(list)?.let { planner.line(list, it.key, today) } }
    val shown = remember(scene, list.id) { session ?: planner.line(list, Keys.day(today), today) }
    val isAnytime = list.show == ListShow.Anytime
    val settings: @Composable () -> Unit = {
        Card(Modifier.padding(bottom = 12.dp)) {
            ListSettings(list, onNewGoal = { scene.go.to(Route.GoalFor(list.id)) }) { next ->
                scene.actions.change(list.id) {
                    copy(show = next.show, goalId = next.goalId, goalAmount = next.goalAmount)
                }
            }
        }
    }
    val state =
        when {
            session != null -> scene.text(R.string.session_now, session.stepsDone, session.steps.size)
            isAnytime -> sessionState(list)
            lines.isEmpty() -> ""
            else -> scene.text(R.string.list_done, done.size, lines.size)
        }
    if (state.isNotEmpty()) {
        Txt(
            state,
            Modifier.padding(start = 4.dp, end = 4.dp, bottom = 10.dp),
            15,
            color = colors.second,
        )
    }
    if (isAnytime && lines.isNotEmpty() && list.archivedOn == null) {
        Button(
            scene.text(
                if (session ==
                    null
                ) {
                    R.string.begin
                } else {
                    R.string.go_on
                },
            ),
            Modifier.fillMaxWidth().padding(bottom = 12.dp),
            icon = Icon.Play,
        ) {
            scene.actions.startSession(list)
            scene.go.tab(Tab.TODAY)
        }
    }
    if (!isAnytime && list.show != ListShow.Hidden) settings()
    when {
        lines.isEmpty() -> Empty(Icon.List, scene.text(R.string.list_empty), scene.text(R.string.list_empty_text))
        session != null -> SessionLines(session)
        isAnytime -> PlainLines(open + done)
        else -> OpenLines(open, shown)
    }
    if (isAnytime) Column(Modifier.padding(top = 12.dp)) { settings() }
    if (!isAnytime && done.isNotEmpty()) DoneLines(done)
}

@Composable
private fun sessionState(list: Item): String {
    val scene = scene
    val last = scene.data.marksOf(list.id).maxOfOrNull { it.day }
    val done = scene.text(R.string.sessions_line, sessionsDone(scene, list))
    return if (last ==
        null
    ) {
        sessionsDone(scene, list).let(scene.words::capital)
    } else {
        scene.text(R.string.sessions_last, done, scene.words.near(last, scene.moment.today))
    }
}

@Composable
private fun OpenLines(
    items: List<Item>,
    shown: Line,
) {
    val scene = scene
    if (items.isEmpty()) return
    val rows = rememberRows()
    var limit by rememberSaveable { mutableIntStateOf(PORTION) }
    Card {
        DragList(items.take(limit), { it.id }, scene.actions::arrange) { item, isFirst ->
            val today = scene.moment.today
            val part = shown.findItem(item.id)
            val line = part ?: scene.moment.planner.let { it.line(item, it.currentKey(item), today) }
            val under =
                if (part != null &&
                    item.schedule.isEmpty
                ) {
                    Under(scene.text(R.string.today))
                } else {
                    scene.lineWords.inList(item, scene.moment.planner)
                }
            DeedRow(if (part == null) line else shown, line, today, rows, isFirst, mode = RowMode.LIST, under = under)
        }
    }
    More(items.size - limit) { limit += PORTION }
}

@Composable
fun More(
    left: Int,
    onTap: () -> Unit,
) {
    if (left >
        0
    ) {
        Button(
            scene.text(R.string.show_more, minOf(left, PORTION)),
            Modifier.fillMaxWidth().padding(top = 8.dp),
            ButtonKind.GHOST,
            onTap = onTap,
        )
    }
}

@Composable
private fun DoneLines(items: List<Item>) {
    val scene = scene
    val rows = rememberRows()
    var limit by rememberSaveable { mutableIntStateOf(PORTION) }
    val sorted = items.sortedByDescending { scene.data.mark(it.id, Keys.ONCE)?.day }
    Section(scene.text(R.string.done_section))
    Card {
        sorted.take(limit).forEachIndexed { at, item ->
            val line = scene.moment.planner.line(item, Keys.ONCE, scene.moment.today)
            DeedRow(
                line,
                line,
                scene.moment.today,
                rows,
                at == 0,
                mode = RowMode.PLAIN,
                under = scene.lineWords.inList(item, scene.moment.planner),
            )
        }
    }
    More(items.size - limit) { limit += PORTION }
}

@Composable
private fun SessionLines(session: Line) {
    val scene = scene
    val rows = rememberRows()
    Card {
        DragList(session.steps, { it.item.id }, scene.actions::arrange) { line, isFirst ->
            DeedRow(session, line, scene.moment.today, rows, isFirst, mode = RowMode.TOP_STEP)
        }
    }
}

/** Exercises of a list that is not started: nothing to mark, only to open and to reorder. */
@Composable
fun PlainLines(items: List<Item>) {
    val scene = scene
    val words = FormWords(scene.words, scene.moment.today)
    var limit by rememberSaveable { mutableIntStateOf(PORTION) }
    Card {
        DragList(items.take(limit), { it.id }, scene.actions::arrange) { item, isFirst ->
            Column {
                if (!isFirst) Divider()
                Row(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(
                            min = 64.dp,
                        ).padding(start = 20.dp, end = 8.dp, top = 9.dp, bottom = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val under = Under(words.exercise(item))
                    RowName(
                        item.title,
                        under,
                        isStep = false,
                        isDone = false,
                        Modifier.weight(1f),
                    ) { scene.go.to(Route.Edit(item.id)) }
                    Icon(Icon.Drag, Modifier.padding(11.dp).silent(), 22.dp, colors.second)
                }
            }
        }
    }
    More(items.size - limit) { limit += PORTION }
}

/** A new list that was begun and not saved yet. */
@Serializable
private data class ListDraft(
    val list: Item,
    val lines: List<String> = emptyList(),
)

/** Creating a list: the name, all its lines at once and how it shows in Today. */
@Composable
fun NewListForm(
    head: @Composable () -> Unit,
    goalId: String?,
    unfinished: Unfinished,
) {
    val scene = scene
    val kept = remember { unfinished.read(ListDraft.serializer()) }
    val lines = rememberLines(kept?.lines.orEmpty())
    var name by rememberSaveable { mutableStateOf(kept?.list?.title.orEmpty()) }
    val id = rememberSaveable { kept?.list?.id ?: newId() }
    val clean = Item(id, "", scene.moment.today, ItemKind.LIST, goalId = goalId)
    var settings by rememberSaveable(stateSaver = Draft.ITEM_SAVER) {
        mutableStateOf(kept?.list?.asOf(scene.moment.today, scene.data, isRoot = true)?.copy(title = "") ?: clean)
    }
    val written = ListDraft(settings.copy(title = name.trim()), lines.all)
    Keep(unfinished, ListDraft.serializer(), written.takeUnless { it == ListDraft(clean) })
    var isGoal by rememberSaveable { mutableStateOf(false) }
    if (isGoal) {
        val close = { isGoal = false }
        BackHandler(onBack = close)
        val top: @Composable () -> Unit = { Head(scene.text(R.string.new_goal), close, scene.text(R.string.back)) }
        NewGoalForm(top, note = scene.text(R.string.goal_for_list), button = R.string.goal_save_link) { goal ->
            settings = settings.copy(goalId = goal.id, goalAmount = null)
            close()
        }
        return
    }
    val save = {
        val position = scene.moment.editing.nextPosition(null)
        val list = settings.copy(title = name.trim(), position = position)
        val inside =
            lines.all.mapIndexed {
                at,
                title,
                ->
                Item(newId(), title, scene.moment.today, parentId = id, position = at.toDouble())
            }
        unfinished.drop()
        scene.actions.save(listOf(list) + inside)
        scene.go.back()
        scene.go.to(Route.ItemList(id))
    }
    Page(foot = {
        Button(scene.text(R.string.list_create), Modifier.fillMaxWidth(), enabled = name.isNotBlank()) { save() }
    }) {
        head()
        NameField(name, Modifier.padding(top = 18.dp), hint = scene.text(R.string.list_name)) { name = it }
        LinesEditor(lines)
        Card(Modifier.padding(top = 14.dp)) { ListSettings(settings, onNewGoal = { isGoal = true }) { settings = it } }
    }
}

/** "Выбрать дела на сегодня": ticks a few lines and gives them one day. */
@Composable
fun PickDeedsPage(route: Route.PickDeeds) {
    val scene = scene
    val list = scene.data.items[route.listId] ?: return Gone()
    val today = scene.moment.today
    val lines = scene.data.children(list.id).filter { !scene.data.isClosed(it) && it.schedule.repeat == null }
    var limit by rememberSaveable { mutableIntStateOf(PORTION) }
    var picked by rememberSaveable { mutableStateOf(emptyList<String>()) }
    var choice by rememberSaveable { mutableIntStateOf(0) }
    var other by rememberSaveable { mutableStateOf(today.plusDays(2).toString()) }
    val day = if (choice == 2) LocalDate.parse(other) else today.plusDays(choice)
    val save: @Composable () -> Unit = {
        Button(scene.text(R.string.give_date), Modifier.fillMaxWidth(), enabled = picked.isNotEmpty()) {
            scene.actions.schedule(picked.toSet(), day)
            scene.go.back()
        }
    }
    Page(foot = save) {
        Head(scene.text(R.string.pick_deeds), { scene.go.back() }, scene.text(R.string.back))
        Card(padding = PaddingValues(horizontal = 14.dp)) {
            lines.take(limit).forEachIndexed { at, item ->
                val isOn = item.id in picked
                val under = scene.lineWords.inList(item, scene.moment.planner).text
                Option(item.title, isOn, at == 0, under, box = true, onTap = {
                    picked =
                        if (isOn) picked - item.id else picked + item.id
                })
            }
        }
        More(lines.size - limit) { limit += PORTION }
        Section(scene.text(R.string.which_day))
        Card(padding = PaddingValues(12.dp)) {
            val names =
                listOf(
                    scene.words.capital(scene.text(R.string.today)),
                    scene.words.capital(scene.text(R.string.tomorrow)),
                    scene.text(R.string.other_day),
                )
            Chips(names, { it == choice }) { choice = it }
            if (choice == 2) MonthPicker(day, { it == day }, first = today) { other = it.toString() }
        }
    }
}
