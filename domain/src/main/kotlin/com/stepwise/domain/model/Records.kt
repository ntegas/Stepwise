package com.stepwise.domain.model

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlin.time.Instant

enum class MarkState { PARTIAL, DONE }

enum class Review { FORGOTTEN, REMEMBERED }

/**
 * The person's answer for one occurrence of an item. "Not done" is the absence of a mark.
 * [goalId] and [amount] are what this mark gave at that moment, so later edits keep the past as it was.
 */
@Serializable
@SerialName("mark")
data class Mark(
    val itemId: String,
    val key: String,
    val day: LocalDate,
    val state: MarkState,
    /** True when it counts as one thing done that day; a step inside a marked deed does not. */
    val unit: Boolean,
    val goalId: String? = null,
    val amount: Double? = null,
    /** The last day a line of a list shown in parts was learnt; starts the wait before a review. */
    val learnedOn: LocalDate? = null,
    val review: Review? = null,
    val reviewedOn: LocalDate? = null,
    /** Partly done because a timer ended, not because the person said so: the next tap means "done". */
    val byTimer: Boolean = false,
) : Record {
    override val id: String get() = idOf(itemId, key)

    companion object {
        fun idOf(
            itemId: String,
            key: String,
        ) = "$itemId|$key"
    }
}

enum class TimeSource { TIMER, SLOT, MANUAL }

/** A piece of time spent on one occurrence. [start] is absent when the person typed the amount. */
@Serializable
@SerialName("time")
data class TimeEntry(
    override val id: String,
    val itemId: String,
    val key: String,
    val unitId: String,
    val unitKey: String,
    val day: LocalDate,
    val seconds: Long,
    val source: TimeSource,
    val start: Instant? = null,
    val goalId: String? = null,
) : Record

@Serializable
data class Stretch(
    val start: Instant,
    val seconds: Long,
)

/** A timer that has been started and not finished yet. Several can run together. */
@Serializable
@SerialName("run")
data class TimerRun(
    val itemId: String,
    val key: String,
    val unitId: String,
    val unitKey: String,
    val day: LocalDate,
    /** Counts down from here; null counts up. */
    val target: Long? = null,
    val markAtEnd: Boolean = true,
    /** Null while paused. */
    val runningSince: Instant? = null,
    val past: List<Stretch> = emptyList(),
    /** When the person last touched the timer or confirmed it still runs. */
    val confirmedAt: Instant,
) : Record {
    override val id: String get() = Mark.idOf(itemId, key)

    fun elapsed(now: Instant): Long =
        past.sumOf { it.seconds } + (runningSince?.let { (now - it).inWholeSeconds.coerceAtLeast(0) } ?: 0)
}

/** One occurrence moved to another day. [shift] pulls the following days of a circle along. */
@Serializable
@SerialName("move")
data class Move(
    val itemId: String,
    val key: String,
    val toDay: LocalDate,
    val shift: Boolean = false,
    /** A new end of the planned time, for this occurrence only. */
    val end: LocalTime? = null,
) : Record {
    override val id: String get() = Mark.idOf(itemId, key)
}

/** The person's own order of Today, for that day only. */
@Serializable
@SerialName("order")
data class DayOrder(
    val day: LocalDate,
    val ids: List<String>,
) : Record {
    override val id: String get() = day.toString()
}

/** One start of a list that is done "whenever I want". */
@Serializable
@SerialName("session")
data class Session(
    override val id: String,
    val listId: String,
    val day: LocalDate,
    /** Taken out of Today with something marked: it stands in the history and nowhere else. */
    val isLeft: Boolean = false,
) : Record {
    val key: String get() = Keys.session(id)
}

enum class Metric { TIME, TIMES, AMOUNT, MONEY, STAGES, NONE }

/** How something is counted: the only thing the words about it depend on. */
data class Measure(
    val metric: Metric,
    val unit: String = "",
) {
    /** Half a time or half a stage does not exist. */
    val isWhole: Boolean get() = metric == Metric.TIMES || metric == Metric.STAGES || metric == Metric.NONE
}

@Serializable
@SerialName("goal")
data class Goal(
    override val id: String,
    val title: String,
    val createdOn: LocalDate,
    val area: Area? = null,
    val note: String = "",
    val metric: Metric = Metric.NONE,
    /** Hours, times, units or money, depending on [metric]. */
    val target: Double? = null,
    val unit: String = "",
    val deadline: LocalDate? = null,
    val position: Double = 0.0,
    val pausedOn: LocalDate? = null,
    val reachedOn: LocalDate? = null,
    val archivedOn: LocalDate? = null,
    val deletedOn: LocalDate? = null,
) : Record {
    val isLive: Boolean get() = deletedOn == null && archivedOn == null
    val accepts: Boolean get() = isLive && pausedOn == null
    val measure: Measure get() = Measure(metric, unit)
}

/** A number added to a goal by hand, not through a deed. Can be negative for money taken back. */
@Serializable
@SerialName("goalEntry")
data class GoalEntry(
    override val id: String,
    val goalId: String,
    val day: LocalDate,
    val amount: Double,
) : Record

/** When the app last marked deeds by itself, see [com.stepwise.domain.engine.Tick]. */
@Serializable
@SerialName("pulse")
data class Pulse(
    val at: Instant,
) : Record {
    override val id: String get() = ID

    companion object {
        const val ID = "pulse"
    }
}

enum class ThemeMode { SYSTEM, LIGHT, DARK }

@Serializable
@SerialName("settings")
data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    /** A language tag, or null to follow the phone. */
    val language: String? = null,
    val firstDayOfWeek: DayOfWeek = DayOfWeek.MONDAY,
    val showBefore: Int? = Schedule.DEFAULT_SHOW_BEFORE,
    /** False silences every reminder and question at once; running timers still show. */
    val remind: Boolean = true,
    val ask: Boolean = true,
    val timerSound: Boolean = true,
    val currency: String = "€",
    val welcomed: Boolean = false,
) : Record {
    override val id: String get() = ID

    companion object {
        const val ID = "settings"
    }
}

/** Occurrence keys: which "time" of an item a mark, a time entry or a timer belongs to. */
object Keys {
    const val ONCE = "once"
    private const val SESSION = "s:"

    fun day(date: LocalDate): String = date.toString()

    fun session(id: String): String = SESSION + id

    fun sessionId(key: String): String? = key.takeIf { it.startsWith(SESSION) }?.removePrefix(SESSION)

    fun dateOf(key: String): LocalDate? = key.takeIf { it != ONCE && !it.startsWith(SESSION) }?.let(LocalDate::parse)
}
