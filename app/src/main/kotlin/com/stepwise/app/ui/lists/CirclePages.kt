package com.stepwise.app.ui.lists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import com.stepwise.app.RowRef
import com.stepwise.app.design.Button
import com.stepwise.app.design.ButtonKind
import com.stepwise.app.design.Card
import com.stepwise.app.design.Divider
import com.stepwise.app.design.Fold
import com.stepwise.app.design.Head
import com.stepwise.app.design.Icon
import com.stepwise.app.design.IconButton
import com.stepwise.app.design.LinkRow
import com.stepwise.app.design.Note
import com.stepwise.app.design.Segments
import com.stepwise.app.design.SettingRow
import com.stepwise.app.design.Toggle
import com.stepwise.app.design.Txt
import com.stepwise.app.design.W400
import com.stepwise.app.design.W600
import com.stepwise.app.design.colors
import com.stepwise.app.ui.Page
import com.stepwise.app.ui.Route
import com.stepwise.app.ui.Scene
import com.stepwise.app.ui.form.Gone
import com.stepwise.app.ui.form.SettingKey
import com.stepwise.app.ui.form.SettingRows
import com.stepwise.app.ui.parts.DragList
import com.stepwise.app.ui.parts.MonthPicker
import com.stepwise.app.ui.past.HistoryView
import com.stepwise.app.ui.past.MarkRows
import com.stepwise.app.ui.scene
import com.stepwise.domain.engine.Circle
import com.stepwise.domain.engine.CircleDay
import com.stepwise.domain.engine.plusDays
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Mark

private const val COMING = 7

/** "Зал": its days in order, what comes next, and the history of all of them together. */
@Composable
fun CirclePage(route: Route.Circle) {
    val scene = scene
    val item = scene.data.items[route.itemId]
    if (item == null || item.deletedOn != null) return Gone()
    var tab by rememberSaveable { mutableIntStateOf(route.tab) }
    Page {
        CircleHead(item)
        val names = listOf(R.string.gym_days, R.string.gym_next, R.string.history).map { scene.text(it) }
        Segments(names, tab, Modifier.padding(bottom = 12.dp)) { tab = it }
        when (tab) {
            0 -> CircleDays(item)
            1 -> Coming(item)
            else -> HistoryView(item)
        }
    }
}

@Composable
private fun CircleHead(item: Item) {
    val scene = scene
    var isOpen by rememberSaveable { mutableStateOf(false) }
    Head(item.title, { scene.go.back() }, scene.text(R.string.back)) {
        IconButton(Icon.Edit, scene.text(R.string.act_edit)) { scene.go.to(Route.Edit(item.id)) }
        IconButton(Icon.More, scene.text(R.string.more), color = colors.second) { isOpen = !isOpen }
    }
    Fold(isOpen) {
        Card(Modifier.padding(top = 2.dp, bottom = 14.dp)) {
            LinkRow(Icon.Copy, scene.text(R.string.make_copy), first = true, arrow = false) {
                val copy = scene.moment.editing.copy(item, scene.text(R.string.copy_name, item.title))
                scene.actions.save(copy)
                scene.go.back()
                scene.go.to(Route.Circle(copy.first().id))
            }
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
            LinkRow(
                Icon.Box,
                scene.text(
                    if (item.archivedOn ==
                        null
                    ) {
                        R.string.to_archive
                    } else {
                        R.string.to_restore
                    },
                ),
                arrow = false,
            ) {
                if (item.archivedOn == null) {
                    scene.actions.archive(item)
                    scene.go.back()
                } else {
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

@Composable
private fun CircleDays(item: Item) {
    val scene = scene
    val days = scene.data.children(item.id)
    Card {
        DragList(days, { it.id }, scene.actions::arrange) { day, isFirst ->
            BigRow(Icon.List, day.title, inside(scene, day), isFirst) { scene.go.to(Route.CircleDay(day.id)) }
        }
    }
    Button(
        scene.text(R.string.add_day),
        Modifier.fillMaxWidth().padding(vertical = 12.dp),
        ButtonKind.SOFT,
        Icon.Plus,
    ) {
        scene.go.to(Route.Edit(item.id, step = Route.NEW))
    }
    val rows = listOf(SettingKey.REPEAT, SettingKey.TIME, SettingKey.GOAL, SettingKey.AREA)
    SettingRows(item, days, rows, isRoot = true, openRow = null, onNewGoal = null) { next ->
        scene.actions.change(item.id) {
            copy(schedule = next.schedule, goalId = next.goalId, goalAmount = next.goalAmount, area = next.area)
        }
    }
    val next = remember(scene, item) { Circle(scene.data, item, scene.moment.today).next() } ?: return
    val near = scene.words.capital(scene.words.near(next.day, scene.moment.today))
    Note(
        scene.text(R.string.gym_coming, near, next.step.title),
        Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp),
    )
}

private const val NAMED = 2

/** "Подтягивания, тяга в наклоне и ещё 3" */
private fun inside(
    scene: Scene,
    day: Item,
): String {
    val names = scene.data.children(day.id).map { it.title }
    val first = names.take(NAMED).joinToString(", ")
    return if (names.size > NAMED) scene.text(R.string.and_more, first, names.size - NAMED) else first
}

@Composable
private fun Coming(item: Item) {
    val scene = scene
    val today = scene.moment.today
    val ahead =
        remember(scene, item) { Circle(scene.data, item, today).ahead(today.plusDays(COMING)).groupBy { it.day } }
    Card {
        val first = if (ahead[today] == null) 1 else 0
        for (shift in first..COMING) {
            val day = today.plusDays(shift)
            val names = ahead[day]?.joinToString(", ") { it.step.title }
            if (shift > first) Divider()
            Row(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp, vertical = 4.dp),
                Arrangement.spacedBy(12.dp),
                Alignment.CenterVertically,
            ) {
                val color = if (names == null) colors.second else colors.ink
                Txt(scene.words.shortDay(day, today), Modifier.weight(1f), color = color)
                Txt(
                    names ?: scene.text(R.string.rest),
                    weight =
                        if (names ==
                            null
                        ) {
                            W400
                        } else {
                            W600
                        },
                    color = if (names == null) colors.second else colors.accent,
                )
            }
        }
    }
    Note(scene.text(R.string.gym_shift), Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp))
}

/** "Грудь": its own list of exercises. */
@Composable
fun CircleDayPage(route: Route.CircleDay) {
    val scene = scene
    val day = scene.data.items[route.itemId]
    val owner = day?.let(scene.data::parent)
    if (day == null || owner == null || day.deletedOn != null) return Gone()
    val planner = scene.moment.planner
    val today = scene.moment.today
    val next =
        remember(scene, day) {
            Circle(scene.data, owner, today)
                .ahead(today.plusDays(AHEAD))
                .firstOrNull { it.step.id == day.id }
        }
    var isOpen by rememberSaveable { mutableStateOf(false) }
    var isHistory by rememberSaveable { mutableStateOf(false) }
    Page {
        Head(day.title, { scene.go.back() }, scene.text(R.string.back)) {
            IconButton(Icon.More, scene.text(R.string.more), color = colors.second) { isOpen = !isOpen }
        }
        Fold(isOpen) {
            Card(Modifier.padding(top = 2.dp, bottom = 14.dp)) {
                if (next != null) MoveDay(next) { isOpen = false }
                LinkRow(Icon.Edit, scene.text(R.string.act_edit), first = next == null, arrow = false) {
                    scene.go.to(Route.Edit(day.id))
                }
                LinkRow(Icon.Trash, scene.text(R.string.delete_day), color = colors.warn, arrow = false) {
                    scene.actions.delete(day)
                    scene.go.back()
                }
            }
        }
        val days = scene.data.children(owner.id)
        val place = scene.text(R.string.day_line, owner.title, days.indexOfFirst { it.id == day.id } + 1, days.size)
        val state = next?.let { scene.text(R.string.day_next, place, scene.words.near(it.day, today)) } ?: place
        Txt(state, Modifier.padding(start = 4.dp, end = 4.dp, bottom = 12.dp), 15, color = colors.second)
        val exercises = scene.data.children(day.id)
        if (exercises.isEmpty()) Note(scene.text(R.string.day_empty), Modifier.padding(4.dp)) else PlainLines(exercises)
        Button(
            scene.text(R.string.add_exercise),
            Modifier.fillMaxWidth().padding(top = 12.dp),
            ButtonKind.SOFT,
            Icon.Plus,
        ) {
            scene.go.to(Route.Edit(day.id, step = Route.NEW))
        }
        Note(scene.text(R.string.day_note), Modifier.padding(start = 4.dp, end = 4.dp, top = 12.dp))
        val marks = scene.data.marksOf(day.id).sortedByDescending { it.day }
        if (marks.isNotEmpty() && planner.isCircleDay(day)) {
            Button(scene.text(R.string.day_history), Modifier.fillMaxWidth().padding(top = 4.dp), ButtonKind.GHOST) {
                isHistory =
                    !isHistory
            }
            Fold(isHistory) { Column { MarkRows(marks) } }
        }
    }
}

private const val AHEAD = 60

@Composable
private fun MoveDay(
    next: CircleDay,
    onDone: () -> Unit,
) {
    val scene = scene
    var isOpen by rememberSaveable { mutableStateOf(false) }
    var shift by rememberSaveable { mutableStateOf(true) }
    SettingRow(Icon.Calendar, scene.text(R.string.act_move), "", isOpen, first = true, onTap = { isOpen = !isOpen }) {
        Column {
            MonthPicker(maxOf(next.day, scene.moment.today), { false }, first = scene.moment.today) { to ->
                val at = RowRef(next.step.id, next.key, Mark.idOf(next.step.id, next.key), scene.moment.today)
                scene.actions.move(at, to, shift)
                onDone()
            }
            Toggle(scene.text(R.string.move_shift), shift, scene.text(R.string.move_shift_note)) { shift = it }
            Note(scene.text(R.string.move_circle_hint), Modifier.padding(top = 10.dp))
        }
    }
}
