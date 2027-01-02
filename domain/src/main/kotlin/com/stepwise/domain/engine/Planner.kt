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
import com.stepwise.domain.model.TimeSource
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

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
    /** The planned time was made longer or shorter this once. */
    val end: LocalTime? = null,
    /** See [Mark.byTimer]. */
    val byTimer: Boolean = false,
) {
    val id: String get() = Mark.idOf(item.id, key)
    val isDone: Boolean get() = state == MarkState.DONE
    val stepsDone: Int get() = steps.count { it.isDone }
    val time: TimeSlot? get() {
        val usual = item.schedule.time ?: owner?.takeIf { kind == LineKind.CIRCLE_DAY }?.schedule?.time
        return if (end == null) usual else usual?.copy(end = end)
    }

    fun withSteps(): List<Line> = listOf(this) + steps.flatMap { it.withSteps() }

    fun find(id: String): Line? = if (this.id == id) this else (steps + review).firstNotNullOfOrNull { it.find(id) }

    fun findItem(itemId: String): Line? =
        if (item.id == itemId) this else steps.firstNotNullOfOrNull { it.findItem(itemId) }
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
    private val queue = Queue(today)
    private val missed = Missed(data)

    fun plan(day: LocalDate): DayPlan {
        if (day < today) return DayPlan(day, emptyList(), order(day, past(day)), emptyList())
        val deeds = roots().flatMap { deedLines(it, day) }
        val lists =
            data.items.values
                .filter { it.isList && data.isActive(it) }
                .mapNotNull { listLine(it, day) }
        val shown = lists.flatMap { list -> list.steps.map { it.item.id } }.toSet()
        val lines = deeds.filter { it.item.id !in shown } + lists + sessions(day)
        val (late, rest) = lines.partition { day == today && it.isOverdue(today) }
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
                item.isList && day < today -> return pastList(item, day)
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

    /**
     * The whole row in which the item is answered now: the deed that holds a step, today's part of a list, or an
     * open session. When the item is not in any of them, it answers for itself.
     */
    fun rootOf(item: Item): Line {
        val chain = (sequenceOf(item) + data.ancestors(item)).takeWhile { !it.isList }.toList()
        val top = chain.firstOrNull(::isCircleDay) ?: chain.lastOrNull() ?: item
        val list = data.parent(top)?.takeIf { it.isList && data.isActive(it) }
        val session = list?.let(::openSession)?.let { sessionLine(list, it) }
        val portion = list?.let { listLine(it, today) }
        val whole = if (top.id == item.id) null else line(top, currentKey(top), today)
        return listOfNotNull(session, portion, whole).firstOrNull { it.findItem(item.id) != null }
            ?: line(item, currentKey(item), today)
    }

    /** False once the schedule was changed so that the occurrence [key] can no longer come. */
    fun isKeyOf(
        item: Item,
        key: String,
    ): Boolean =
        when {
            Keys.sessionId(key) != null || item.isList || isCircleDay(item) -> true
            else -> (key == Keys.ONCE) == (currentKey(item) == Keys.ONCE)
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
            repeat != null ->
                repeatDays(item, day).map {
                    deedLine(item, Keys.day(it), day, data.move(item.id, Keys.day(it))?.toDay ?: it)
                }
            isDriven(item) -> drivenLine(item, Keys.day(day), day)
            onceDay(item) == null -> undatedLine(item, day)
            else -> onceLine(item, day)
        }
    }

    // One-off deeds

    /** A deed without a day shows up on the day it was marked, so the mark can be seen and taken back. */
    private fun undatedLine(
        item: Item,
        day: LocalDate,
    ): List<Line> {
        val isMarkedNow = data.mark(item.id, Keys.ONCE)?.day == day
        return if (isMarkedNow) listOf(deedLine(item, Keys.ONCE, day, day)) else drivenLine(item, Keys.ONCE, day)
    }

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
            data
                .movesOf(item.id)
                .filter {
                    it.toDay == day || isMissed(item, it.toDay, day)
                }.mapNotNull { Keys.dateOf(it.key) }
                .filter {
                    val mark = data.mark(item.id, Keys.day(it))
                    mark == null || mark.day == day || mark.state == MarkState.PARTIAL && item.schedule.due != null
                }
        val marked = data.marksOf(item.id).filter { it.day == day }.mapNotNull { Keys.dateOf(it.key) }
        return (here + moved + marked).distinct()
    }

    /** A deadline that was moved and still not answered waits, like any other deadline. */
    private fun isMissed(
        item: Item,
        toDay: LocalDate,
        day: LocalDate,
    ): Boolean = item.schedule.due != null && day == today && toDay < day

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
        canAttach: Boolean = true,
    ): Line {
        // The lines of an attached list do not open lists of their own: two lists could hold each other.
        val attached =
            item.attachedListId
                ?.takeIf { canAttach }
                ?.let(data.items::get)
                ?.takeIf { it.isLive }
        val lines =
            attached
                ?.let { list ->
                    openLines(list, day, canAttach = false).map { it.copy(owner = list) }
                }.orEmpty()
        val steps = stepsOf(item, key, day) + lines
        return Line(
            item = item,
            key = key,
            kind = LineKind.DEED,
            state = if (steps.isEmpty()) stateOf(item, key) else sumOf(steps, item, key),
            steps = steps,
            owner = data.parent(item)?.takeIf { it.isList },
            planned = planned,
            end = data.move(item.id, key)?.end,
            byTimer = data.mark(item.id, key)?.byTimer == true,
        )
    }

    private fun stepsOf(
        item: Item,
        key: String,
        day: LocalDate,
    ): List<Line> {
        val moved = data.move(item.id, key)
        val steps = data.children(item.id).filter { it.pausedOn == null && (it.createdOn <= day || day >= today) }
        val gone = data.deletedChildren(item.id).filter { day < today && data.mark(it.id, key) != null }
        return (steps + gone)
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
            schedule.repeat != null ->
                repeatDays(
                    step,
                    day,
                ).map { deedLine(step, Keys.day(it), day, it, canAttach = false) }
            onceDay(step) != null -> onceLine(step, day)
            else -> listOf(deedLine(step, key, day, canAttach = false))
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
            data.entriesOf(item.id, key).any { it.source != TimeSource.SLOT } -> MarkState.PARTIAL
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
        canAttach: Boolean = true,
    ): List<Line> =
        data
            .children(list.id)
            .filter { it.pausedOn == null }
            .flatMap {
                val isCircle = it.schedule.repeat is Repeat.Circle
                if (isCircle) circleLines(it, day) else listOf(deedLine(it, currentKey(it), day, canAttach = canAttach))
            }.filter { !it.isDone || data.mark(it.item.id, it.key)?.day == day }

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
                marks.filterValues(queue::isWaiting).keys.take(show.count)
            } else {
                emptyList()
            }
        val back = show.relearnAfter?.let { after -> marks.filterValues { queue.comesBack(it, after) }.keys }.orEmpty()
        if (waiting.isEmpty() && back.isEmpty()) return null
        val lines = waiting.map { plainLine(it, Keys.ONCE).copy(state = queue.state(marks[it]), owner = list) }
        val review = back.map { Line(it, Keys.ONCE, LineKind.DEED, queue.reviewState(marks[it]), owner = list) }
        return listOfLines(list, lines).copy(review = review)
    }

    /** A line of a list whose own dates do not matter: a word of the day, an exercise of a session. */
    private fun plainLine(
        item: Item,
        key: String,
    ): Line {
        val steps = data.children(item.id).map { plainLine(it, key) }
        val state = if (steps.isEmpty()) stateOf(item, key) else sumOf(steps, item, key)
        return Line(item, key, LineKind.DEED, state, steps, byTimer = data.mark(item.id, key)?.byTimer == true)
    }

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
        data.sessions.values.firstOrNull {
            it.listId == list.id && it.day == today && !it.isLeft && !sessionLine(list, it).isDone
        }

    private fun sessions(day: LocalDate): List<Line> =
        data.sessions.values.filter { it.day == day && !it.isLeft }.mapNotNull { session ->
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

    // The past shows what was done, and one-off deeds that still wait since that day

    private fun past(day: LocalDate): List<Line> {
        val marked =
            data.marksOn(day).filter { it.unit }.mapNotNull { mark ->
                data.items[mark.itemId]?.let {
                    it to
                        mark.key
                }
            }
        val (ofLists, own) = marked.partition { (item, _) -> data.shownList(item) != null }
        val (ofListsMissed, ownMissed) = missed(day).partition { data.shownList(it.item) != null }
        val lists =
            (ofLists.map { it.first } + ofListsMissed.map { it.item })
                .mapNotNull(data::shownList)
                .distinctBy { it.id }
                .map { list -> pastList(list, day, ofListsMissed.filter { it.item.parentId == list.id }) }
        return (
            own.map { (item, key) ->
                line(item, key, day).copy(planned = day)
            } + lists + ownMissed
        ).distinctBy { it.id }
    }

    /** What stood on a past day and got no answer: it stays there until the person marks or moves it. */
    private fun missed(day: LocalDate): List<Line> =
        data.items.values
            .filter { item ->
                !item.isList &&
                    (data.parent(item)?.isList ?: (item.parentId == null)) &&
                    missed.couldCome(item, day)
            }.flatMap { item -> missedOf(item, day) }
            .map { it.copy(planned = day) }

    private fun missedOf(
        item: Item,
        day: LocalDate,
    ): List<Line> {
        val then = item.scheduleOn(day)?.let { item.copy(schedule = it) } ?: return emptyList()
        val repeat = then.schedule.repeat
        val isNew = item.createdOn > day
        return when {
            repeat is Repeat.Circle && !isNew -> missed.ofCircle(then, today)[day].orEmpty().map { circleLine(it, day) }
            repeat is Repeat.Circle -> emptyList()
            // A list shown a few lines a day keeps no record of which lines they were.
            repeat != null && !isNew && data.shownList(item)?.show !is ListShow.Parts ->
                missed.keys(then, day).map { deedLine(item, it, day, day) }
            repeat != null || data.mark(item.id, Keys.ONCE) != null || data.shownList(item) != null -> emptyList()
            isDriven(item) && !isNew ->
                if (data.mark(item.id, Keys.day(day)) == null) drivenLine(item, Keys.day(day), day) else emptyList()
            onceDay(item) == day -> listOf(deedLine(item, Keys.ONCE, day, day))
            else -> emptyList()
        }
    }

    /** What was done of a list on a past day, as one row. */
    private fun pastList(
        list: Item,
        day: LocalDate,
        missed: List<Line> = missed(day).filter { it.item.parentId == list.id },
    ): Line {
        val lines =
            data
                .marksOn(day)
                .mapNotNull { mark -> data.items[mark.itemId]?.takeIf { it.parentId == list.id }?.let { it to mark } }
                .sortedBy { (item, _) -> item.position }
                .map { (item, mark) -> Line(item, mark.key, LineKind.DEED, mark.state, owner = list) }
        val all = (lines + missed.map { it.copy(owner = list) }).distinctBy { it.id }
        return listOfLines(list, all).copy(key = Keys.day(day), planned = day)
    }

    // Order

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

private fun Line.isOverdue(today: LocalDate): Boolean {
    val day = planned ?: return false
    val oneOff = key == Keys.ONCE || item.schedule.due != null
    return kind == LineKind.DEED && oneOff && day < today && !isDone
}
