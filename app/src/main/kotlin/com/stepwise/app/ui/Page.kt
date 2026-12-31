package com.stepwise.app.ui

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.app.R
import com.stepwise.app.design.Icon
import com.stepwise.app.design.TABULAR
import com.stepwise.app.design.Txt
import com.stepwise.app.design.W500
import com.stepwise.app.design.W600
import com.stepwise.app.design.colors
import com.stepwise.app.design.tap
import com.stepwise.app.refOf
import com.stepwise.domain.model.TimerRun
import kotlinx.coroutines.delay
import kotlin.time.Instant

/** The scroll of the page, so that a dragged row can move the page along. */
val LocalPageScroll = compositionLocalOf<ScrollState?> { null }

private const val NOTICE_MS = 7000L

/** Every page: its content scrolls, [foot] stays, and above it the running timers and "Вернуть" are always seen. */
@Composable
fun Page(
    scroll: ScrollState = rememberScrollState(),
    showRuns: Boolean = true,
    foot: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) = Column(Modifier.fillMaxSize().background(colors.back)) {
    Box(Modifier.weight(1f)) {
        CompositionLocalProvider(LocalPageScroll provides scroll) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(
                        scroll,
                    ).padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 84.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) { Column(Modifier.widthIn(max = 640.dp).fillMaxWidth(), content = content) }
        }
        Column(
            Modifier.align(Alignment.BottomCenter).widthIn(max = 656.dp).padding(horizontal = 8.dp, vertical = 6.dp),
            Arrangement.spacedBy(6.dp),
        ) {
            Notices()
            if (showRuns) RunLine()
        }
    }
    foot?.let { Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp), Alignment.Center) { it() } }
}

@Composable
private fun Notices() {
    val model = scene.model
    val notice by model.notice.collectAsStateWithLifecycle()
    val failed by model.failed.collectAsStateWithLifecycle()
    LaunchedEffect(notice) {
        if (notice != null) {
            delay(NOTICE_MS)
            model.dismissNotice()
        }
    }
    failed?.let { again ->
        Strip(scene.text(R.string.failed_title), scene.text(R.string.failed_retry), scene.text(R.string.failed_text)) {
            again()
        }
    }
    notice?.let { Strip(scene.text(it.text, it.name), scene.text(R.string.undo)) { model.undo() } }
}

@Composable
private fun Strip(
    text: String,
    action: String,
    more: String = "",
    onAction: () -> Unit,
) = Row(
    Modifier
        .fillMaxWidth()
        .heightIn(min = 52.dp)
        .clip(RoundedCornerShape(18.dp))
        .background(colors.strip)
        .semantics { liveRegion = LiveRegionMode.Polite }
        .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Txt(text, size = 15, color = colors.onStrip, maxLines = 2)
        if (more.isNotEmpty()) Txt(more, size = 14, color = colors.heroSecond)
    }
    Box(Modifier.heightIn(min = 44.dp).tap(onTap = onAction).padding(horizontal = 12.dp), Alignment.Center) {
        Txt(action, size = 15, weight = W600, color = colors.stripAccent)
    }
}

/** One thin line with every running timer; a tap leads to it. */
@Composable
private fun RunLine() {
    val scene = scene
    val runs =
        scene.data.runs.values
            .filter { scene.data.items[it.itemId] != null }
            .sortedBy { it.past.firstOrNull()?.start ?: it.confirmedAt }
    val ended by scene.model.ended.collectAsStateWithLifecycle()
    LaunchedEffect(ended) {
        // It has sounded already; the strip must not stand over the page for good.
        if (ended != null) {
            delay(NOTICE_MS)
            scene.model.dismissEnded()
        }
    }
    var isOpen by rememberSaveable { mutableStateOf(false) }
    if (runs.isEmpty() && ended == null) return
    val now by scene.model.now.collectAsStateWithLifecycle()
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(colors.strip)) {
        ended?.let { end ->
            val mark = scene.data.mark(end.run.itemId, end.run.key)
            RunRow(
                end.name.let {
                    scene.text(
                        if (mark ==
                            null
                        ) {
                            R.string.timer_over
                        } else {
                            R.string.timer_ended
                        },
                        it,
                    )
                },
                "",
                {},
            ) {
                Box(
                    Modifier.height(46.dp).tap { scene.actions.toggleTimer(refOf(end.run)) }.padding(horizontal = 8.dp),
                    Alignment.Center,
                ) { Txt(scene.text(R.string.timer_again), size = 15, weight = W600, color = colors.stripAccent) }
                StripIcon(Icon.Close, scene.text(R.string.close)) { scene.model.dismissEnded() }
            }
        }
        if (runs.size > 1) {
            val label = scene.text(if (isOpen) R.string.runs_hide else R.string.runs_show)
            val all = runs.joinToString(" · ") { "${scene.data.items[it.itemId]?.title} ${clockOf(scene, it, now)}" }
            Row(
                Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .tap(label) { isOpen = !isOpen }
                    .padding(horizontal = 14.dp),
                Arrangement.spacedBy(8.dp),
                Alignment.CenterVertically,
            ) {
                val text = if (isOpen) scene.text(R.string.runs_title) else all
                Txt(
                    text,
                    Modifier.weight(1f),
                    if (isOpen) 14 else 16,
                    color = colors.onStrip,
                    maxLines = 1,
                    features = TABULAR,
                )
                Icon(if (isOpen) Icon.Down else Icon.Up, size = 20.dp, color = colors.onStrip)
            }
        }
        if (runs.size == 1 || isOpen) {
            runs.forEach { run ->
                val name =
                    scene.data.items[run.itemId]
                        ?.title
                        .orEmpty()
                RunRow(name, clockOf(scene, run, now), { openRun(scene, run) }) {
                    val isOn = run.runningSince != null
                    val label = scene.text(if (isOn) R.string.timer_pause_of else R.string.timer_resume_of, name)
                    StripIcon(if (isOn) Icon.Pause else Icon.Play, label) { scene.actions.toggleRun(run.id) }
                }
            }
        }
    }
}

@Composable
private fun RunRow(
    name: String,
    clock: String,
    onOpen: () -> Unit,
    buttons: @Composable () -> Unit,
) = Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
    Row(
        Modifier.weight(1f).height(46.dp).tap(onTap = onOpen),
        Arrangement.spacedBy(10.dp),
        Alignment.CenterVertically,
    ) {
        Txt(name, Modifier.weight(1f), color = colors.onStrip, maxLines = 1)
        if (clock.isNotEmpty()) Txt(clock, size = 17, weight = W600, color = colors.onStrip, features = TABULAR)
    }
    buttons()
}

@Composable
private fun StripIcon(
    icon: Icon,
    label: String,
    onTap: () -> Unit,
) = Box(Modifier.size(46.dp).tap(onTap = onTap).semantics { contentDescription = label }, Alignment.Center) {
    Icon(icon, size = 20.dp, color = colors.onStrip)
}

fun openRun(
    scene: Scene,
    run: TimerRun,
) = if (run.target == null) scene.go.run(refOf(run)) else scene.go.deed(run.itemId, refOf(run))

/** What a timer shows: the time left of a countdown, the time gone of the other kind. */
fun clockOf(
    scene: Scene,
    run: TimerRun,
    now: Instant,
): String = scene.words.clock(run.target?.let { (it - run.elapsed(now)).coerceAtLeast(0) } ?: run.elapsed(now))

@Composable
fun TabBar(
    current: Tab?,
    onCreate: () -> Unit,
    onTab: (Tab) -> Unit,
) = Column(Modifier.fillMaxWidth().background(colors.card)) {
    com.stepwise.app.design
        .Divider()
    val label = scene.text(R.string.tabs)
    Row(
        Modifier
            .fillMaxWidth()
            .height(79.dp)
            .padding(horizontal = 8.dp)
            .semantics { contentDescription = label },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        TabButton(Icon.Today, R.string.tab_today, current == Tab.TODAY) { onTab(Tab.TODAY) }
        TabButton(Icon.Calendar, R.string.tab_calendar, current == Tab.CALENDAR) { onTab(Tab.CALENDAR) }
        val create = scene.text(R.string.create)
        Box(
            Modifier
                .padding(horizontal = 6.dp)
                .size(56.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(colors.accent)
                .tap(onTap = onCreate)
                .semantics { contentDescription = create },
            Alignment.Center,
        ) { Icon(Icon.Plus, size = 28.dp, color = colors.onAccent, weight = 2.2f) }
        TabButton(Icon.List, R.string.tab_lists, current == Tab.LISTS) { onTab(Tab.LISTS) }
        TabButton(Icon.Goal, R.string.tab_goals, current == Tab.GOALS) { onTab(Tab.GOALS) }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.TabButton(
    icon: Icon,
    name: Int,
    on: Boolean,
    onTap: () -> Unit,
) = Column(
    Modifier
        .weight(1f)
        .heightIn(min = 56.dp)
        .clip(RoundedCornerShape(16.dp))
        .tap(role = androidx.compose.ui.semantics.Role.Tab, onTap = onTap)
        .semantics { selected = on },
    Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
    Alignment.CenterHorizontally,
) {
    val color = if (on) colors.accent else colors.second
    Icon(icon, size = 24.dp, color = color)
    Txt(
        scene.text(name),
        size = 12,
        weight = if (on) W600 else W500,
        color = color,
        align = TextAlign.Center,
        maxLines = 1,
    )
}
