package com.stepwise.app.ui.deed

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.app.R
import com.stepwise.app.RowRef
import com.stepwise.app.design.Bar
import com.stepwise.app.design.Button
import com.stepwise.app.design.ButtonKind
import com.stepwise.app.design.Card
import com.stepwise.app.design.Chips
import com.stepwise.app.design.Dial
import com.stepwise.app.design.Head
import com.stepwise.app.design.Icon
import com.stepwise.app.design.Note
import com.stepwise.app.design.Ring
import com.stepwise.app.design.SettingRow
import com.stepwise.app.design.Title
import com.stepwise.app.design.Txt
import com.stepwise.app.design.W500
import com.stepwise.app.design.colors
import com.stepwise.app.design.tap
import com.stepwise.app.ui.Page
import com.stepwise.app.ui.Route
import com.stepwise.app.ui.clockOf
import com.stepwise.app.ui.form.Caption
import com.stepwise.app.ui.form.Gone
import com.stepwise.app.ui.form.Under
import com.stepwise.app.ui.form.shortNote
import com.stepwise.app.ui.parts.MarkButtons
import com.stepwise.app.ui.parts.NoteField
import com.stepwise.app.ui.parts.NumberBox
import com.stepwise.app.ui.parts.Typed
import com.stepwise.app.ui.scene
import com.stepwise.domain.engine.Line
import com.stepwise.domain.engine.Progress
import com.stepwise.domain.engine.Tick
import com.stepwise.domain.engine.TimeSpent
import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Metric
import com.stepwise.domain.model.Repeat
import com.stepwise.domain.model.TimeSource
import com.stepwise.domain.model.TimerSpec
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

private const val MINUTE = 60L
private const val HOUR = 3600L
private val LONGER = listOf(0, 15, 30, 60)

private fun Data.hasMarkedItself(
    line: Line,
    at: RowRef,
): Boolean =
    line.time?.autoMark == true &&
        line.isDone &&
        entriesOfUnit(at.rootId, at.rootKey).any { it.itemId == line.item.id && it.source != TimeSource.TIMER }

/** A deed with a slot: how it goes right now, or that it has marked itself. */
@Composable
fun SlotCard(
    line: Line,
    at: RowRef,
) {
    val scene = scene
    val slot = line.time ?: return
    val end = Tick.slotEnd(at.day, line, scene.moment.zone) ?: return
    val start = LocalDateTime(at.day, slot.start).toInstant(scene.moment.zone)
    val now = scene.moment.now
    if (scene.data.hasMarkedItself(line, at)) {
        Card(padding = PaddingValues(14.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Ring(line.state, 28.dp)
                Column(Modifier.weight(1f)) {
                    Txt(
                        scene.text(R.string.auto_at, scene.words.time(slot.end ?: slot.start)),
                        size = 17,
                        weight = W500,
                    )
                    Txt(scene.text(R.string.auto_fix), size = 15, color = colors.second)
                }
            }
            val spent = TimeSpent(scene.data).ofLine(line)
            NumberBox(
                scene.text(R.string.auto_minutes),
                (spent / MINUTE).toDouble(),
                Modifier.fillMaxWidth().padding(top = 12.dp),
                isWhole = true,
            ) {
                scene.actions.time(at, (it ?: 0.0).toLong() * MINUTE)
            }
        }
    }
    if (line.state != null || now < start || now >= end) return
    val passed = (now - start).inWholeSeconds
    val whole = (end - start).inWholeSeconds
    // The choices are counted from the end that was there when the page opened.
    val before by rememberSaveable { mutableStateOf(end.epochSeconds) }
    var picked by rememberSaveable { mutableIntStateOf(0) }
    Card(padding = PaddingValues(14.dp)) {
        val until = end.toLocalDateTime(scene.moment.zone).time
        Txt(
            scene.text(R.string.slot_now, scene.words.time(slot.start), scene.words.time(until)),
            size = 17,
            weight = W500,
        )
        val left = scene.words.duration((whole - passed + MINUTE - 1) / MINUTE * MINUTE)
        val gone = scene.words.duration(passed / MINUTE * MINUTE)
        Txt(
            scene.text(R.string.slot_passed, gone, left),
            Modifier.padding(top = 2.dp, bottom = 12.dp),
            15,
            color = colors.second,
        )
        Bar(passed.toDouble() / whole)
        Caption(scene.text(R.string.slot_extend))
        val names = LONGER.map { if (it == 0) scene.text(R.string.none) else scene.words.duration(it * MINUTE) }
        Chips(names, { it == picked }) { index ->
            picked = index
            val next = Instant.fromEpochSeconds(before) + LONGER[index].minutes
            scene.actions.extend(at, next.toLocalDateTime(scene.moment.zone).time)
        }
        Button(
            scene.text(R.string.slot_finish),
            Modifier.fillMaxWidth().padding(top = 14.dp),
            ButtonKind.SOFT,
            height = 44.dp,
        ) {
            scene.actions.finishSlot(at)
        }
    }
}

@Composable
fun GoalCard(line: Line) {
    val scene = scene
    val goal = line.item.goalId?.let(scene.data.goals::get) ?: return
    val progress = Progress(scene.data).of(goal)
    if (goal.metric == Metric.NONE || progress.target == null) return
    val open = Modifier.clip(RoundedCornerShape(18.dp)).tap { scene.go.to(Route.GoalPage(goal.id)) }
    Card(open, PaddingValues(horizontal = 14.dp, vertical = 12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icon.Goal, color = colors.accent)
            Column(Modifier.weight(1f)) {
                Txt(goal.title, weight = W500)
                Bar(progress.share, Modifier.padding(top = 8.dp))
            }
            Txt(scene.words.value(goal, progress.value), size = 15, color = colors.second)
        }
    }
}

/** The start button of a timer that counts up; while it runs, it leads to the clock. */
@Composable
fun CountUp(
    line: Line,
    at: RowRef,
) {
    val scene = scene
    val run = scene.data.runs[line.id]
    if (run == null) {
        Button(scene.text(R.string.start), Modifier.fillMaxWidth(), icon = Icon.Play) {
            scene.actions.toggleTimer(at)
            scene.go.run(at)
        }
    } else {
        val now by scene.model.now.collectAsStateWithLifecycle()
        Button(scene.text(R.string.open_timer, clockOf(scene, run, now)), Modifier.fillMaxWidth(), icon = Icon.Clock) {
            scene.go.run(at)
        }
    }
}

/** A countdown lives on the page of its deed. */
@Composable
fun Countdown(
    line: Line,
    at: RowRef,
) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    val scene = scene
    val total = (line.item.timer as TimerSpec.Down).seconds.toLong()
    val run = scene.data.runs[line.id]
    val now by scene.model.now.collectAsStateWithLifecycle()
    val left = run?.let { ((it.target ?: total) - it.elapsed(now)).coerceAtLeast(0) } ?: total
    Column(Modifier.padding(top = 18.dp, bottom = 28.dp)) {
        Dial(
            scene.words.clock(left),
            scene.text(R.string.timer_of, scene.words.duration(total)),
            left.toFloat() / total,
        )
    }
    val (text, icon, kind) =
        when {
            run?.runningSince != null -> Triple(R.string.pause, Icon.Pause, ButtonKind.PLAIN)
            run != null -> Triple(R.string.resume, Icon.Play, ButtonKind.PLAIN)
            line.state != null -> Triple(R.string.timer_again, Icon.Play, ButtonKind.MAIN)
            else -> Triple(R.string.start, Icon.Play, ButtonKind.MAIN)
        }
    Button(scene.text(text), Modifier.fillMaxWidth(), kind, icon, 56.dp) { scene.actions.toggleTimer(at) }
    if (run != null) {
        Button(scene.text(R.string.timer_drop), Modifier.fillMaxWidth(), ButtonKind.GHOST, height = 44.dp) {
            scene.actions.discard(run.id, line.item.title)
        }
    }
}

/** Rows that open in place: time typed by hand and the note. */
@Composable
fun Extras(
    line: Line,
    at: RowRef,
    isTime: Boolean = false,
) {
    val scene = scene
    val item = line.item
    val goal = item.goalId?.let(scene.data.goals::get)
    val canCount = item.timer == TimerSpec.Up || line.time != null || goal?.metric == Metric.TIME
    // A deed that has marked itself has its minutes on top already.
    val hasTime = canCount && !scene.data.hasMarkedItself(line, at)
    // An empty note has its row too, so it is plain where to write one. "Зал" is only a frame and has none.
    val hasNote = item.schedule.repeat !is Repeat.Circle
    if (!hasTime && !hasNote) return
    var opened by rememberSaveable { mutableStateOf(if (isTime) "time" else "") }
    Card {
        if (hasTime) {
            val spent = TimeSpent(scene.data).ofLine(line)
            val value = if (spent > 0) scene.words.duration(spent) else scene.text(R.string.none)
            SettingRow(
                Icon.Clock,
                scene.text(R.string.type_time),
                value,
                opened == "time",
                first = true,
                isSet =
                    spent > 0,
                onTap = {
                    opened = if (opened == "time") "" else "time"
                },
            ) {
                Column {
                    HoursAndMinutes(spent) { scene.actions.time(at, it) }
                    Under(scene.text(R.string.type_time_note))
                }
            }
        }
        if (hasNote) {
            SettingRow(
                Icon.Note,
                scene.text(
                    R.string.row_note,
                ),
                shortNote(item.note).ifEmpty { scene.text(R.string.none) },
                opened == "note",
                first = !hasTime,
                isSet = item.note.isNotBlank(),
                onTap = {
                    opened = if (opened == "note") "" else "note"
                },
            ) {
                Typed(item.note, { note ->
                    scene.actions.change(item.id) {
                        copy(note = note)
                    }
                }) { text, onType -> NoteField(text, onType) }
            }
        }
    }
}

@Composable
fun HoursAndMinutes(
    seconds: Long,
    onChange: (Long) -> Unit,
) = Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    val hours = seconds / HOUR
    val minutes = seconds % HOUR / MINUTE
    NumberBox(scene.text(R.string.hours), hours.toDouble(), Modifier.weight(1f), isWhole = true) {
        onChange(((it ?: 0.0).toLong() * HOUR + minutes * MINUTE).coerceAtMost(MAX_TYPED))
    }
    NumberBox(scene.text(R.string.minutes), minutes.toDouble(), Modifier.weight(1f), isWhole = true) {
        onChange((hours * HOUR + (it ?: 0.0).toLong().coerceAtMost(MAX_MINUTES) * MINUTE).coerceAtMost(MAX_TYPED))
    }
}

private const val MAX_TYPED = 99 * HOUR
private const val MAX_MINUTES = 59L

/** The clock of a timer that counts up; after "Закончить" the same page shows what was saved. */
@Composable
fun RunPage(route: Route.Run) {
    val scene = scene
    val at = RowRef(route.rootId, route.rootKey, route.lineId, LocalDate.parse(route.day))
    val line = remember(scene, at) { scene.moment.root(at)?.find(at.lineId) } ?: return Gone()
    val run = scene.data.runs[at.lineId]
    var wasSeen by rememberSaveable { mutableStateOf(false) }
    if (run != null) wasSeen = true
    if (run == null &&
        line.state == null &&
        !wasSeen
    ) {
        return Page { Head(line.item.title, { scene.go.back() }, scene.text(R.string.back)) }
    }
    if (run == null) return SavedPage(line, at)
    val now by scene.model.now.collectAsStateWithLifecycle()
    val elapsed = run.elapsed(now)
    val plan =
        line.time?.takeIf { it.end != null }?.let { Tick.slotEnd(at.day, line, scene.moment.zone) }?.let { end ->
            (end - LocalDateTime(at.day, checkNotNull(line.time).start).toInstant(scene.moment.zone)).inWholeSeconds
        }
    Page(showRuns = false) {
        Head(line.item.title, { scene.go.back() }, scene.text(R.string.back))
        Column(Modifier.padding(top = 44.dp, bottom = 48.dp)) {
            val under =
                plan?.let { scene.text(R.string.timer_plan, scene.words.duration(it)) }
                    ?: scene.text(R.string.timer_counts)
            Dial(
                scene.words.clock(elapsed),
                under,
                if (plan ==
                    null
                ) {
                    elapsed % HOUR / HOUR.toFloat()
                } else {
                    elapsed / plan.toFloat()
                },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val isOn = run.runningSince != null
            Button(
                scene.text(if (isOn) R.string.pause else R.string.resume),
                Modifier.weight(1f),
                ButtonKind.PLAIN,
                if (isOn) Icon.Pause else Icon.Play,
                56.dp,
            ) { scene.actions.toggleRun(run.id) }
            Button(scene.text(R.string.finish), Modifier.weight(1f), icon = Icon.Stop, height = 56.dp) {
                scene.actions.finish(run.id)
            }
        }
        Txt(
            scene.text(R.string.timer_free),
            Modifier.fillMaxWidth().padding(top = 18.dp),
            15,
            color = colors.second,
            align = TextAlign.Center,
        )
        Button(scene.text(R.string.timer_drop), Modifier.fillMaxWidth().padding(top = 8.dp), ButtonKind.GHOST) {
            scene.go.back()
            scene.actions.discard(run.id, line.item.title)
        }
    }
}

@Composable
private fun SavedPage(
    line: Line,
    at: RowRef,
) = Page {
    val scene = scene
    Head(line.item.title, { scene.go.back() }, scene.text(R.string.back))
    Title(scene.text(R.string.saved), Modifier.padding(top = 8.dp, bottom = 4.dp))
    val goal =
        scene.data
            .entriesOfUnit(at.rootId, at.rootKey)
            .firstNotNullOfOrNull { it.goalId }
            ?.let(scene.data.goals::get)
    if (goal != null) Txt(scene.text(R.string.saved_goal, goal.title), color = colors.second)
    Card(Modifier.padding(top = 14.dp), PaddingValues(12.dp)) {
        HoursAndMinutes(TimeSpent(scene.data).ofLine(line)) { scene.actions.time(at, it) }
    }
    Note(scene.text(R.string.saved_note), Modifier.padding(start = 4.dp, end = 4.dp, top = 10.dp, bottom = 16.dp))
    if (line.steps.isEmpty()) MarkButtons(line.state) { scene.actions.set(at, it) }
    Button(scene.text(R.string.done), Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 52.dp)) {
        scene.go.back()
    }
}
