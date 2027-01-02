package com.stepwise.domain

import com.stepwise.domain.engine.plusDays
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Metric
import com.stepwise.domain.model.Repeat
import com.stepwise.domain.model.Schedule
import com.stepwise.domain.model.Until
import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals

/** "Спина, Грудь, Ноги, Плечи, then two days of rest", starting on 30 December. */
class CircleTest {
    private val w = World()
    private lateinit var gym: Item

    @BeforeEach
    fun gym() {
        w.put(Goal("g", "50 тренировок", w.today, metric = Metric.TIMES, target = 50.0))
        gym = w.deed("Зал", Schedule(date = w.today, repeat = Repeat.Circle(restDays = 2))) { copy(goalId = "g") }
        for (name in listOf("Спина", "Грудь", "Ноги", "Плечи")) {
            val step = w.deed(name, parent = gym)
            w.deed("$name 1", parent = step)
            w.deed("$name 2", parent = step)
        }
    }

    private fun ahead(days: Int): List<String> =
        (0 until days).map {
            w
                .titles(
                    LocalDate.fromEpochDays(w.today.toEpochDays() + it),
                ).joinToString("+")
                .ifEmpty { "-" }
        }

    @Test
    fun `days take turns and then rest`() {
        assertEquals(listOf("Спина", "Грудь", "Ноги", "Плечи", "-", "-", "Спина"), ahead(7))
    }

    @Test
    fun `a missed day stays where it was and the circle goes on`() {
        w.today = day(12, 31)
        assertEquals(listOf("Грудь", "Ноги", "Плечи", "-", "-", "Спина"), ahead(6))
        assertEquals(listOf("Спина"), w.titles(day(12, 30)))
        w.today = day(1, 2, 2027)
        assertEquals(listOf("Плечи", "-"), ahead(2))
        assertEquals(listOf("Грудь", "Ноги"), listOf(day(12, 31), day(1, 1, 2027)).flatMap(w::titles))
    }

    @Test
    fun `a missed day moved by the person takes the circle along`() {
        w.today = day(1, 1, 2027)
        val missed =
            w.planner
                .plan(day(12, 30))
                .lines
                .single()
        w.apply(w.editing.move(missed, w.today, shift = true))
        assertEquals(listOf("Спина", "Грудь", "Ноги", "Плечи", "-", "-", "Спина"), ahead(7))
        assertEquals(emptyList<String>(), listOf(day(12, 30), day(12, 31)).flatMap(w::titles))
    }

    @Test
    fun `a missed day moved alone stands beside the planned one`() {
        w.today = day(12, 31)
        w.apply(
            w.editing.move(
                w.planner
                    .plan(day(12, 30))
                    .lines
                    .single(),
                w.today,
            ),
        )
        assertEquals(setOf("Спина", "Грудь"), w.titles().toSet())
        assertEquals("Ноги", w.titles(day(1, 1, 2027)).single())
    }

    @Test
    fun `a day marked late stays on its own day`() {
        w.today = day(1, 1, 2027)
        val missed =
            w.planner
                .plan(day(12, 31))
                .lines
                .single()
        w.apply(w.marking.tap(missed, missed, day(12, 31)))
        assertEquals(
            MarkState.DONE,
            w.planner
                .plan(day(12, 31))
                .lines
                .single()
                .state,
        )
        assertEquals(listOf("Ноги", "Плечи"), ahead(2))
    }

    @Test
    fun `a later training can be moved to today`() {
        val next =
            w.planner
                .plan(day(12, 31))
                .lines
                .single()
        w.apply(w.editing.move(next, w.today))
        assertEquals(setOf("Спина", "Грудь"), w.titles().toSet())
        assertEquals(emptyList<String>(), w.titles(day(12, 31)))
        assertEquals("Ноги", w.titles(day(1, 1, 2027)).single())
    }

    @Test
    fun `a circle of one day can be moved back with all that follow`() {
        val run = w.deed("Бег", Schedule(date = day(12, 31), repeat = Repeat.Circle(restDays = 0)))
        val next =
            w.planner
                .plan(day(12, 31))
                .lines
                .first { it.item.id == run.id }
        w.apply(w.editing.move(next, w.today, shift = true))
        assertEquals(listOf(true, false, true), (0..2).map { "Бег" in w.titles(w.today.plusDays(it)) })
    }

    @Test
    fun `missed days do not use up the number of times`() {
        w.apply(w.editing.save(listOf(gym.copy(schedule = gym.schedule.copy(until = Until.Times(2)))), emptySet()))
        w.today = day(12, 31)
        assertEquals(listOf("Грудь", "Ноги", "-"), ahead(3))
    }

    @Test
    fun `a partly done training counts as held but adds nothing to the goal`() {
        w.tapStep("Спина", "Спина 1")
        assertEquals(MarkState.PARTIAL, w.state("Спина"))
        w.today = day(12, 31)
        assertEquals("Грудь", w.titles().single())
        w.tap("Грудь")
        assertEquals(1.0, w.value(w.data.goals.getValue("g")))
        assertEquals(
            1,
            com.stepwise.domain.engine
                .Progress(w.data)
                .of(w.data.goals.getValue("g"))
                .partial,
        )
    }

    @Test
    fun `rest follows the last day of the circle`() {
        repeat(4) {
            w.tap(w.titles().single())
            w.today = LocalDate.fromEpochDays(w.today.toEpochDays() + 1)
        }
        assertEquals(listOf("-", "-", "Спина"), ahead(3))
    }

    @Test
    fun `a new start puts moved days back into the plan and holds the circle`() {
        w.apply(w.editing.move(w.row("Спина"), day(1, 2, 2027), shift = true))
        val later = gym.copy(schedule = gym.schedule.copy(date = day(12, 31)))
        w.apply(w.editing.save(listOf(later), emptySet()))
        assertEquals(listOf("-", "Спина", "Грудь"), ahead(3))
        w.today = day(12, 31)
        w.tap("Спина")
        w.apply(w.editing.save(listOf(later.copy(schedule = later.schedule.copy(date = day(1, 3, 2027)))), emptySet()))
        w.today = day(1, 1, 2027)
        assertEquals(listOf("-", "-", "Грудь"), ahead(3))
    }

    @Test
    fun `moving with the following days shifts them too`() {
        w.apply(w.editing.move(w.row("Спина"), day(1, 1, 2027), shift = true))
        assertEquals(listOf("-", "-", "Спина", "Грудь", "Ноги"), ahead(5))
    }

    @Test
    fun `moving only this day leaves the others in place`() {
        w.apply(w.editing.move(w.row("Спина"), day(1, 3, 2027)))
        assertEquals(listOf("-", "Грудь", "Ноги", "Плечи", "Спина", "-", "Спина"), ahead(7))
        w.today = day(12, 31)
        w.tap("Грудь")
        w.today = day(1, 3, 2027)
        assertEquals(listOf("Спина"), w.titles())
        w.tap("Спина")
        assertEquals(listOf("Спина", "-", "Спина"), ahead(3))
    }

    @Test
    fun `the undone rest of a training moves and the done part stays in its own day`() {
        w.tapStep("Спина", "Спина 1")
        w.apply(w.editing.move(w.row("Спина"), day(12, 31), shift = true))
        assertEquals("Спина", w.titles(day(12, 31)).single())
        w.today = day(12, 31)
        assertEquals(listOf("Спина 2"), w.row("Спина").steps.map { it.item.title })
        w.tap("Спина")
        assertEquals(MarkState.DONE, w.state("Спина"))
        w.today = day(1, 1, 2027)
        assertEquals("Грудь", w.titles().single())
        assertEquals(1.0, w.value(w.data.goals.getValue("g")))
    }
}
