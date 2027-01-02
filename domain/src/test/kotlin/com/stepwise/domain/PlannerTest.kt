package com.stepwise.domain

import com.stepwise.domain.model.ItemKind
import com.stepwise.domain.model.ListShow
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Repeat
import com.stepwise.domain.model.Schedule
import com.stepwise.domain.model.TimeSlot
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalTime
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PlannerTest {
    private val w = World()
    private val daily = Schedule(date = day(12, 30), repeat = Repeat.EveryDays(1))

    @Test
    fun `an undone one-off stays on top until it is done`() {
        w.deed("Страховка", Schedule(date = day(12, 30)))
        w.today = day(1, 2, 2027)
        assertEquals(
            listOf("Страховка"),
            w.planner
                .plan(w.today)
                .overdue
                .map { it.item.title },
        )
        w.tap("Страховка")
        assertEquals(1, w.planner.plan(w.today).done)
        w.today = day(1, 3, 2027)
        assertEquals(emptyList(), w.titles())
    }

    @Test
    fun `an undone repeating deed does not follow to the next day`() {
        w.deed("Цветы", Schedule(date = day(12, 30), repeat = Repeat.EveryDays(4)))
        w.today = day(12, 31)
        assertEquals(emptyList(), w.titles())
        w.today = day(1, 3, 2027)
        assertEquals(listOf("Цветы"), w.titles())
    }

    @Test
    fun `a deadline shows a few days before and then waits as overdue`() {
        w.deed("Виза", Schedule(due = day(1, 5, 2027), showBefore = 3))
        assertEquals(emptyList(), w.planner.plan(w.today).soon)
        w.today = day(1, 2, 2027)
        assertEquals(
            listOf("Виза"),
            w.planner
                .plan(w.today)
                .soon
                .map { it.item.title },
        )
        w.today = day(1, 5, 2027)
        assertEquals(listOf("Виза"), w.titles())
        w.today = day(1, 6, 2027)
        assertEquals(
            1,
            w.planner
                .plan(w.today)
                .overdue.size,
        )
    }

    @Test
    fun `a monthly deadline waits until paid and then gives way to the next month`() {
        val schedule =
            Schedule(
                due = day(1, 1, 2027),
                showBefore = 3,
                repeat = Repeat.Dates(setOf(day(1, 1, 2027)), monthly = true),
            )
        w.deed("Квартира", schedule)
        assertEquals(
            1,
            w.planner
                .plan(w.today)
                .soon.size,
        )
        w.today = day(1, 4, 2027)
        assertEquals(
            1,
            w.planner
                .plan(w.today)
                .overdue.size,
        )
        w.tap("Квартира")
        w.today = day(1, 5, 2027)
        assertEquals(emptyList(), w.titles())
        w.today = day(1, 30, 2027)
        assertEquals(
            1,
            w.planner
                .plan(w.today)
                .soon.size,
        )
    }

    @Test
    fun `steps with their own repeat come only on their days`() {
        val morning = w.deed("Утро", daily)
        w.deed("Умыться", parent = morning)
        w.deed("Бритьё", Schedule(date = day(12, 30), repeat = Repeat.EveryDays(3)), morning)
        assertEquals(listOf("Умыться", "Бритьё"), w.row("Утро").steps.map { it.item.title })
        w.today = day(12, 31)
        assertEquals(listOf("Умыться"), w.row("Утро").steps.map { it.item.title })
    }

    @Test
    fun `a deed without a day comes when one of its steps does`() {
        val gym = w.deed("Зал")
        w.deed("Планка", parent = gym)
        w.deed("Жим", Schedule(date = day(12, 30), repeat = Repeat.EveryDays(2)), gym)
        assertEquals(listOf("Планка", "Жим"), w.row("Зал").steps.map { it.item.title })
        w.today = day(12, 31)
        assertEquals(emptyList(), w.titles())
        w.today = day(1, 1, 2027)
        assertEquals(listOf("Зал"), w.titles())
        assertNull(w.step("Зал", "Планка").state)
    }

    @Test
    fun `moving a repeating deed changes one day only`() {
        w.deed("Бокс", Schedule(date = day(12, 30), repeat = Repeat.Weekdays(setOf(DayOfWeek.WEDNESDAY))))
        w.apply(w.editing.move(w.row("Бокс"), day(12, 31)))
        assertEquals(emptyList(), w.titles())
        assertEquals(listOf("Бокс"), w.titles(day(12, 31)))
        assertEquals(listOf("Бокс"), w.titles(day(1, 6, 2027)))
        w.today = day(12, 31)
        w.tap("Бокс")
        assertEquals(MarkState.DONE, w.state("Бокс"))
    }

    @Test
    fun `today goes by time and the own order lasts one day`() {
        w.deed("Молоко", daily)
        w.deed("Бокс", daily.copy(time = TimeSlot(LocalTime(19, 0))))
        w.deed("Английский", daily.copy(time = TimeSlot(LocalTime(9, 0))))
        assertEquals(listOf("Английский", "Бокс", "Молоко"), w.titles())
        w.apply(w.editing.orderDay(w.today, listOf(w.row("Молоко").id, w.row("Бокс").id, w.row("Английский").id)))
        assertEquals(listOf("Молоко", "Бокс", "Английский"), w.titles())
        w.today = day(12, 31)
        assertEquals(listOf("Английский", "Бокс", "Молоко"), w.titles())
    }

    @Test
    fun `a list in parts gives the next lines and never piles up`() {
        val words = w.deed("Слова") { copy(kind = ItemKind.LIST, show = ListShow.Parts(3)) }
        w.apply(
            w.editing
                .add(
                    (1..10).joinToString("\n") { "слово $it" },
                    words.id,
                ).map {
                    com.stepwise.domain.model
                        .put(it)
                },
        )
        w.tapStep("Слова", "слово 1")
        w.tapStep("Слова", "слово 3")
        assertEquals(listOf("слово 1", "слово 2", "слово 3"), w.row("Слова").steps.map { it.item.title })
        assertEquals(MarkState.PARTIAL, w.state("Слова"))
        w.today = day(1, 5, 2027)
        assertEquals(listOf("слово 2", "слово 4", "слово 5"), w.row("Слова").steps.map { it.item.title })
    }

    @Test
    fun `a learnt line comes back once and a forgotten one joins the queue again`() {
        val words = w.deed("Слова") { copy(kind = ItemKind.LIST, show = ListShow.Parts(2, relearnAfter = 7)) }
        w.apply(
            w.editing.add("a\nb\nc\nd\ne", words.id).map {
                com.stepwise.domain.model
                    .put(it)
            },
        )
        w.tapStep("Слова", "a")
        w.tapStep("Слова", "b")
        w.today = day(1, 6, 2027)
        assertEquals(listOf("a", "b"), w.row("Слова").review.map { it.item.title })
        w.apply(w.marking.review(w.step("Слова", "a"), remembered = false))
        w.tapStep("Слова", "b")
        assertEquals(listOf("c", "d"), w.row("Слова").steps.map { it.item.title })
        w.today = day(1, 7, 2027)
        assertEquals(listOf("a", "c"), w.row("Слова").steps.map { it.item.title })
        assertEquals(emptyList(), w.row("Слова").review)
        w.tapStep("Слова", "a")
        assertEquals(MarkState.DONE, w.step("Слова", "a").state)
        w.today = day(1, 14, 2027)
        assertEquals(listOf("a"), w.row("Слова").review.map { it.item.title })
    }

    @Test
    fun `the past shows what was done and what was not`() {
        w.deed("Бокс", daily)
        w.deed("Цветы", daily)
        w.tap("Бокс")
        w.today = day(12, 31)
        val past = w.planner.plan(day(12, 30)).lines
        assertEquals(mapOf("Бокс" to MarkState.DONE, "Цветы" to null), past.associate { it.item.title to it.state })
        assertEquals(emptyList(), w.titles(day(12, 29)))
    }

    @Test
    fun `a new repeat and a pause do not change the days behind`() {
        val deed = w.deed("Цветы", daily)
        w.today = day(1, 1, 2027)
        val later = deed.copy(schedule = deed.schedule.copy(repeat = Repeat.EveryDays(7), date = w.today))
        w.apply(w.editing.save(listOf(later), emptySet()))
        assertEquals(listOf("Цветы"), w.titles(day(12, 31)))
        w.today = day(1, 2, 2027)
        w.apply(w.editing.pause(w.data.items.getValue(deed.id), true))
        assertEquals(listOf("Цветы"), w.titles(day(1, 1, 2027)))
        w.today = day(1, 15, 2027)
        w.apply(w.editing.pause(w.data.items.getValue(deed.id), false))
        assertEquals(listOf("Цветы"), w.titles())
        assertEquals(emptyList(), w.titles(day(1, 8, 2027)))
        assertEquals(listOf("Цветы"), w.titles(day(12, 31)))
    }

    @Test
    fun `a missed deed moved by the person leaves its day`() {
        w.deed("Цветы", Schedule(w.today, repeat = Repeat.EveryDays(7)))
        w.today = day(12, 31)
        w.apply(
            w.editing.move(
                w.planner
                    .plan(day(12, 30))
                    .lines
                    .single(),
                day(1, 1, 2027),
            ),
        )
        assertEquals(listOf(0, 1), listOf(day(12, 30), day(1, 1, 2027)).map { w.titles(it).size })
        w.today = day(1, 2, 2027)
        assertEquals(listOf("Цветы"), w.titles(day(1, 1, 2027)))
    }

    @Test
    fun `a paused or archived deed leaves today`() {
        w.deed("Бокс", daily) { copy(pausedOn = day(12, 30)) }
        w.deed("Цветы", daily) { copy(archivedOn = day(12, 30)) }
        assertEquals(emptyList(), w.titles())
    }
}
