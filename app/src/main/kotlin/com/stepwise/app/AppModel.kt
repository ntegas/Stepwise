package com.stepwise.app

import com.stepwise.data.Store
import com.stepwise.domain.engine.Editing
import com.stepwise.domain.engine.Line
import com.stepwise.domain.engine.Marking
import com.stepwise.domain.engine.Planner
import com.stepwise.domain.engine.Tick
import com.stepwise.domain.engine.Timers
import com.stepwise.domain.model.Change
import com.stepwise.domain.model.Data
import com.stepwise.domain.model.TimerRun
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** The data and the clock at the moment of one action, with every engine ready to use. */
class Moment(
    val data: Data,
    val now: Instant,
    val zone: TimeZone,
) {
    val today: LocalDate = now.toLocalDateTime(zone).date
    val planner = Planner(data, today)
    val marking = Marking(data, today, zone)
    val timers = Timers(marking)
    val editing = Editing(data, today, ::newId)

    fun root(at: RowRef): Line? = data.items[at.rootId]?.let { planner.line(it, at.rootKey, at.day) }
}

@OptIn(ExperimentalUuidApi::class)
fun newId(): String = Uuid.random().toString()

/** Names one line of one row of one day, for a tap that is carried out a moment later. */
data class RowRef(
    val rootId: String,
    val rootKey: String,
    val lineId: String,
    val day: LocalDate,
)

fun refOf(
    root: Line,
    line: Line,
    day: LocalDate,
) = RowRef(root.item.id, root.key, line.id, day)

/** "Удалено: Бокс · Вернуть" */
data class Notice(
    val text: Int,
    val name: String,
    val undo: List<Change> = emptyList(),
)

/** A countdown that has just reached zero while the app was open. */
data class Ended(
    val run: TimerRun,
    val name: String,
)

/** What is common to all pages. Lives as long as the process; pages only show it and call [Actions]. */
class AppModel(
    private val store: Store,
    private val scope: CoroutineScope,
    private val clock: () -> Instant = { Clock.System.now() },
    val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    val data: StateFlow<Data?> = store.data

    private val nowState = MutableStateFlow(clock())
    val now: StateFlow<Instant> = nowState.asStateFlow()

    private val noticeState = MutableStateFlow<Notice?>(null)
    val notice: StateFlow<Notice?> = noticeState.asStateFlow()

    /** The line marked last: a word of joy stands under it until the next action. */
    private val cheeredState = MutableStateFlow<String?>(null)
    val cheered: StateFlow<String?> = cheeredState.asStateFlow()

    private val endedState = MutableStateFlow<Ended?>(null)
    val ended: StateFlow<Ended?> = endedState.asStateFlow()

    private val failedState = MutableStateFlow<(() -> Unit)?>(null)

    /** Set when the last change could not be saved; calling it tries again. */
    val failed: StateFlow<(() -> Unit)?> = failedState.asStateFlow()

    val actions = Actions(this)

    @Volatile private var tickedMinute = 0L

    fun start() {
        scope.launch {
            store.load()
            beat()
        }
    }

    /** One step of the clock while the app is on screen. */
    suspend fun beat() {
        val at = clock()
        val before = store.data.value ?: return
        val isNewMinute = at.epochSeconds / MINUTE != tickedMinute
        val isOver =
            before.runs.values.any { run ->
                listOfNotNull(Timers.endsAt(run), Timers.stopsAt(run)).any {
                    it <=
                        at
                }
            }
        if (isNewMinute || before.runs.values.any { it.runningSince != null }) nowState.value = at
        if (!isNewMinute && !isOver) return
        tickedMinute = at.epochSeconds / MINUTE
        store.update { Tick(it, at, zone()).changes() }
        val gone =
            before.runs.values.filter {
                it.target != null &&
                    it.id !in
                    store.data.value
                        ?.runs
                        .orEmpty()
            }
        gone.firstOrNull { run -> Timers.endsAt(run)?.let { it <= at } == true }?.let { run ->
            endedState.value = Ended(run, before.items[run.itemId]?.title.orEmpty())
        }
    }

    fun act(
        notice: Notice? = null,
        cheer: String? = null,
        decide: Moment.() -> List<Change>,
    ) {
        scope.launch { save(notice, cheer, decide) }
    }

    @Suppress("TooGenericExceptionCaught") // A full disk and a broken database look different on every phone.
    private suspend fun save(
        notice: Notice?,
        cheer: String?,
        decide: Moment.() -> List<Change>,
    ) {
        try {
            val at = clock()
            val undo = store.update { Moment(it, at, zone()).decide() }
            nowState.value = at
            cheeredState.value = cheer
            if (undo.isNotEmpty()) noticeState.value = notice?.copy(undo = undo)
            failedState.value = null
        } catch (stop: kotlinx.coroutines.CancellationException) {
            throw stop
        } catch (_: Exception) {
            failedState.value = { act(notice, cheer, decide) }
        }
    }

    fun undo() {
        val undo = noticeState.value?.undo ?: return
        noticeState.value = null
        act { undo }
    }

    fun dismissNotice() {
        noticeState.value = null
    }

    fun dismissEnded() {
        endedState.value = null
    }

    fun dismissFailed() {
        failedState.value = null
    }

    private companion object {
        const val MINUTE = 60L
    }
}
