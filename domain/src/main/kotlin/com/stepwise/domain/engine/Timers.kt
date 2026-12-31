package com.stepwise.domain.engine

import com.stepwise.domain.model.Change
import com.stepwise.domain.model.Mark
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Stretch
import com.stepwise.domain.model.TimeEntry
import com.stepwise.domain.model.TimeSource
import com.stepwise.domain.model.TimerRun
import com.stepwise.domain.model.TimerSpec
import com.stepwise.domain.model.drop
import com.stepwise.domain.model.put
import kotlinx.datetime.LocalDate
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Timers never stop each other. None runs forever: after [ASK_AFTER] it asks, [STOP_AFTER] later it stops. */
class Timers(
    private val marking: Marking,
) {
    fun start(
        root: Line,
        line: Line,
        day: LocalDate,
        now: Instant,
    ): List<Change> {
        val down = line.item.timer as? TimerSpec.Down
        val run =
            TimerRun(
                itemId = line.item.id,
                key = line.key,
                unitId = root.item.id,
                unitKey = root.key,
                day = day,
                target = down?.seconds?.toLong(),
                markAtEnd = down?.markAtEnd ?: true,
                runningSince = now,
                confirmedAt = now,
            )
        return listOf(put(run))
    }

    fun pause(
        run: TimerRun,
        now: Instant,
    ): List<Change> = listOf(put(run.copy(runningSince = null, past = stretches(run, now), confirmedAt = now)))

    fun resume(
        run: TimerRun,
        now: Instant,
    ): List<Change> =
        if (run.runningSince !=
            null
        ) {
            emptyList()
        } else {
            listOf(put(run.copy(runningSince = now, confirmedAt = now)))
        }

    /** "Yes, still going": the question comes again after another [ASK_AFTER]. */
    fun confirm(
        run: TimerRun,
        now: Instant,
    ): List<Change> = listOf(put(run.copy(confirmedAt = now)))

    fun discard(run: TimerRun): List<Change> = listOf(drop(run))

    /** Writes the time and marks the deed. [root] is the row the run was started from. */
    fun finish(
        run: TimerRun,
        root: Line,
        now: Instant,
    ): List<Change> {
        val path = Marking.pathTo(root, run.id) ?: return discard(run)
        val line = path.last()
        val goal = marking.timeGoal(path)
        val entries =
            stretches(run, now).filter { it.seconds > 0 }.map { stretch ->
                TimeEntry(
                    id = "${run.id}|${stretch.start.epochSeconds}",
                    itemId = run.itemId,
                    key = run.key,
                    unitId = run.unitId,
                    unitKey = run.unitKey,
                    day = run.day,
                    seconds = stretch.seconds,
                    source = TimeSource.TIMER,
                    start = stretch.start,
                    goalId = goal?.id,
                )
            }
        return listOf(drop(run)) + entries.map(::put) + answer(run, root, line)
    }

    /** With steps the whole stays partly done until they are done; the time is kept anyway. */
    private fun answer(
        run: TimerRun,
        root: Line,
        line: Line,
    ): List<Change> =
        when {
            line.isDone -> emptyList()
            line.steps.isEmpty() && run.markAtEnd -> marking.set(root, line, MarkState.DONE, run.day)
            line.steps.isEmpty() && line.state == null ->
                marking.set(root, line, MarkState.PARTIAL, run.day).map { byTimer(it, line.id) }
            line.state == null -> marking.begin(root, line, run.day)
            else -> emptyList()
        }

    private fun byTimer(
        change: Change,
        id: String,
    ): Change {
        val mark = (change as? Change.Put)?.record as? Mark
        return if (mark?.id == id) put(mark.copy(byTimer = true)) else change
    }

    private fun stretches(
        run: TimerRun,
        now: Instant,
    ): List<Stretch> {
        val since = run.runningSince ?: return run.past
        val before = run.past.sumOf { it.seconds }
        val left = run.target?.minus(before) ?: Long.MAX_VALUE
        val length = minOf((now - since).inWholeSeconds.coerceAtLeast(0), left)
        return run.past + Stretch(since, length)
    }

    companion object {
        val ASK_AFTER = 3.hours
        val STOP_AFTER = 1.hours

        /** When a countdown reaches zero; null for a paused timer or one that counts up. */
        fun endsAt(run: TimerRun): Instant? {
            val target = run.target ?: return null
            return run.runningSince?.plus((target - run.past.sumOf { it.seconds }).seconds)
        }

        fun asksAt(run: TimerRun): Instant? = run.runningSince?.let { run.confirmedAt + ASK_AFTER }

        fun stopsAt(run: TimerRun): Instant? = asksAt(run)?.plus(STOP_AFTER)
    }
}
