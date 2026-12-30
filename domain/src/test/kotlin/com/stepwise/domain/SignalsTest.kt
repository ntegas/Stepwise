package com.stepwise.domain

import com.stepwise.domain.engine.Signal
import com.stepwise.domain.engine.SignalKind
import com.stepwise.domain.engine.Signals
import com.stepwise.domain.engine.plusDays
import com.stepwise.domain.model.ListShow
import com.stepwise.domain.model.Remind
import com.stepwise.domain.model.Repeat
import com.stepwise.domain.model.Schedule
import com.stepwise.domain.model.TimeSlot
import com.stepwise.domain.model.TimerSpec
import kotlinx.datetime.LocalTime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** What the phone says while the app is closed, and when it wakes up. */
class SignalsTest {
    private val world = World()
    private val signals get() = Signals(world.data, world.zone)

    private fun slot(
        from: Int,
        to: Int?,
        autoMark: Boolean = false,
        ask: Boolean = true,
    ) = TimeSlot(LocalTime(from, 0), to?.let { LocalTime(it, 0) }, autoMark, ask)

    private fun told(
        from: Instant,
        to: Instant,
    ): List<Pair<SignalKind, String>> = signals.between(from, to).map { it.kind to it.line.item.title }

    private fun allDay() = told(world.at(0), world.at(23, 59))

    @Test
    fun `reminds before the start and asks after the end`() {
        world.deed("Бокс", Schedule(world.today, time = slot(19, 20), remind = Remind.Before(30)))
        assertEquals(world.at(18, 30), signals.next(world.at(9)))
        assertEquals(listOf(SignalKind.REMIND to "Бокс"), told(world.at(9), world.at(18, 30)))
        assertEquals(emptyList<Any>(), told(world.at(18, 30), world.at(19, 59)))
        assertEquals(world.at(20), signals.next(world.at(18, 30)))
        assertEquals(listOf(SignalKind.ASK to "Бокс"), told(world.at(18, 30), world.at(20)))
    }

    @Test
    fun `a marked deed is neither reminded of nor asked about`() {
        world.deed("Бокс", Schedule(world.today, time = slot(19, 20), remind = Remind.Before(30)))
        world.tap("Бокс")
        assertTrue(allDay().isEmpty())
    }

    @Test
    fun `without the question the end is silent`() {
        world.deed("Бокс", Schedule(world.today, time = slot(19, 20, ask = false)))
        assertTrue(allDay().isEmpty())
    }

    @Test
    fun `a running timer answers instead of the question`() {
        world.deed("Бокс", Schedule(world.today, time = slot(19, 20))) { copy(timer = TimerSpec.Up) }
        world.start("Бокс", at = world.at(19, 5))
        assertTrue(allDay().isEmpty())
    }

    @Test
    fun `a deed that marks itself is told about after it was marked`() {
        world.put(
            com.stepwise.domain.model
                .Pulse(world.at(8)),
        )
        world.deed("Урок", Schedule(world.today, time = slot(9, 10, autoMark = true)))
        assertTrue(told(world.at(9), world.at(10)).isEmpty())
        world.tick(world.at(10))
        assertEquals(listOf(SignalKind.MARKED to "Урок"), told(world.at(9), world.at(10)))
    }

    @Test
    fun `a deed by a day speaks only on that day`() {
        val due = world.today.plusDays(2)
        world.deed("Счёт", Schedule(due = due, remind = Remind.At(LocalTime(9, 0))))
        assertTrue(allDay().isEmpty())
        world.today = due
        assertEquals(listOf(SignalKind.REMIND to "Счёт"), allDay())
    }

    @Test
    fun `a time past midnight is asked about the next day`() {
        world.deed("Смена", Schedule(world.today, time = slot(22, 6), remind = Remind.Before(0)))
        world.today = world.today.plusDays(1)
        val asked: List<Signal> = signals.between(world.at(0), world.at(6))
        // A one-off deed of yesterday stands under "Не сделано вчера", but its question still comes.
        assertEquals(listOf(SignalKind.ASK), asked.map { it.kind })
        assertEquals(world.today.plusDays(-1), asked.single().day)
    }

    @Test
    fun `a reminder can come on the evening before`() {
        val time = TimeSlot(LocalTime(0, 15))
        world.deed("Поезд", Schedule(world.today.plusDays(1), time = time, remind = Remind.Before(60)))
        assertEquals(world.at(23, 15), signals.next(world.at(12)))
        assertEquals(listOf(SignalKind.REMIND to "Поезд"), allDay())
    }

    @Test
    fun `steps and lines of a shown list have their own reminders`() {
        val remind = Schedule(remind = Remind.At(LocalTime(9, 0)))
        val morning = world.deed("Утро", Schedule(world.today, repeat = Repeat.EveryDays(1)))
        world.deed("Зарядка", remind, parent = morning)
        val list =
            world.deed("Дом") { copy(kind = com.stepwise.domain.model.ItemKind.LIST, show = ListShow.All) }
        world.deed("Цветы", remind.copy(date = world.today), parent = list)
        world.deed("Потом", remind.copy(date = world.today.plusDays(3)), parent = list)
        assertEquals(setOf("Зарядка", "Цветы"), allDay().map { it.second }.toSet())
    }

    @Test
    fun `the day of a circle is reminded of by the circle`() {
        val schedule =
            Schedule(world.today, time = slot(18, null), repeat = Repeat.Circle(1), remind = Remind.Before(60))
        val gym = world.deed("Зал", schedule)
        world.deed("Грудь", parent = gym)
        world.deed("Спина", parent = gym)
        assertEquals(listOf(SignalKind.REMIND to "Грудь"), told(world.at(0), world.at(17)))
    }

    @Test
    fun `wakes for the end of a countdown and for the question of a long timer`() {
        world.deed("Планка", Schedule(world.today)) { copy(timer = TimerSpec.Down(40)) }
        world.deed("Работа", Schedule(world.today)) { copy(timer = TimerSpec.Up) }
        world.start("Планка", at = world.at(10))
        assertEquals(world.at(10) + 40.seconds, signals.next(world.at(10)))
        world.tick(world.at(10, 1))
        val run = world.start("Работа", at = world.at(11))
        assertEquals(run.confirmedAt + 3.hours, signals.next(world.at(11)))
        assertEquals(run.confirmedAt + 4.hours, signals.next(world.at(14)))
        world.apply(world.timers.confirm(run, world.at(14, 10)))
        assertEquals(world.at(14, 10) + 3.hours, signals.next(world.at(14, 10)))
    }

    @Test
    fun `wakes at midnight when nothing else is planned`() {
        assertEquals(world.at(0, day = world.today.plusDays(1)), signals.next(world.at(23, 59) + 1.minutes / 2))
    }
}
