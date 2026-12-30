package com.stepwise.app.ui.parts

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.stepwise.app.R
import com.stepwise.app.design.Icon
import com.stepwise.app.design.IconButton
import com.stepwise.app.design.Txt
import com.stepwise.app.design.W400
import com.stepwise.app.design.W600
import com.stepwise.app.design.choice
import com.stepwise.app.design.colors
import com.stepwise.app.design.silent
import com.stepwise.app.ui.scene
import com.stepwise.domain.engine.firstOfMonth
import com.stepwise.domain.engine.lengthOfMonth
import com.stepwise.domain.engine.plusDays
import com.stepwise.domain.engine.plusMonths
import com.stepwise.domain.engine.weekStart
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil

private const val WEEK = 7

/** A month to pick days from; the arrows go to any other one. */
@Composable
fun MonthPicker(
    start: LocalDate,
    isOn: (LocalDate) -> Boolean,
    first: LocalDate? = null,
    onPick: (LocalDate) -> Unit,
) {
    var shift by rememberSaveable { mutableIntStateOf(0) }
    val month = start.firstOfMonth().plusMonths(shift)
    Column {
        MonthHead(month) { shift += it }
        MonthGrid(month, isOn, first = first, onPick = onPick)
    }
}

@Composable
fun MonthHead(
    month: LocalDate,
    size: Int = 17,
    onShift: (Int) -> Unit,
) = Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    Txt(scene.words.month(month), Modifier.weight(1f).padding(start = 6.dp), size, W600)
    IconButton(Icon.Prev, scene.text(R.string.prev_month)) { onShift(-1) }
    IconButton(Icon.Next, scene.text(R.string.next_month)) { onShift(1) }
}

/** [first] is the earliest day that can be picked; [dots] marks the days with something planned. */
@Composable
fun MonthGrid(
    month: LocalDate,
    isOn: (LocalDate) -> Boolean,
    first: LocalDate? = null,
    dots: ((LocalDate) -> Boolean)? = null,
    onPick: (LocalDate) -> Unit,
) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(2.dp)) {
    val scene = scene
    Row(Modifier.silent()) {
        scene.words.inOrder().forEach { day ->
            val name = scene.words.weekdayShort(day)
            Txt(
                name,
                Modifier.weight(1f).padding(vertical = 4.dp),
                13,
                color = colors.second,
                align = TextAlign.Center,
                maxLines = 1,
            )
        }
    }
    val from = month.weekStart(scene.data.settings.firstDayOfWeek)
    val cells = from.daysUntil(month) + month.lengthOfMonth()
    for (week in 0 until (cells + WEEK - 1) / WEEK) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(2.dp)) {
            for (at in 0 until WEEK) {
                val day = from.plusDays(week * WEEK + at)
                if (day.month != month.month) {
                    Box(Modifier.weight(1f))
                } else {
                    DayCell(
                        day,
                        isOn(day),
                        first == null || day >= first,
                        dots?.invoke(day),
                        Modifier.weight(1f),
                    ) { onPick(day) }
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    day: LocalDate,
    on: Boolean,
    enabled: Boolean,
    dot: Boolean?,
    modifier: Modifier,
    onTap: () -> Unit,
) {
    val scene = scene
    val label = scene.words.onDay(day, scene.moment.today)
    val isToday = day == scene.moment.today
    val color =
        if (on) {
            colors.onAccent
        } else if (enabled) {
            colors.ink
        } else {
            colors.outline
        }
    val box =
        modifier
            .heightIn(
                min = 44.dp,
            ).clip(RoundedCornerShape(14.dp))
            .background(if (on) colors.accent else Color.Transparent)
    Column(
        (if (enabled) box.choice(on, Role.Checkbox, onTap) else box).semantics { contentDescription = label },
        Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        Alignment.CenterHorizontally,
    ) {
        Txt(day.day.toString(), Modifier.silent(), 16, if (on || isToday) W600 else W400, color)
        if (dot != null) {
            val tint =
                if (!dot) {
                    Color.Transparent
                } else if (on) {
                    colors.onAccent
                } else {
                    colors.accent
                }
            Box(Modifier.size(5.dp).clip(CircleShape).background(tint))
        }
    }
}
