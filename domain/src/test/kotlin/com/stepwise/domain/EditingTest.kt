package com.stepwise.domain

import com.stepwise.domain.engine.Editing
import com.stepwise.domain.engine.Gain
import com.stepwise.domain.engine.Progress
import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.ItemKind
import com.stepwise.domain.model.Metric
import com.stepwise.domain.model.Schedule
import com.stepwise.domain.model.put
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EditingTest {
    private val w = World()

    @Test
    fun `one line is one deed`() {
        val text = "1. хлеб, молоко, сыр\n\n- позвонить маме\n1.5 литра молока\n[ ] билеты\n2) окна\n— пол"
        val expected = listOf("хлеб, молоко, сыр", "позвонить маме", "1.5 литра молока", "билеты", "окна", "пол")
        assertEquals(expected, Editing.linesOf(text))
    }

    @Test
    fun `deleting takes the steps and undo returns them`() {
        val deed = w.deed("Утро", Schedule(date = w.today))
        w.deed("Умыться", parent = deed)
        val undo = w.apply(w.editing.delete(deed))
        assertTrue(w.data.items.isEmpty())
        w.apply(undo)
        assertEquals(2, w.data.items.size)
    }

    @Test
    fun `a deleted deed leaves the goal what it gave`() {
        val goal = Goal("g", "Бег", w.today, metric = Metric.AMOUNT, target = 300.0)
        w.put(goal)
        val run = w.deed("Пробежка", Schedule(date = w.today)) { copy(goalId = "g", goalAmount = 5.0) }
        w.tap("Пробежка")
        w.apply(w.editing.delete(run))
        assertEquals(emptyList(), w.titles())
        assertEquals(5.0, w.value(goal))
    }

    @Test
    fun `a list can go while its deeds stay`() {
        val list = w.deed("Дом") { copy(kind = ItemKind.LIST) }
        w.deed("Окна", parent = list)
        w.apply(w.editing.delete(list, keepLines = true))
        assertNull(
            w.data.items.values
                .single()
                .parentId,
        )
    }

    @Test
    fun `a copy has its own steps and no history`() {
        val deed = w.deed("Утро", Schedule(date = w.today))
        w.deed("Умыться", parent = deed)
        w.tap("Утро")
        w.apply(w.editing.copy(deed, "Утро 2").map(::put))
        assertEquals(4, w.data.items.size)
        assertNull(w.state("Утро 2"))
        assertEquals(1, w.row("Утро 2").steps.size)
    }

    @Test
    fun `milestones with a goal are shares of it`() {
        val gains = listOf(Gain(day(12, 1), 40.0, null), Gain(day(12, 12), 40.0, null))
        val marks = Progress.milestones(gains, 300.0)
        assertEquals(listOf(30.0, 75.0, 150.0, 225.0, 300.0), marks.map { it.value })
        assertEquals(listOf(day(12, 1), day(12, 12), null, null, null), marks.map { it.reachedOn })
    }

    @Test
    fun `milestones without a goal are round numbers and one ahead`() {
        val marks = Progress.milestones(List(6) { Gain(day(12, it + 1), 1.0, null) }, null)
        assertEquals(listOf(1.0, 5.0, 10.0), marks.map { it.value })
        assertNull(marks.last().reachedOn)
    }

    @Test
    fun `a saved file returns everything and never doubles it`() {
        w.put(Goal("g", "Бег", w.today, metric = Metric.AMOUNT, target = 300.0))
        w.deed("Пробежка", Schedule(date = w.today)) { copy(goalId = "g", goalAmount = 5.0, note = "ё \"кавычки\"\n") }
        w.tap("Пробежка")
        val file = assertNotNull(Backup.read(Backup.write(w.data, w.at(12))))
        val fresh = Data.EMPTY.apply(Backup.merge(Data.EMPTY, file))
        assertEquals(w.data.all.toSet(), fresh.all.toSet())
        assertTrue(Backup.merge(fresh, file).isEmpty())
    }

    @Test
    fun `import keeps what was changed on the phone`() {
        val deed = w.deed("Бег")
        val file = assertNotNull(Backup.read(Backup.write(w.data, w.at(12))))
        w.put(deed.copy(title = "Бег утром"))
        w.apply(Backup.merge(w.data, file))
        assertEquals(
            "Бег утром",
            w.data.items.values
                .single()
                .title,
        )
    }

    @Test
    fun `a foreign file is refused`() {
        assertNull(Backup.read("{}"))
        assertNull(Backup.read("не файл"))
        assertNull(Backup.read("""{"format":"stepwise","version":99}"""))
        assertFalse(Backup.write(Data.EMPTY, w.at(12)).isEmpty())
    }
}
