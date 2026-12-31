package com.stepwise.app.ui.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.app.R
import com.stepwise.app.RowRef
import com.stepwise.app.design.Divider
import com.stepwise.app.design.Fold
import com.stepwise.app.design.Icon
import com.stepwise.app.design.IconButton
import com.stepwise.app.design.Note
import com.stepwise.app.design.Ring
import com.stepwise.app.design.TABULAR
import com.stepwise.app.design.Toggle
import com.stepwise.app.design.Txt
import com.stepwise.app.design.W400
import com.stepwise.app.design.W500
import com.stepwise.app.design.W600
import com.stepwise.app.design.W700
import com.stepwise.app.design.choice
import com.stepwise.app.design.colors
import com.stepwise.app.design.tap
import com.stepwise.app.text.Under
import com.stepwise.app.text.folded
import com.stepwise.app.ui.Route
import com.stepwise.app.ui.Scene
import com.stepwise.app.ui.clockOf
import com.stepwise.app.ui.scene
import com.stepwise.domain.engine.Cheer
import com.stepwise.domain.engine.Line
import com.stepwise.domain.engine.LineKind
import com.stepwise.domain.engine.TimeSpent
import com.stepwise.domain.model.Keys
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Metric
import com.stepwise.domain.model.TimerSpec
import kotlinx.coroutines.delay
import kotlinx.datetime.LocalDate

/** Which row shows its actions, calendar or note, one at a time, and which rows have their steps folded. */
class RowsState(
    opened: String = "",
    turned: Set<String> = emptySet(),
    private val isFolded: Boolean = false,
) {
    var opened by mutableStateOf(opened)
        private set
    var turned by mutableStateOf(turned)
        private set

    fun toggle(name: String) {
        opened = if (opened == name) "" else name
    }

    /** "⋮" closes the calendar too, because it stands under the actions. */
    fun menu(lineId: String) {
        opened = if (opened == "menu:$lineId" || opened == "move:$lineId") "" else "menu:$lineId"
    }

    fun moveOnly(lineId: String) {
        opened = "move:$lineId"
    }

    fun close() {
        opened = ""
    }

    /** Steps are open while the deed is not done; what the person opened or closed stays so after any mark. */
    fun isOpen(line: Line): Boolean =
        OPEN + line.id in turned || CLOSED + line.id !in turned && !line.isDone && !isFolded

    fun turn(line: Line) {
        val next = if (isOpen(line)) CLOSED else OPEN
        turned = turned - (OPEN + line.id) - (CLOSED + line.id) + (next + line.id)
    }

    companion object {
        private const val OPEN = "open:"
        private const val CLOSED = "closed:"

        fun saver(isFolded: Boolean) =
            Saver<RowsState, ArrayList<String>>(
                { arrayListOf(it.opened).apply { addAll(it.turned) } },
                { RowsState(it.first(), it.drop(1).toSet(), isFolded) },
            )
    }
}

@Composable
fun rememberRows(isFolded: Boolean = false): RowsState =
    rememberSaveable(saver = RowsState.saver(isFolded)) { RowsState(isFolded = isFolded) }

private const val DIM = 0.68f

/**
 * Where a row stands: a deed of a day, a step under its deed, a step on the page of the deed, a line of
 * a list, or a row with nothing but its mark.
 */
enum class RowMode { DAY, STEP, TOP_STEP, LIST, PLAIN }

/**
 * A row of a day: the circle, the name, and everything that can be done about it without leaving the page.
 * [given] is what the deed has already given a goal, on the page of that goal.
 */
@Composable
fun DeedRow(
    root: Line,
    line: Line,
    day: LocalDate,
    rows: RowsState,
    isFirst: Boolean,
    isLate: Boolean = false,
    mode: RowMode = if (root.id == line.id) RowMode.DAY else RowMode.STEP,
    under: Under? = null,
    given: String? = null,
) {
    val scene = scene
    val at = RowRef(root.item.id, root.key, line.id, day)
    val isPart = mode == RowMode.STEP || mode == RowMode.TOP_STEP
    val isStep = mode == RowMode.STEP
    val isPlain = mode == RowMode.PLAIN
    val note = "note:${line.id}"
    val move = "move:${line.id}"
    val noteText = folded(line.item.note, isPart)
    val hasNote = noteText.isNotEmpty()
    val hasFold = line.steps.isNotEmpty() && !isPlain
    val hasPill = if (isPlain) given != null && line.item.timer != null && !line.isDone else hasNumber(scene, line)
    // On the right stand only the number or the timer and "⋮", which is always the last and always there.
    // Everything else is written in words under the name.
    val links =
        buildList<@Composable () -> Unit> {
            if (hasFold) add { StepsLink(line, rows) }
            if (isLate) {
                add { Link(scene.text(R.string.act_move), line, rows.opened == move) { rows.toggle(move) } }
            }
            if (hasNote) {
                add { Link(scene.text(R.string.row_note), line, rows.opened == note) { rows.toggle(note) } }
            }
            if (isPlain && hasPill) add { TimerPill(line, at) }
        }
    Column {
        if (!isFirst && !isStep) Divider()
        RowBody(
            line = line,
            under = under ?: scene.lineWords.under(line, isPart, day, hasSteps = !hasFold),
            isStep = isStep,
            onMark = { scene.actions.tap(at) },
            links = links,
        ) {
            if (given != null) Txt(given, Modifier.padding(horizontal = 6.dp), 15, W500, colors.second, maxLines = 1)
            if (hasPill && !isPlain) RowNumber(line, at)
            IconButton(Icon.More, scene.text(R.string.more_of, line.item.title), color = colors.second) {
                rows.menu(line.id)
            }
        }
        Fold(rows.opened == note) { NoteUnder(noteText) }
        if (!isPart) CheerUnder(line)
        RowActions(line, at, rows, isLate, canMove = !isPart && !isPlain && !isLate)
        if (line.steps.isNotEmpty() && mode != RowMode.PLAIN) {
            Fold(rows.isOpen(line)) {
                Column(Modifier.padding(bottom = 6.dp)) {
                    DragList(line.steps, {
                        it.id
                    }, { ids -> scene.actions.arrange(ids.mapNotNull { root.find(it)?.item?.id }) }) { step, _ ->
                        DeedRow(root, step, day, rows, isFirst = true)
                    }
                }
            }
        }
    }
}

@Composable
fun RowBody(
    line: Line,
    under: Under,
    isStep: Boolean,
    onMark: () -> Unit,
    links: List<@Composable () -> Unit> = emptyList(),
    right: @Composable RowScope.() -> Unit,
) = Column(
    Modifier
        .fillMaxWidth()
        .heightIn(min = if (isStep) 52.dp else 64.dp)
        .padding(
            start = if (isStep) 38.dp else 6.dp,
            end = 8.dp,
            top = if (isStep) 4.dp else 9.dp,
            bottom = if (isStep || links.isNotEmpty()) 4.dp else 9.dp,
        ),
    Arrangement.Center,
) {
    val label = "${line.item.title}: ${scene.lineWords.state(line.state)}"
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(44.dp).clip(CircleShape).tap(onTap = onMark).semantics {
                contentDescription = label
            },
            Alignment.Center,
        ) {
            Ring(line.state, if (isStep) 22.dp else 26.dp)
        }
        // The whole row marks, not only the circle: a tap never leads away from the page.
        RowName(line.item.title, under, isStep, line.isDone, Modifier.weight(1f), onMark)
        right()
    }
    if (links.isNotEmpty()) {
        FlowRow(Modifier.padding(start = 48.dp), Arrangement.spacedBy(20.dp)) { links.forEach { it() } }
    }
}

@Composable
fun RowName(
    title: String,
    under: Under,
    isStep: Boolean,
    isDone: Boolean,
    modifier: Modifier = Modifier,
    onOpen: (() -> Unit)?,
) = Column(
    modifier
        .heightIn(min = 44.dp)
        .then(if (onOpen != null) Modifier.tap(onTap = onOpen) else Modifier)
        .padding(vertical = 4.dp),
    Arrangement.Center,
) {
    Txt(
        title,
        Modifier.alpha(if (isDone) DIM else 1f),
        if (isStep) 16 else 17,
        if (isStep) W400 else W500,
        line = 1.3f,
        decoration = if (isDone) TextDecoration.LineThrough else null,
    )
    if (under.text.isNotEmpty() || under.goal != null) {
        val accent = colors.accent
        val text =
            buildAnnotatedString {
                append(under.text)
                if (under.text.isNotEmpty() && under.goal != null) append(" · ")
                under.goal?.let { withStyle(SpanStyle(accent, fontWeight = W600)) { append(it) } }
            }
        Txt(text, Modifier.padding(top = 2.dp), 14, color = if (under.isWarning) colors.warn else colors.second)
    }
}

private fun numberUnit(
    scene: Scene,
    line: Line,
): String? {
    val goal =
        scene.data
            .mark(line.item.id, line.key)
            ?.goalId
            ?.let(scene.data.goals::get) ?: return null
    if (line.state == null || line.item.isList || line.owner != null) return null
    return when (goal.metric) {
        Metric.MONEY -> scene.data.settings.currency
        Metric.AMOUNT -> goal.unit
        else -> null
    }
}

private fun hasTime(
    scene: Scene,
    line: Line,
): Boolean = line.state != null && line.steps.isEmpty() && TimeSpent(scene.data).ofLine(line) > 0

private fun hasNumber(
    scene: Scene,
    line: Line,
): Boolean =
    scene.data.runs[line.id] != null ||
        numberUnit(scene, line) != null ||
        hasTime(scene, line) ||
        (line.item.timer != null && !line.isDone)

/** What the deed gives or takes: its number, its time or the button of its timer. */
@Composable
private fun RowNumber(
    line: Line,
    at: RowRef,
) {
    val scene = scene
    val unit = numberUnit(scene, line)
    when {
        scene.data.runs[line.id] != null -> TimerPill(line, at)
        unit != null -> {
            val amount = scene.data.mark(line.item.id, line.key)?.amount
            PillField(line.item.title, amount, unit) { scene.actions.amount(at, it) }
        }
        hasTime(scene, line) -> TimePill(line, at)
        line.item.timer != null && !line.isDone -> TimerPill(line, at)
    }
}

@Composable
private fun TimePill(
    line: Line,
    at: RowRef,
) {
    val scene = scene
    val seconds = TimeSpent(scene.data).ofLine(line)
    val isShort = seconds < MINUTE
    val unit = scene.text(if (isShort) R.string.sec_short else R.string.min_short)
    val shown = if (isShort) seconds else (seconds + MINUTE / 2) / MINUTE
    PillField(line.item.title, shown.toDouble(), unit, isWhole = true) { typed ->
        val number = (typed ?: 0.0).toLong()
        scene.actions.time(at, if (isShort) number else number * MINUTE)
    }
}

private const val MINUTE = 60L

@Composable
private fun TimerPill(
    line: Line,
    at: RowRef,
) {
    val scene = scene
    val run = scene.data.runs[line.id]
    val isOn = run?.runningSince != null
    val label =
        when {
            run == null -> R.string.timer_start_of
            isOn -> R.string.timer_pause_of
            else -> R.string.timer_resume_of
        }
    val text =
        if (run != null) {
            val now by scene.model.now.collectAsStateWithLifecycle()
            clockOf(scene, run, now)
        } else {
            (line.item.timer as? TimerSpec.Down)?.let { scene.words.duration(it.seconds.toLong()) }
                ?: scene.text(R.string.timer_start)
        }
    val description = scene.text(label, line.item.title)
    Row(
        Modifier
            .heightIn(min = 44.dp)
            .widthIn(min = 92.dp)
            .clip(CircleShape)
            .background(colors.soft)
            .tap { scene.actions.toggleTimer(at) }
            .semantics { contentDescription = description }
            .padding(start = 10.dp, end = 13.dp),
        Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically,
    ) {
        Icon(if (isOn) Icon.Pause else Icon.Play, size = 18.dp, color = colors.accent)
        Txt(text, size = 15, weight = W600, color = colors.accent, maxLines = 1, features = TABULAR)
    }
}

@Composable
private fun StepsLink(
    line: Line,
    rows: RowsState,
) {
    val isOpen = rows.isOpen(line)
    val label = scene.text(if (isOpen) R.string.steps_hide else R.string.steps_show, line.item.title)
    Link(scene.lineWords.steps(line).orEmpty(), line, isOpen, label) { rows.turn(line) }
}

/** What unfolds right under the row, in words. */
@Composable
private fun Link(
    text: String,
    line: Line,
    isOpen: Boolean,
    label: String = "$text: ${line.item.title}",
    onTap: () -> Unit,
) = Row(
    Modifier.heightIn(min = 40.dp).tap(onTap = onTap).semantics { contentDescription = label },
    Arrangement.spacedBy(3.dp),
    Alignment.CenterVertically,
) {
    Txt(text, size = 15, weight = W600, color = colors.accent, maxLines = 1)
    com.stepwise.app.design
        .Chevron(isOpen, 18.dp, colors.accent)
}

@Composable
fun NoteUnder(text: String) =
    Box(Modifier.padding(start = 50.dp, end = 12.dp, bottom = 12.dp)) {
        SelectionContainer {
            Txt(
                text,
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(colors.back)
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                15,
                line = 1.45f,
            )
        }
    }

/** How far the person has come, right under the deed that was just marked. */
@Composable
private fun CheerUnder(line: Line) {
    val scene = scene
    val last by scene.model.cheered.collectAsStateWithLifecycle()
    val isLast = last != null && line.find(last.orEmpty()) != null
    val cheer = if (isLast) Cheer.of(scene.data, line, scene.moment.today) else null
    Fold(cheer != null) { if (cheer != null) CheerPanel(cheer) }
}

@Composable
fun CheerPanel(
    cheer: Cheer,
    isInset: Boolean = true,
) {
    val isBig = cheer.milestone != null
    val title = scene.lineWords.cheerTitle(cheer)
    val text = scene.lineWords.cheerText(cheer)
    Box(if (isInset) Modifier.padding(start = 50.dp, end = 12.dp, bottom = 12.dp) else Modifier) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(if (isBig) colors.hero else colors.soft)
                .padding(horizontal = if (isBig) 16.dp else 14.dp, vertical = if (isBig) 14.dp else 10.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                if (isBig) Icon(Icon.Star, size = 22.dp, color = colors.onStrip)
                Txt(
                    title,
                    size = if (isBig) 24 else 16,
                    weight = if (isBig) W700 else W600,
                    color = if (isBig) colors.onStrip else colors.accent,
                )
            }
            if (text.isNotEmpty()) {
                Txt(
                    text,
                    Modifier.padding(top = 2.dp),
                    if (isBig) 15 else 14,
                    color = if (isBig) colors.heroSecond else colors.second,
                )
            }
        }
    }
}

@Composable
private fun RowActions(
    line: Line,
    at: RowRef,
    rows: RowsState,
    isLate: Boolean,
    canMove: Boolean,
) {
    val scene = scene
    val menu = "menu:${line.id}"
    val move = "move:${line.id}"
    val buttons =
        buildList<@Composable (Modifier) -> Unit> {
            add {
                ActionButton(Icon.Info, scene.text(R.string.act_open), it) {
                    scene.go.open(scene.data, line.item, at)
                }
            }
            if (line.kind == LineKind.LIST) return@buildList
            if (line.kind == LineKind.SESSION) {
                add {
                    ActionButton(Icon.Close, scene.text(R.string.act_leave), it) {
                        Keys.sessionId(line.key)?.let { id -> scene.actions.leaveToday(id, line.item.title) }
                    }
                }
                return@buildList
            }
            // What is done stays on its day; a late deed has the word on its row.
            if (canMove && !line.isDone) {
                add {
                    ActionButton(Icon.Calendar, scene.text(R.string.act_move), it) {
                        rows.toggle(if (rows.opened == move) menu else move)
                    }
                }
            }
            add {
                ActionButton(Icon.Edit, scene.text(R.string.act_edit), it) {
                    scene.go.to(Route.Edit(line.item.id))
                }
            }
            add {
                ActionButton(Icon.Trash, scene.text(R.string.act_delete), it, isWarning = true) {
                    rows.close()
                    scene.actions.delete(line.item)
                }
            }
        }
    // The calendar button of a late deed opens the calendar alone.
    Fold(rows.opened == menu || (rows.opened == move && !isLate)) {
        val here = remember { BringIntoViewRequester() }
        LaunchedEffect(Unit) {
            delay(UNFOLDED_MS)
            here.bringIntoView()
        }
        Column(
            Modifier
                .fillMaxWidth()
                .bringIntoViewRequester(here)
                .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
            Arrangement.spacedBy(8.dp),
        ) {
            // Four words do not fit side by side.
            buttons.chunked(if (buttons.size > MOST_IN_ROW) 2 else MOST_IN_ROW).forEach { part ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { part.forEach { it(Modifier.weight(1f)) } }
            }
        }
    }
    Fold(rows.opened == move) { MoveUnder(line, at, rows) }
}

private const val MOST_IN_ROW = 3
private const val UNFOLDED_MS = 300L

@Composable
private fun MoveUnder(
    line: Line,
    at: RowRef,
    rows: RowsState,
) {
    val scene = scene
    val isCircle = line.kind == LineKind.CIRCLE_DAY
    var shift by rememberSaveable { mutableStateOf(true) }
    val here = remember { BringIntoViewRequester() }
    LaunchedEffect(Unit) {
        // The calendar unfolds first; before that it has no height to scroll to.
        delay(UNFOLDED_MS)
        here.bringIntoView()
    }
    Column(Modifier.bringIntoViewRequester(here).padding(start = 12.dp, end = 12.dp, bottom = 14.dp)) {
        MonthPicker(maxOf(line.planned ?: at.day, scene.moment.today), { false }, first = scene.moment.today) { day ->
            rows.close()
            scene.actions.move(at, day, isCircle && shift)
        }
        if (isCircle) {
            Toggle(
                scene.text(R.string.move_shift),
                shift,
                scene.text(R.string.move_shift_note),
            ) { shift = it }
        }
        Note(scene.text(if (isCircle) R.string.move_circle_hint else R.string.move_hint), Modifier.padding(top = 10.dp))
    }
}

@Composable
fun ActionButton(
    icon: Icon,
    text: String,
    modifier: Modifier = Modifier,
    isWarning: Boolean = false,
    onTap: () -> Unit,
) = Column(
    modifier
        .heightIn(min = 58.dp)
        .clip(RoundedCornerShape(14.dp))
        .background(colors.back)
        .tap(onTap = onTap)
        .padding(horizontal = 4.dp, vertical = 6.dp),
    Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    Alignment.CenterHorizontally,
) {
    val color = if (isWarning) colors.warn else colors.ink
    Icon(icon, size = 20.dp, color = color)
    Txt(text, size = 14, weight = W500, color = color, align = TextAlign.Center)
}

/** "Не сделано", "Частично", "Сделано" as three large buttons. */
@Composable
fun MarkButtons(
    state: MarkState?,
    onPick: (MarkState?) -> Unit,
) = Row(
    Modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .background(colors.card)
        .padding(4.dp),
    Arrangement.spacedBy(3.dp),
) {
    val names =
        listOf(
            null to R.string.mark_todo,
            MarkState.PARTIAL to R.string.mark_partial,
            MarkState.DONE to R.string.mark_done,
        )
    names.forEach { (value, name) ->
        val on = value == state
        Column(
            Modifier
                .weight(1f)
                .heightIn(min = 70.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(if (on) colors.soft else Color.Transparent)
                .choice(on, Role.RadioButton) { onPick(value) }
                .padding(horizontal = 2.dp, vertical = 6.dp),
            Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
            Alignment.CenterHorizontally,
        ) {
            Ring(value, 24.dp)
            Txt(
                scene.text(name),
                size = 15,
                weight = if (on) W600 else W500,
                color = if (on) colors.accent else colors.second,
                align = TextAlign.Center,
            )
        }
    }
}
