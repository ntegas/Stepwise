package com.stepwise.domain

import com.stepwise.domain.engine.LineKind
import com.stepwise.domain.engine.plusDays
import com.stepwise.domain.model.ItemKind
import com.stepwise.domain.model.ListShow
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Repeat
import com.stepwise.domain.model.Schedule
import com.stepwise.domain.model.TimeSlot
import kotlinx.datetime.LocalTime
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** What stands on past days, in which row an item is answered, and changes made for one day only. */
class ShownTest {
    private val world = World()

    @Test
    fun `a past day shows a list shown in parts as one row`() {
        val list = world.deed("Слова") { copy(kind = ItemKind.LIST, show = ListShow.Parts(2)) }
        listOf("a", "b", "c").forEach { world.deed(it, parent = list) }
        val row = world.row("Слова")
        world.apply(
            row.steps.fold(emptyList()) { all, step ->
                all +
                    world.marking.set(row, step, MarkState.DONE, world.today)
            },
        )
        world.today = world.today.plusDays(1)
        val past =
            world.planner
                .plan(world.today.plusDays(-1))
                .lines
                .single()
        assertEquals(LineKind.LIST, past.kind)
        assertEquals(listOf("a", "b"), past.steps.map { it.item.title })
        assertEquals(past.steps, world.planner.line(list, past.key, world.today.plusDays(-1)).steps)
    }

    @Test
    fun `an unanswered one-off deed stays on its own past day and is late today`() {
        world.deed("Страховка", Schedule(world.today.plusDays(-1)))
        assertEquals(listOf("Страховка"), world.titles(world.today.plusDays(-1)))
        assertEquals(
            listOf("Страховка"),
            world.planner
                .plan(world.today)
                .overdue
                .map { it.item.title },
        )
    }

    @Test
    fun `an unanswered repeating deed leaves no trace in the past`() {
        world.deed("Зарядка", Schedule(world.today.plusDays(-5), repeat = Repeat.EveryDays(1)))
        assertEquals(emptyList<String>(), world.titles(world.today.plusDays(-1)))
    }

    @Test
    fun `a step is answered inside the row of its deed`() {
        val deed = world.deed("Утро", Schedule(world.today))
        val step = world.deed("Умыться", parent = deed)
        val root = world.planner.rootOf(step)
        assertEquals(deed.id, root.item.id)
        assertEquals(step.id, root.findItem(step.id)?.item?.id)
    }

    @Test
    fun `a line of an ordinary list answers for itself`() {
        val list = world.deed("Покупки") { copy(kind = ItemKind.LIST) }
        val milk = world.deed("Молоко", parent = list)
        assertEquals(
            milk.id,
            world.planner
                .rootOf(milk)
                .item.id,
        )
    }

    @Test
    fun `a longer slot counts for this day only`() {
        val slot = TimeSlot(LocalTime(13, 0), LocalTime(14, 0))
        world.deed("Отчёт", Schedule(world.today, time = slot))
        world.apply(world.editing.extend(world.row("Отчёт"), world.today, LocalTime(14, 30)))
        assertEquals(LocalTime(14, 30), world.row("Отчёт").time?.end)
        assertEquals(
            slot,
            world
                .row("Отчёт")
                .item.schedule.time,
        )
    }

    @Test
    fun `arranging the shown lines keeps the hidden ones in place`() {
        val list = world.deed("Дом") { copy(kind = ItemKind.LIST) }
        val (a, b, c) = listOf("a", "b", "c").map { world.deed(it, parent = list) }
        world.apply(world.editing.arrange(listOf(c.id, a.id)))
        assertEquals(listOf(c.id, b.id, a.id), world.data.children(list.id).map { it.id })
    }
}
