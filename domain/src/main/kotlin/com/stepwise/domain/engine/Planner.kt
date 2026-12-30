package com.stepwise.domain.engine

import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Keys
import com.stepwise.domain.model.ListShow
import com.stepwise.domain.model.Mark
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Repeat
import com.stepwise.domain.model.Session
import com.stepwise.domain.model.TimeSlot
import kotlinx.datetime.LocalDate

enum class LineKind { DEED, CIRCLE_DAY, LIST, SESSION }

/** One row on a day: an occurrence of an item with its state and the steps that belong to that day. */
data class Line(
    val item: Item,
    val key: String,
    val kind: LineKind,
    val state: MarkState?,
    val steps: List<Line> = emptyList(),
    /** Done lines that came back once to be remembered; they never change a goal. */
    val review: List<Line> = emptyList(),
    /** "Зал" for the day "Грудь", the list for its line. */
    val owner: Item? = null,
    /** The day it was meant for: the date, the deadline, or the day it was moved to. */
    val planned: LocalDate? = null,
) {
    val id: String get() = Mark.idOf(item.id, key)
    val isDone: Boolean get() = state == MarkState.DONE
    val stepsDone: Int get() = steps.count { it.isDone }
    val time: TimeSlot? get() = item.schedule.time ?: owner?.takeIf { kind == LineKind.CIRCLE_DAY }?.schedule?.time

    fun find(id: String): Line? = if (this.id == id) this else (steps + review).firstNotNullOfOrNull { it.find(id) }
}

data class DayPlan(
    val day: LocalDate,
    /** One-off deeds from past days that still wait for an answer. */
    val overdue: List<Line>,
    val lines: List<Line>,
    /** Deeds whose deadline is near but not today. */
    val soon: List<Line>,
) {
    val counted: List<Line> get() = overdue + lines
    val done: Int get() = counted.count { it.isDone }

    fun find(id: String): Line? = (counted + soon).firstNotNullOfOrNull { it.find(id) }
}

/** Builds a day from the data. Today, the calendar, the widget and the reminders all ask here. */
class Planner(
    private val data: Data,
    val today: LocalDate,
) {
    fun plan(day: LocalDate): DayPlan {
        if (day < today) return DayPlan(day, emptyList(), order(day, past(day)), emptyList())
        val deeds = roots().flatMap { deedLines(it, day) }
        val lists =
            data.items.values
                .filter { it.isList && data.isActive(it) }
                .mapNotNull { listLine(it, day) }
        val shown = lists.flatMap { list -> list.steps.map { it.item.id } }.toSet()
        val lines = deeds.filter { it.item.id !in shown } + lists + sessions(day)
        val (late, rest) = lines.partition { day == today && isOverdue(it) }
        val (soon, now) = rest.partition { isSoon(it, day) }
        return DayPlan(day, late.sortedBy { it.planned }, order(day, now), soon.sortedBy { it.planned })
    }

    /** One occurrence with its steps, for any day: used by history and by the page of a deed. */
    fun line(
        item: Item,
        key: String,
        day: LocalDate,
    ): Line {
        val session = Keys.sessionId(key)?.let(data.sessions::get)
        val line =
            when {
                session != null && session.listId == item.id -> sessionLine(item, session)
                item.isList -> listLine(item, day) ?: Line(item, key, LineKind.LIST, stateOf(item, key))
                isCircleDay(item) -> circleLine(CircleDay(item, key, day), day)
                else -> deedLine(item, key, day, Keys.dateOf(key) ?: onceDay(item))
            }
        return if (day < today) line.copy(state = stateOf(item, key)) else line
    }

    /** The occurrence that a tap answers when the item is seen outside of a day, on a list or its page. */
    fun currentKey(item: Item): String {
        val repeat = item.schedule.repeat
        return when {
            isCircleDay(item) -> circleKey(item)
            repeat == null -> if (isDriven(item)) Keys.day(today) else Keys.ONCE
            item.schedule.due != null -> Keys.day(openDue(item) ?: today)
            else -> Keys.day(nextRepeat(item, today)?.key ?: today)
        }
    }

    /** The nearest day from [from] on which the item comes, or null when it has no day. */
    fun nextDay(
        item: Item,
        from: LocalDate,
    ): LocalDate? {
        val repeat = item.schedule.repeat
        return when {
            repeat is Repeat.Circle ->
                Circle(data, item, today).ahead(from.plusDays(MONTH)).firstOrNull { it.day >= from }?.day
            repeat != null -> nextRepeat(item, from)?.day
            isDriven(item) -> data.children(item.id).mapNotNull { nextDay(it, from) }.minOrNull()
            else -> onceDay(item)
        }
    }

    fun isCircleDay(item: Item): Boolean = data.parent(item)?.schedule?.repeat is Repeat.Circle

    /** Deeds that stand on their own: not steps, but lines of lists do count. */
    private fun roots(): List<Item> =
        data.items.values.filter { item ->
            !item.isList && (data.parent(item)?.isList ?: (item.parentId == null)) && data.isActive(item)
        }

    private fun deedLines(
        item: Item,
        day: LocalDate,
    ): List<Line> {
        val repeat = item.schedule.repeat
        return when {
            repeat is Repeat.Circle -> circleLines(item, day)
            repeat != null -> repeatDays(item, day).map { deedLine(item, Keys.day(it), day, it) }
            isDriven(item) -> drivenLine(item, Keys.day(day), day)
            onceDay(item) == null -> drivenLine(item, Keys.ONCE, day)
            else -> onceLine(item, day)
        }
    }

    // One-off deeds

    private fun onceDay(item: Item): LocalDate? =
        data.move(item.id, Keys.ONCE)?.toDay ?: item.schedule.date ?: item.schedule.due

    private fun onceLine(
        item: Item,
        day: LocalDate,
    ): List<Line> {
        val planned = onceDay(item) ?: return emptyList()
        val mark = data.mark(item.id, Keys.ONCE)
        val comes =
            when {
                mark?.state == MarkState.DONE -> mark.day == day
                day > today -> planned == day
                else -> firstShown(item, planned) <= day
            }
        return if (comes) listOf(deedLine(item, Keys.ONCE, day, planned)) else emptyList()
    }

    private fun firstShown(
        item: Item,
        planned: LocalDate,
    ): LocalDate {
        val isDeadline = item.schedule.due != null && data.move(item.id, Keys.ONCE) == null
        val before = item.schedule.showBefore
        return when {
            !isDeadline -> planned
            before == null -> LocalDate.fromEpochDays(0)
            else -> planned.plusDays(-before)
        }
    }

    // Repeating deeds

    private fun repeatDays(
        item: Item,
        day: LocalDate,
    ): List<LocalDate> {
        val own =
            if (item.schedule.due !=
                null
            ) {
                dueDays(item, day)
            } else {
                listOf(day).filter { Recurrence.occursOn(item, it) }
            }
        val here = own.filter { isOpen(item, it, day) }
        val moved =
            data.movesOf(item.id).filter { it.toDay == day }.mapNotNull { Keys.dateOf(it.key) }.filter {
                data.mark(item.id, Keys.day(it))?.day.let { marked -> marked == null || marked == day }
            }
        val marked = data.marksOf(item.id).filter { it.day == day }.mapNotNull { Keys.dateOf(it.key) }
        return (here + moved + marked).distinct()
    }

    /** Planned for [planned] and neither moved away nor answered on another day. */
    private fun isOpen(
        item: Item,
        planned: LocalDate,
        day: LocalDate,
    ): Boolean {
        val key = Keys.day(planned)
        val mark = data.mark(item.id, key)
        val away = data.move(item.id, key)?.let { it.toDay != day } ?: false
        val waits = mark?.state == MarkState.PARTIAL && item.schedule.due != null
        return if (mark != null && !waits) mark.day == day else !away
    }

    private fun dueDays(
        item: Item,
        day: LocalDate,
    ): List<LocalDate> {
        if (day > today) return listOf(day).filter { Recurrence.occursOn(item, it) }
        val before = item.schedule.showBefore
        return listOfNotNull(openDue(item)?.takeIf { before == null || it.plusDays(-before) <= today })
    }

    /** A repeating deadline stays until it is answered; only then the next one takes its place. */
    private fun openDue(item: Item): LocalDate? {
        val latest = Recurrence.previous(item, today)
        val isOpen = latest != null && data.mark(item.id, Keys.day(latest))?.state != MarkState.DONE
        return if (isOpen) latest else Recurrence.next(item, today.plusDays(1))
    }

    private data class Planned(
        val key: LocalDate,
        val day: LocalDate,
    )

    private fun nextRepeat(
        item: Item,
        from: LocalDate,
    ): Planned? {
        val moved =
            data
                .movesOf(item.id)
                .filter { it.toDay >= from && data.mark(item.id, it.key)?.state != MarkState.DONE }
                .mapNotNull { move -> Keys.dateOf(move.key)?.let { Planned(it, move.toDay) } }
        val own =
            generateSequence(Recurrence.next(item, from)) { Recurrence.next(item, it.plusDays(1)) }
                .take(MONTH)
                .firstOrNull { data.move(item.id, Keys.day(it)) == null }
        return (moved + listOfNotNull(own?.let { Planned(it, it) })).minByOrNull { it.day }
    }

    // Deeds that come because one of their steps does: "Зал" with an exercise every two days

    private fun isDriven(item: Item): Boolean =
        !item.isList && item.schedule.isEmpty && data.children(item.id).any { it.schedule.repeat != null }

    private fun drivenLine(
        item: Item,
        key: String,
        day: LocalDate,
    ): List<Line> {
        val comes =
            data.children(item.id).any { step ->
                !step.schedule.isEmpty && step.pausedOn == null && stepLines(step, key, day).isNotEmpty()
            }
        return if (comes) listOf(deedLine(item, key, day, day)) else emptyList()
    }

    // The circle

    private fun circleLines(
        item: Item,
        day: LocalDate,
    ): List<Line> {
        val steps = data.children(item.id).ifEmpty { listOf(item) }
        val marked =
            steps.flatMap { step ->
                data.marksOf(step.id).filter { it.day == day }.map { CircleDay(step, it.key, day) }
            }
        val planned = Circle(data, item, today).on(day)
        return (marked + planned).distinctBy { it.step.id to it.key }.map { circleLine(it, day) }
    }

    private fun circleLine(
        at: CircleDay,
        day: LocalDate,
    ): Line = deedLine(at.step, at.key, day, day).copy(kind = LineKind.CIRCLE_DAY, owner = data.parent(at.step))

    private fun circleKey(item: Item): String {
        val owner = data.parent(item) ?: return Keys.day(today)
        val now = circleLines(owner, today).firstOrNull { it.item.id == item.id }
        return now?.key
            ?: Circle(data, owner, today).ahead(today.plusDays(MONTH)).firstOrNull { it.step.id == item.id }?.key
            ?: Keys.day(today)
    }

    // Steps

    private fun deedLine(
        item: Item,
        key: String,
        day: LocalDate,
        planned: LocalDate? = null,
    ): Line {
        val attached = item.attachedListId?.let(data.items::get)?.takeIf { it.isLive }
        val lines = attached?.let { list -> openLines(list, day).map { it.copy(owner = list) } }.orEmpty()
        val steps = stepsOf(item, key, day) + lines
        return Line(
            item = item,
            key = key,
            kind = LineKind.DEED,
            state = if (steps.isEmpty()) stateOf(item, key) else sumOf(steps, item, key),
            steps = steps,
            owner = data.parent(item)?.takeIf { it.isList },
            planned = planned,
        )
    }

    private fun stepsOf(
        item: Item,
        key: String,
        day: LocalDate,
    ): List<Line> {
        val moved = data.move(item.id, key)
        return data
            .children(item.id)
            .filter { it.pausedOn == null && (it.createdOn <= day || day >= today) }
            .flatMap { step -> stepLines(step, key, day) }
            .filter { step ->
                // What was done before the rest was moved stays in the history of its own day.
                moved == null || data.mark(step.item.id, step.key)?.day.let { it == null || it == day }
            }
    }

    private fun stepLines(
        step: Item,
        key: String,
        day: LocalDate,
    ): List<Line> {
        val schedule = step.schedule
        return when {
            schedule.repeat != null -> repeatDays(step, day).map { deedLine(step, Keys.day(it), day, it) }
            onceDay(step) != null -> onceLine(step, day)
            else -> listOf(deedLine(step, key, day))
        }
    }

    private fun stateOf(
        item: Item,
        key: String,
    ): MarkState? = data.mark(item.id, key)?.state

    /** All steps done make the whole done; some steps, or time spent on the whole, make it partly done. */
    private fun sumOf(
        steps: List<Line>,
        item: Item,
        key: String,
    ): MarkState? =
        when {
            steps.all { it.isDone } -> MarkState.DONE
            steps.any { it.state != null } -> MarkState.PARTIAL
            data.entriesOfUnit(item.id, key).isNotEmpty() -> MarkState.PARTIAL
            else -> null
        }

    // Lists

    private fun listLine(
        list: Item,
        day: LocalDate,
    ): Line? =
        when (val show = list.show) {
            ListShow.Hidden, ListShow.Anytime -> null
            ListShow.All -> if (day == today) wholeList(list) else null
            is ListShow.Parts -> if (day == today) portion(list, show) else null
        }

    private fun wholeList(list: Item): Line? {
        val lines =
            openLines(
                list,
                today,
            ).filter { it.item.schedule.repeat == null || nextDay(it.item, today) == today }
        return lines.ifEmpty { null }?.let { listOfLines(list, it) }
    }

    /** Lines still to do, and those answered on [day]. */
    private fun openLines(
        list: Item,
        day: LocalDate,
    ): List<Line> =
        data.children(list.id).filter { it.pausedOn == null }.map { deedLine(it, currentKey(it), day) }.filter {
            !it.isDone || data.mark(it.item.id, it.key)?.day == day
        }

    /** The next lines in order: undone ones come back tomorrow, a skipped day does not pile up. */
    private fun portion(
        list: Item,
        show: ListShow.Parts,
    ): Line? {
        val marks = data.children(list.id).associateWith { data.mark(it.id, Keys.ONCE) }
        val waiting =
            if (today.dayOfWeek in
                show.days
            ) {
                marks.filterValues(::isWaiting).keys.take(show.count)
            } else {
                emptyList()
            }
        val back = show.relearnAfter?.let { after -> marks.filterValues { comesBack(it, after) }.keys }.orEmpty()
        if (waiting.isEmpty() && back.isEmpty()) return null
        val lines = waiting.map { plainLine(it, Keys.ONCE).copy(state = wordState(marks[it]), owner = list) }
        val review = back.map { Line(it, Keys.ONCE, LineKind.DEED, reviewState(marks[it]), owner = list) }
        return listOfLines(list, lines).copy(review = review)
    }

    /** A line of a list whose own dates do not matter: a word of the day, an exercise of a session. */
    private fun plainLine(
        item: Item,
        key: String,
    ): Line {
        val steps = data.children(item.id).map { plainLine(it, key) }
        val state = if (steps.isEmpty()) stateOf(item, key) else sumOf(steps, item, key)
        return Line(item, key, LineKind.DEED, state, steps)
    }

    /** A forgotten line returns to the queue from the next day. */
    private fun isWaiting(mark: Mark?): Boolean =
        when {
            mark == null || mark.state == MarkState.PARTIAL -> true
            mark.review == Review.FORGOTTEN -> mark.reviewedOn != today
            else -> mark.learned() == today
        }

    private fun wordState(mark: Mark?): MarkState? =
        when {
            mark == null || mark.review == Review.FORGOTTEN -> null
            mark.state == MarkState.DONE || mark.day == today -> mark.state
            else -> null
        }

    private fun comesBack(
        mark: Mark?,
        after: Int,
    ): Boolean =
        mark != null &&
            mark.state == MarkState.DONE &&
            (mark.reviewedOn == today || mark.review == null && mark.learned().plusDays(after) <= today)

    private fun reviewState(mark: Mark?): MarkState? = MarkState.DONE.takeIf { mark?.review == Review.REMEMBERED }

    private fun listOfLines(
        list: Item,
        lines: List<Line>,
    ): Line {
        val state =
            when {
                lines.isNotEmpty() && lines.all { it.isDone } -> MarkState.DONE
                lines.any { it.state != null } -> MarkState.PARTIAL
                else -> null
            }
        return Line(list, Keys.day(today), LineKind.LIST, state, lines, planned = today)
    }

    // "Whenever I want"

    /** The session started today and not finished yet. */
    fun openSession(list: Item): Session? =
        data.sessions.values.firstOrNull { it.listId == list.id && it.day == today && !sessionLine(list, it).isDone }

    private fun sessions(day: LocalDate): List<Line> =
        data.sessions.values.filter { it.day == day }.mapNotNull { session ->
            data.items[session.listId]?.takeIf { data.isActive(it) }?.let { sessionLine(it, session) }
        }

    private fun sessionLine(
        list: Item,
        session: Session,
    ): Line {
        val steps = data.children(list.id).map { plainLine(it, session.key).copy(owner = list) }
        val state = if (steps.isEmpty()) null else sumOf(steps, list, session.key)
        return Line(list, session.key, LineKind.SESSION, state, steps, planned = session.day)
    }

    // The past shows only what was done

    private fun past(day: LocalDate): List<Line> =
        data.marks.values.filter { it.day == day && it.unit }.mapNotNull { mark ->
            data.items[mark.itemId]?.let { line(it, mark.key, day).copy(planned = day) }
        }

    // Order

    private fun isOverdue(line: Line): Boolean {
        val planned = line.planned ?: return false
        val oneOff = line.key == Keys.ONCE || line.item.schedule.due != null
        return line.kind == LineKind.DEED && oneOff && planned < today && !line.isDone
    }

    private fun isSoon(
        line: Line,
        day: LocalDate,
    ): Boolean = line.item.schedule.due != null && (line.planned ?: day) > day && line.state == null

    /** By time first, then in the order the deeds were added; the person's own order wins for its day. */
    private fun order(
        day: LocalDate,
        lines: List<Line>,
    ): List<Line> {
        val natural =
            lines.sortedWith(
                compareBy(nullsLast<kotlinx.datetime.LocalTime>()) { line: Line -> line.time?.start },
            )
        val own = data.orders[day.toString()]?.ids ?: return natural
        val place = own.withIndex().associate { it.value to it.index }
        return natural
            .withIndex()
            .sortedBy { (at, line) ->
                place[line.id]?.toDouble() ?: (own.size + at.toDouble())
            }.map { it.value }
    }

    private companion object {
        const val MONTH = 31
    }
}

private typealias Review = com.stepwise.domain.model.Review

private fun Mark.learned(): LocalDate = learnedOn ?: day
