package com.stepwise.app.widget

import android.content.res.Configuration
import android.os.SystemClock
import android.util.TypedValue
import android.widget.RemoteViews
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.LinearProgressIndicator
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.appWidgetBackground
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextDecoration
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.stepwise.app.Moment
import com.stepwise.app.R
import com.stepwise.app.RowRef
import com.stepwise.app.design.DarkPalette
import com.stepwise.app.design.LightPalette
import com.stepwise.app.design.Palette
import com.stepwise.app.phone.Act
import com.stepwise.app.phone.Door
import com.stepwise.app.refOf
import com.stepwise.app.text.LineWords
import com.stepwise.app.text.Words
import com.stepwise.app.text.folded
import com.stepwise.domain.engine.Line
import com.stepwise.domain.engine.Marking
import com.stepwise.domain.engine.plusDays
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.ThemeMode
import com.stepwise.domain.model.TimerRun
import com.stepwise.domain.model.TimerSpec
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.Json

/** What every part of the widget needs. */
private class WidgetScene(
    val moment: Moment,
    val words: Words,
    val day: LocalDate,
    val size: DpSize,
    private val turned: Set<String>,
    private val isNight: Boolean,
) {
    val lineWords = LineWords(words, moment.data, moment.now, moment.zone)
    val plan = moment.planner.plan(day)
    val isToday = day == moment.today

    /** Two rows tall: the name of the day takes one line and what is not done yet stands first. */
    val isSmall = size.height < SMALL
    val isNarrow = size.width < NARROW
    private val theme = moment.data.settings.theme

    /** The first deed with something left inside stands open, until the person folds it. */
    private val current =
        plan.counted
            .firstOrNull { !it.isDone && it.steps.isNotEmpty() }
            ?.takeIf { isToday && !isSmall }
            ?.id

    fun color(of: Palette.() -> Color): ColorProvider =
        when (theme) {
            ThemeMode.SYSTEM -> ColorProvider(LightPalette.of(), DarkPalette.of())
            ThemeMode.LIGHT -> ColorProvider(LightPalette.of())
            ThemeMode.DARK -> ColorProvider(DarkPalette.of())
        }

    val isDark: Boolean get() = if (theme == ThemeMode.SYSTEM) isNight else theme == ThemeMode.DARK

    fun isOpen(id: String): Boolean = "+$id" in turned || (id == current && "-$id" !in turned)

    fun rows(): List<WidgetRow> {
        val soon = plan.soon.takeIf { isToday }.orEmpty()
        val roots = (plan.counted + soon).let { all -> if (isSmall) all.sortedBy { it.isDone } else all }
        val rows = roots.flatMap { rowsOf(it, it) }
        return rows.mapIndexed { at, row ->
            row.copy(
                isFirst = at == 0,
                isLast = at == rows.lastIndex,
                isReached =
                    at > 0 && rows[at - 1].line.isDone,
            )
        }
    }

    private fun rowsOf(
        root: Line,
        line: Line,
    ): List<WidgetRow> {
        val row = WidgetRow(root, line)
        val note = row.copy(isNote = true).takeIf { isOpen(it.noteId) }
        val steps = line.steps.takeIf { isOpen(line.id) }.orEmpty()
        return listOfNotNull(row, note) + steps.flatMap { rowsOf(root, it) }
    }

    fun brief(
        line: Line,
        isOpen: Boolean,
    ) = lineWords.brief(line, day, isOpen)

    private companion object {
        val SMALL = 180.dp
        val NARROW = 300.dp
    }
}

private val LocalWidget = staticCompositionLocalOf<WidgetScene> { error("No widget") }

private val widget: WidgetScene
    @Composable get() = LocalWidget.current

/** One row of the flat list: a deed, a step under it, or an opened note. */
internal data class WidgetRow(
    val root: Line,
    val line: Line,
    val isNote: Boolean = false,
    val isFirst: Boolean = false,
    val isLast: Boolean = false,
    /** The row above is done, so the line has come down to this one. */
    val isReached: Boolean = false,
) {
    val isStep: Boolean get() = root.id != line.id
    val noteId: String get() = "note:${line.id}"
}

/** Gives the parts of the widget what they need; a picture for a test draws them one by one. */
@Composable
internal fun WidgetFrame(
    moment: Moment,
    words: Words,
    turned: Set<String>,
    day: LocalDate,
    content: @Composable (List<WidgetRow>) -> Unit,
) {
    val night = LocalContext.current.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    val isNight = night == Configuration.UI_MODE_NIGHT_YES
    val scene = WidgetScene(moment, words, day, LocalSize.current, turned, isNight)
    CompositionLocalProvider(LocalWidget provides scene) { content(scene.rows()) }
}

/** Only the home screen can scroll the rows, so [list] may put them in another way. */
@Composable
internal fun DayContent(
    rows: List<WidgetRow>,
    list: @Composable (List<WidgetRow>) -> Unit = { ScrollingRows(it) },
) {
    val scene = widget
    val runs = scene.moment.data.runs.values
    Column(
        GlanceModifier
            .fillMaxSize()
            .appWidgetBackground()
            .cornerRadius(28.dp)
            .background(scene.color { card }),
    ) {
        WidgetHead()
        runs
            .filter { it.itemId in scene.moment.data.items }
            .sortedBy { it.past.firstOrNull()?.start ?: it.confirmedAt }
            .take(if (scene.isSmall) 1 else MAX_RUNS)
            .forEach { RunStrip(it) }
        if (rows.isEmpty()) {
            Label(
                scene.words.get(if (scene.isToday) R.string.widget_empty else R.string.day_free),
                GlanceModifier.padding(horizontal = 18.dp, vertical = 12.dp),
                color = scene.color { second },
            )
        } else {
            list(rows)
        }
    }
}

@Composable
private fun ScrollingRows(rows: List<WidgetRow>) =
    LazyColumn(GlanceModifier.fillMaxSize()) {
        items(rows, { (if (it.isNote) it.noteId else it.line.id).hashCode().toLong() }) { AnyRow(it) }
    }

@Composable
internal fun AnyRow(row: WidgetRow) = if (row.isNote) NoteRow(row) else DeedRow(row)

/** More than three would leave no room for the deeds; the app shows all of them. */
private const val MAX_RUNS = 3

private fun act(act: Act): Action =
    actionRunCallback<ActCallback>(actionParametersOf(ACT to Json.encodeToString(Act.serializer(), act)))

@Composable
private fun go(door: Door): Action = actionStartActivity(Door.open(LocalContext.current, door))

@Composable
private fun Label(
    text: String,
    modifier: GlanceModifier = GlanceModifier,
    size: Int = 16,
    weight: FontWeight = FontWeight.Normal,
    color: ColorProvider = widget.color { ink },
    decoration: TextDecoration = TextDecoration.None,
    maxLines: Int = 2,
) = Text(text, modifier, TextStyle(color, size.sp, weight, textDecoration = decoration), maxLines)

@Composable
private fun Tap(
    icon: Int,
    label: String,
    action: Action,
    size: Dp = 24.dp,
) = Box(
    GlanceModifier.size(48.dp).clickable(action).semantics { contentDescription = label },
    Alignment.Center,
) { Image(ImageProvider(icon), null, GlanceModifier.size(size), colorFilter = tint { accent }) }

@Composable
private fun tint(of: Palette.() -> Color): ColorFilter = ColorFilter.tint(widget.color(of))

@Composable
private fun WidgetHead() {
    val scene = widget
    val today = scene.moment.today
    val (name, date) = scene.words.dayTitle(scene.day, today)
    val total = scene.plan.counted.size
    val count = scene.words.get(R.string.of_count, scene.plan.done, total)
    val hasCount = scene.isToday && total > 0
    Row(
        GlanceModifier.fillMaxWidth().padding(start = if (scene.isToday) 18.dp else 2.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!scene.isToday) Tap(R.drawable.w_prev, scene.words.get(R.string.prev_day), turnTo(scene.day.plusDays(-1)))
        Column(
            GlanceModifier.defaultWeight().height(if (scene.isSmall) 48.dp else 64.dp).clickable(go(Door.Today)),
            Alignment.CenterVertically,
        ) {
            Label(name, size = if (scene.isSmall) 18 else 23, weight = FontWeight.Bold, maxLines = 1)
            val under = if (scene.isSmall && hasCount) count else date
            Label(under, size = 14, color = scene.color { second }, maxLines = 1)
        }
        NextDay()
        Tap(R.drawable.w_plus, scene.words.get(R.string.create), go(Door.Create(scene.day.toString())))
    }
    if (scene.isSmall || !hasCount) return
    Row(
        GlanceModifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LinearProgressIndicator(
            scene.plan.done.toFloat() / total,
            GlanceModifier.defaultWeight().height(8.dp).cornerRadius(4.dp),
            scene.color { accent },
            scene.color { track },
        )
        Label(count, GlanceModifier.padding(start = 12.dp), size = 15, weight = FontWeight.Bold)
    }
}

/** "Завтра" beside "Сегодня": the way to the next day. */
@Composable
private fun NextDay() {
    val scene = widget
    val next = scene.day.plusDays(1)
    val label = scene.words.get(R.string.next_day)
    if (scene.isNarrow) return Tap(R.drawable.w_next, label, turnTo(next))
    val name =
        if (scene.isToday) scene.words.dayTitle(next, scene.day).first else scene.words.weekdayShort(next.dayOfWeek)
    Row(
        GlanceModifier
            .height(48.dp)
            .clickable(turnTo(next))
            .semantics { contentDescription = label }
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Label(name, size = 17, weight = FontWeight.Bold, color = scene.color { second }, maxLines = 1)
        Image(ImageProvider(R.drawable.w_next), null, GlanceModifier.size(20.dp), colorFilter = tint { second })
    }
}

private fun turnTo(day: LocalDate): Action = actionRunCallback<DayCallback>(actionParametersOf(DAY to day.toString()))

/** A running timer: the time goes by itself, so the widget is not drawn again every second. */
@Composable
private fun RunStrip(run: TimerRun) {
    val scene = widget
    val name =
        scene.moment.data.items
            .getValue(run.itemId)
            .title
    val isOn = run.runningSince != null
    Row(
        GlanceModifier
            .fillMaxWidth()
            .height(56.dp)
            .background(scene.color { strip })
            .padding(start = 16.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(GlanceModifier.defaultWeight().clickable(go(Door.Run(refOf(run))))) {
            Label(name, size = 14, color = ColorProvider(LightPalette.heroSecond), maxLines = 1)
            Clock(run, STRIP_CLOCK, LightPalette.onStrip)
        }
        val turn = scene.words.get(if (isOn) R.string.timer_pause_of else R.string.timer_resume_of, name)
        Box(
            GlanceModifier
                .size(44.dp)
                .cornerRadius(22.dp)
                .background(STRIP_BUTTON)
                .clickable(act(Act.Timer(run.id, !isOn)))
                .semantics { contentDescription = turn },
            Alignment.Center,
        ) {
            val icon = if (isOn) R.drawable.w_pause else R.drawable.w_play
            val white = ColorFilter.tint(ColorProvider(LightPalette.onStrip))
            Image(ImageProvider(icon), null, GlanceModifier.size(20.dp), colorFilter = white)
        }
        Spacer(GlanceModifier.width(8.dp))
        Box(
            GlanceModifier
                .height(44.dp)
                .cornerRadius(22.dp)
                .background(LightPalette.stripAccent)
                .clickable(act(Act.Finish(run.id)))
                .padding(horizontal = 16.dp),
            Alignment.Center,
        ) {
            val ink = ColorProvider(LightPalette.ink)
            Label(scene.words.get(R.string.widget_done), size = 15, weight = FontWeight.Bold, color = ink)
        }
    }
}

private val STRIP_BUTTON = Color(0xFF3A4742)
private const val STRIP_CLOCK = 20f
private const val PILL_CLOCK = 15f

@Composable
private fun Clock(
    run: TimerRun,
    size: Float,
    color: Color,
) {
    val scene = widget
    val now = scene.moment.now
    val elapsed = run.elapsed(now)
    val left = run.target?.minus(elapsed)?.coerceAtLeast(0)
    if (run.runningSince == null) {
        val bold = FontWeight.Bold
        Label(scene.words.clock(left ?: elapsed), size = size.toInt(), weight = bold, color = ColorProvider(color))
        return
    }
    val views = RemoteViews(LocalContext.current.packageName, R.layout.widget_clock)
    val base = SystemClock.elapsedRealtime() + (left ?: -elapsed) * MILLIS
    views.setChronometer(R.id.clock, base, null, true)
    views.setChronometerCountDown(R.id.clock, left != null)
    views.setTextColor(R.id.clock, color.toArgb())
    views.setTextViewTextSize(R.id.clock, TypedValue.COMPLEX_UNIT_SP, size)
    AndroidRemoteViews(views)
}

private const val MILLIS = 1000L

@Composable
private fun DeedRow(row: WidgetRow) {
    val scene = widget
    val line = row.line
    val at = refOf(row.root, line, scene.day)
    // A coming day is there to look at; it is marked when it comes.
    val mark = act(Act.Mark(at, Marking.afterTap(line))).takeIf { scene.isToday }
    val isOpen = scene.isOpen(line.id)
    val space = if (scene.isSmall) 5.dp else 8.dp
    val onName = if (line.steps.isEmpty()) mark else turn(line.id, !isOpen)
    Row(
        GlanceModifier.fillMaxWidth().padding(start = 6.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(GlanceModifier.width(48.dp).fillMaxHeight(), Alignment.Center) {
            Rail(row)
            if (mark == null) Dot(row.isStep) else MarkButton(row, mark)
        }
        Column(
            GlanceModifier.defaultWeight().padding(start = 4.dp, top = space, bottom = space),
            Alignment.CenterVertically,
        ) {
            val name = GlanceModifier.fillMaxWidth()
            Column(if (onName == null) name else name.clickable(onName)) { Name(row, isOpen) }
            val isUnfolded = row.isStep || isOpen || line.steps.isEmpty()
            if (isUnfolded && !scene.isSmall) NoteLink(row)
        }
        RowEnd(row, at)
    }
}

/** The line of the day: it fills with color where the deeds are done. */
@Composable
private fun Rail(row: WidgetRow) {
    val none = ColorProvider(Color.Transparent)
    val done = widget.color { accent }
    val left = widget.color { line }
    Column(GlanceModifier.width(RAIL).fillMaxHeight()) {
        Spacer(
            GlanceModifier.width(RAIL).defaultWeight().background(
                if (row.isFirst) {
                    none
                } else if (row.isReached) {
                    done
                } else {
                    left
                },
            ),
        )
        Spacer(
            GlanceModifier.width(RAIL).defaultWeight().background(
                if (row.isLast) {
                    none
                } else if (row.line.isDone) {
                    done
                } else {
                    left
                },
            ),
        )
    }
}

private val RAIL = 4.dp

@Composable
private fun MarkButton(
    row: WidgetRow,
    mark: Action,
) {
    val line = row.line
    val label = "${line.item.title}: ${widget.lineWords.state(line.state)}"
    Box(
        GlanceModifier.size(48.dp).clickable(mark).semantics { contentDescription = label },
        Alignment.Center,
    ) { Ring(line.state, row.isStep) }
}

@Composable
private fun Dot(isStep: Boolean) =
    Box(GlanceModifier.size(48.dp), Alignment.Center) {
        val size = if (isStep) 8.dp else 14.dp
        val base = GlanceModifier.size(size + 8.dp)
        Image(ImageProvider(R.drawable.w_disc), null, base, colorFilter = tint { card })
        Image(ImageProvider(R.drawable.w_disc), null, GlanceModifier.size(size), colorFilter = tint { accent })
    }

@Composable
private fun Name(
    row: WidgetRow,
    isOpen: Boolean,
) {
    val scene = widget
    val line = row.line
    Label(
        line.item.title,
        size = if (row.isStep) 16 else 17,
        weight = if (row.isStep || line.isDone) FontWeight.Normal else FontWeight.Bold,
        color = if (line.isDone) scene.color { second } else scene.color { ink },
        maxLines = MAX_NAME_LINES,
    )
    val under =
        if (row.isStep) scene.lineWords.under(line, isStep = true, isStill = true) else scene.brief(line, isOpen)
    // The button of the timer takes the place of the time.
    val time = line.time?.takeIf { !row.isStep && hasTimer(line) }?.let { scene.words.time(it.start) }
    // What stands at the end of the row is not told twice.
    val told = under.text.takeIf { it.isNotEmpty() && (!row.isStep || it != scene.lineWords.amount(line)) }
    val text = listOfNotNull(time, told).joinToString(" · ")
    if (text.isNotEmpty()) {
        Label(text, size = 14, color = if (under.isWarning) scene.color { warn } else scene.color { second })
    }
}

/** A short note of a step is written in its row already; a longer one unfolds. */
@Composable
private fun NoteLink(row: WidgetRow) {
    if (folded(row.line.item.note, row.isStep).isEmpty()) return
    val label = widget.words.get(R.string.note_of, row.line.item.title)
    Label(
        widget.words.get(R.string.row_note),
        GlanceModifier
            .padding(vertical = 8.dp)
            .clickable(turn(row.noteId, !widget.isOpen(row.noteId)))
            .semantics { contentDescription = label },
        size = 14,
        weight = FontWeight.Medium,
        color = widget.color { accent },
    )
}

@Composable
private fun hasTimer(line: Line): Boolean = widget.isToday && line.item.timer != null && !line.isDone

@Composable
private fun RowEnd(
    row: WidgetRow,
    at: RowRef,
) {
    val scene = widget
    val line = row.line
    if (hasTimer(line)) return TimerPill(line, at)
    val text = line.time?.let { scene.words.time(it.start) } ?: scene.lineWords.amount(line).takeIf { row.isStep }
    if (text.isNullOrEmpty()) return
    Label(
        text,
        GlanceModifier.padding(start = 8.dp),
        size = 15,
        weight = if (row.isStep) FontWeight.Normal else FontWeight.Bold,
        color = scene.color { second },
        maxLines = 1,
    )
}

private fun turn(
    row: String,
    isOpen: Boolean,
): Action = actionRunCallback<TurnCallback>(actionParametersOf(ROW to (if (isOpen) "+" else "-") + row))

@Composable
private fun TimerPill(
    line: Line,
    at: RowRef,
) {
    val scene = widget
    val run = scene.moment.data.runs[line.id]
    val isOn = run?.runningSince != null
    val label =
        when {
            run == null -> R.string.timer_start_of
            isOn -> R.string.timer_pause_of
            else -> R.string.timer_resume_of
        }
    val action = act(if (run == null) Act.Start(at) else Act.Timer(run.id, !isOn))
    val said = scene.words.get(label, line.item.title)
    Row(
        GlanceModifier
            .height(40.dp)
            .cornerRadius(20.dp)
            .background(scene.color { soft })
            .clickable(action)
            .semantics { contentDescription = said }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val icon = if (isOn) R.drawable.w_pause else R.drawable.w_play
        Image(ImageProvider(icon), null, GlanceModifier.size(16.dp), colorFilter = tint { accent })
        Spacer(GlanceModifier.width(5.dp))
        if (run != null) {
            Clock(run, PILL_CLOCK, (if (scene.isDark) DarkPalette else LightPalette).accent)
        } else {
            val length = (line.item.timer as? TimerSpec.Down)?.let { scene.words.duration(it.seconds.toLong()) }
            val text = length ?: scene.words.get(R.string.timer_start)
            Label(text, size = 15, weight = FontWeight.Bold, color = scene.color { accent }, maxLines = 1)
        }
    }
}

@Composable
private fun Ring(
    state: MarkState?,
    isStep: Boolean,
) {
    val size = if (isStep) 22.dp else 30.dp
    val fit = GlanceModifier.size(size)
    // The rail does not show through the circle.
    Image(ImageProvider(R.drawable.w_disc), null, GlanceModifier.size(size + 8.dp), colorFilter = tint { card })
    when (state) {
        null ->
            Image(
                ImageProvider(R.drawable.w_ring),
                null,
                fit,
                colorFilter =
                    if (isStep) {
                        tint {
                            outline
                        }
                    } else {
                        tint { accent }
                    },
            )
        MarkState.PARTIAL -> Image(ImageProvider(R.drawable.w_half), null, fit, colorFilter = tint { accent })
        MarkState.DONE ->
            Box(contentAlignment = Alignment.Center) {
                Image(ImageProvider(R.drawable.w_disc), null, fit, colorFilter = tint { accent })
                val check = GlanceModifier.size(size * CHECK_SHARE)
                Image(ImageProvider(R.drawable.w_check), null, check, colorFilter = tint { onAccent })
            }
    }
}

private const val CHECK_SHARE = 0.64f

@Composable
private fun NoteRow(row: WidgetRow) =
    Row(GlanceModifier.fillMaxWidth().padding(start = 6.dp, end = 14.dp)) {
        Box(GlanceModifier.width(48.dp).fillMaxHeight(), Alignment.Center) { Rail(row) }
        Box(GlanceModifier.defaultWeight().padding(start = 4.dp, bottom = 10.dp)) {
            Box(
                GlanceModifier
                    .fillMaxWidth()
                    .cornerRadius(14.dp)
                    .background(widget.color { back })
                    .padding(horizontal = 14.dp, vertical = 10.dp),
            ) { Label(folded(row.line.item.note, row.isStep), size = 15, maxLines = MAX_NOTE_LINES) }
        }
    }

private const val MAX_NAME_LINES = 3
private const val MAX_NOTE_LINES = 12
