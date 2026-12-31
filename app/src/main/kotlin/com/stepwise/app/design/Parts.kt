package com.stepwise.app.design

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.stepwise.domain.model.MarkState
import kotlinx.coroutines.delay

private const val FOLD_MS = 220

val W400 = FontWeight.Normal
val W500 = FontWeight.Medium
val W600 = FontWeight.SemiBold
val W700 = FontWeight.Bold

/** Digits of equal width, so that a running clock does not tremble. */
const val TABULAR = "tnum"

@Composable
fun textStyle(
    size: Int = 16,
    weight: FontWeight = W400,
    color: Color = colors.ink,
    align: TextAlign = TextAlign.Start,
    line: Float = 1.35f,
    decoration: TextDecoration? = null,
    features: String? = null,
): TextStyle =
    TextStyle(
        fontFamily = Golos,
        fontSize = size.sp,
        fontWeight = weight,
        color = color,
        textAlign = align,
        lineHeight = line.em,
        letterSpacing = if (size >= 25) (-0.5).sp else 0.sp,
        textDecoration = decoration,
        fontFeatureSettings = features,
    )

@Composable
fun Txt(
    text: String,
    modifier: Modifier = Modifier,
    size: Int = 16,
    weight: FontWeight = W400,
    color: Color = colors.ink,
    align: TextAlign = TextAlign.Start,
    line: Float = 1.35f,
    decoration: TextDecoration? = null,
    maxLines: Int = Int.MAX_VALUE,
    features: String? = null,
) = Txt(AnnotatedString(text), modifier, size, weight, color, align, line, decoration, maxLines, features)

@Composable
fun Txt(
    text: AnnotatedString,
    modifier: Modifier = Modifier,
    size: Int = 16,
    weight: FontWeight = W400,
    color: Color = colors.ink,
    align: TextAlign = TextAlign.Start,
    line: Float = 1.35f,
    decoration: TextDecoration? = null,
    maxLines: Int = Int.MAX_VALUE,
    features: String? = null,
) = BasicText(
    text = text,
    modifier = modifier,
    style = textStyle(size, weight, color, align, line, decoration, features),
    maxLines = maxLines,
    overflow = TextOverflow.Ellipsis,
)

@Composable
fun Title(
    text: String,
    modifier: Modifier = Modifier,
) = Txt(text, modifier.semantics { heading() }, 30, W700, line = 1.15f)

@Composable
fun Note(
    text: String,
    modifier: Modifier = Modifier,
    size: Int = 14,
    maxLines: Int = Int.MAX_VALUE,
) = Txt(text, modifier, size, color = colors.second, maxLines = maxLines)

@Composable
fun Section(
    text: String,
    modifier: Modifier = Modifier,
    right: @Composable () -> Unit = {},
) = Row(
    modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 20.dp, bottom = 8.dp),
    Arrangement.SpaceBetween,
    Alignment.CenterVertically,
) {
    Txt(text, Modifier.weight(1f).semantics { heading() }, 15, W600, colors.second)
    right()
}

/** "Вся история" on the right of a section. */
@Composable
fun SectionLink(
    text: String,
    onTap: () -> Unit,
) = Box(Modifier.heightIn(min = 44.dp).tap(onTap = onTap), Alignment.Center) {
    Txt(text, size = 15, weight = W600, color = colors.accent)
}

@Composable
fun Card(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(0.dp),
    content: @Composable ColumnScope.() -> Unit,
) = Column(
    modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(18.dp))
        .background(colors.card)
        .padding(padding),
    content = content,
)

@Composable
fun Divider() = Spacer(Modifier.fillMaxWidth().height(1.dp).background(colors.line))

/** A tap without a ripple of its own shape: the row is the button. */
@Composable
fun Modifier.tap(
    label: String? = null,
    role: Role = Role.Button,
    enabled: Boolean = true,
    onTap: () -> Unit,
): Modifier = clickable(enabled = enabled, onClickLabel = label, role = role, onClick = onTap)

@Composable
fun IconButton(
    icon: Icon,
    label: String,
    modifier: Modifier = Modifier,
    color: Color = colors.ink,
    size: Dp = 22.dp,
    onTap: () -> Unit,
) = Box(
    modifier
        .size(44.dp)
        .clip(CircleShape)
        .tap(onTap = onTap)
        .semantics { contentDescription = label },
    Alignment.Center,
) { Icon(icon, size = size, color = color) }

enum class ButtonKind { MAIN, SOFT, PLAIN, GHOST, WARN }

@Composable
fun Button(
    text: String,
    modifier: Modifier = Modifier,
    kind: ButtonKind = ButtonKind.MAIN,
    icon: Icon? = null,
    height: Dp = 52.dp,
    enabled: Boolean = true,
    onTap: () -> Unit,
) {
    val (back, front) =
        when (kind) {
            ButtonKind.MAIN -> colors.accent to colors.onAccent
            ButtonKind.SOFT -> colors.soft to colors.accent
            ButtonKind.PLAIN -> colors.card to colors.ink
            ButtonKind.GHOST -> Color.Transparent to colors.accent
            ButtonKind.WARN -> Color.Transparent to colors.warn
        }
    val isSmall = height < 50.dp
    // The page still takes taps while it slides away, and a second "Сохранить" would save twice.
    val last = remember { longArrayOf(-SECOND_TAP_MS) }
    val once = {
        val now = SystemClock.uptimeMillis()
        if (now - last[0] >= SECOND_TAP_MS) {
            last[0] = now
            onTap()
        }
    }
    Row(
        modifier
            .heightIn(min = height)
            .clip(RoundedCornerShape(if (isSmall) 14.dp else 16.dp))
            .background(if (enabled) back else colors.track)
            .tap(enabled = enabled, onTap = once)
            .padding(horizontal = 16.dp, vertical = 6.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        Alignment.CenterVertically,
    ) {
        val tint = if (enabled) front else colors.second
        icon?.let { Icon(it, size = 20.dp, color = tint) }
        Txt(text, size = if (isSmall) 15 else 17, weight = W600, color = tint, align = TextAlign.Center)
    }
}

private const val SECOND_TAP_MS = 400L

/** The circle of a deed. Half full means partly done. */
@Composable
fun Ring(
    state: MarkState?,
    size: Dp = 26.dp,
    color: Color = colors.accent,
) {
    val empty = colors.outline
    Box(Modifier.size(size), Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val stroke = 2.dp.toPx()
            val radius = (this.size.minDimension - stroke) / 2
            when (state) {
                MarkState.DONE -> drawCircle(color)
                MarkState.PARTIAL -> {
                    clipRect(top = this.size.height / 2) { drawCircle(color, radius) }
                    drawCircle(color, radius, style = Stroke(stroke))
                }
                null -> drawCircle(empty, radius, style = Stroke(stroke))
            }
        }
        if (state == MarkState.DONE) Icon(Icon.Check, size = size * CHECK_SHARE, color = colors.onAccent, weight = 3f)
    }
}

private const val CHECK_SHARE = 0.64f

@Composable
fun Bar(
    share: Double,
    modifier: Modifier = Modifier,
    color: Color = colors.accent,
    height: Dp = 8.dp,
    track: Color = if (colors.isDark) colors.track else colors.line,
) = Box(
    modifier
        .fillMaxWidth()
        .height(height)
        .clip(CircleShape)
        .background(track),
) {
    if (share > 0) {
        Box(
            Modifier
                .fillMaxWidth(
                    share.toFloat().coerceIn(0.02f, 1f),
                ).fillMaxHeight()
                .clip(CircleShape)
                .background(color),
        )
    }
}

/** What unfolds at the edge of the screen comes into view; what was open from the start stays where it is. */
@Composable
fun Modifier.unfoldsInSight(open: Boolean): Modifier {
    val here = remember { BringIntoViewRequester() }
    var before by remember { mutableStateOf(open) }
    LaunchedEffect(open) {
        if (open && !before) {
            delay(FOLD_MS + FRAME_MS)
            here.bringIntoView()
        }
        before = open
    }
    return bringIntoViewRequester(here)
}

private const val FRAME_MS = 40L

/** Everything that opens, opens in its place. */
@Composable
fun Fold(
    open: Boolean,
    content: @Composable () -> Unit,
) = AnimatedVisibility(open, enter = expandVertically(tween(FOLD_MS)), exit = shrinkVertically(tween(FOLD_MS))) {
    Box { content() }
}

@Composable
fun Chevron(
    open: Boolean,
    size: Dp = 16.dp,
    color: Color = colors.second,
) {
    val turn by animateFloatAsState(if (open) 180f else 0f, tween(FOLD_MS), label = "chevron")
    Icon(Icon.Down, Modifier.rotate(turn), size, color)
}

@Composable
fun Head(
    title: String,
    onBack: (() -> Unit)?,
    backLabel: String,
    right: @Composable RowScope.() -> Unit = {},
) = Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
    onBack?.let { IconButton(Icon.Back, backLabel, onTap = it) }
    Txt(title, Modifier.weight(1f).padding(horizontal = 4.dp).semantics { heading() }, 19, W600, line = 1.2f)
    right()
}

/** One of several; the chosen one is lifted. */
@Composable
fun Segments(
    options: List<String>,
    selected: Int,
    modifier: Modifier = Modifier,
    onPick: (Int) -> Unit,
) = Row(
    modifier
        .fillMaxWidth()
        .clip(RoundedCornerShape(15.dp))
        .background(colors.track)
        .padding(3.dp),
    Arrangement.spacedBy(3.dp),
) {
    options.forEachIndexed { at, text ->
        val on = at == selected
        Box(
            Modifier
                .weight(1f)
                .heightIn(min = 44.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(if (on) colors.card else Color.Transparent)
                .choice(on, Role.Tab) { onPick(at) }
                .padding(horizontal = 4.dp, vertical = 4.dp),
            Alignment.Center,
        ) {
            Txt(
                text,
                size = 15,
                weight = if (on) W600 else W500,
                color = if (on) colors.ink else colors.second,
                align = TextAlign.Center,
            )
        }
    }
}

@Composable
fun Modifier.choice(
    on: Boolean,
    role: Role,
    onTap: () -> Unit,
): Modifier = selectableCompat(on, role, remember { MutableInteractionSource() }, onTap)

/** Small answers in a row; the chosen one is filled. */
@Composable
fun Chips(
    options: List<String>,
    isOn: (Int) -> Boolean,
    modifier: Modifier = Modifier,
    fill: Boolean = false,
    onCard: Boolean = true,
    onPick: (Int) -> Unit,
) {
    val rest = if (onCard) colors.back else colors.card
    val gap = Arrangement.spacedBy(if (fill) 4.dp else 8.dp)
    if (fill) {
        Row(modifier.fillMaxWidth(), gap) {
            options.forEachIndexed {
                at,
                text,
                ->
                ChipBox(text, isOn(at), Modifier.weight(1f), 2.dp, rest) { onPick(at) }
            }
        }
    } else {
        val chips = @Composable {
            options.forEachIndexed {
                at,
                text,
                ->
                ChipBox(text, isOn(at), Modifier, 13.dp, rest) { onPick(at) }
            }
        }
        // Filters above a list stay in one line that can be scrolled.
        if (onCard) {
            FlowRow(modifier.fillMaxWidth(), gap, gap) { chips() }
        } else {
            Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), gap) { chips() }
        }
    }
}

@Composable
private fun ChipBox(
    text: String,
    on: Boolean,
    modifier: Modifier,
    side: Dp,
    rest: Color,
    onTap: () -> Unit,
) = Box(
    modifier
        .heightIn(min = 44.dp)
        .clip(RoundedCornerShape(13.dp))
        .background(if (on) colors.accent else rest)
        .choice(on, Role.Checkbox, onTap)
        .padding(horizontal = side, vertical = 6.dp),
    Alignment.Center,
) { Txt(text, size = 15, weight = W500, color = if (on) colors.onAccent else colors.ink, maxLines = 1) }

@Composable
fun Dot(
    on: Boolean,
    box: Boolean = false,
) {
    val shape = if (box) RoundedCornerShape(8.dp) else CircleShape
    if (on) {
        Box(Modifier.size(24.dp).clip(shape).background(colors.accent), Alignment.Center) {
            Icon(Icon.Check, size = 15.dp, color = colors.onAccent, weight = 3f)
        }
    } else {
        Box(Modifier.size(24.dp).border(2.dp, colors.outline, shape))
    }
}

/** A choice of a list with an explanation; what it needs unfolds under it. */
@Composable
fun Option(
    text: String,
    on: Boolean,
    first: Boolean = false,
    note: String = "",
    box: Boolean = false,
    isStrong: Boolean = false,
    onTap: () -> Unit,
    inner: (@Composable () -> Unit)? = null,
) = Column {
    if (!first) Divider()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 50.dp)
            .choice(on, if (box) Role.Checkbox else Role.RadioButton, onTap)
            .padding(vertical = 7.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Dot(on, box)
        Column(Modifier.weight(1f)) {
            Txt(text, weight = if (isStrong) W600 else W400)
            if (note.isNotEmpty()) Note(note, Modifier.padding(top = 2.dp))
        }
    }
    if (inner != null) Fold(on) { Box(Modifier.padding(top = 4.dp, bottom = 14.dp)) { inner() } }
}

@Composable
fun Toggle(
    text: String,
    on: Boolean,
    note: String = "",
    icon: Icon? = null,
    line: Boolean = false,
    side: Dp = 0.dp,
    onTap: (Boolean) -> Unit,
) = Column {
    if (line) Divider()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .choice(on, Role.Switch) { onTap(!on) }
            .padding(horizontal = side, vertical = 8.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, size = 21.dp, color = colors.second) }
        Column(Modifier.weight(1f)) {
            Txt(text)
            if (note.isNotEmpty()) Note(note, Modifier.padding(top = 2.dp))
        }
        Box(
            Modifier
                .size(
                    50.dp,
                    30.dp,
                ).clip(CircleShape)
                .background(if (on) colors.accent else colors.outline)
                .padding(3.dp),
            if (on) Alignment.CenterEnd else Alignment.CenterStart,
        ) { Box(Modifier.size(24.dp).clip(CircleShape).background(if (on) colors.onAccent else Color.White)) }
    }
}

/** A row with a setting: its value on the right, everything about it under it. */
@Composable
fun SettingRow(
    icon: Icon,
    name: String,
    value: String,
    open: Boolean,
    first: Boolean = false,
    isSet: Boolean = true,
    onTap: () -> Unit,
    panel: @Composable () -> Unit,
) = Column(Modifier.unfoldsInSight(open)) {
    if (!first) Divider()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(
                min = 54.dp,
            ).choice(open, Role.DropdownList, onTap)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        Icon(icon, size = 21.dp, color = colors.second)
        Txt(name, Modifier.weight(1f))
        Txt(
            value,
            Modifier.widthIn(max = 190.dp),
            15,
            if (isSet) W500 else W400,
            if (isSet) colors.accent else colors.second,
            TextAlign.End,
            maxLines = 2,
        )
        Chevron(open)
    }
    Fold(open) { Box(Modifier.padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 16.dp)) { panel() } }
}

/** A row that leads to another page. */
@Composable
fun LinkRow(
    icon: Icon?,
    name: String,
    value: String = "",
    first: Boolean = false,
    note: String = "",
    color: Color = colors.ink,
    arrow: Boolean = true,
    onTap: () -> Unit,
) = Column {
    if (!first) Divider()
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 54.dp)
            .tap(onTap = onTap)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        Arrangement.spacedBy(12.dp),
        Alignment.CenterVertically,
    ) {
        icon?.let { Icon(it, size = 21.dp, color = if (color == colors.ink) colors.second else color) }
        Column(Modifier.weight(1f)) {
            Txt(name, color = color)
            if (note.isNotEmpty()) Note(note, Modifier.padding(top = 2.dp))
        }
        if (value.isNotEmpty()) Txt(value, size = 15, color = colors.second, align = TextAlign.End)
        if (arrow) Icon(Icon.Next, size = 16.dp, color = colors.second)
    }
}

/** Facts about a deed under its name. */
@Composable
fun Facts(rows: List<Pair<Icon, String>>) {
    if (rows.isEmpty()) return
    Card {
        rows.forEachIndexed { at, (icon, text) ->
            if (at > 0) Divider()
            Row(
                Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 14.dp, vertical = 6.dp),
                Arrangement.spacedBy(12.dp),
                Alignment.CenterVertically,
            ) {
                Icon(icon, size = 21.dp, color = colors.second)
                Txt(text, Modifier.weight(1f))
            }
        }
    }
}

@Composable
fun Empty(
    icon: Icon,
    title: String,
    text: String,
    top: Int = 110,
    buttons: @Composable ColumnScope.() -> Unit = {},
) = Column(
    Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = top.dp, bottom = 24.dp),
    Arrangement.spacedBy(14.dp),
    Alignment.CenterHorizontally,
) {
    Box(Modifier.size(72.dp).clip(RoundedCornerShape(24.dp)).background(colors.soft), Alignment.Center) {
        Icon(icon, size = 34.dp, color = colors.accent)
    }
    Txt(title, size = 21, weight = W600, align = TextAlign.Center)
    Txt(text, Modifier.widthIn(max = 290.dp), color = colors.second, align = TextAlign.Center)
    buttons()
}

/** A clock face with the time in the middle. [share] is how much of the circle is drawn. */
@Composable
fun Dial(
    clock: String,
    under: String,
    share: Float,
) = Box(Modifier.fillMaxWidth(), Alignment.Center) {
    val track = colors.track
    val arc = colors.accent
    Canvas(Modifier.size(270.dp)) {
        val stroke = 10.dp.toPx()
        val box = Size(size.width - stroke, size.height - stroke)
        val corner = Offset(stroke / 2, stroke / 2)
        drawArc(track, 0f, 360f, false, corner, box, style = Stroke(stroke))
        if (share > 0) {
            val round = Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round)
            drawArc(arc, -90f, 360f * share.coerceAtMost(1f), false, corner, box, style = round)
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Txt(clock, size = 54, weight = W600, line = 1.15f, features = TABULAR)
        Txt(under, size = 15, color = colors.second)
    }
}

/** Decoration that a screen reader skips. */
fun Modifier.silent(): Modifier = clearAndSetSemantics { }
