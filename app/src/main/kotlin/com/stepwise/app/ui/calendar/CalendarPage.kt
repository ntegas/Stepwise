package com.stepwise.app.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.stepwise.app.R
import com.stepwise.app.RowRef
import com.stepwise.app.design.Button
import com.stepwise.app.design.Card
import com.stepwise.app.design.Divider
import com.stepwise.app.design.Empty
import com.stepwise.app.design.Icon
import com.stepwise.app.design.IconButton
import com.stepwise.app.design.Note
import com.stepwise.app.design.Section
import com.stepwise.app.design.Segments
import com.stepwise.app.design.TABULAR
import com.stepwise.app.design.Txt
import com.stepwise.app.design.W500
import com.stepwise.app.design.W600
import com.stepwise.app.design.colors
import com.stepwise.app.design.tap
import com.stepwise.app.ui.Page
import com.stepwise.app.ui.Route
import com.stepwise.app.ui.Scene
import com.stepwise.app.ui.lists.TabHead
import com.stepwise.app.ui.parts.DeedRow
import com.stepwise.app.ui.parts.MonthGrid
import com.stepwise.app.ui.parts.MonthHead
import com.stepwise.app.ui.parts.rememberRows
import com.stepwise.app.ui.scene
import com.stepwise.domain.engine.DayPlan
import com.stepwise.domain.engine.Line
import com.stepwise.domain.engine.LineKind
import com.stepwise.domain.engine.firstOfMonth
import com.stepwise.domain.engine.lengthOfMonth
import com.stepwise.domain.engine.plusDays
import com.stepwise.domain.engine.plusMonths
import com.stepwise.domain.engine.weekStart
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toLocalDateTime

private const val WEEK = 7
private const val DAY = 0
private const val MONTH = 2

@Composable
fun CalendarPage() {
    val scene = scene
    var mode by rememberSaveable { mutableIntStateOf(MONTH) }
    var picked by rememberSaveable { mutableStateOf(scene.moment.today.toString()) }
    val day = LocalDate.parse(picked)
    val today = scene.moment.today
    val go = scene.go
    DisposableEffect(picked) {
        go.createDay = picked.takeIf { day >= today }
        onDispose { go.createDay = null }
    }
    val pick = { next: LocalDate -> picked = next.toString() }
    Page {
        TabHead(scene.text(R.string.tab_calendar)) {
            IconButton(Icon.Search, scene.text(R.string.search)) { scene.go.to(Route.Search) }
        }
        Segments(scene.words.array(R.array.calendar_modes).toList(), mode) { mode = it }
        when (mode) {
            DAY -> {
                Stepper(scene.words.dayAndDate(day, scene.moment.today), R.string.prev_day, R.string.next_day) {
                    pick(day.plusDays(it))
                }
                Hours(day)
            }
            MONTH -> {
                Month(day, pick)
                Section(scene.words.dayAndDate(day, scene.moment.today))
                DayCard(day)
            }
            else -> {
                val from = day.weekStart(scene.data.settings.firstDayOfWeek)
                val name = scene.words.range(from, from.plusDays(WEEK - 1), scene.moment.today)
                Stepper(name, R.string.prev_week, R.string.next_week) { pick(day.plusDays(it * WEEK)) }
                Week(from) {
                    pick(it)
                    mode = DAY
                }
            }
        }
    }
}

/** The arrow back is absent where there is nowhere to go. */
@Composable
internal fun Stepper(
    name: String,
    previous: Int,
    next: Int,
    hasPrevious: Boolean = true,
    onStep: (Int) -> Unit,
) = Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    if (hasPrevious) IconButton(Icon.Prev, scene.text(previous)) { onStep(-1) } else Spacer(Modifier.width(ARROW))
    Txt(name, Modifier.weight(1f), weight = W600, align = TextAlign.Center)
    IconButton(Icon.Next, scene.text(next)) { onStep(1) }
}

private val ARROW = 48.dp

/** What stands on this very day. A deed that is late stays on the day it was meant for. */
@Composable
private fun planOf(day: LocalDate): DayPlan {
    val scene = scene
    return remember(scene, day) { scene.moment.planner.plan(day) }
}

@Composable
private fun Month(
    day: LocalDate,
    onPick: (LocalDate) -> Unit,
) {
    val scene = scene
    val month = day.firstOfMonth()
    val busy = remember(scene, month) { busyDays(scene, month) }
    Card(Modifier.padding(top = 12.dp), PaddingValues(start = 8.dp, end = 8.dp, top = 6.dp, bottom = 10.dp)) {
        MonthHead(month, 18) { shift ->
            val next = month.plusMonths(shift)
            onPick(scene.moment.today.takeIf { it.firstOfMonth() == next } ?: next)
        }
        MonthGrid(month, { it == day }, dots = { it in busy }, onPick = onPick)
    }
}

private fun busyDays(
    scene: Scene,
    month: LocalDate,
): Set<LocalDate> {
    val marked =
        scene.data.marks.values
            .mapTo(mutableSetOf()) { it.day }
    return List(month.lengthOfMonth()) { month.plusDays(it) }
        .filter {
            it in marked ||
                scene.moment.planner
                    .plan(it)
                    .lines
                    .isNotEmpty()
        }.toSet()
}

@Composable
private fun DayCard(day: LocalDate) {
    val plan = planOf(day)
    if (plan.lines.isEmpty()) DayFree(day) else Rows(plan.lines, day)
}

@Composable
private fun Rows(
    lines: List<Line>,
    day: LocalDate,
) {
    val rows = rememberRows(isFolded = true)
    Card { lines.forEachIndexed { at, line -> DeedRow(line, line, day, rows, at == 0) } }
}

@Composable
internal fun DayFree(day: LocalDate) {
    val scene = scene
    val isPast = day < scene.moment.today
    Empty(
        Icon.Calendar,
        scene.text(R.string.day_free),
        if (isPast) "" else scene.text(R.string.day_free_text),
        top = 40,
    ) {
        if (!isPast) {
            Button(scene.text(R.string.add_on, scene.words.date(day, scene.moment.today)), Modifier.width(270.dp)) {
                scene.go.to(Route.Create(day = day.toString()))
            }
        }
    }
}

@Composable
private fun Week(
    from: LocalDate,
    onPick: (LocalDate) -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val scene = scene
    for (shift in 0 until WEEK) {
        val day = from.plusDays(shift)
        val isToday = day == scene.moment.today
        val plan = planOf(day)
        val shape = RoundedCornerShape(18.dp)
        Row(
            Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(colors.card)
                .then(if (isToday) Modifier.border(2.dp, colors.accent, shape) else Modifier)
                .tap { onPick(day) }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            Arrangement.spacedBy(14.dp),
        ) {
            Column(Modifier.width(34.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Txt(
                    scene.words.weekdayShort(day.dayOfWeek),
                    size = 13,
                    weight = W500,
                    color = if (isToday) colors.accent else colors.second,
                )
                Txt(day.day.toString(), size = 21, weight = W600)
            }
            Column(Modifier.weight(1f).align(Alignment.CenterVertically), Arrangement.spacedBy(4.dp)) {
                if (plan.lines.isEmpty()) Txt(scene.text(R.string.nothing), size = 15, color = colors.second)
                plan.lines.forEach { line ->
                    val isDue = line.item.schedule.due != null
                    val time =
                        line.time?.let { scene.words.time(it.start) }
                            ?: if (isDue) scene.text(R.string.due_short) else ""
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Txt(time, Modifier.width(44.dp), 15, color = colors.second, features = TABULAR, maxLines = 1)
                        Txt(line.item.title, size = 15)
                    }
                }
            }
        }
    }
}

// The day by the hour

private const val HOUR_HEIGHT = 50f
private const val MINUTES = 60
private const val HOURS = 24
private const val FIRST_HOUR = 8
private const val LAST_HOUR = 21
private const val SHORTEST = 46

/** Where a deed stands on the clock face of the day; [lane] keeps two at the same time apart. */
private data class Block(
    val line: Line,
    val from: Int,
    val to: Int,
    val lane: Int = 0,
    val lanes: Int = 1,
)

private fun blocksOf(lines: List<Line>): List<Block> {
    val blocks =
        lines
            .mapNotNull { line ->
                val time = line.time ?: return@mapNotNull null
                val from = time.start.hour * MINUTES + time.start.minute
                val end = time.end?.let { it.hour * MINUTES + it.minute }
                // A deed that ends after midnight is drawn to the end of its day.
                Block(
                    line,
                    from,
                    if (end == null) {
                        from + MINUTES
                    } else if (end <= from) {
                        MINUTES * HOURS
                    } else {
                        end
                    },
                )
            }.sortedBy { it.from }
    val result = mutableListOf<Block>()
    var group = mutableListOf<Block>()

    fun close() {
        val lanes = (group.maxOfOrNull { it.lane } ?: 0) + 1
        result += group.map { it.copy(lanes = lanes) }
        group = mutableListOf()
    }
    for (block in blocks) {
        if (group.isNotEmpty() && group.maxOf { it.shownTo } <= block.from) close()
        val taken = group.filter { it.shownTo > block.from }.map { it.lane }.toSet()
        group += block.copy(lane = generateSequence(0) { it + 1 }.first { it !in taken })
    }
    close()
    return result
}

/** A short deed still needs room for its name. */
private val Block.shownTo: Int get() = maxOf(to, from + (SHORTEST * MINUTES / HOUR_HEIGHT).toInt())

@Composable
private fun Hours(day: LocalDate) {
    val scene = scene
    val plan = planOf(day)
    val (timed, loose) = plan.lines.partition { it.time != null }
    if (plan.lines.isEmpty()) return DayFree(day)
    if (loose.isNotEmpty()) Rows(loose, day)
    if (timed.isEmpty()) return
    val blocks = remember(plan) { blocksOf(timed) }
    val first = minOf(FIRST_HOUR, blocks.minOf { it.from } / MINUTES)
    val last = maxOf(LAST_HOUR, (blocks.maxOf { it.to } + MINUTES - 1) / MINUTES).coerceAtMost(HOURS)
    val y = { minutes: Int -> ((minutes - first * MINUTES) * HOUR_HEIGHT / MINUTES).dp }
    Section(scene.text(R.string.by_hours))
    Card(padding = PaddingValues(start = 12.dp, end = 12.dp, top = 14.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth().height(y(last * MINUTES) + 40.dp)) {
            for (hour in first..last) {
                Row(
                    Modifier.offset(y = y(hour * MINUTES) - 9.dp),
                    Arrangement.spacedBy(10.dp),
                    Alignment.CenterVertically,
                ) {
                    Txt("%02d:00".format(hour), Modifier.width(44.dp), 13, color = colors.second, features = TABULAR)
                    Box(Modifier.weight(1f)) { Divider() }
                }
            }
            val space = maxWidth - 58.dp
            blocks.forEach { block ->
                val width = space / block.lanes
                BlockBox(
                    block.line,
                    Modifier
                        .offset(x = 58.dp + width * block.lane, y = y(block.from) + 1.dp)
                        .width(width - if (block.lanes > 1) 4.dp else 0.dp)
                        .height(y(block.shownTo) - y(block.from) - 2.dp),
                ) {
                    scene.go.open(
                        scene.data,
                        block.line.item,
                        RowRef(block.line.item.id, block.line.key, block.line.id, day),
                    )
                }
            }
            if (day == scene.moment.today) Now(scene, y, first * MINUTES..last * MINUTES)
        }
    }
}

@Composable
private fun Now(
    scene: Scene,
    y: (Int) -> Dp,
    range: IntRange,
) {
    val time =
        scene.moment.now
            .toLocalDateTime(scene.moment.zone)
            .time
    val minutes = time.hour * MINUTES + time.minute
    if (minutes !in range) return
    Box(
        Modifier
            .offset(
                y = y(minutes) - 10.dp,
            ).clip(RoundedCornerShape(8.dp))
            .background(colors.warn)
            .padding(horizontal = 6.dp, vertical = 1.dp),
    ) { Txt(scene.words.time(time), size = 13, weight = W600, color = colors.onAccent, features = TABULAR) }
}

@Composable
private fun BlockBox(
    line: Line,
    modifier: Modifier,
    onOpen: () -> Unit,
) = Column(
    modifier
        .clip(RoundedCornerShape(12.dp))
        .background(if (line.isDone) colors.track else colors.soft)
        .tap(onTap = onOpen)
        .padding(horizontal = 12.dp, vertical = 5.dp),
) {
    val scene = scene
    val owner = line.owner?.takeIf { line.kind == LineKind.CIRCLE_DAY }?.title
    Txt(line.item.title, size = 15, weight = W600, line = 1.25f, maxLines = 1)
    Note(listOfNotNull(owner, line.time?.let(scene.words::slot)).joinToString(" · "), Modifier, 13, 1)
}
