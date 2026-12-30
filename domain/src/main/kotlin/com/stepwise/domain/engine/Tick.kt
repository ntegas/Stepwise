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
     * Every day since the last run is looked at, because the phone can be off for a while. A slot that ended
     * before the last run is left alone: the person may have taken its mark away.
     */
    private fun markSlots(from: Data): List<Change> {
        val last = from.pulse?.at ?: (now - 1.days)
        val first = maxOf(last.toLocalDateTime(zone).date.plusDays(-1), today.plusDays(-MAX_DAYS))
        val changes =
            daysFrom(first, today).toList().flatMap { day ->
                Planner(from, day).plan(day).lines.filter { isOver(day, it, last) }.flatMap {
                    Marking(from, day, zone).set(it, it, MarkState.DONE, day)
                }
            }
        return if (changes.isEmpty()) changes else changes + put(Pulse(now))
    }

    private fun isOver(
        day: LocalDate,
        line: Line,
        last: Instant,
    ): Boolean {
        val end = slotEnd(day, line, zone).takeIf { line.time?.autoMark == true && line.state == null }
        return end != null && end > last && end <= now
    }

    companion object {
        private const val MAX_DAYS = 31

        fun rootOf(
            data: Data,
            run: TimerRun,
        ): Line? {
            val item = data.items[run.unitId]?.takeIf { it.deletedOn == null } ?: return null
            return Planner(data, run.day).line(item, run.unitKey, run.day)
        }

        fun slotEnd(
            day: LocalDate,
            line: Line,
            zone: TimeZone,
        ): Instant? {
            val time = line.time ?: return null
            val end = time.end ?: return null
            val sameDay = LocalDateTime(day, end).toInstant(zone)
            return if (end <= time.start) sameDay + 1.days else sameDay
        }
    }
}
