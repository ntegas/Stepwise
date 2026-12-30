package com.stepwise.domain.model

import kotlinx.datetime.LocalDate
import kotlin.reflect.KClass

sealed interface Change {
    data class Put(
        val record: Record,
    ) : Change

    data class Drop(
        val type: KClass<out Record>,
        val id: String,
    ) : Change
}

fun put(record: Record): Change = Change.Put(record)

fun drop(record: Record): Change = Change.Drop(record::class, record.id)

/**
 * Everything the person has, at one moment. Immutable: an action turns it into a list of [Change]s,
 * and the same list is applied to memory and to the database. Engines only read it.
 */
class Data private constructor(
    private val tables: Map<KClass<out Record>, Map<String, Record>>,
) {
    val items: Map<String, Item> = table()
    val marks: Map<String, Mark> = table()
    val entries: Map<String, TimeEntry> = table()
    val runs: Map<String, TimerRun> = table()
    val moves: Map<String, Move> = table()
    val orders: Map<String, DayOrder> = table()
    val sessions: Map<String, Session> = table()
    val goals: Map<String, Goal> = table()
    val goalEntries: Map<String, GoalEntry> = table()
    val pulse: Pulse? = table<Pulse>()[Pulse.ID]
    val settings: Settings = table<Settings>()[Settings.ID] ?: Settings()

    val all: List<Record> get() = tables.values.flatMap { it.values }

    private val childrenOf: Map<String?, List<Item>> by lazy {
        items.values
            .filter { it.deletedOn == null }
            .sortedWith(ORDER)
            .groupBy { it.parentId }
    }
    private val marksOf: Map<String, List<Mark>> by lazy { marks.values.groupBy { it.itemId } }
    private val movesOf: Map<String, List<Move>> by lazy { moves.values.groupBy { it.itemId } }
    private val marksOn: Map<LocalDate, List<Mark>> by lazy { marks.values.groupBy { it.day } }
    private val deletedOf: Map<String?, List<Item>> by lazy {
        items.values
            .filter { it.deletedOn != null }
            .sortedWith(ORDER)
            .groupBy { it.parentId }
    }
    private val entriesOf: Map<String, List<TimeEntry>> by lazy {
        entries.values.groupBy { Mark.idOf(it.itemId, it.key) }
    }
    private val entriesOfUnit: Map<String, List<TimeEntry>> by lazy {
        entries.values.groupBy { Mark.idOf(it.unitId, it.unitKey) }
    }

    /** Steps of a deed, lines of a list, or the top level for null; archived ones are left out. */
    fun children(parentId: String?): List<Item> = childrenOf[parentId].orEmpty().filter { it.archivedOn == null }

    /** The same with archived items, for deleting and copying a whole branch. */
    fun childrenWithArchived(parentId: String): List<Item> = childrenOf[parentId].orEmpty()

    /** Deleted ones that are still needed by the history. */
    fun deletedChildren(parentId: String): List<Item> = deletedOf[parentId].orEmpty()

    fun parent(item: Item): Item? = item.parentId?.let(items::get)

    fun marksOf(itemId: String): List<Mark> = marksOf[itemId].orEmpty()

    fun marksOn(day: LocalDate): List<Mark> = marksOn[day].orEmpty()

    fun movesOf(itemId: String): List<Move> = movesOf[itemId].orEmpty()

    fun mark(
        itemId: String,
        key: String,
    ): Mark? = marks[Mark.idOf(itemId, key)]

    fun move(
        itemId: String,
        key: String,
    ): Move? = moves[Mark.idOf(itemId, key)]

    fun entriesOfUnit(
        unitId: String,
        unitKey: String,
    ): List<TimeEntry> = entriesOfUnit[Mark.idOf(unitId, unitKey)].orEmpty()

    /** Time written on this very line, without its steps. */
    fun entriesOf(
        itemId: String,
        key: String,
    ): List<TimeEntry> = entriesOf[Mark.idOf(itemId, key)].orEmpty()

    fun ancestors(item: Item): Sequence<Item> = generateSequence(parent(item)) { parent(it) }.take(MAX_DEPTH)

    /** Done and not coming again. */
    fun isClosed(item: Item): Boolean =
        item.schedule.repeat == null && mark(item.id, Keys.ONCE)?.state == MarkState.DONE

    /** True when neither the item nor anything that holds it is archived, deleted or paused. */
    fun isActive(item: Item): Boolean = (sequenceOf(item) + ancestors(item)).all { it.isLive && it.pausedOn == null }

    fun apply(changes: List<Change>): Data {
        if (changes.isEmpty()) return this
        val next = tables.toMutableMap()
        for ((type, group) in changes.groupBy(::typeOf)) {
            val table = next[type].orEmpty().toMutableMap()
            for (change in group) {
                when (change) {
                    is Change.Put -> table[change.record.id] = change.record
                    is Change.Drop -> table.remove(change.id)
                }
            }
            next[type] = table
        }
        return Data(next)
    }

    /** The changes that bring this state back after [changes] have been applied to it. */
    fun undoOf(changes: List<Change>): List<Change> =
        changes
            .distinctBy { typeOf(it) to idOf(it) }
            .map { change ->
                val type = typeOf(change)
                val id = idOf(change)
                tables[type]?.get(id)?.let(::put) ?: Change.Drop(type, id)
            }

    private inline fun <reified T : Record> table(): Map<String, T> {
        @Suppress("UNCHECKED_CAST")
        return tables[T::class].orEmpty() as Map<String, T>
    }

    companion object {
        /** A deed, a day, an exercise, and the list that may hold the deed. */
        private const val MAX_DEPTH = 8
        private val ORDER = compareBy<Item>({ it.position }, { it.createdOn }, { it.id })

        val EMPTY = Data(emptyMap())

        fun of(records: Iterable<Record>): Data =
            Data(records.groupBy { it::class }.mapValues { (_, list) -> list.associateBy { it.id } })

        private fun typeOf(change: Change): KClass<out Record> =
            when (change) {
                is Change.Put -> change.record::class
                is Change.Drop -> change.type
            }

        private fun idOf(change: Change): String =
            when (change) {
                is Change.Put -> change.record.id
                is Change.Drop -> change.id
            }
    }
}
