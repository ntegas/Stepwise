package com.stepwise.domain.engine

import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Remind
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

enum class SignalKind {
    /** The time the person chose before a deed. */
    REMIND,

    /** The time "from … to …" is over and nothing is marked. */
    ASK,

    /** The time is over and the deed has marked itself. */
    MARKED,
}

/** Something the phone tells while the app is closed. */
data class Signal(
    val kind: SignalKind,
    val at: Instant,
    val root: Line,
    val line: Line,
    val day: LocalDate,
)

/** Says what has to be told and when to wake up next. Counted from the data each time, so nothing can go stale. */
class Signals(
    private val data: Data,
    private val zone: TimeZone,
) {
    /** Everything that fell between two moments and still matters: a deed that is done is not asked about. */
    fun between(
        after: Instant,
        now: Instant,
    ): List<Signal> =
        around(now)
            .filter { it.at > after && it.at <= now }
            // What marks itself is told by [Tick]. A running timer will mark the deed, so nothing is asked.
            .filter { it.kind != SignalKind.MARKED && it.line.state == null }
            .filter { it.kind != SignalKind.ASK || it.line.id !in data.runs }
            .sortedBy { it.at }

    /** The nearest moment at which something happens by itself; midnight at the latest. */
    fun next(now: Instant): Instant {
        val tomorrow =
            now
                .toLocalDateTime(zone)
                .date
                .plusDays(1)
                .atStartOfDayIn(zone)
        val timers = data.runs.values.flatMap { listOf(Timers.endsAt(it), Timers.asksAt(it), Timers.stopsAt(it)) }
        return (around(now).map { it.at } + timers.filterNotNull() + tomorrow).filter { it > now }.min()
    }

    /** Yesterday counts for a time that runs past midnight, tomorrow for a reminder before an early start. */
    private fun around(now: Instant): List<Signal> {
        val today = now.toLocalDateTime(zone).date
        return listOf(today, today.plusDays(1), today.plusDays(-1))
            .flatMap { day ->
                Planner(data, minOf(day, today)).plan(day).lines.flatMap { root ->
                    root.withSteps().flatMap { signalsOf(root, it, day) }
                }
            }.distinctBy { it.kind to it.line.id }
    }

    private fun signalsOf(
        root: Line,
        line: Line,
        day: LocalDate,
    ): List<Signal> {
        if (!Tick.isDay(data, line, day)) return emptyList()
        val end =
            Tick.slotEnd(day, line, zone)?.let { end ->
                val time = checkNotNull(line.time)
                val kind = if (time.autoMark) SignalKind.MARKED else SignalKind.ASK.takeIf { time.ask }
                kind?.let { Signal(it, end, root, line, day) }
            }
        return listOfNotNull(remindAt(line, day)?.let { Signal(SignalKind.REMIND, it, root, line, day) }, end)
    }

    private fun remindAt(
        line: Line,
        day: LocalDate,
    ): Instant? {
        val owner = line.owner?.takeIf { line.kind == LineKind.CIRCLE_DAY }
        return when (val remind = line.item.schedule.remind ?: owner?.schedule?.remind) {
            is Remind.At -> LocalDateTime(day, remind.time).toInstant(zone)
            is Remind.Before -> startOf(line, day, zone)?.minus(remind.minutes.minutes)
            null -> null
        }
    }

    companion object {
        fun startOf(
            line: Line,
            day: LocalDate,
            zone: TimeZone,
        ): Instant? = line.time?.let { LocalDateTime(day, it.start).toInstant(zone) }
    }
}
