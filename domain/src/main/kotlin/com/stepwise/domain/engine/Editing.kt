package com.stepwise.domain.engine

import com.stepwise.domain.model.Change
import com.stepwise.domain.model.Data
import com.stepwise.domain.model.DayOrder
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.GoalEntry
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Keys
import com.stepwise.domain.model.Metric
import com.stepwise.domain.model.Move
import com.stepwise.domain.model.Plan
import com.stepwise.domain.model.Session
import com.stepwise.domain.model.drop
import com.stepwise.domain.model.put
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** Changes to the deeds, lists and goals themselves. Undo is [Data.undoOf] of what these return. */
class Editing(
    private val data: Data,
    private val today: LocalDate,
    private val newId: () -> String,
) {
    /** One line of [text] is one deed: blank lines and numbers or dashes in front are left out. */
    fun add(
        text: String,
        parentId: String?,
        template: (Item) -> Item = { it },
    ): List<Item> {
        val start = nextPosition(parentId)
        return linesOf(text).mapIndexed { at, title ->
            template(
                Item(
                    id = newId(),
                    title = title.take(MAX_TITLE),
                    createdOn = today,
                    parentId = parentId,
                    position =
                        start + at,
                ),
            )
        }
    }

    fun nextPosition(parentId: String?): Double = (siblings(parentId).maxOfOrNull { it.position } ?: -1.0) + 1

    private fun siblings(parentId: String?): List<Item> =
        if (parentId == null) data.children(null) else data.childrenWithArchived(parentId)

    /** Moves one occurrence; a deed that comes once simply gets the new date. */
    fun move(
        line: Line,
        toDay: LocalDate,
        shift: Boolean = false,
    ): List<Change> {
        val item = line.item
        val isOnce = line.key == Keys.ONCE
        val order = data.orders[toDay.toString()]?.let { it.copy(ids = it.ids - line.id) }
        val changes =
            if (isOnce && item.schedule.due == null) {
                listOf(put(item.copy(schedule = item.schedule.copy(date = toDay)))) + forgetMove(item)
            } else {
                listOf(put(Move(item.id, line.key, toDay, shift)))
            }
        return changes + listOfNotNull(order?.let(::put))
    }

    fun schedule(
        items: List<Item>,
        day: LocalDate,
    ): List<Change> =
        items.flatMap { listOf(put(it.copy(schedule = it.schedule.copy(date = day, due = null)))) + forgetMove(it) }

    /** Saves what a form holds. A new date wins over an earlier "Перенести". */
    fun save(
        items: List<Item>,
        removed: Set<String>,
    ): List<Change> {
        val gone = removed.mapNotNull(data.items::get).flatMap { delete(it) }
        val changed = items.filter { data.items[it.id] != it }.map(::withPlan)
        val redated =
            changed.filter { item ->
                val old = data.items[item.id]?.schedule
                old != null && (old.date != item.schedule.date || old.due != item.schedule.due)
            }
        val replanned = changed.filter { isReplanned(it) }.flatMap(::forgetPlaces)
        return gone + changed.map(::put) + redated.flatMap(::forgetMove) + replanned
    }

    /** The days behind keep the plan they had, so a new repeat does not change what was missed. */
    private fun withPlan(item: Item): Item {
        val old = data.items[item.id] ?: return item
        val isSame =
            old.schedule.copy(time = item.schedule.time, remind = item.schedule.remind, showBefore = null) ==
                item.schedule.copy(showBefore = null)
        val isNew = old.createdOn >= today || old.earlier.lastOrNull()?.until == today
        if (isSame || isNew || old.schedule.repeat == null) return item.copy(earlier = old.earlier)
        return item.copy(earlier = (old.earlier + Plan(today, old.schedule)).takeLast(MAX_PLANS))
    }

    fun pause(
        item: Item,
        isOn: Boolean,
    ): List<Change> =
        listOf(put(if (isOn) item.copy(pausedOn = today) else back(item, item.pausedOn).copy(pausedOn = null)))

    /** While it was put away since [since] nothing was missed. */
    private fun back(
        item: Item,
        since: LocalDate?,
    ): Item {
        if (since == null || since >= today || item.schedule.repeat == null) return item
        val before = item.earlier.filter { it.until <= since }
        val then = Plan(since, item.scheduleOn(since.plusDays(-1)))
        return item.copy(earlier = (before + then + Plan(today)).distinctBy { it.until }.takeLast(MAX_PLANS))
    }

    private fun isReplanned(item: Item): Boolean {
        val old = data.items[item.id]?.schedule
        return old?.repeat != null && (old.date != item.schedule.date || old.repeat != item.schedule.repeat)
    }

    /** A new start or repeat is a new plan: days that were moved and not marked stand where it puts them. */
    private fun forgetPlaces(item: Item): List<Change> =
        (listOf(item) + data.children(item.id))
            .flatMap { data.movesOf(it.id) }
            .filter { data.mark(it.itemId, it.key) == null && it.key != Keys.ONCE }
            .map(::drop)

    /** The date of a deed that comes once is its own; an earlier move or a longer time no longer matters. */
    private fun forgetMove(item: Item): List<Change> = listOfNotNull(data.move(item.id, Keys.ONCE)?.let(::drop))

    /** Deletes the whole branch. What has history stays as a tombstone, so goals keep what was earned. */
    fun delete(
        item: Item,
        keepLines: Boolean = false,
    ): List<Change> {
        val lines = data.childrenWithArchived(item.id)
        val freed =
            if (keepLines) {
                lines.map {
                    put(it.copy(parentId = null, goalId = it.goalId ?: item.goalId))
                }
            } else {
                emptyList()
            }
        val branch = if (keepLines) listOf(item) else branch(item)
        val ids = branch.map { it.id }.toSet()
        val attached =
            data.items.values
                .filter { it.attachedListId in ids }
                .map { put(it.copy(attachedListId = null)) }
        val runs =
            data.runs.values
                .filter { it.itemId in ids || it.unitId in ids }
                .map(::drop)
        val moves =
            data.moves.values
                .filter { it.itemId in ids }
                .map(::drop)
        return freed + attached + runs + moves +
            branch.map { if (hasHistory(it)) put(it.copy(deletedOn = today)) else drop(it) }
    }

    fun archive(item: Item): List<Change> =
        data.runs.values
            .filter { it.unitId == item.id }
            .map(::drop) + put(item.copy(archivedOn = today))

    /** What holds the item comes back with it, otherwise it would stay out of sight. */
    fun restore(item: Item): List<Change> =
        (listOf(item) + data.ancestors(item).filter { it.archivedOn != null && it.deletedOn == null })
            .map { put(back(it, it.archivedOn).copy(archivedOn = null)) }

    /** A copy with everything inside and no history. */
    fun copy(
        item: Item,
        title: String,
    ): List<Item> {
        val ids = branch(item).associate { it.id to newId() }
        return branch(item).map { old ->
            val isTop = old.id == item.id
            old.copy(
                id = ids.getValue(old.id),
                title = if (isTop) title else old.title,
                parentId = if (isTop) old.parentId else ids[old.parentId],
                position = if (isTop) nextPosition(old.parentId) else old.position,
                createdOn = today,
                archivedOn = null,
                earlier = emptyList(),
            )
        }
    }

    fun deleteGoal(goal: Goal): List<Change> {
        val links =
            data.items.values.filter { it.goalId == goal.id }.map {
                put(
                    it.copy(
                        goalId = null,
                        goalAmount = null,
                        area =
                            it.area ?: goal.area,
                    ),
                )
            }
        val used =
            data.marks.values.any { it.goalId == goal.id } || data.goalEntries.values.any { it.goalId == goal.id }
        return links + if (used) put(goal.copy(deletedOn = today)) else drop(goal)
    }

    /** Links deeds to a goal from today; what was done before stays where it was. */
    fun link(
        items: List<Item>,
        goalId: String?,
    ): List<Change> =
        items.map {
            put(
                it.copy(
                    goalId = goalId,
                    goalAmount =
                        it.goalAmount.takeIf { _ ->
                            it.goalId ==
                                goalId
                        },
                ),
            )
        }

    fun nextGoalPosition(): Double = (data.goals.values.maxOfOrNull { it.position } ?: -1.0) + 1

    /** Saves a goal with what the person already had. [helpers] are linked, [stages] become deeds without a date. */
    fun saveGoal(
        goal: Goal,
        start: Double?,
        stages: List<String> = emptyList(),
        helpers: Set<String> = emptySet(),
    ): List<Change> {
        val old = data.goalEntries[Gain.startId(goal.id)]
        val had = start?.takeIf { it != 0.0 && goal.metric in COUNTED }
        val entry =
            if (had == null) {
                listOfNotNull(old?.let(::drop))
            } else {
                listOf(put(GoalEntry(Gain.startId(goal.id), goal.id, old?.day ?: goal.createdOn, had)))
            }
        val lines =
            if (goal.metric == Metric.STAGES) {
                add(stages.joinToString("\n"), null) { it.copy(goalId = goal.id) }
            } else {
                emptyList()
            }
        val time =
            if (goal.metric == Metric.TIME &&
                data.goals[goal.id]?.metric == Metric.NONE
            ) {
                earlierTime(goal)
            } else {
                emptyList()
            }
        return listOf(put(goal)) + entry + time + lines.map(::put) + link(helpers.mapNotNull(data.items::get), goal.id)
    }

    /** A goal without a count that starts to count hours gets those its deeds have taken already. */
    private fun earlierTime(goal: Goal): List<Change> {
        val progress = Progress(data)
        return data.entries.values
            .filter { it.goalId == null && progress.isPart(it.itemId, goal) }
            .map { put(it.copy(goalId = goal.id)) }
    }

    /** Kilometres can't turn into euros: once something is counted, what is counted stays. */
    fun canRecount(goal: Goal): Boolean = goal.metric == Metric.NONE || Progress(data).of(goal).gains.isEmpty()

    /** A number typed straight into the goal; null takes the entry away. */
    fun goalAmount(
        goal: Goal,
        amount: Double?,
        entryId: String? = null,
    ): List<Change> {
        val old = entryId?.let(data.goalEntries::get)
        return when {
            amount == null -> listOfNotNull(old?.let(::drop))
            old == null && amount == 0.0 -> emptyList()
            old != null -> listOf(put(old.copy(amount = amount)))
            else -> listOf(put(GoalEntry(newId(), goal.id, today, amount)))
        }
    }

    fun startSession(list: Item): Session = Session(newId(), list.id, today)

    /** Takes a started list out of Today. What was done of it stays in the history; an untouched start is forgotten. */
    fun leaveSession(session: Session): List<Change> =
        listOf(if (data.marks.values.any { it.key == session.key }) put(session.copy(isLeft = true)) else drop(session))

    fun orderDay(
        day: LocalDate,
        ids: List<String>,
    ): List<Change> = listOf(put(DayOrder(day, ids)))

    /** Puts the items a person sees into a new order; the ones out of sight keep their places between them. */
    fun arrange(ids: List<String>): List<Change> {
        val parentId = ids.firstOrNull()?.let(data.items::get)?.parentId
        val all = siblings(parentId)
        val known = all.map { it.id }.toSet()
        val queue = ids.filter { it in known }.iterator()
        val seen = ids.toSet()
        return reorder(all.map { if (it.id in seen) data.items.getValue(queue.next()) else it })
    }

    /** Ends the planned time of this occurrence at another moment. */
    fun extend(
        line: Line,
        day: LocalDate,
        end: LocalTime,
    ): List<Change> =
        listOf(
            put(
                data.move(line.item.id, line.key)?.copy(end = end)
                    ?: Move(line.item.id, line.key, line.planned ?: day, end = end),
            ),
        )

    /** Gives [items] the order they stand in; only the ones that changed place are written. */
    fun reorder(items: List<Item>): List<Change> =
        items.mapIndexedNotNull { at, item ->
            put(item.copy(position = at.toDouble())).takeIf {
                item.position !=
                    at.toDouble()
            }
        }

    private fun branch(item: Item): List<Item> = listOf(item) + data.childrenWithArchived(item.id).flatMap(::branch)

    private fun hasHistory(item: Item): Boolean = branch(item).any { data.marksOf(it.id).isNotEmpty() }

    companion object {
        private const val MAX_TITLE = 1000
        private const val MAX_PLANS = 50
        private val COUNTED = setOf(Metric.TIME, Metric.TIMES, Metric.AMOUNT, Metric.MONEY)
        private val BULLET = Regex("""^\s*(?:(?:[-–—•*·]+(?=\s)|\d{1,4}[.)](?=\s)|\[[ xXхХ]?]|[☐☑✓✔])\s*)+(?=\S)""")

        fun linesOf(text: String): List<String> =
            text.lines().map { it.replaceFirst(BULLET, "").trim() }.filter { it.isNotEmpty() }
    }
}
