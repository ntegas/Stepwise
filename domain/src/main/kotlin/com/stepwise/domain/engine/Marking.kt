package com.stepwise.domain.engine

import com.stepwise.domain.model.Change
import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.ListShow
import com.stepwise.domain.model.Mark
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Metric
import com.stepwise.domain.model.Review
import com.stepwise.domain.model.TimeEntry
import com.stepwise.domain.model.TimeSource
import com.stepwise.domain.model.drop
import com.stepwise.domain.model.put
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant

/** Not done, then done, then partly done, then not done again. */
fun nextState(state: MarkState?): MarkState? =
    when (state) {
        null -> MarkState.DONE
        MarkState.DONE -> MarkState.PARTIAL
        MarkState.PARTIAL -> null
    }

/**
 * Turns an answer about a line into changes: the mark itself, the marks of the steps under it and of the
 * deed above it, what it gives to a goal, and the time of a planned slot. [root] is the whole row the line
 * belongs to; [day] is the day the answer is about.
 */
class Marking(
    private val data: Data,
    private val today: LocalDate,
    private val zone: TimeZone,
) {
    /** One tap on the circle. A deed with steps answers for all of them, so it has no "partly" of its own. */
    fun tap(
        root: Line,
        line: Line,
        day: LocalDate,
    ): List<Change> =
        if (line in root.review) {
            review(line, remembered = line.state != MarkState.DONE)
        } else {
            set(root, line, afterTap(line), day)
        }

    fun set(
        root: Line,
        line: Line,
        state: MarkState?,
        day: LocalDate,
    ): List<Change> {
        val path = pathTo(root, line.id) ?: return emptyList()
        val leaves = leavesOf(line)
        val marked = leaves.map { it.copy(state = if (line.steps.isEmpty()) state else wholeState(state, it)) }
        val next = replace(root, marked.associateBy { it.id })
        val changed = marked.map { it.id }.toSet() + path.map { it.id } + withSteps(line)
        return allLines(next, emptyList())
            .filter { (at, _) -> at.id in changed }
            .flatMap { (at, above) -> write(at, above, day) }
    }

    /** After steps were added or taken away the mark of the whole follows what is left. */
    fun settle(
        root: Line,
        day: LocalDate,
    ): List<Change> =
        allLines(root, emptyList())
            .filter { (at, _) ->
                at.steps.isNotEmpty() &&
                    data.mark(at.item.id, at.key).let { it != null && it.state != at.state }
            }.flatMap { (at, above) -> write(at, above, day) }

    /** Time was spent on a deed whose steps are all still open: it becomes partly done. */
    fun begin(
        root: Line,
        line: Line,
        day: LocalDate,
    ): List<Change> {
        val above = pathTo(root, line.id)?.dropLast(1) ?: return emptyList()
        return (above.filter { it.state == null } + line).map { at ->
            put(
                markOf(
                    at.copy(state = MarkState.PARTIAL),
                    above.takeWhile { it.id != at.id },
                    MarkState.PARTIAL,
                    null,
                    day,
                ),
            )
        }
    }

    /** The person remembered a line that came back, or forgot it and will learn it again. */
    fun review(
        line: Line,
        remembered: Boolean,
    ): List<Change> {
        val mark = data.mark(line.item.id, line.key) ?: return emptyList()
        val answer = if (remembered) Review.REMEMBERED else Review.FORGOTTEN
        val isUndo = mark.review == answer || (!remembered && line.state == MarkState.DONE)
        return listOf(put(mark.copy(review = answer.takeIf { !isUndo }, reviewedOn = today.takeIf { !isUndo })))
    }

    /** The number this deed gives its goal, corrected in the row. Null leaves it empty. */
    fun amount(
        line: Line,
        amount: Double?,
    ): List<Change> = listOfNotNull(data.mark(line.item.id, line.key)?.copy(amount = amount)?.let(::put))

    /** Time typed by hand replaces everything measured for this occurrence. */
    fun time(
        root: Line,
        line: Line,
        seconds: Long,
        day: LocalDate,
        newId: () -> String,
    ): List<Change> {
        val path = pathTo(root, line.id) ?: return emptyList()
        val old = data.entries.values.filter { it.itemId == line.item.id && it.key == line.key }
        val entry =
            TimeEntry(
                id = newId(),
                itemId = line.item.id,
                key = line.key,
                unitId = root.item.id,
                unitKey = root.key,
                day = day,
                seconds = seconds,
                source = TimeSource.MANUAL,
                goalId = timeGoal(path)?.id,
            )
        val time = old.map(::drop) + listOfNotNull(entry.takeIf { seconds > 0 }?.let(::put))
        val mark =
            when {
                line.state != null || seconds == 0L -> emptyList()
                line.steps.isEmpty() -> set(root, line, MarkState.PARTIAL, day)
                else -> begin(root, line, day)
            }
        return mark + time
    }

    // Writing

    private fun write(
        line: Line,
        above: List<Line>,
        day: LocalDate,
    ): List<Change> {
        val old = data.mark(line.item.id, line.key)
        val state = line.state
        return when {
            state == null && old?.learnedOn != day -> listOfNotNull(old?.let(::drop)) + slotEntries(line).map(::drop)
            old != null && old.learnedOn == day && state != MarkState.DONE -> listOf(put(forgottenAgain(old, day)))
            old != null && old.state == state && old.review != Review.FORGOTTEN -> slot(line, above, day)
            state == null -> emptyList()
            else -> listOf(put(markOf(line, above, state, old, day))) + slot(line, above, day)
        }
    }

    private fun markOf(
        line: Line,
        above: List<Line>,
        state: MarkState,
        old: Mark?,
        day: LocalDate,
    ): Mark {
        val goal = goalOf(line, above)
        val isListLine = line.item.goalId == null && line.kind != LineKind.CIRCLE_DAY && !line.item.isList
        val usual = line.item.goalAmount ?: if (isListLine && state == MarkState.DONE) 1.0 else null
        val isTyped = old?.amount != null && !(isListLine && line.item.goalAmount == null)
        val isNew = old == null || old.goalId != goal?.id
        // A mark returned to a forgotten word keeps its first day: the goal has already grown from it.
        val isRelearnt = old?.review == Review.FORGOTTEN
        return Mark(
            itemId = line.item.id,
            key = line.key,
            day = if (isRelearnt) old.day else day,
            state = state,
            unit = isUnit(line, above),
            goalId = goal?.id,
            amount =
                if (goal?.countsNumbers != true) {
                    null
                } else if (isNew || !isTyped) {
                    usual
                } else {
                    old.amount
                },
            learnedOn = day.takeIf { isRelearnt },
        )
    }

    /** A line learnt again and then untapped returns to the queue; the goal keeps what it got the first time. */
    private fun forgottenAgain(
        old: Mark,
        day: LocalDate,
    ): Mark = old.copy(learnedOn = null, review = Review.FORGOTTEN, reviewedOn = day.plusDays(-1))

    private fun isUnit(
        line: Line,
        above: List<Line>,
    ): Boolean {
        val list = data.parent(line.item)?.takeIf { it.isList }
        return above.isEmpty() && (list == null || list.show == ListShow.Hidden)
    }

    /** The goal of the deed; a day of a circle and a line of a list borrow the goal of what holds them. */
    private fun goalOf(
        line: Line,
        above: List<Line>,
    ): Goal? {
        val holder = data.parent(line.item)
        val list = holder?.takeIf { it.isList && it.show != ListShow.Anytime }
        val circle = holder?.takeIf { line.kind == LineKind.CIRCLE_DAY }
        val isPortion = line.item.isList && line.kind == LineKind.LIST
        val id = line.item.goalId ?: (circle ?: list)?.goalId
        return id?.takeIf { !isPortion && (above.isEmpty() || line.item.goalId != null || list != null) }?.let(
            ::accepting,
        )
    }

    private fun accepting(goalId: String): Goal? = data.goals[goalId]?.takeIf { it.accepts }

    // Time

    /** Time of a slot "from … to …" is written when the deed is done, unless its own time was measured or typed. */
    private fun slot(
        line: Line,
        above: List<Line>,
        day: LocalDate,
    ): List<Change> {
        val seconds = line.time?.seconds
        val existing = slotEntries(line)
        val hasOther = data.entriesOf(line.item.id, line.key).any { it.source != TimeSource.SLOT }
        return when {
            seconds == null || above.any { !it.item.isList } -> emptyList()
            line.state != MarkState.DONE -> existing.map(::drop)
            hasOther || existing.isNotEmpty() -> emptyList()
            else -> listOf(put(slotEntry(line, seconds, day)))
        }
    }

    private fun slotEntry(
        line: Line,
        seconds: Long,
        day: LocalDate,
    ): TimeEntry =
        TimeEntry(
            id = "slot|${line.id}",
            itemId = line.item.id,
            key = line.key,
            unitId = line.item.id,
            unitKey = line.key,
            day = day,
            seconds = seconds,
            source = TimeSource.SLOT,
            start = line.time?.let { LocalDateTime(day, it.start).toInstant(zone) },
            goalId = timeGoal(listOf(line))?.id,
        )

    private fun slotEntries(line: Line): List<TimeEntry> =
        data.entriesOf(line.item.id, line.key).filter { it.source == TimeSource.SLOT }

    /** The nearest time goal on the way from the step up to the whole deed and what holds it. */
    fun timeGoal(path: List<Line>): Goal? =
        (path.asReversed().map { it.item } + listOfNotNull(path.firstOrNull()?.let { data.parent(it.item) }))
            .mapNotNull { it.goalId?.let(::accepting) }
            .firstOrNull { it.metric == Metric.TIME }

    // Walking the row

    private fun wholeState(
        state: MarkState?,
        leaf: Line,
    ): MarkState? = if (state == MarkState.PARTIAL) leaf.state ?: MarkState.PARTIAL else state

    private fun leavesOf(line: Line): List<Line> =
        if (line.steps.isEmpty()) listOf(line) else line.steps.flatMap(::leavesOf)

    private fun withSteps(line: Line): Set<String> = (line.steps.flatMap(::withSteps) + line.id).toSet()

    private fun replace(
        line: Line,
        leaves: Map<String, Line>,
    ): Line {
        if (line.steps.isEmpty()) return leaves[line.id] ?: line
        val steps = line.steps.map { replace(it, leaves) }
        val state =
            when {
                steps.all { it.isDone } -> MarkState.DONE
                steps.any { it.state != null } ||
                    data.entriesOf(line.item.id, line.key).any { it.source != TimeSource.SLOT } ->
                    MarkState.PARTIAL
                else -> null
            }
        return line.copy(steps = steps, state = state)
    }

    private fun allLines(
        line: Line,
        above: List<Line>,
    ): List<Pair<Line, List<Line>>> = listOf(line to above) + line.steps.flatMap { allLines(it, above + line) }

    companion object {
        /** What one tap on the circle leads to, on a page and in the widget alike. */
        fun afterTap(line: Line): MarkState? =
            when {
                line.steps.isEmpty() && line.byTimer && !line.isDone -> MarkState.DONE
                line.steps.isEmpty() -> nextState(line.state)
                line.isDone -> null
                else -> MarkState.DONE
            }

        fun pathTo(
            root: Line,
            id: String,
        ): List<Line>? {
            if (root.id == id) return listOf(root)
            return (root.steps + root.review).firstNotNullOfOrNull { pathTo(it, id) }?.let { listOf(root) + it }
        }
    }
}

val Goal.countsNumbers: Boolean get() = metric == Metric.AMOUNT || metric == Metric.MONEY

private const val DAY_SECONDS = 24 * 3600L

val com.stepwise.domain.model.TimeSlot.seconds: Long?
    get() = end?.let { (it.toSecondOfDay() - start.toSecondOfDay() + DAY_SECONDS) % DAY_SECONDS }
