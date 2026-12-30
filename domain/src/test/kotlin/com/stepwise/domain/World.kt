package com.stepwise.domain

import com.stepwise.domain.engine.Editing
import com.stepwise.domain.engine.Line
import com.stepwise.domain.engine.Marking
import com.stepwise.domain.engine.Planner
import com.stepwise.domain.engine.Progress
import com.stepwise.domain.engine.Tick
import com.stepwise.domain.engine.Timers
import com.stepwise.domain.model.Change
import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Record
import com.stepwise.domain.model.Schedule
import com.stepwise.domain.model.TimerRun
import com.stepwise.domain.model.put
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.time.Instant

/** A phone with a date that a test moves by hand. */
class World(
    var today: LocalDate = LocalDate(2026, 12, 30),
) {
    val zone = TimeZone.of("Europe/Madrid")
    var data = Data.EMPTY
    private var ids = 0

    val planner get() = Planner(data, today)
    val marking get() = Marking(data, today, zone)
    val editing get() = Editing(data, today, ::newId)
    val timers get() = Timers(marking)

    fun newId() = "id${++ids}"

    fun put(vararg records: Record) = apply(records.map(::put))

    fun apply(changes: List<Change>): List<Change> {
        val undo = data.undoOf(changes)
        data = data.apply(changes)
        return undo
    }

    fun deed(
        title: String,
        schedule: Schedule = Schedule(),
        parent: Item? = null,
        change: Item.() -> Item = { this },
    ): Item {
        val position = editing.nextPosition(parent?.id)
        val item = Item(newId(), title, today, parentId = parent?.id, schedule = schedule, position = position).change()
        put(item)
        return item
    }

    fun titles(day: LocalDate = today): List<String> = planner.plan(day).counted.map { it.item.title }

    fun row(title: String): Line = planner.plan(today).counted.first { it.item.title == title }

    fun step(
        root: String,
        title: String,
    ): Line = row(root).let { (it.steps + it.review).first { step -> step.item.title == title } }

    fun tap(title: String) = apply(row(title).let { marking.tap(it, it, today) })

    fun tapStep(
        root: String,
        title: String,
    ) = apply(marking.tap(row(root), step(root, title), today))

    fun state(title: String): MarkState? = row(title).state

    fun at(
        hour: Int,
        minute: Int = 0,
        day: LocalDate = today,
    ): Instant = LocalDateTime(day, LocalTime(hour, minute)).toInstant(zone)

    fun start(
        root: String,
        step: String? = null,
        at: Instant,
    ): TimerRun {
        val line = if (step == null) row(root) else step(root, step)
        apply(timers.start(row(root), line, today, at))
        return data.runs.getValue(line.id)
    }

    fun finish(
        run: TimerRun,
        at: Instant,
    ) = apply(timers.finish(run, Tick.rootOf(data, run)!!, at))

    fun tick(at: Instant) = apply(Tick(data, at, zone).changes())

    fun goal(goal: Goal) = Progress(data).of(data.goals.getValue(goal.id))

    fun value(goal: Goal): Double = Progress(data).of(data.goals.getValue(goal.id)).value
}

fun day(
    month: Int,
    day: Int,
    year: Int = 2026,
) = LocalDate(year, month, day)
