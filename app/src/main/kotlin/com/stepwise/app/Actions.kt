package com.stepwise.app

import com.stepwise.domain.Backup
import com.stepwise.domain.engine.Line
import com.stepwise.domain.engine.Marking
import com.stepwise.domain.engine.Tick
import com.stepwise.domain.model.Change
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Record
import com.stepwise.domain.model.Settings
import com.stepwise.domain.model.put
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.toInstant

/** Everything a person can do, for the app, the widget and the notifications alike. */
class Actions(
    private val model: AppModel,
) {
    private fun on(
        at: RowRef,
        cheer: Boolean = false,
        notice: Moment.() -> Notice? = { null },
        decide: Moment.(root: Line, line: Line) -> List<Change>,
    ) = model.actTelling(notice, at.lineId.takeIf { cheer }) {
        val root = root(at)
        val line = root?.find(at.lineId)
        if (root == null || line == null) emptyList() else decide(root, line)
    }

    /**
     * The way back is offered right there where a tap can lose something: a corrected mark can take its row off
     * a past day, and one tap on a deed replaces the marks of all its steps.
     */
    private fun corrected(at: RowRef): Moment.() -> Notice? =
        {
            val steps = root(at)?.find(at.lineId)?.steps.orEmpty()
            Notice(R.string.notice_mark, "").takeIf { at.day < today || steps.any { it.state != null } }
        }

    fun tap(at: RowRef) =
        on(at, cheer = true, corrected(at)) { root, line ->
            if (line in root.review) marking.tap(root, line, at.day) else mark(at, root, line, Marking.afterTap(line))
        }

    fun set(
        at: RowRef,
        state: MarkState?,
    ) = on(at, cheer = true, corrected(at)) { root, line -> mark(at, root, line, state) }

    /** What is marked done is over, so its timer is over too, and the time it has counted is kept. */
    private fun Moment.mark(
        at: RowRef,
        root: Line,
        line: Line,
        state: MarkState?,
    ): List<Change> {
        val runs = if (state == MarkState.DONE) line.withSteps().mapNotNull { data.runs[it.id] } else emptyList()
        if (runs.isEmpty()) return marking.set(root, line, state, at.day)
        val closing = runs.flatMap { timers.finish(it, Tick.rootOf(data, it) ?: root, now) }
        val after = Moment(data.apply(closing), now, zone)
        val whole = after.root(at)
        val same = whole?.find(at.lineId)
        return if (same == null) closing else closing + after.marking.set(whole, same, state, at.day)
    }

    fun forgot(at: RowRef) = on(at) { _, line -> marking.review(line, remembered = false) }

    fun amount(
        at: RowRef,
        amount: Double?,
    ) = on(at, cheer = true) { _, line -> marking.amount(line, amount) }

    fun time(
        at: RowRef,
        seconds: Long,
    ) = on(at) { root, line -> marking.time(root, line, seconds, at.day, ::newId) }

    fun move(
        at: RowRef,
        toDay: LocalDate,
        shift: Boolean = false,
    ) = model.act(Notice(R.string.notice_moved, "")) {
        root(at)?.find(at.lineId)?.let { editing.move(it, toDay, shift) }.orEmpty()
    }

    fun order(
        day: LocalDate,
        ids: List<String>,
    ) = model.act { editing.orderDay(day, ids) }

    // Timers

    /** Starts, pauses or continues, whatever fits now. */
    fun toggleTimer(at: RowRef) {
        model.dismissEnded()
        model.act {
            val run = data.runs[at.lineId]
            val root = root(at)
            val line = root?.find(at.lineId)
            when {
                run != null -> if (run.runningSince == null) timers.resume(run, now) else timers.pause(run, now)
                root != null && line != null -> timers.start(root, line, at.day, now)
                else -> emptyList()
            }
        }
    }

    fun toggleRun(runId: String) =
        model.act {
            val run = data.runs[runId]
            when {
                run == null -> emptyList()
                run.runningSince == null -> timers.resume(run, now)
                else -> timers.pause(run, now)
            }
        }

    /** For a button outside of the app, which can be tapped twice: a timer that runs already stays as it is. */
    fun startTimer(at: RowRef) =
        on(at) { root, line ->
            val isRight = line.id !in data.runs && data.isActive(line.item)
            if (isRight) timers.start(root, line, at.day, now) else emptyList()
        }

    fun setRun(
        runId: String,
        isOn: Boolean,
    ) = model.act {
        val run = data.runs[runId]
        when {
            run == null || (run.runningSince != null) == isOn -> emptyList()
            isOn -> timers.resume(run, now)
            else -> timers.pause(run, now)
        }
    }

    /** "Да, идёт" */
    fun confirm(runId: String) = model.act { data.runs[runId]?.let { timers.confirm(it, now) }.orEmpty() }

    fun finish(runId: String) =
        model.act(cheer = runId) {
            val run = data.runs[runId]
            val root = run?.let { Tick.rootOf(data, it) }
            when {
                run == null -> emptyList()
                root == null -> timers.discard(run)
                else -> timers.finish(run, root, now)
            }
        }

    fun discard(
        runId: String,
        name: String,
    ) = model.act(Notice(R.string.notice_dropped, name)) { data.runs[runId]?.let(timers::discard).orEmpty() }

    // Settings and the copy

    fun settings(edit: Settings.() -> Settings) = model.act { listOf(put(data.settings.edit())) }

    /** Adds what the file has and the phone has not. */
    fun load(file: Backup.File) = model.act { Backup.merge(data, file) }

    /** Ends the first start, with the first deed if there is one. */
    fun welcome(first: Item?) =
        model.act {
            listOf(put(data.settings.copy(welcomed = true))) +
                listOfNotNull(first?.let(::put))
        }

    // Deeds, lists, goals

    fun save(records: List<Record>) = model.act { records.map(::put) }

    fun change(
        id: String,
        edit: Item.() -> Item,
    ) = model.act { listOfNotNull(data.items[id]?.edit()?.let(::put)) }

    fun pause(
        id: String,
        isOn: Boolean,
    ) = model.act { data.items[id]?.let { editing.pause(it, isOn) }.orEmpty() }

    fun delete(
        item: Item,
        keepLines: Boolean = false,
    ) = model.act(Notice(R.string.notice_deleted, item.title)) {
        data.items[item.id]?.let { settled(editing.delete(it, keepLines), it.parentId) }.orEmpty()
    }

    /** When a step comes or goes, the mark of its deed follows what is left. */
    private fun Moment.settled(
        changes: List<Change>,
        ownerId: String?,
    ): List<Change> {
        val after = Moment(data.apply(changes), now, zone)
        val owner = ownerId?.let(after.data.items::get)?.takeIf { !it.isList && it.deletedOn == null } ?: return changes
        return changes + after.marking.settle(after.planner.rootOf(owner), today)
    }

    fun saveGoal(
        goal: Goal,
        start: Double?,
        stages: List<String> = emptyList(),
        helpers: Set<String> = emptySet(),
    ) = model.act {
        val isNew = data.goals[goal.id] == null
        editing.saveGoal(if (isNew) goal.copy(position = editing.nextGoalPosition()) else goal, start, stages, helpers)
    }

    fun changeGoal(
        id: String,
        notice: Notice? = null,
        edit: Goal.() -> Goal,
    ) = model.act(notice) { listOfNotNull(data.goals[id]?.edit()?.let(::put)) }

    fun deleteGoal(goal: Goal) =
        model.act(
            Notice(R.string.notice_deleted, goal.title),
        ) { data.goals[goal.id]?.let(editing::deleteGoal).orEmpty() }

    fun goalAmount(
        goal: Goal,
        amount: Double?,
        entryId: String? = null,
        notice: Notice? = null,
    ) = model.act(notice) { editing.goalAmount(goal, amount, entryId) }

    /** Links deeds to a goal, or lets them go when [goalId] is null. */
    fun link(
        ids: Set<String>,
        goalId: String?,
    ) = model.act { editing.link(ids.mapNotNull(data.items::get), goalId) }

    fun restore(item: Item) =
        model.act(Notice(R.string.notice_restored, item.title)) { data.items[item.id]?.let(editing::restore).orEmpty() }

    fun archive(item: Item) =
        model.act(Notice(R.string.notice_archived, item.title)) { data.items[item.id]?.let(editing::archive).orEmpty() }

    fun schedule(
        ids: Set<String>,
        day: LocalDate,
    ) = model.act { editing.schedule(ids.mapNotNull(data.items::get), day) }

    /** Each line of [text] becomes a line of the list; "Вернуть" takes a long paste back. */
    fun addLines(
        text: String,
        listId: String?,
    ) = model.act(Notice(R.string.notice_added, "")) { editing.add(text, listId).map(::put) }

    fun startSession(list: Item) =
        model.act { if (planner.openSession(list) == null) listOf(put(editing.startSession(list))) else emptyList() }

    fun arrange(ids: List<String>) = model.act { editing.arrange(ids) }

    fun leaveToday(
        sessionId: String,
        name: String,
    ) = model.act(Notice(R.string.notice_left, name)) {
        val session = data.sessions[sessionId]
        val closing =
            data.runs.values.filter { it.key == session?.key }.flatMap { run ->
                Tick.rootOf(data, run)?.let { timers.finish(run, it, now) } ?: timers.discard(run)
            }
        val after = Moment(data.apply(closing), now, zone)
        if (session == null) emptyList() else closing + after.editing.leaveSession(session)
    }

    fun extend(
        at: RowRef,
        end: LocalTime,
    ) = on(at) { _, line -> editing.extend(line, at.day, end) }

    /** The planned time ends now: the deed is done and only the time that really passed is written. */
    fun finishSlot(at: RowRef) =
        on(at, cheer = true) { root, line ->
            val start = line.time?.let { LocalDateTime(at.day, it.start).toInstant(zone) } ?: now
            val done = marking.set(root, line, MarkState.DONE, at.day)
            val after = Moment(data.apply(done), now, zone)
            val row = after.root(at)
            val again = row?.find(at.lineId)
            val seconds = (now - start).inWholeSeconds.coerceAtLeast(0)
            done +
                if (row == null ||
                    again == null
                ) {
                    emptyList()
                } else {
                    after.marking.time(row, again, seconds, at.day, ::newId)
                }
        }

    /** Saves what the form holds and removes what was taken out of it. */
    fun saveBranch(
        items: List<Item>,
        removed: Set<String>,
    ) = model.act { settled(editing.save(items, removed), items.firstOrNull()?.id) }

    /** Finds the row for an item seen on a list or on its own page. */
    fun refOf(
        moment: Moment,
        item: Item,
    ): RowRef {
        val root = moment.planner.rootOf(item)
        val line = root.findItem(item.id) ?: root
        return refOf(root, line, moment.today)
    }
}
