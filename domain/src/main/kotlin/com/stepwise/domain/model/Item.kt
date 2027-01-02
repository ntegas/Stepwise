package com.stepwise.domain.model

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Everything the app stores is a [Record]; one id is unique inside one record type. */
@Serializable
sealed interface Record {
    val id: String
}

enum class ItemKind { DEED, LIST }

/** The eight standard spheres of life. Their order is the order on every screen. */
enum class Area { HEALTH, MONEY, CAREER, RELATIONSHIPS, FAMILY, EDUCATION, GROWTH, LIFESTYLE }

/**
 * The single building block: a deed, a step of a deed, a line of a list, or a list itself.
 * A step or a line is an [Item] whose [parentId] is the deed or the list that holds it.
 */
@Serializable
@SerialName("item")
data class Item(
    override val id: String,
    val title: String,
    val createdOn: LocalDate,
    val kind: ItemKind = ItemKind.DEED,
    val parentId: String? = null,
    val position: Double = 0.0,
    val note: String = "",
    val schedule: Schedule = Schedule(),
    val timer: TimerSpec? = null,
    val goalId: String? = null,
    /** What one "done" adds to an amount or money goal; null means it is typed after marking. */
    val goalAmount: Double? = null,
    /** Own sphere, used only while no goal is linked. */
    val area: Area? = null,
    val attachedListId: String? = null,
    val show: ListShow = ListShow.Hidden,
    val pausedOn: LocalDate? = null,
    val archivedOn: LocalDate? = null,
    /** A deleted item with history stays as a tombstone, so past progress never shrinks. */
    val deletedOn: LocalDate? = null,
    /** Repeats it had before, the oldest first: a past day is shown by the plan of that day. */
    val earlier: List<Plan> = emptyList(),
) : Record {
    val isList: Boolean get() = kind == ItemKind.LIST

    /** When the item was to come on [day]; null while it was put away. */
    fun scheduleOn(day: LocalDate): Schedule? = (earlier.firstOrNull { day < it.until } ?: return schedule).schedule

    val isLive: Boolean get() = deletedOn == null && archivedOn == null
}

/** A plan that held before the day [until]; without a [schedule] the item was paused or archived. */
@Serializable
data class Plan(
    val until: LocalDate,
    val schedule: Schedule? = null,
)

@Serializable
data class Schedule(
    /** The day to do it, or the first day when there is a repeat. */
    val date: LocalDate? = null,
    /** The day it must be ready by; exclusive with [date]. */
    val due: LocalDate? = null,
    /** How many days before [due] it shows up in Today; null means at once. */
    val showBefore: Int? = DEFAULT_SHOW_BEFORE,
    val time: TimeSlot? = null,
    val repeat: Repeat? = null,
    val until: Until = Until.Always,
    val remind: Remind? = null,
) {
    val isEmpty: Boolean get() = date == null && due == null && repeat == null

    companion object {
        const val DEFAULT_SHOW_BEFORE = 3
    }
}

/** A start time alone, or a slot from [start] to [end]. An end before the start is on the next day. */
@Serializable
data class TimeSlot(
    val start: LocalTime,
    val end: LocalTime? = null,
    val autoMark: Boolean = false,
    val ask: Boolean = true,
)

@Serializable
sealed interface Repeat {
    @Serializable
    @SerialName("every")
    data class EveryDays(
        val days: Int,
    ) : Repeat

    @Serializable
    @SerialName("weekdays")
    data class Weekdays(
        val days: Set<DayOfWeek>,
    ) : Repeat

    /** Picked calendar days; with [monthly] the same numbers come back every month. */
    @Serializable
    @SerialName("dates")
    data class Dates(
        val dates: Set<LocalDate>,
        val monthly: Boolean,
    ) : Repeat

    /** The steps take turns, one a day, then [restDays] days of rest. Weekdays do not matter. */
    @Serializable
    @SerialName("circle")
    data class Circle(
        val restDays: Int,
    ) : Repeat
}

@Serializable
sealed interface Until {
    @Serializable
    @SerialName("always")
    data object Always : Until

    @Serializable
    @SerialName("date")
    data class Date(
        val last: LocalDate,
    ) : Until

    @Serializable
    @SerialName("times")
    data class Times(
        val count: Int,
    ) : Until
}

@Serializable
sealed interface Remind {
    @Serializable
    @SerialName("before")
    data class Before(
        val minutes: Int,
    ) : Remind

    @Serializable
    @SerialName("at")
    data class At(
        val time: LocalTime,
    ) : Remind
}

@Serializable
sealed interface TimerSpec {
    @Serializable
    @SerialName("down")
    data class Down(
        val seconds: Int,
        val markAtEnd: Boolean = true,
    ) : TimerSpec

    @Serializable
    @SerialName("up")
    data object Up : TimerSpec
}

/** How a list shows in Today. */
@Serializable
sealed interface ListShow {
    @Serializable
    @SerialName("hidden")
    data object Hidden : ListShow

    @Serializable
    @SerialName("all")
    data object All : ListShow

    /** [count] open lines a day; with [relearnAfter] a done line comes back once after so many days. */
    @Serializable
    @SerialName("parts")
    data class Parts(
        val count: Int,
        val days: Set<DayOfWeek> = DayOfWeek.entries.toSet(),
        val relearnAfter: Int? = null,
    ) : ListShow

    @Serializable
    @SerialName("anytime")
    data object Anytime : ListShow
}
