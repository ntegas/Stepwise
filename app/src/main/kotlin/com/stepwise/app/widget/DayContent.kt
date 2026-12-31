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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.ColorFilter
import androidx.glance.GlanceModifier
import androidx.glance.Image
import androidx.glance.ImageProvider
import androidx.glance.LocalContext
import androidx.glance.action.Action
import androidx.glance.action.actionParametersOf
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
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
import com.stepwise.app.text.isShort
import com.stepwise.domain.engine.Line
import com.stepwise.domain.engine.Marking
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.ThemeMode
import com.stepwise.domain.model.TimerRun
import com.stepwise.domain.model.TimerSpec
import kotlinx.serialization.json.Json

/** What every part of the widget needs. */
private class WidgetScene(
    val moment: Moment,
    val words: Words,
    val turned: Set<String>,
    val isNight: Boolean,
) {
    val lineWords = LineWords(words, moment.data, moment.now, moment.zone)
    private val theme = moment.data.settings.theme

    fun color(of: Palette.() -> Color): ColorProvider =
        when (theme) {
            ThemeMode.SYSTEM -> ColorProvider(LightPalette.of(), DarkPalette.of())
            ThemeMode.LIGHT -> ColorProvider(LightPalette.of())
            ThemeMode.DARK -> ColorProvider(DarkPalette.of())
        }

    val isDark: Boolean get() = if (theme == ThemeMode.SYSTEM) isNight else theme == ThemeMode.DARK

    fun isOpen(line: Line): Boolean = line.isDone == (line.id in turned)
}

private val LocalWidget = staticCompositionLocalOf<WidgetScene> { error("No widget") }

private val widget: WidgetScene
    @Composable get() = LocalWidget.current

/** One row of the flat list: a deed, a step under it, or an opened note. */
internal class WidgetRow(
    val root: Line,
    val line: Line,
    val isFirst: Boolean,
    val isNote: Boolean = false,
) {
    val isStep: Boolean get() = root.id != line.id
    val noteId: String get() = "note:${line.id}"
}

/** [list] puts the rows one under another; only the home screen can scroll them. */
@Composable
internal fun DayContent(
    moment: Moment,
    words: Words,
    turned: Set<String>,
    list: @Composable (List<WidgetRow>) -> Unit = { ScrollingRows(it) },
) {
    val night = LocalContext.current.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    val scene = WidgetScene(moment, words, turned, night == Configuration.UI_MODE_NIGHT_YES)
    val plan = moment.planner.plan(moment.today)
    val rows = (plan.counted + plan.soon).flatMapIndexed { at, root -> rowsOf(scene, root, root, at == 0) }
    CompositionLocalProvider(LocalWidget provides scene) {
        Column(
            GlanceModifier
                .fillMaxSize()
                .appWidgetBackground()
                .cornerRadius(24.dp)
                .background(scene.color { card }),
        ) {
            WidgetHead()
            moment.data.runs.values
                .filter { it.itemId in moment.data.items }
                .sortedBy { it.past.firstOrNull()?.start ?: it.confirmedAt }
                .take(MAX_RUNS)
                .forEach { RunStrip(it) }
            Line()
            if (rows.isEmpty()) {
                Label(
                    words.get(R.string.widget_empty),
                    GlanceModifier.padding(horizontal = 16.dp, vertical = 20.dp),
                    color = scene.color { second },
                )
            } else {
                list(rows)
            }
        }
    }
}

@Composable
private fun ScrollingRows(rows: List<WidgetRow>) =
    LazyColumn(GlanceModifier.fillMaxSize()) {
        items(rows, { (if (it.isNote) it.noteId else it.line.id).hashCode().toLong() }) { AnyRow(it) }
    }

@Composable
internal fun AnyRow(row: WidgetRow) = if (row.isNote) NoteRow(row.line.item.note) else DeedRow(row)

/** More than three would leave no room for the deeds; the app shows all of them. */
private const val MAX_RUNS = 3

private fun rowsOf(
    scene: WidgetScene,
    root: Line,
    line: Line,
    isFirst: Boolean,
): List<WidgetRow> {
    val row = WidgetRow(root, line, isFirst)
    val note = WidgetRow(root, line, isFirst, isNote = true).takeIf { it.noteId in scene.turned }
    val steps =
        line.steps
            .takeIf { scene.isOpen(line) }
            .orEmpty()
            .flatMap { rowsOf(scene, root, it, false) }
    return listOfNotNull(row, note) + steps
}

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
private fun Line() = Spacer(GlanceModifier.fillMaxWidth().height(1.dp).background(widget.color { line }))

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
    Row(GlanceModifier.fillMaxWidth().padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(GlanceModifier.defaultWeight().height(48.dp).clickable(go(Door.Today)), Alignment.CenterStart) {
            Label(scene.words.dayAndDate(today, today), size = 17, weight = FontWeight.Bold, maxLines = 1)
        }
        Tap(R.drawable.w_plus, scene.words.get(R.string.create), go(Door.Create))
    }
}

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
    val at: RowRef = refOf(row.root, line, scene.moment.today)
    Column(GlanceModifier.fillMaxWidth()) {
        if (!row.isFirst && !row.isStep) Line()
        Row(
            GlanceModifier.fillMaxWidth().padding(start = if (row.isStep) 34.dp else 4.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val label = "${line.item.title}: ${scene.lineWords.state(line.state)}"
            Box(
                GlanceModifier
                    .size(48.dp)
                    .clickable(act(Act.Mark(at, Marking.afterTap(line))))
                    .semantics { contentDescription = label },
                Alignment.Center,
            ) { Ring(line.state, if (row.isStep) 22.dp else 26.dp) }
            Column(GlanceModifier.defaultWeight().padding(vertical = 6.dp), Alignment.CenterVertically) {
                Column(GlanceModifier.fillMaxWidth().clickable(go(Door.Open(at)))) { Name(row) }
                NoteLink(row)
            }
            Buttons(row, at)
        }
    }
}

@Composable
private fun Name(row: WidgetRow) {
    val scene = widget
    val line = row.line
    Label(
        line.item.title,
        weight = if (row.isStep) FontWeight.Normal else FontWeight.Medium,
        color = if (line.isDone) scene.color { second } else scene.color { ink },
        decoration = if (line.isDone) TextDecoration.LineThrough else TextDecoration.None,
    )
    val under = scene.lineWords.under(line, row.isStep, isStill = true)
    if (under.text.isNotEmpty()) {
        Label(under.text, size = 14, color = if (under.isWarning) scene.color { warn } else scene.color { second })
    }
}

/** A short note of a step is written under its name already; a longer one unfolds. */
@Composable
private fun NoteLink(row: WidgetRow) {
    val note = row.line.item.note
    if (note.isBlank() || (row.isStep && isShort(note))) return
    val label = widget.words.get(R.string.note_of, row.line.item.title)
    Label(
        widget.words.get(R.string.row_note),
        GlanceModifier.padding(vertical = 8.dp).clickable(turn(row.noteId)).semantics { contentDescription = label },
        size = 14,
        weight = FontWeight.Medium,
        color = widget.color { accent },
    )
}

@Composable
private fun Buttons(
    row: WidgetRow,
    at: RowRef,
) {
    val scene = widget
    val line = row.line
    val name = line.item.title
    if (line.item.timer != null && !line.isDone) TimerPill(line, at)
    if (line.steps.isNotEmpty()) {
        val isOpen = scene.isOpen(line)
        val label = scene.words.get(if (isOpen) R.string.steps_hide else R.string.steps_show, name)
        Tap(if (isOpen) R.drawable.w_up else R.drawable.w_down, label, turn(line.id), 20.dp)
    }
}

@Composable
private fun turn(row: String): Action = actionRunCallback<TurnCallback>(actionParametersOf(ROW to row))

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
    size: Dp,
) {
    val fit = GlanceModifier.size(size)
    when (state) {
        null -> Image(ImageProvider(R.drawable.w_ring), null, fit, colorFilter = tint { outline })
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
private fun NoteRow(text: String) =
    Box(GlanceModifier.fillMaxWidth().padding(start = 52.dp, end = 12.dp, bottom = 10.dp)) {
        Box(
            GlanceModifier
                .fillMaxWidth()
                .cornerRadius(14.dp)
                .background(widget.color { back })
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) { Label(text, size = 15, maxLines = MAX_NOTE_LINES) }
    }

private const val MAX_NOTE_LINES = 12
