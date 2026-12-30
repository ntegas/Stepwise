package com.stepwise.data

import android.content.Context
import com.stepwise.domain.Backup
import com.stepwise.domain.model.Change
import com.stepwise.domain.model.Data
import com.stepwise.domain.model.DayOrder
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.GoalEntry
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Mark
import com.stepwise.domain.model.Move
import com.stepwise.domain.model.Pulse
import com.stepwise.domain.model.Record
import com.stepwise.domain.model.Session
import com.stepwise.domain.model.Settings
import com.stepwise.domain.model.TimeEntry
import com.stepwise.domain.model.TimerRun
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.SerializationException
import kotlin.reflect.KClass

/**
 * The only door to the person's data. Everything is kept in memory as one immutable [Data]; every change is
 * written to the database first and becomes visible only after that, so the screen never shows what was not saved.
 */
class Store internal constructor(
    private val records: RecordDao,
) {
    private val lock = Mutex()
    private val state = MutableStateFlow<Data?>(null)

    /** Null until [load] has finished. */
    val data: StateFlow<Data?> = state.asStateFlow()

    suspend fun load(): Data = lock.withLock { state.value ?: read().also { state.value = it } }

    /**
     * Applies what [decide] makes of the current data and returns the changes that undo it.
     * Decisions go one after another, so two quick taps never work with the same old state.
     */
    suspend fun update(decide: (Data) -> List<Change>): List<Change> {
        load()
        return lock.withLock {
            val before = checkNotNull(state.value)
            val changes = decide(before)
            if (changes.isEmpty()) return@withLock emptyList()
            write(changes)
            state.value = before.apply(changes)
            before.undoOf(changes)
        }
    }

    private suspend fun read(): Data = Data.of(records.all().mapNotNull(::decode))

    /** A row that cannot be read is left in the database and out of the app, instead of losing all the rest. */
    private fun decode(row: RecordRow): Record? =
        try {
            Backup.json.decodeFromString(Record.serializer(), row.body)
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    private suspend fun write(changes: List<Change>) {
        val last =
            changes.associateBy { change ->
                when (change) {
                    is Change.Put -> nameOf(change.record::class) to change.record.id
                    is Change.Drop -> nameOf(change.type) to change.id
                }
            }
        val rows =
            last.mapNotNull { (key, change) ->
                (change as? Change.Put)?.let {
                    RecordRow(key.first, key.second, Backup.json.encodeToString(Record.serializer(), it.record))
                }
            }
        records.write(rows, last.filterValues { it is Change.Drop }.keys.toList())
    }

    private fun nameOf(type: KClass<out Record>): String = NAMES.getValue(type)

    companion object {
        /** Names live in the database, so a renamed class keeps its old name here. */
        private val NAMES: Map<KClass<out Record>, String> =
            mapOf(
                Item::class to "item",
                Mark::class to "mark",
                TimeEntry::class to "time",
                TimerRun::class to "run",
                Move::class to "move",
                DayOrder::class to "order",
                Session::class to "session",
                Goal::class to "goal",
                GoalEntry::class to "goalEntry",
                Pulse::class to "pulse",
                Settings::class to "settings",
            )

        fun open(context: Context): Store = Store(StepwiseDb.open(context).records())
    }
}
