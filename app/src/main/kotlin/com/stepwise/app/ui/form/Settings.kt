package com.stepwise.app.ui.form

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.stepwise.app.R
import com.stepwise.app.design.Button
import com.stepwise.app.design.ButtonKind
import com.stepwise.app.design.Chips
import com.stepwise.app.design.Icon
import com.stepwise.app.design.Note
import com.stepwise.app.design.Option
import com.stepwise.app.design.Segments
import com.stepwise.app.design.Toggle
import com.stepwise.app.design.Txt
import com.stepwise.app.design.W500
import com.stepwise.app.design.colors
import com.stepwise.app.text.FormWords
import com.stepwise.app.ui.parts.How
import com.stepwise.app.ui.parts.MonthPicker
import com.stepwise.app.ui.parts.NumberBox
import com.stepwise.app.ui.parts.TimeBox
import com.stepwise.app.ui.parts.TurnedOff
import com.stepwise.app.ui.scene
import com.stepwise.domain.engine.Progress
import com.stepwise.domain.engine.plusDays
import com.stepwise.domain.engine.plusMonths
import com.stepwise.domain.model.Area
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Metric
import com.stepwise.domain.model.Remind
import com.stepwise.domain.model.Repeat
import com.stepwise.domain.model.Schedule
import com.stepwise.domain.model.TimeSlot
import com.stepwise.domain.model.TimerSpec
import com.stepwise.domain.model.Until
import kotlinx.datetime.LocalTime
import kotlinx.datetime.toLocalDateTime

/** The inside of every setting row. Each one gets the deed and gives back the changed one. */
typealias Edit = (Item) -> Unit

@Composable
fun Caption(text: String) = Txt(text, Modifier.padding(top = 14.dp, bottom = 8.dp), 14, W500, colors.second)

@Composable
fun Under(text: String) = Note(text, Modifier.padding(top = 12.dp))

private fun Item.with(change: Schedule.() -> Schedule): Item = copy(schedule = schedule.change())

@Composable
fun WhenPanel(
    item: Item,
    onEdit: Edit,
) = Column {
    val scene = scene
    val today = scene.moment.today
    val schedule = item.schedule
    val kind =
        if (schedule.due != null) {
            1
        } else if (schedule.date != null) {
            0
        } else {
            2
        }
    val names = listOf(R.string.when_day, R.string.when_due, R.string.when_none).map { scene.text(it) }
    Segments(names, kind) { picked ->
        onEdit(
            item.with {
                when (picked) {
                    0 -> copy(date = date ?: today, due = null)
                    1 -> copy(date = null, due = due ?: today.plusDays(7))
                    else -> copy(date = null, due = null)
                }
            },
        )
    }
    when (kind) {
        0 -> {
            MonthPicker(schedule.date ?: today, { it == schedule.date }) { onEdit(item.with { copy(date = it) }) }
            Under(scene.text(R.string.when_day_note))
        }
        1 -> {
            MonthPicker(schedule.due ?: today, { it == schedule.due }) { onEdit(item.with { copy(due = it) }) }
            Caption(scene.text(R.string.show_in_today))
            ShowBefore(schedule.showBefore) { onEdit(item.with { copy(showBefore = it) }) }
        }
        else -> Under(scene.text(R.string.when_none_note))
    }
}

@Composable
fun ShowBefore(
    value: Int?,
    onPick: (Int?) -> Unit,
) = Chips(scene.words.array(R.array.show_before).toList(), {
    FormWords.SHOW_BEFORE[it] == value
}) { onPick(FormWords.SHOW_BEFORE[it]) }

@Composable
fun TimePanel(
    item: Item,
    onEdit: Edit,
) = Column {
    val scene = scene
    val time = item.schedule.time
    val edit = { slot: TimeSlot? ->
        onEdit(
            item.with {
                copy(
                    time = slot,
                    remind =
                        remind.takeIf {
                            slot != null ||
                                it is Remind.At
                        },
                )
            },
        )
    }
    val kind =
        if (time == null) {
            0
        } else if (time.end == null) {
            1
        } else {
            2
        }
    val start =
        time?.start ?: nextHour(
            scene.moment.now
                .toLocalDateTime(scene.moment.zone)
                .time,
        )
    Segments(scene.words.array(R.array.time_kinds).toList(), kind) { picked ->
        edit(
            when (picked) {
                0 -> null
                1 -> TimeSlot(start)
                else -> TimeSlot(start, time?.end ?: hourAfter(start), ask = scene.data.settings.ask)
            },
        )
    }
    if (time != null) {
        Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(10.dp)) {
            TimeBox(scene.text(R.string.time_start), time.start, Modifier.weight(1f)) { edit(time.copy(start = it)) }
            time.end?.let { end ->
                TimeBox(scene.text(R.string.time_end), end, Modifier.weight(1f)) { edit(time.copy(end = it)) }
            }
        }
    }
    if (time?.end != null) {
        Toggle(scene.text(R.string.auto_mark), time.autoMark, scene.text(R.string.auto_mark_note)) {
            edit(time.copy(autoMark = it))
        }
        if (!time.autoMark) {
            Toggle(scene.text(R.string.ask_done), time.ask, scene.text(R.string.ask_done_note), line = true) {
                edit(time.copy(ask = it))
            }
        }
    }
    How(R.array.info_time)
}

private const val HOURS = 24

private fun nextHour(now: LocalTime) = LocalTime((now.hour + 1) % HOURS, 0)

private fun hourAfter(start: LocalTime) = LocalTime((start.hour + 1) % HOURS, start.minute)

@Composable
fun RepeatPanel(
    item: Item,
    steps: List<Item>,
    canCircle: Boolean,
    onEdit: Edit,
) = Column {
    val scene = scene
    val repeat = item.schedule.repeat
    val edit = { next: Repeat? ->
        onEdit(
            item.with {
                copy(
                    repeat = next,
                    until =
                        if (next ==
                            null
                        ) {
                            Until.Always
                        } else {
                            until
                        },
                )
            },
        )
    }
    val isEvery = repeat is Repeat.EveryDays && repeat.days > 1
    Option(scene.text(R.string.repeat_none), repeat == null, first = true, onTap = { edit(null) })
    Option(scene.text(R.string.repeat_opt_daily), repeat is Repeat.EveryDays && !isEvery, onTap = {
        edit(Repeat.EveryDays(1))
    })
    Option(scene.text(R.string.repeat_opt_every), isEvery, onTap = { edit(Repeat.EveryDays(2)) }) {
        EveryPicker((repeat as? Repeat.EveryDays)?.days ?: 2) { edit(Repeat.EveryDays(it)) }
    }
    val days = (repeat as? Repeat.Weekdays)?.days.orEmpty()
    val order = scene.words.inOrder()
    val start = item.schedule.date ?: item.schedule.due ?: scene.moment.today
    Option(scene.text(R.string.repeat_opt_weekdays), repeat is Repeat.Weekdays, onTap = {
        edit(Repeat.Weekdays(setOf(start.dayOfWeek)))
    }) {
        Chips(order.map { scene.words.weekdayShort(it) }, { order[it] in days }, fill = true) { at ->
            val next = if (order[at] in days) days - order[at] else days + order[at]
            if (next.isNotEmpty()) edit(Repeat.Weekdays(next))
        }
    }
    Option(scene.text(R.string.repeat_opt_dates), repeat is Repeat.Dates, onTap = {
        edit(Repeat.Dates(setOf(start), monthly = true))
    }) {
        (repeat as? Repeat.Dates)?.let { DatesPicker(it, start, edit) }
    }
    if (canCircle) {
        val note = scene.text(R.string.repeat_circle_note)
        Option(scene.text(R.string.repeat_opt_circle), repeat is Repeat.Circle, note = note, onTap = {
            edit(Repeat.Circle(2))
        }) {
            CirclePicker((repeat as? Repeat.Circle)?.restDays ?: 2, steps) { edit(Repeat.Circle(it)) }
        }
    }
    if (repeat != null) UntilPicker(item.schedule.until, start) { onEdit(item.with { copy(until = it) }) }
    How(R.array.info_repeat)
}

private const val USUAL_EVERY = 5
private const val MAX_EVERY = 365.0

@Composable
private fun EveryPicker(
    days: Int,
    onPick: (Int) -> Unit,
) = Column {
    var isOther by rememberSaveable { mutableStateOf(days > USUAL_EVERY) }
    val usual = (2..USUAL_EVERY).toList()
    val names = usual.map { scene.words.count(R.plurals.days, it) } + scene.text(R.string.other)
    Chips(names, { if (it == usual.size) isOther else !isOther && usual[it] == days }) { at ->
        isOther = at == usual.size
        onPick(usual.getOrNull(at) ?: maxOf(days, USUAL_EVERY + 2))
    }
    if (isOther) {
        NumberBox(
            scene.text(R.string.every_label),
            days.toDouble(),
            Modifier.fillMaxWidth().padding(top = 12.dp),
            isWhole = true,
        ) { typed ->
            typed?.takeIf { it in 1.0..MAX_EVERY }?.let { onPick(it.toInt()) }
        }
    }
}

@Composable
private fun DatesPicker(
    repeat: Repeat.Dates,
    start: kotlinx.datetime.LocalDate,
    onEdit: (Repeat) -> Unit,
) = Column {
    Note(scene.text(R.string.dates_hint))
    val isOn = { day: kotlinx.datetime.LocalDate ->
        if (repeat.monthly) repeat.dates.any { it.day == day.day } else day in repeat.dates
    }
    MonthPicker(repeat.dates.minOrNull() ?: start, isOn) { day ->
        val same = repeat.dates.filter { if (repeat.monthly) it.day == day.day else it == day }.toSet()
        val next = if (same.isEmpty()) repeat.dates + day else repeat.dates - same
        if (next.isNotEmpty()) onEdit(repeat.copy(dates = next))
    }
    Toggle(scene.text(R.string.monthly), repeat.monthly, line = true) { onEdit(repeat.copy(monthly = it)) }
    Note(FormWords(scene.words, scene.moment.today).datesNote(repeat))
}

private const val USUAL_REST = 3
private const val MAX_REST = 60.0

@Composable
private fun CirclePicker(
    rest: Int,
    steps: List<Item>,
    onPick: (Int) -> Unit,
) = Column {
    var isOther by rememberSaveable { mutableStateOf(rest > USUAL_REST) }
    if (steps.isNotEmpty()) Txt(steps.joinToString(", ") { it.title }, size = 15, weight = W500)
    Caption(scene.text(if (steps.isEmpty()) R.string.rest_between else R.string.rest_after))
    val names = (0..USUAL_REST).map { it.toString() } + scene.text(R.string.other)
    Chips(names, { if (it > USUAL_REST) isOther else !isOther && it == rest }) { at ->
        isOther = at > USUAL_REST
        onPick(if (isOther) maxOf(rest, USUAL_REST + 1) else at)
    }
    if (isOther) {
        NumberBox(
            scene.text(R.string.rest_label),
            rest.toDouble(),
            Modifier.fillMaxWidth().padding(top = 12.dp),
            isWhole = true,
        ) { typed ->
            typed?.takeIf { it in 0.0..MAX_REST }?.let { onPick(it.toInt()) }
        }
    }
}

private const val USUAL_TIMES = 10
private const val MAX_TIMES = 9999.0

@Composable
private fun UntilPicker(
    until: Until,
    start: kotlinx.datetime.LocalDate,
    onEdit: (Until) -> Unit,
) = Column {
    Caption(scene.text(R.string.until))
    val kind =
        if (until is Until.Date) {
            1
        } else if (until is Until.Times) {
            2
        } else {
            0
        }
    Chips(scene.words.array(R.array.until_kinds).toList(), { it == kind }) { at ->
        onEdit(
            if (at ==
                0
            ) {
                Until.Always
            } else if (at == 1) {
                Until.Date(start.plusMonths(3))
            } else {
                Until.Times(USUAL_TIMES)
            },
        )
    }
    if (until is Until.Date) MonthPicker(until.last, { it == until.last }, first = start) { onEdit(Until.Date(it)) }
    if (until is Until.Times) {
        val label = scene.text(R.string.until_times)
        NumberBox(
            label,
            until.count.toDouble(),
            Modifier.fillMaxWidth().padding(top = 12.dp),
            isWhole = true,
        ) { typed ->
            typed?.takeIf { it in 1.0..MAX_TIMES }?.let { onEdit(Until.Times(it.toInt())) }
        }
    }
}

private const val MINUTE = 60
private const val PLANK = 40
private const val MAX_MINUTES = 24 * 60

@Composable
fun TimerPanel(
    item: Item,
    onEdit: Edit,
) = Column {
    val scene = scene
    val timer = item.timer
    val down = timer as? TimerSpec.Down
    Option(scene.text(R.string.timer_none), timer == null, first = true, onTap = { onEdit(item.copy(timer = null)) })
    Option(
        scene.text(R.string.timer_down),
        down != null,
        note = scene.text(R.string.timer_down_note),
        onTap = { if (down == null) onEdit(item.copy(timer = TimerSpec.Down(PLANK))) },
    ) {
        val seconds = down?.seconds ?: PLANK
        val put = { minutes: Int, rest: Int ->
            val total = minutes.coerceIn(0, MAX_MINUTES) * MINUTE + rest.coerceIn(0, MINUTE - 1)
            if (total > 0) onEdit(item.copy(timer = TimerSpec.Down(total, down?.markAtEnd ?: true)))
        }
        Column {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                NumberBox(
                    scene.text(R.string.minutes),
                    (seconds / MINUTE).toDouble(),
                    Modifier.weight(1f),
                    isWhole = true,
                ) {
                    put(it?.toInt() ?: 0, seconds % MINUTE)
                }
                NumberBox(
                    scene.text(R.string.seconds),
                    (seconds % MINUTE).toDouble(),
                    Modifier.weight(1f),
                    isWhole = true,
                ) {
                    put(seconds / MINUTE, it?.toInt() ?: 0)
                }
            }
            Toggle(scene.text(R.string.mark_at_end), down?.markAtEnd ?: true) {
                onEdit(item.copy(timer = TimerSpec.Down(seconds, it)))
            }
        }
    }
    val upNote = scene.text(R.string.timer_up_note)
    Option(scene.text(R.string.timer_up), timer == TimerSpec.Up, note = upNote, onTap = {
        onEdit(item.copy(timer = TimerSpec.Up))
    })
    Under(scene.text(R.string.timer_note))
    How(R.array.info_timer)
}

/** A goal is picked by hand; the note under it says what one mark will add. */
@Composable
fun GoalPanel(
    goalId: String?,
    amount: Double?,
    onNew: (() -> Unit)?,
    onEdit: (goalId: String?, amount: Double?) -> Unit,
) = Column {
    val scene = scene
    val words = FormWords(scene.words, scene.moment.today)
    val progress = Progress(scene.data)
    onNew?.let { create ->
        Button(
            scene.text(R.string.goal_new),
            Modifier.fillMaxWidth().padding(bottom = 8.dp),
            ButtonKind.SOFT,
            Icon.Plus,
            48.dp,
        ) {
            create()
        }
    }
    Option(scene.text(R.string.goal_none), goalId == null, first = true, onTap = { onEdit(null, null) })
    val goals =
        scene.data.goals.values
            .filter {
                (it.accepts && progress.of(it).reachedOn == null) || it.id == goalId
            }.sortedBy { it.position }
    goals.forEach { goal ->
        val isOn = goal.id == goalId
        val isNumber = goal.metric == Metric.AMOUNT || goal.metric == Metric.MONEY
        val unit = if (goal.metric == Metric.MONEY) scene.data.settings.currency else goal.unit
        val pick = { if (!isOn) onEdit(goal.id, null) }
        if (isNumber) {
            Option(goal.title, isOn, note = words.goalNote(goal), onTap = pick) {
                Column {
                    val label = if (unit.isBlank()) R.string.usual_plain else R.string.usual_amount
                    NumberBox(
                        scene.text(label, unit),
                        amount,
                        Modifier.fillMaxWidth(),
                        isSigned =
                            goal.metric == Metric.MONEY,
                        hint = "＋",
                    ) {
                        onEdit(goal.id, it)
                    }
                    Under(scene.text(R.string.usual_note))
                }
            }
        } else {
            Option(goal.title, isOn, note = words.goalNote(goal), onTap = pick)
        }
    }
    How(R.array.info_link)
}

@Composable
fun AreaPanel(
    goalId: String?,
    area: Area?,
    onEdit: (Area?) -> Unit,
) = Column {
    val scene = scene
    if (goalId != null && scene.data.goals[goalId]?.area != null) {
        Txt(scene.text(R.string.area_from_goal), weight = W500)
        Under(scene.text(R.string.area_from_goal_note))
    } else {
        Option(scene.text(R.string.area_none), area == null, first = true, onTap = { onEdit(null) })
        Area.entries.forEach { Option(scene.words.area(it), area == it, onTap = { onEdit(it) }) }
        Under(scene.text(R.string.area_note))
    }
}

@Composable
fun ListPanel(
    listId: String?,
    attachedId: String?,
    onPick: (String?) -> Unit,
) = Column {
    val scene = scene
    Option(scene.text(R.string.list_none), listId == null, first = true, onTap = { onPick(null) })
    scene.data.children(null).filter { it.isList && it.id != attachedId }.forEach { list ->
        val count = scene.data.children(list.id).size
        Option(
            list.title,
            list.id == listId,
            note = scene.words.count(R.plurals.deeds, count),
            onTap = { onPick(list.id) },
        )
    }
    How(R.array.info_lists)
}

@Composable
fun AttachPanel(
    listId: String?,
    holderId: String?,
    onPick: (String?) -> Unit,
) = Column {
    val scene = scene
    Option(scene.text(R.string.attach_none), listId == null, first = true, onTap = { onPick(null) })
    scene.data.children(null).filter { it.isList && it.id != holderId }.forEach { list ->
        val lines = scene.data.children(list.id)
        val inside =
            if (lines.size in
                1..3
            ) {
                lines.joinToString(", ") { it.title }
            } else {
                scene.words.count(R.plurals.deeds, lines.size)
            }
        Option(list.title, list.id == listId, note = inside, onTap = { onPick(list.id) })
    }
    Under(scene.text(R.string.attach_note))
}

@Composable
fun RemindPanel(
    item: Item,
    onEdit: Edit,
) = Column {
    val scene = scene
    val remind = item.schedule.remind
    val edit = { next: Remind? -> onEdit(item.with { copy(remind = next) }) }
    Option(scene.text(R.string.remind_none), remind == null, first = true, onTap = { edit(null) })
    if (item.schedule.time != null) {
        val before =
            listOf(
                0 to R.string.remind_start,
                FormWords.HALF_HOUR to R.string.remind_30,
                FormWords.HOUR to R.string.remind_60,
            )
        before.forEach { (minutes, name) ->
            Option(scene.text(name), remind == Remind.Before(minutes), onTap = { edit(Remind.Before(minutes)) })
        }
    }
    Option(scene.text(R.string.remind_other), remind is Remind.At, onTap = {
        if (remind !is Remind.At) edit(Remind.At(MORNING))
    }) {
        TimeBox(scene.text(R.string.remind_at), (remind as? Remind.At)?.time ?: MORNING, Modifier.fillMaxWidth()) {
            edit(Remind.At(it))
        }
    }
    Under(scene.text(R.string.remind_note))
    if (remind != null) TurnedOff(Modifier.padding(top = 12.dp))
}

private val MORNING = LocalTime(9, 0)
