package com.stepwise.domain

import com.stepwise.domain.engine.Cheer
import com.stepwise.domain.engine.plusDays
import com.stepwise.domain.model.Area
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.Metric
import com.stepwise.domain.model.Repeat
import com.stepwise.domain.model.Schedule
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

/** The words of joy under a done deed. */
class CheerTest {
    private val world = World()
    private val daily = Schedule(world.today, repeat = Repeat.EveryDays(1))

    private fun cheer(title: String) = Cheer.of(world.data, world.row(title), world.today)

    private fun goal(metric: Metric) = Goal("g", "Цель", world.today, Area.HEALTH, metric = metric, target = 100.0)

    @Test
    fun `nothing is said before the deed is done`() {
        world.put(goal(Metric.TIMES))
        world.deed("Урок", daily) { copy(goalId = "g") }
        assertNull(cheer("Урок"))
    }

    @Test
    fun `a goal counted by times grows by one`() {
        world.put(goal(Metric.TIMES))
        world.deed("Урок", daily) { copy(goalId = "g") }
        world.tap("Урок")
        assertEquals(1.0, cheer("Урок")?.value)
        world.today = world.today.plusDays(1)
        world.tap("Урок")
        assertEquals(2.0, cheer("Урок")?.value)
    }

    @Test
    fun `a deed without a goal is praised only for a round number`() {
        world.deed("Зарядка", daily)
        val praised =
            List(5) {
                world.tap("Зарядка")
                val hasWords = cheer("Зарядка") != null
                world.today = world.today.plusDays(1)
                hasWords
            }
        assertEquals(listOf(false, false, false, false, true), praised)
    }

    @Test
    fun `a goal without counting stays quiet`() {
        world.put(goal(Metric.NONE))
        world.deed("Звонок", daily) { copy(goalId = "g") }
        world.tap("Звонок")
        assertNotNull(world.row("Звонок").state)
        assertNull(cheer("Звонок"))
    }
}
