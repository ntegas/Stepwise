package com.stepwise.app.text

import com.stepwise.app.R
import com.stepwise.domain.engine.Cheer
import com.stepwise.domain.engine.Line
import com.stepwise.domain.engine.LineKind
import com.stepwise.domain.engine.Planner
import com.stepwise.domain.engine.Tick
import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Keys
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Metric
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.math.roundToInt
import kotlin.time.Instant

/** The small print under a deed: plain words, then the goal it helps. */
data class Under(
    val text: String,
    val goal: String? = null,
    val isWarning: Boolean = false,
)

private const val SHORT = 24
private const val AMOUNT = 8

/** Parts of a goal that have words of their own. */
private val SHARES =
    mapOf(
        10 to R.string.cheer_10,
        25 to R.string.cheer_25,
        50 to R.string.cheer_50,
        75 to R.string.cheer_75,
        100 to R.string.cheer_100,
    )

/** "3×10": the first line of a step's note, when it is short enough to stand under the name. */
private fun firstLine(note: String): String? =
    note
        .trim()
        .lineSequence()
        .first()
        .trim()
        .takeIf { it.isNotEmpty() && it.length <= SHORT }

/** What of the note unfolds: all of it, or for a step what does not stand under the name. */
fun folded(
    note: String,
    isStep: Boolean,
): String {
    val whole = note.trim()
    val first = firstLine(whole).takeIf { isStep } ?: return whole
    return whole.removePrefix(first).trim()
}

/** Puts the small print together the same way on a page, in the widget and in a notification. */
class LineWords(
    private val words: Words,
    private val data: Data,
    private val now: Instant,
    private val zone: TimeZone,
) {
    private val today: LocalDate = now.toLocalDateTime(zone).date

    /** [isStill] leaves out what changes from minute to minute: the widget is drawn again only after a change. */
    fun under(
        line: Line,
        isStep: Boolean = false,
        day: LocalDate = today,
        isStill: Boolean = false,
        hasSteps: Boolean = true,
    ): Under {
        val planned = line.planned
        val isLate =
            !isStep && planned != null && planned < minOf(day, today) && !line.isDone && line.kind == LineKind.DEED
        if (isLate) return Under(lateness(line.item, planned), isWarning = true)
        val parts =
            listOfNotNull(
                line.owner?.takeIf { line.kind == LineKind.CIRCLE_DAY }?.title,
                steps(line).takeIf { hasSteps },
                slot(line, day.takeIf { !isStill }),
                deadline(line).takeIf { !isStep },
                words.repeat(line.item).takeIf {
                    it.isNotEmpty() &&
                        (line.time == null || isStep) &&
                        line.item.schedule.due == null
                },
                line.owner?.takeIf { !isStep && it.isList }?.let { words.get(R.string.from_list, it.title) },
                words.get(R.string.anytime).takeIf { line.kind == LineKind.SESSION },
            )
        val note = firstLine(line.item.note).takeIf { isStep }
        return Under((parts + listOfNotNull(note)).joinToString(SEPARATOR), goalOf(line)?.title)
    }

    /** One short line for the widget: what comes next inside, or why the deed stands here. */
    fun brief(
        line: Line,
        day: LocalDate,
        isOpen: Boolean,
    ): Under {
        line.planned?.takeIf { it < minOf(day, today) && !line.isDone && line.kind == LineKind.DEED }?.let {
            return Under(lateness(line.item, it), isWarning = true)
        }
        val inside =
            when {
                line.steps.isEmpty() -> state(line.state).takeIf { line.state == MarkState.PARTIAL } ?: deadline(line)
                line.isDone -> state(line.state)
                isOpen -> words.get(R.string.of_count, line.stepsDone, line.steps.size)
                day > today -> words.count(R.plurals.of_steps_plain, line.steps.size)
                else ->
                    line.steps
                        .firstOrNull { !it.isDone }
                        ?.item
                        ?.title
            }
        return Under(inside.orEmpty())
    }

    /** "3×10" of a step, when it is short enough to stand at the end of the row. */
    fun amount(line: Line): String = firstLine(line.item.note)?.takeIf { it.length <= AMOUNT }.orEmpty()

    private fun goalOf(line: Line): Goal? {
        val id = line.item.goalId ?: line.owner?.goalId?.takeIf { line.kind == LineKind.CIRCLE_DAY }
        return id?.let(data.goals::get)?.takeIf { it.isLive }
    }

    private fun lateness(
        item: Item,
        planned: LocalDate,
    ): String {
        if (item.schedule.due != null) return words.get(R.string.due_was, words.onDay(planned, today))
        val weekday = words.array(R.array.for_weekday)[planned.dayOfWeek.ordinal]
        return words.get(R.string.was_for, "$weekday, ${words.date(planned, today)}")
    }

    /** "0 из 2 шагов". */
    fun steps(line: Line): String? {
        if (line.steps.isEmpty()) return null
        val isPlain = line.kind != LineKind.DEED
        val total = line.steps.size
        val whole = if (isPlain) total.toString() else words.count(R.plurals.of_steps, total)
        return words.get(R.string.steps_of, line.stepsDone, whole)
    }

    private fun slot(
        line: Line,
        day: LocalDate?,
    ): String? {
        val time = line.time ?: return null
        return listOfNotNull(words.slot(time), progressOf(line).takeIf { day == today }).joinToString(SEPARATOR)
    }

    private fun progressOf(line: Line): String? {
        val time = line.time ?: return null
        val end = Tick.slotEnd(today, line, zone) ?: return null
        val start = LocalDateTime(today, time.start).toInstant(zone)
        return when {
            line.state != null -> words.get(R.string.auto_marked).takeIf { time.autoMark && line.isDone && now >= end }
            now in start..<end -> words.get(R.string.going, words.duration((now - start).inWholeMinutes * SECONDS))
            now >= end -> words.get(R.string.time_over)
            else -> null
        }
    }

    private fun deadline(line: Line): String? {
        val due = line.planned?.takeIf { line.item.schedule.due != null } ?: return null
        if (due == today) return words.get(R.string.due_today)
        val until = words.array(R.array.until_weekday)[due.dayOfWeek.ordinal]
        return words.get(R.string.due_on, until, words.date(due, today))
    }

    /** A line of a list or of all deeds: its nearest day, its repeat and how much is inside. */
    fun inList(
        item: Item,
        planner: Planner,
        withDate: Boolean = true,
    ): Under {
        val repeat = item.schedule.repeat
        val done = data.mark(item.id, Keys.ONCE)?.takeIf { repeat == null && it.state == MarkState.DONE }
        if (done != null) return Under(words.near(done.day, today))
        val planned = planner.nextDay(item, today)
        val isLate = repeat == null && planned != null && planned < today
        if (isLate) return Under(lateness(item, planned), isWarning = true)
        val due = item.schedule.due?.let { planned ?: it }
        val inside = data.children(item.id).size
        val parts =
            listOfNotNull(
                due?.let { words.get(R.string.when_until, words.date(it, today)) },
                planned?.takeIf { due == null && withDate }?.let { words.near(it, today) },
                words.repeat(item).takeIf { it.isNotEmpty() },
                item.schedule.time?.let { words.time(it.start) },
                words.count(R.plurals.of_steps_plain, inside).takeIf { inside > 0 },
            )
        return Under(parts.joinToString(SEPARATOR))
    }

    // Joy under a done deed

    fun cheerTitle(cheer: Cheer): String {
        val isBig = cheer.milestone != null
        val value = if (isBig) checkNotNull(cheer.milestone).value else cheer.value
        return words.get(if (isBig) R.string.cheer_already_big else R.string.cheer_already, measure(cheer.goal, value))
    }

    fun cheerText(cheer: Cheer): String {
        val target = cheer.goal?.target
        val next = cheer.next
        val first =
            cheer.first?.takeIf {
                cheer.milestone != null &&
                    cheer.goal?.metric != Metric.TIMES &&
                    cheer.goal != null
            }
        val share = cheer.milestone?.let { mark -> target?.let { shareText(mark.value / it) } }
        val left =
            next?.takeIf { share == null }?.let {
                words.get(
                    R.string.cheer_left,
                    measure(cheer.goal, it.value),
                    measure(
                        cheer.goal,
                        it.value - cheer.value,
                    ),
                )
            }
        return listOfNotNull(
            first?.let {
                words.get(R.string.cheer_first, measure(cheer.goal, it))
            },
            share,
            left,
        ).joinToString(" ")
    }

    private fun shareText(share: Double): String? = SHARES[(share * PERCENT).roundToInt()]?.let { words.get(it) }

    private fun measure(
        goal: Goal?,
        value: Double,
    ): String =
        if (goal == null || goal.metric == Metric.TIMES) {
            words.count(R.plurals.times, value.roundToInt(), words.number(value))
        } else {
            words.value(goal, value)
        }

    fun state(state: MarkState?): String =
        words.get(
            when (state) {
                null -> R.string.state_todo
                MarkState.DONE -> R.string.state_done
                MarkState.PARTIAL -> R.string.state_partial
            },
        )

    private companion object {
        const val SEPARATOR = " · "
        const val SECONDS = 60L
        const val PERCENT = 100
    }
}
