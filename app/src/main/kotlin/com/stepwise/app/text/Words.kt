package com.stepwise.app.text

import android.content.res.Resources
import com.stepwise.app.R
import com.stepwise.domain.model.Area
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Measure
import com.stepwise.domain.model.Metric
import com.stepwise.domain.model.Repeat
import com.stepwise.domain.model.Settings
import com.stepwise.domain.model.TimeSlot
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.daysUntil
import kotlinx.datetime.toJavaDayOfWeek
import kotlinx.datetime.toJavaLocalDate
import kotlinx.datetime.toJavaLocalTime
import java.text.NumberFormat
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private const val TENTHS = 10.0

/**
 * Every date, number and short phrase of the app, for the screens, the widget and the notifications.
 * The person's own words only pass through: they are never declined, translated or guessed at.
 */
class Words(
    private val res: Resources,
    private val settings: Settings,
    private val is24Hour: Boolean = true,
) {
    val locale: Locale = res.configuration.locales[0]

    fun get(
        id: Int,
        vararg args: Any,
    ): String = if (args.isEmpty()) res.getString(id) else res.getString(id, *args)

    fun count(
        id: Int,
        count: Int,
        vararg args: Any = arrayOf(count),
    ): String = res.getQuantityString(id, count, *args)

    fun array(id: Int): Array<String> = res.getStringArray(id)

    // Dates

    /** "30 декабря", with the year only when it could be mistaken for another one. */
    fun date(
        day: LocalDate,
        today: LocalDate,
    ): String =
        format(
            if (day.year == today.year ||
                abs(today.daysUntil(day)) < HALF_YEAR
            ) {
                R.string.format_date
            } else {
                R.string.format_date_year
            },
            day,
        )

    /** Always with the year: for the name of a file. */
    fun fullDate(day: LocalDate): String = format(R.string.format_date_year, day)

    /** "Среда, 30 декабря" */
    fun dayAndDate(
        day: LocalDate,
        today: LocalDate,
    ): String = capital("${weekday(day.dayOfWeek)}, ${date(day, today)}")

    /** "вторник, 29 декабря" inside a phrase. */
    fun onDay(
        day: LocalDate,
        today: LocalDate,
    ): String = "${weekday(day.dayOfWeek)}, ${date(day, today)}"

    /** "Пн, 28 декабря" */
    fun shortDay(
        day: LocalDate,
        today: LocalDate,
    ): String = "${weekdayShort(day.dayOfWeek)}, ${date(day, today)}"

    fun near(
        day: LocalDate,
        today: LocalDate,
    ): String =
        when (today.daysUntil(day)) {
            0 -> get(R.string.today)
            1 -> get(R.string.tomorrow)
            -1 -> get(R.string.yesterday)
            else -> date(day, today)
        }

    /** The name of a day and its date under it: "Завтра" and "Пятница, 1 января", "Суббота" and "2 января". */
    fun dayTitle(
        day: LocalDate,
        today: LocalDate,
    ): Pair<String, String> =
        when (today.daysUntil(day)) {
            0 -> capital(get(R.string.today)) to dayAndDate(day, today)
            1 -> capital(get(R.string.tomorrow)) to dayAndDate(day, today)
            -1 -> capital(get(R.string.yesterday)) to dayAndDate(day, today)
            else -> capital(weekday(day.dayOfWeek)) to date(day, today)
        }

    fun month(day: LocalDate): String = capital(standalone("LLLL yyyy", day))

    fun monthName(day: LocalDate): String = capital(standalone("LLLL", day))

    fun monthShort(day: LocalDate): String = standalone("LLL", day).removeSuffix(".").take(MONTH_LETTERS)

    fun weekday(day: DayOfWeek): String = day.toJavaDayOfWeek().getDisplayName(TextStyle.FULL, locale)

    fun weekdayShort(day: DayOfWeek): String =
        capital(day.toJavaDayOfWeek().getDisplayName(TextStyle.SHORT, locale).removeSuffix("."))

    fun range(
        from: LocalDate,
        to: LocalDate,
        today: LocalDate,
    ): String =
        if (from.month ==
            to.month
        ) {
            "${from.day}–${date(to, today)}"
        } else {
            "${date(from, today)} – ${date(to, today)}"
        }

    private fun format(
        pattern: Int,
        day: LocalDate,
    ): String = DateTimeFormatter.ofPattern(get(pattern), locale).format(day.toJavaLocalDate())

    private fun standalone(
        pattern: String,
        day: LocalDate,
    ): String = DateTimeFormatter.ofPattern(pattern, locale).format(day.toJavaLocalDate())

    fun capital(text: String): String = text.replaceFirstChar { it.titlecase(locale) }

    // Time

    fun time(time: LocalTime): String =
        DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h:mm a", locale).format(time.toJavaLocalTime())

    fun slot(slot: TimeSlot): String = slot.end?.let { "${time(slot.start)}–${time(it)}" } ?: time(slot.start)

    /** "1 ч 10 мин", "40 сек" */
    fun duration(seconds: Long): String {
        val hours = seconds / HOUR
        val minutes = seconds % HOUR / MINUTE
        val rest = seconds % MINUTE
        val parts =
            listOfNotNull(
                get(R.string.unit_hours, number(hours.toDouble())).takeIf { hours > 0 },
                get(R.string.unit_minutes, minutes.toString()).takeIf { minutes > 0 },
                get(R.string.unit_seconds, rest.toString()).takeIf { hours == 0L && (rest > 0 || minutes == 0L) },
            )
        return parts.joinToString(" ")
    }

    /** Large sums: "72 ч", and minutes only while there is less than an hour. */
    fun hoursOrMinutes(seconds: Long): String =
        if (seconds >= HOUR ||
            seconds == 0L
        ) {
            get(R.string.unit_hours, hours(seconds / HOUR.toDouble()))
        } else {
            duration(seconds)
        }

    /** "24:10", "1:05:00" */
    fun clock(seconds: Long): String {
        val minutes = seconds % HOUR / MINUTE
        val rest = (seconds % MINUTE).toString().padStart(2, '0')
        val hours = seconds / HOUR
        return if (hours > 0) "$hours:${minutes.toString().padStart(2, '0')}:$rest" else "$minutes:$rest"
    }

    // Numbers

    fun number(value: Double): String {
        val format = NumberFormat.getNumberInstance(locale)
        format.maximumFractionDigits = if (abs(value) >= BIG) 0 else 2
        return format.format(value)
    }

    fun money(value: Double): String {
        val sign = if (value < 0) "−" else ""
        return sign + get(R.string.format_money, settings.currency, number(abs(value)))
    }

    /** A number in the measure of the goal: "72 ч", "€3 400", "120 км", "46". */
    fun value(
        goal: Goal,
        value: Double,
    ): String = value(goal.measure, value)

    fun value(
        measure: Measure,
        value: Double,
    ): String =
        when (measure.metric) {
            Metric.TIME -> hoursOrMinutes((value * HOUR).roundToLong())
            Metric.MONEY -> money(value)
            Metric.AMOUNT -> listOf(number(value), measure.unit).filter { it.isNotBlank() }.joinToString(" ")
            else -> number(value)
        }

    /** The same with a sign, for what one deed added. */
    fun gain(
        measure: Measure,
        value: Double,
    ): String = if (value < 0) "−" + exact(measure, -value) else "+" + exact(measure, value)

    /** Small times to the minute, "1 ч 20 мин"; from ten hours on the minutes only distract. */
    fun exact(
        measure: Measure,
        value: Double,
    ): String {
        if (!measure.isUnitShort) return number(value)
        val seconds = (value * HOUR).roundToLong()
        val isLong = measure.metric != Metric.TIME || seconds >= TEN * HOUR
        return if (isLong) {
            value(measure, value)
        } else {
            duration(
                if (seconds >=
                    MINUTE
                ) {
                    seconds / MINUTE * MINUTE
                } else {
                    seconds
                },
            )
        }
    }

    /**
     * "км" stands at any number. A longer word ("слов") was typed to go with the target and would be wrong after
     * many others, so it is written only there: "33 из 100 слов".
     */
    private val Measure.isUnitShort: Boolean get() = metric != Metric.AMOUNT || unit.length <= SHORT_UNIT

    /** What is left to the target; together with [value] it makes exactly the target. */
    fun left(
        measure: Measure,
        value: Double,
    ): String =
        if (measure.metric == Metric.TIME && value >= TEN) {
            get(R.string.unit_hours, number(ceil(value * TENTHS - ROUNDING) / TENTHS))
        } else {
            exact(measure, value)
        }

    /** "72 ч" and "100"; "33" and "100 слов" */
    fun numberAndTarget(
        goal: Goal,
        value: Double,
        target: Double,
    ): Pair<String, String> {
        val measure = goal.measure
        return when {
            goal.metric == Metric.STAGES -> number(value) to count(R.plurals.of_stages, target.toInt())
            goal.metric == Metric.MONEY -> money(value) to money(target)
            measure.isUnitShort -> value(measure, value) to number(target)
            else -> number(value) to value(measure, target)
        }
    }

    /** With the whole word, for a headline: "72 часа", "8 раз", "3 этапа", "14 дел". */
    fun long(
        measure: Measure,
        value: Double,
    ): String {
        val whole = value.roundToInt()
        val seconds = (value * HOUR).roundToLong()
        return when (measure.metric) {
            Metric.TIME ->
                when {
                    seconds < MINUTE -> duration(seconds)
                    seconds < HOUR -> count(R.plurals.long_minutes, (seconds / MINUTE).toInt())
                    seconds % HOUR < MINUTE || seconds >= TEN * HOUR ->
                        floor(value + ROUNDING).let { count(R.plurals.long_hours, it.toInt(), number(it)) }
                    else -> exact(measure, value)
                }
            Metric.TIMES -> count(R.plurals.times, whole, number(value))
            Metric.STAGES -> count(R.plurals.long_stages, whole)
            Metric.NONE -> count(R.plurals.deeds, whole)
            else -> value(measure, value)
        }
    }

    /** "72 из 100 ч": the number and its target with the unit once. */
    fun ofTarget(
        goal: Goal,
        value: Double,
        target: Double,
    ): String =
        when (goal.metric) {
            Metric.TIME -> get(R.string.of_target, hours(value), get(R.string.unit_hours, number(target)))
            Metric.STAGES -> get(R.string.of_target, number(value), count(R.plurals.of_stages, target.toInt()))
            else -> get(R.string.of_target, value(goal.copy(unit = ""), value), value(goal, target))
        }

    fun hours(value: Double): String = number(floor(value * TENTHS) / TENTHS)

    // A deed in a few words

    fun repeat(item: Item): String =
        when (val repeat = item.schedule.repeat) {
            null -> ""
            is Repeat.EveryDays -> every(repeat.days)
            is Repeat.Weekdays -> weekdays(repeat.days)
            is Repeat.Dates -> dates(repeat)
            is Repeat.Circle -> get(R.string.repeat_circle)
        }

    fun every(days: Int): String = if (days <= 1) get(R.string.repeat_daily) else count(R.plurals.repeat_every, days)

    fun weekdays(days: Set<DayOfWeek>): String {
        val sorted = inOrder().filter { it in days }
        return when (sorted.size) {
            0 -> get(R.string.repeat_weekdays)
            1 -> res.getStringArray(R.array.on_weekday)[sorted.single().ordinal]
            DayOfWeek.entries.size -> get(R.string.repeat_daily)
            else -> sorted.joinToString(", ") { weekdayShort(it) }
        }
    }

    fun inOrder(): List<DayOfWeek> {
        val all = DayOfWeek.entries
        val first = settings.firstDayOfWeek.ordinal
        return List(all.size) { all[(it + first) % all.size] }
    }

    private fun dates(repeat: Repeat.Dates): String {
        val sorted = repeat.dates.sorted()
        return when {
            sorted.isEmpty() -> get(R.string.repeat_dates)
            repeat.monthly ->
                get(
                    R.string.repeat_monthly,
                    sorted
                        .map { it.day }
                        .distinct()
                        .sorted()
                        .joinToString(", "),
                )
            sorted.size > SHOWN_DATES -> count(R.plurals.dates, sorted.size)
            else -> sorted.joinToString(", ") { date(it, sorted.first()) }
        }
    }

    fun area(area: Area): String = res.getStringArray(R.array.areas)[area.ordinal]

    private companion object {
        const val HOUR = 3600L
        const val MINUTE = 60L
        const val BIG = 1000.0
        const val TEN = 10L
        const val SHORT_UNIT = 3
        const val ROUNDING = 1e-6
        const val HALF_YEAR = 180
        const val SHOWN_DATES = 3
        const val MONTH_LETTERS = 3
    }
}
