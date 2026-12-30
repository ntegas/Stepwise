package com.stepwise.app.ui.lists

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import com.stepwise.app.design.Button
import com.stepwise.app.design.Card
import com.stepwise.app.design.Chips
import com.stepwise.app.design.Divider
import com.stepwise.app.design.Empty
import com.stepwise.app.design.Head
import com.stepwise.app.design.Icon
import com.stepwise.app.design.IconButton
import com.stepwise.app.design.Note
import com.stepwise.app.design.Section
import com.stepwise.app.design.Title
import com.stepwise.app.design.Txt
import com.stepwise.app.design.W500
import com.stepwise.app.design.colors
import com.stepwise.app.design.tap
import com.stepwise.app.text.Under
import com.stepwise.app.ui.Page
import com.stepwise.app.ui.Route
import com.stepwise.app.ui.Scene
import com.stepwise.app.ui.parts.AddBar
import com.stepwise.app.ui.parts.DeedRow
import com.stepwise.app.ui.parts.RowMode
import com.stepwise.app.ui.parts.RowsState
import com.stepwise.app.ui.parts.rememberRows
import com.stepwise.app.ui.scene
import com.stepwise.domain.engine.Circle
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Keys
import com.stepwise.domain.model.ListShow
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Repeat

/** The title of a tab with its buttons on the right. */
@Composable
fun TabHead(
    title: String,
    right: @Composable RowScope.() -> Unit = {},
) = Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
    Title(title, Modifier.weight(1f))
    right()
}

@Composable
fun BigRow(
    icon: Icon,
    name: String,
    note: String,
    first: Boolean,
    onTap: () -> Unit,
) = Column {
    if (!first) Divider()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 64.dp)
            .tap(onTap = onTap)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).clip(RoundedCornerShape(13.dp)).background(colors.soft), Alignment.Center) {
            Icon(icon, size = 21.dp, color = colors.accent)
        }
        Column(Modifier.weight(1f)) {
            Txt(name, size = 17, weight = W500)
            if (note.isNotEmpty()) Note(note, Modifier.padding(top = 2.dp))
        }
        Icon(Icon.Next, size = 16.dp, color = colors.second)
    }
}

@Composable
fun ListsPage() =
    Page {
        val scene = scene
        val lists = remember(scene) { scene.data.children(null).filter { it.isList } }
        val changing = remember(scene) { topDeeds(scene).filter { isChanging(scene, it) } }
        TabHead(scene.text(R.string.tab_lists)) {
            IconButton(Icon.Search, scene.text(R.string.search)) { scene.go.to(Route.Search) }
            IconButton(Icon.Plus, scene.text(R.string.new_list)) { scene.go.to(Route.Create(1)) }
        }
        val undated = remember(scene) { undatedDeeds(scene).size }
        val all = remember(scene) { topDeeds(scene).size }
        if (all > 0) {
            Card(Modifier.padding(top = 10.dp)) {
                BigRow(
                    Icon.Calendar,
                    scene.text(R.string.undated),
                    scene.words.count(R.plurals.undated_note, undated),
                    true,
                ) {
                    scene.go.to(Route.Undated)
                }
                BigRow(Icon.Box, scene.text(R.string.all_deeds), scene.words.count(R.plurals.deeds, all), false) {
                    scene.go.to(Route.AllDeeds)
                }
            }
        }
        if (lists.isNotEmpty()) {
            Section(scene.text(R.string.my_lists))
            Card {
                lists.forEachIndexed { at, list ->
                    BigRow(
                        Icon.List,
                        list.title,
                        listNote(scene, list),
                        at == 0,
                    ) { scene.go.to(Route.ItemList(list.id)) }
                }
            }
        }
        if (changing.isNotEmpty()) {
            Section(scene.text(R.string.changing))
            Card {
                changing.forEachIndexed { at, item ->
                    val isCircle = item.schedule.repeat is Repeat.Circle
                    BigRow(if (isCircle) Icon.List else Icon.Steps, item.title, changingNote(scene, item), at == 0) {
                        scene.go.open(scene.data, item)
                    }
                }
            }
        }
        if (lists.isEmpty() && changing.isEmpty()) {
            Empty(Icon.List, scene.text(R.string.lists_empty), scene.text(R.string.lists_empty_text)) {
                Button(scene.text(R.string.list_new), Modifier.width(260.dp)) { scene.go.to(Route.Create(1)) }
            }
        }
    }

/**
 * Deeds that stand on their own or on an ordinary list, without the one-off ones already done. A list shown in Today
 * is one row there, so its lines (100 words) stay on its own page.
 */
fun topDeeds(
    scene: Scene,
    withMarkedToday: Boolean = false,
): List<Item> {
    val data = scene.data
    return data.items.values
        .filter { item ->
            val holder = data.parent(item)
            val isTop =
                if (item.parentId ==
                    null
                ) {
                    true
                } else {
                    holder?.isList == true && holder.isLive && holder.show == ListShow.Hidden
                }
            val isJustMarked = withMarkedToday && data.mark(item.id, Keys.ONCE)?.day == scene.moment.today
            isTop && !item.isList && item.isLive && (isJustMarked || !data.isClosed(item))
        }.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
}

private fun undatedDeeds(
    scene: Scene,
    withMarkedToday: Boolean = false,
): List<Item> =
    topDeeds(scene, withMarkedToday).filter { item ->
        item.pausedOn == null &&
            item.schedule.repeat == null &&
            scene.moment.planner.nextDay(item, scene.moment.today) == null
    }

/** Its steps differ from day to day: a circle, or steps with a repeat of their own. */
private fun isChanging(
    scene: Scene,
    item: Item,
): Boolean = item.schedule.repeat is Repeat.Circle || scene.data.children(item.id).any { it.schedule.repeat != null }

/** "по кругу · завтра «Спина»" */

/** The line under a list or a circle wherever it is named. */
fun bigNote(
    scene: Scene,
    item: Item,
): String = if (item.isList) listNote(scene, item) else circleNote(scene, item)

private fun circleNote(
    scene: Scene,
    item: Item,
): String {
    val next = Circle(scene.data, item, scene.moment.today).next()
    val near = next?.let { "${scene.words.near(it.day, scene.moment.today)} «${it.step.title}»" }
    return listOfNotNull(scene.words.repeat(item), near).joinToString(" · ")
}

private fun changingNote(
    scene: Scene,
    item: Item,
): String {
    val inside = scene.data.children(item.id).size
    val repeat = item.schedule.repeat
    if (repeat is Repeat.Circle) {
        val days = scene.words.count(R.plurals.circle_days, inside)
        return if (repeat.restDays == 0) days else "$days, ${scene.words.count(R.plurals.rest_days, repeat.restDays)}"
    }
    return listOf(scene.words.repeat(item), scene.words.count(R.plurals.of_steps_plain, inside))
        .filter {
            it.isNotEmpty()
        }.joinToString(" · ")
}

fun listNote(
    scene: Scene,
    list: Item,
): String {
    val lines = scene.data.children(list.id)
    val done = lines.count(scene.data::isClosed)
    return when (val show = list.show) {
        ListShow.Anytime -> "${scene.text(R.string.anytime)} · ${sessionsDone(scene, list)}"
        is ListShow.Parts -> "${scene.text(
            R.string.list_done_short,
            done,
            lines.size,
        )} · ${scene.text(R.string.per_day, show.count)}"
        else ->
            if (lines.isEmpty()) {
                scene.text(
                    R.string.list_no_lines,
                )
            } else {
                scene.text(R.string.list_done, done, lines.size)
            }
    }
}

/** "7 раз, ещё 1 частично" */
fun sessionsDone(
    scene: Scene,
    list: Item,
): String {
    val marks = scene.data.marksOf(list.id)
    val done = marks.count { it.state == MarkState.DONE }
    val partial = marks.size - done
    if (marks.isEmpty()) return scene.text(R.string.sessions_none)
    val times = scene.words.count(R.plurals.sessions_done, done)
    return if (partial == 0) times else scene.text(R.string.sessions_partial, times, partial)
}

@Composable
fun UndatedPage() {
    val scene = scene
    val rows = rememberRows()
    var limit by rememberSaveable { mutableIntStateOf(PORTION) }
    // What was marked just now stays until tomorrow, so a slip can be corrected.
    val deeds = remember(scene) { undatedDeeds(scene, withMarkedToday = true) }
    val bar: @Composable () -> Unit = {
        AddBar({ scene.actions.addLines(it, null) }) { scene.go.to(Route.Create(title = it)) }
    }
    Page(foot = bar) {
        Head(scene.text(R.string.undated), { scene.go.back() }, scene.text(R.string.back))
        Txt(
            scene.text(if (deeds.isEmpty()) R.string.undated_empty else R.string.undated_text),
            Modifier.padding(start = 4.dp, bottom = 12.dp),
            15,
            color = colors.second,
        )
        if (deeds.isEmpty()) return@Page
        Card {
            deeds.take(limit).forEachIndexed { at, item ->
                val line = scene.moment.planner.line(item, Keys.ONCE, scene.moment.today)
                val place = scene.data.parent(item)?.title ?: item.area?.let(scene.words::area).orEmpty()
                DeedRow(line, line, scene.moment.today, rows, at == 0, isLate = true, under = Under(place))
            }
        }
        More(deeds.size - limit) { limit += PORTION }
    }
}

@Composable
fun AllDeedsPage() {
    val scene = scene
    val rows = rememberRows()
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var limit by rememberSaveable { mutableIntStateOf(PORTION) }
    val undated = remember(scene) { undatedDeeds(scene, withMarkedToday = true).map { it.id }.toSet() }
    val deeds =
        remember(scene, filter) {
            topDeeds(scene, withMarkedToday = true).filter {
                when (filter) {
                    1 -> it.schedule.repeat != null
                    2 -> it.goalId != null
                    3 -> it.id in undated
                    else -> true
                }
            }
        }
    Page {
        Head(scene.text(R.string.all_deeds), { scene.go.back() }, scene.text(R.string.back))
        Chips(scene.words.array(R.array.deed_filters).toList(), {
            it == filter
        }, Modifier.padding(bottom = 12.dp), onCard = false) {
            filter = it
            limit = PORTION
        }
        if (deeds.isEmpty()) {
            Note(scene.text(R.string.filter_empty), Modifier.padding(start = 4.dp))
        } else {
            Card { deeds.take(limit).forEachIndexed { at, item -> AnyRow(item, at == 0, rows) } }
            More(deeds.size - limit) { limit += PORTION }
        }
    }
}

/** A deed outside of any day. A circle has no mark of its own, so it only opens. */
@Composable
fun AnyRow(
    item: Item,
    isFirst: Boolean,
    rows: RowsState,
) {
    val scene = scene
    val under = scene.lineWords.inList(item, scene.moment.planner)
    if (item.schedule.repeat is Repeat.Circle) {
        BigRow(Icon.List, item.title, circleNote(scene, item), isFirst) { scene.go.open(scene.data, item) }
        return
    }
    val root = scene.moment.planner.rootOf(item)
    val line = root.findItem(item.id) ?: root
    DeedRow(
        root,
        line,
        scene.moment.today,
        rows,
        isFirst,
        mode = RowMode.PLAIN,
        under =
            under.takeIf { it.text.isNotEmpty() } ?: Under(scene.text(R.string.without_date)),
    )
}
