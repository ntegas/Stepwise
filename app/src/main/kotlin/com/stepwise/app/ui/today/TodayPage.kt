package com.stepwise.app.ui.today

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.stepwise.app.R
import com.stepwise.app.RowRef
import com.stepwise.app.design.Bar
import com.stepwise.app.design.Button
import com.stepwise.app.design.ButtonKind
import com.stepwise.app.design.Card
import com.stepwise.app.design.Divider
import com.stepwise.app.design.Empty
import com.stepwise.app.design.Icon
import com.stepwise.app.design.IconButton
import com.stepwise.app.design.Note
import com.stepwise.app.design.Section
import com.stepwise.app.design.Title
import com.stepwise.app.design.Txt
import com.stepwise.app.design.W600
import com.stepwise.app.text.Under
import com.stepwise.app.ui.Page
import com.stepwise.app.ui.Route
import com.stepwise.app.ui.Tab
import com.stepwise.app.ui.calendar.DayFree
import com.stepwise.app.ui.calendar.Stepper
import com.stepwise.app.ui.parts.DeedRow
import com.stepwise.app.ui.parts.DragList
import com.stepwise.app.ui.parts.RowBody
import com.stepwise.app.ui.parts.RowsState
import com.stepwise.app.ui.parts.rememberRows
import com.stepwise.app.ui.scene
import com.stepwise.domain.engine.DayPlan
import com.stepwise.domain.engine.Line
import com.stepwise.domain.engine.plusDays
import com.stepwise.domain.model.Review
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlin.math.abs

/** Today, and the days before and after it one by one: with the arrows or with a swipe. */
@Composable
fun TodayPage() {
    val scene = scene
    val go = scene.go
    val today = scene.moment.today
    val day = go.dayShown(today)
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val step: (Int) -> Unit = { shift ->
        go.turnTo(day.plusDays(shift), today)
        scope.launch { scroll.scrollTo(0) }
    }
    BackHandler(day != today) { go.turnTo(today, today) }
    DisposableEffect(day) {
        go.createDay = day.toString().takeIf { day > today }
        onDispose { go.createDay = null }
    }
    val rows = rememberRows()
    LaunchedEffect(go.moving) {
        go.moving?.let(rows::moveOnly)
        go.moving = null
    }
    val turn by rememberUpdatedState(step)
    Box(Modifier.pointerInput(Unit) { swipes { turn(it) } }) {
        Page(scroll) {
            DayHead(day, step)
            AnimatedContent(day, transitionSpec = { slide(targetState > initialState) }, label = "day") { shown ->
                Column(Modifier.fillMaxWidth()) { if (shown < today) PastBody(shown) else DayBody(shown, rows) }
            }
        }
    }
}

private fun slide(isForward: Boolean): ContentTransform {
    val side = if (isForward) 1 else -1
    return (slideInHorizontally { it * side } + fadeIn()) togetherWith (slideOutHorizontally { -it * side } + fadeOut())
}

private val SWIPE = 64.dp

/** A finger drawn to the left asks for the next day. */
private suspend fun PointerInputScope.swipes(onStep: (Int) -> Unit) {
    var way = 0f
    detectHorizontalDragGestures(
        onDragStart = { way = 0f },
        onDragEnd = { if (abs(way) > SWIPE.toPx()) onStep(if (way < 0) 1 else -1) },
    ) { _, by -> way += by }
}

@Composable
private fun DayBody(
    day: LocalDate,
    rows: RowsState,
) {
    val scene = scene
    val isToday = day == scene.moment.today
    val plan = remember(scene, day) { scene.moment.planner.plan(day) }
    if (isToday) Progress(plan)
    if (!isToday && plan.lines.isEmpty()) return DayFree(day)
    if (plan.counted.isEmpty() && plan.soon.isEmpty()) NothingToday()
    if (plan.overdue.isNotEmpty()) {
        val isYesterday = plan.overdue.all { it.planned == scene.moment.today.plusDays(-1) }
        Section(scene.text(if (isYesterday) R.string.today_overdue_yesterday else R.string.today_overdue))
        Rows(plan.overdue, plan, rows, isLate = true)
    }
    if (plan.lines.isNotEmpty()) {
        Section(scene.text(R.string.today_plan))
        Card {
            DragList(plan.lines, { it.id }, { scene.actions.order(plan.day, it) }) { line, isFirst ->
                DeedRow(line, line, plan.day, rows, isFirst)
            }
        }
    }
    if (!isToday) return
    if (plan.soon.isNotEmpty()) {
        Section(scene.text(R.string.today_soon))
        Rows(plan.soon, plan, rows)
    }
    plan.lines.filter { it.review.isNotEmpty() }.forEach { Reviews(it, plan) }
}

/** What was done on a day behind and what was not. Both can still be marked, and the rest can be moved. */
@Composable
private fun PastBody(day: LocalDate) {
    val scene = scene
    val rows = rememberRows(isFolded = true)
    val plan = remember(scene, day) { scene.moment.planner.plan(day) }
    if (plan.lines.isEmpty()) return DayFree(day)
    Progress(plan)
    val (open, held) = plan.lines.partition { it.state == null }
    if (held.isNotEmpty()) {
        Section(scene.text(R.string.goal_done))
        Rows(held, plan, rows)
    }
    if (open.isNotEmpty()) {
        Section(scene.text(R.string.today_overdue))
        Rows(open, plan, rows, isLate = true)
    }
}

@Composable
private fun NothingToday() {
    val scene = scene
    Empty(Icon.Today, scene.text(R.string.today_empty), scene.text(R.string.today_empty_text)) {
        Button(scene.text(R.string.add_deed), Modifier.width(260.dp)) { scene.go.to(Route.Create()) }
        Button(scene.text(R.string.open_lists), Modifier.width(260.dp), ButtonKind.GHOST) { scene.go.tab(Tab.LISTS) }
    }
}

@Composable
private fun DayHead(
    day: LocalDate,
    onStep: (Int) -> Unit,
) {
    val scene = scene
    val (name, date) = scene.words.dayTitle(day, scene.moment.today)
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Top) {
        Column(Modifier.weight(1f).padding(top = 6.dp)) { Title(name) }
        IconButton(Icon.Stats, scene.text(R.string.statistics)) { scene.go.to(Route.Statistics) }
        IconButton(Icon.Search, scene.text(R.string.search)) { scene.go.to(Route.Search) }
        IconButton(Icon.Gear, scene.text(R.string.settings)) { scene.go.to(Route.Settings) }
    }
    Stepper(date, R.string.prev_day, R.string.next_day, onStep = onStep)
}

@Composable
private fun Progress(plan: DayPlan) {
    val total = plan.counted.size
    if (total == 0) return
    Row(Modifier.padding(top = 4.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Bar(plan.done.toDouble() / total, Modifier.weight(1f))
        Txt(scene.text(R.string.of_count, plan.done, total), size = 15, weight = W600)
    }
}

@Composable
private fun Rows(
    lines: List<Line>,
    plan: DayPlan,
    rows: RowsState,
    isLate: Boolean = false,
) = Card { lines.forEachIndexed { at, line -> DeedRow(line, line, plan.day, rows, at == 0, isLate) } }

/** Learned lines that came back once: remembered ones leave for good, forgotten ones join the queue. */
@Composable
private fun Reviews(
    list: Line,
    plan: DayPlan,
) {
    val scene = scene
    Section(scene.text(R.string.today_review))
    Card {
        list.review.forEachIndexed { at, line ->
            val ref = RowRef(list.item.id, list.key, line.id, plan.day)
            val isForgotten = scene.data.mark(line.item.id, line.key)?.review == Review.FORGOTTEN
            if (at > 0) Divider()
            val under = Under(if (isForgotten) scene.text(R.string.forgot_back) else "")
            RowBody(line, under, isStep = false, onMark = { scene.actions.tap(ref) }) {
                if (!line.isDone && !isForgotten) {
                    Button(
                        scene.text(R.string.forgot),
                        kind = ButtonKind.SOFT,
                        height = 44.dp,
                    ) { scene.actions.forgot(ref) }
                }
            }
        }
    }
    Note(scene.text(R.string.today_review_note), Modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp))
}
