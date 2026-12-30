package com.stepwise.domain.engine

import com.stepwise.domain.model.Change
import com.stepwise.domain.model.Data
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Pulse
import com.stepwise.domain.model.TimerRun
import com.stepwise.domain.model.put
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/**
 * What time itself does without the person: ends countdowns, stops forgotten timers and marks the deeds that
 * mark themselves. Runs when the app opens, when an alarm fires and while a screen is on; running it twice
 * changes nothing.
 */
class Tick(
    private val data: Data,
    private val now: Instant,
    private val zone: TimeZone,
) {
    private val today: LocalDate = now.toLocalDateTime(zone).date

    fun changes(): List<Change> {
        var state = data
        val all = mutableListOf<Change>()
        for (step in listOf(::endTimers, ::markSlots)) {
            val changes = step(state)
            all += changes
            state = state.apply(changes)
        }
        return all
    }

    private fun endTimers(from: Data): List<Change> {
        var state = from
        val all = mutableListOf<Change>()
        for (run in from.runs.values) {
            val end =
                listOfNotNull(Timers.endsAt(run), Timers.stopsAt(run)).filter { it <= now }.minOrNull() ?: continue
            val changes = finish(state, run, end)
            all += changes
            state = state.apply(changes)
        }
        return all
    }

    private fun finish(
        state: Data,
        run: TimerRun,
        at: Instant,
    ): List<Change> {
        val marking = Marking(state, today, zone)
        val root = rootOf(state, run) ?: return Timers(marking).discard(run)
        return Timers(marking).finish(run, root, at)
    }

    /**
     * Every day since the last run is looked at, because the phone can be off for a while, one after another:
     * in a circle each day depends on the one before. A slot that ended before the last run is left alone: the
     * person may have taken its mark away, or switched the marking on only later.
     */
    private fun markSlots(from: Data): List<Change> {
        val last = from.pulse?.at ?: (now - 1.days)
        val first = maxOf(last.toLocalDateTime(zone).date.plusDays(-1), today.plusDays(-MAX_DAYS))
        var state = from
        val all = mutableListOf<Change>()
        var hasEnded = false
        for (day in daysFrom(first, today)) {
            val ended =
                Planner(state, day).plan(day).lines.flatMap(::answering).filter { (_, line) ->
                    isOver(day, line, last)
                }
            hasEnded = hasEnded || ended.isNotEmpty()
            for ((root, line) in ended.filter { (_, line) -> line.state == null }) {
                val changes = Marking(state, day, zone).set(root, line, MarkState.DONE, day)
                all += changes
                state = state.apply(changes)
            }
        }
        val isStale = from.pulse == null || now - last >= PULSE
        return if (hasEnded || isStale) all + put(Pulse(now)) else all
    }

    /** A list shown whole is one row, but each of its lines has its own time. */
    private fun answering(root: Line): List<Pair<Line, Line>> =
        if (root.kind == LineKind.LIST) root.steps.map { root to it } else listOf(root to root)

    private fun isOver(
        day: LocalDate,
        line: Line,
        last: Instant,
    ): Boolean {
        val end = slotEnd(day, line, zone).takeIf { line.time?.autoMark == true }
        return end != null && end > last && end <= now
    }

    companion object {
        private const val MAX_DAYS = 31
        private val PULSE = 1.hours

        fun rootOf(
            data: Data,
            run: TimerRun,
        ): Line? {
            val planner = Planner(data, run.day)
            val whole =
                data.items[run.unitId]?.takeIf { it.deletedOn == null }?.let {
                    planner.line(
                        it,
                        run.unitKey,
                        run.day,
                    )
                }
            if (whole?.find(run.id) != null) return whole
            // The line has left its row meanwhile, for example it was marked after midnight.
            return data.items[run.itemId]?.takeIf { it.deletedOn == null }?.let { planner.line(it, run.key, run.day) }
        }

        fun slotEnd(
            day: LocalDate,
            line: Line,
            zone: TimeZone,
        ): Instant? {
            val time = line.time ?: return null
            val end = time.end ?: return null
            val endDay = if (end <= time.start) day.plusDays(1) else day
            return LocalDateTime(endDay, end).toInstant(zone)
        }
    }
}
