package com.stepwise.app

import com.stepwise.app.phone.Door
import com.stepwise.data.Store
import com.stepwise.domain.engine.Editing
import com.stepwise.domain.engine.Line
import com.stepwise.domain.engine.Marking
import com.stepwise.domain.engine.Planner
import com.stepwise.domain.engine.Signal
import com.stepwise.domain.engine.Tick
import com.stepwise.domain.engine.Timers
import com.stepwise.domain.model.Change
import com.stepwise.domain.model.Data
import com.stepwise.domain.model.TimerRun
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import java.util.concurrent.ConcurrentLinkedQueue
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

    /** A row of yesterday holds only what was marked, so a line that is not in it any more answers for itself. */
    fun root(at: RowRef): Line? {
        val whole = data.items[at.rootId]?.let { planner.line(it, at.rootKey, at.day) }
        if (whole?.find(at.lineId) != null) return whole
        return ownLine(at) ?: whole
    }

    private fun ownLine(at: RowRef): Line? {
        val key = at.lineId.substringAfter('|', "")
        val item = data.items[at.lineId.substringBefore('|')]?.takeIf { it.isLive && key.isNotEmpty() }
        return item?.takeIf { planner.isKeyOf(it, key) }?.let { planner.line(it, key, at.day) }
    }
}

@OptIn(ExperimentalUuidApi::class)
fun newId(): String = Uuid.random().toString()

/** Names one line of one row of one day, for a tap that is carried out a moment later. */
@Serializable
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

fun refOf(run: TimerRun) = RowRef(run.unitId, run.unitKey, run.id, run.day)

/** "Удалено: Бокс · Вернуть" */
data class Notice(
    val text: Int,
    val name: String,
    val undo: List<Change> = emptyList(),
)

/** A countdown that has just reached zero. */
data class Ended(
    val run: TimerRun,
    val name: String,
    /** It ended while the app was closed: the notification has sounded already. */
    val isPast: Boolean = false,
)

/** What time has done by itself and the person may not have seen. */
sealed interface News {
    data class CountdownOver(
        val ended: Ended,
    ) : News

    /** Nobody answered whether the timer still runs. */
    data class TimerStopped(
        val run: TimerRun,
        val name: String,
    ) : News

    data class Marked(
        val signal: Signal,
    ) : News
}

/** What is common to all pages. Lives as long as the process; pages only show it and call [Actions]. */
class AppModel(
    private val store: Store,
    private val scope: CoroutineScope,
    private val clock: () -> Instant = { Clock.System.now() },
    val zone: () -> TimeZone = { TimeZone.currentSystemDefault() },
) {
    val data: StateFlow<Data?> = store.data
    val today: LocalDate get() = clock().toLocalDateTime(zone()).date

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

    @Volatile var isOnScreen = false

    private val news = ConcurrentLinkedQueue<News>()

    private val doorState = MutableStateFlow<Door?>(null)

    /** The place a notification or the widget asked for; the pages go there and call [entered]. */
    val door: StateFlow<Door?> = doorState.asStateFlow()

    fun enter(door: Door) {
        doorState.value = door
    }

    fun entered() {
        doorState.value = null
    }

    /** Actions wait for each other, so what was typed last is also saved last. */
    private val queue = Channel<suspend () -> Unit>(Channel.UNLIMITED)

    init {
        scope.launch { for (step in queue) step() }
    }

    fun start() {
        scope.launch {
            load()
        }
    }

    /** One step of the clock while the app is on screen. */
    suspend fun beat() {
        // After a failure the person decides when to try again.
        if (failedState.value == null) guarded({ failedState.value = null }) { tick() }
    }

    /** For the widget, which is drawn without any page. */
    suspend fun load() = guarded({ start() }) { store.load() }

    /** Does what time has brought while the app was closed. */
    suspend fun wake() =
        guarded({ start() }) {
            store.load()
            tick()
        }

    /** Everything that happened by itself since the last call. */
    fun takeNews(): List<News> = generateSequence { news.poll() }.toList()

    /** Waits until everything asked for so far has been saved. */
    suspend fun settled() {
        val done = CompletableDeferred<Unit>()
        queue.trySend { done.complete(Unit) }
        done.await()
    }

    private suspend fun tick() {
        val at = clock()
        val before = store.data.value ?: return
        val isNewMinute = at.epochSeconds / MINUTE != tickedMinute
        val isOver = before.runs.values.any { run -> endOf(run)?.let { it <= at } == true }
        if (isNewMinute || before.runs.values.any { it.runningSince != null }) nowState.value = at
        if (!isNewMinute && !isOver) return
        withContext(Dispatchers.Default) {
            var tick: Tick? = null
            var from = before
            store.update {
                from = it
                Tick(it, at, zone()).also { made -> tick = made }.changes()
            }
            tell(from, at, tick?.marked.orEmpty())
        }
        tickedMinute = at.epochSeconds / MINUTE
    }

    private fun tell(
        before: Data,
        at: Instant,
        marked: List<Signal>,
    ) {
        news += marked.map { News.Marked(it) }
        for (run in before.runs.values.filter { run -> endOf(run)?.let { it <= at } == true }) {
            val name = before.items[run.itemId]?.title ?: continue
            if (Timers.endsAt(run)?.let { it <= at } == true) {
                val ended = Ended(run, name, isPast = !isOnScreen)
                endedState.value = ended
                news += News.CountdownOver(ended)
            } else {
                news += News.TimerStopped(run, name)
            }
        }
    }

    private fun endOf(run: TimerRun): Instant? = listOfNotNull(Timers.endsAt(run), Timers.stopsAt(run)).minOrNull()

    fun act(
        notice: Notice? = null,
        cheer: String? = null,
        decide: Moment.() -> List<Change>,
    ) = actTelling({ notice }, cheer, decide)

    /** [notice] is chosen by what was there before the change. */
    fun actTelling(
        notice: Moment.() -> Notice?,
        cheer: String? = null,
        decide: Moment.() -> List<Change>,
    ) {
        queue.trySend { guarded({ actTelling(notice, cheer, decide) }) { save(notice, cheer, decide) } }
    }

    private suspend fun save(
        notice: Moment.() -> Notice?,
        cheer: String?,
        decide: Moment.() -> List<Change>,
    ) {
        val at = clock()
        var said: Notice? = null
        val undo =
            store.update {
                val before = Moment(it, at, zone())
                said = before.notice()
                before.decide()
            }
        nowState.value = at
        cheeredState.value = cheer
        if (undo.isNotEmpty()) noticeState.value = said?.copy(undo = undo)
        failedState.value = null
    }

    @Suppress("TooGenericExceptionCaught") // A full disk and a broken database look different on every phone.
    private suspend fun guarded(
        again: () -> Unit,
        work: suspend () -> Unit,
    ) {
        try {
            work()
        } catch (stop: CancellationException) {
            throw stop
        } catch (_: Exception) {
            failedState.value = again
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

    private companion object {
        const val MINUTE = 60L
    }
}
