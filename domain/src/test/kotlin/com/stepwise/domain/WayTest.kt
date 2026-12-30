package com.stepwise.domain

import com.stepwise.domain.engine.Gain
import com.stepwise.domain.engine.Progress
import com.stepwise.domain.engine.Way
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.ItemKind
import com.stepwise.domain.model.Measure
import com.stepwise.domain.model.Metric
import com.stepwise.domain.model.Schedule
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The history of a goal: growth, milestones and records from numbers and days alone. */
class WayTest {
    private val today = day(12, 30)

    private fun way(
        metric: Metric,
        target: Double?,
        vararg gains: Pair<LocalDate, Double>,
    ) = Way(gains.map { (day, value) -> Gain(day, value, "i") }, target, today, DayOfWeek.MONDAY, Measure(metric))

    @Test
    fun `money grows as a sum and hours month by month`() {
        val gains = arrayOf(day(10, 5) to 100.0, day(11, 5) to 50.0, day(12, 5) to 200.0)
        assertEquals(listOf(100.0, 150.0, 350.0), way(Metric.MONEY, null, *gains).growth.map { it.value })
        assertEquals(listOf(100.0, 50.0, 200.0), way(Metric.TIME, null, *gains).growth.map { it.value })
    }

    @Test
    fun `less than at the start is never compared`() {
        assertNull(way(Metric.TIME, null, day(10, 5) to 9.0, day(12, 5) to 4.0).change)
        val more = way(Metric.TIME, null, day(10, 5) to 4.0, day(12, 5) to 9.0).change
        assertEquals(4.0 to 9.0, more?.let { it.first.value to it.second.value })
    }

    @Test
    fun `the first days have nothing to compare with`() {
        val way = way(Metric.TIMES, 20.0, today to 1.0)
        assertTrue(way.isBeginning)
        assertFalse(way.isLong)
        assertNull(way.change)
    }

    @Test
    fun `a long way is shown by years`() {
        val way = way(Metric.TIMES, null, day(3, 1, 2024) to 5.0, day(3, 1, 2025) to 6.0, day(3, 1) to 7.0)
        assertTrue(way.isByYears)
        assertEquals(listOf(5.0, 6.0, 7.0), way.growth.map { it.value })
    }

    @Test
    fun `records find the best month week and time`() {
        val way = way(Metric.TIME, null, day(10, 5) to 3.0, day(12, 7) to 1.0, day(12, 9) to 1.5, day(12, 20) to 1.0)
        assertEquals(day(12, 1) to 3.5, way.bestMonth?.let { it.from to it.value })
        assertEquals(day(10, 5) to 3.0, way.bestWeek?.let { it.from to it.value })
        assertEquals(3.0, way.bestOnce?.value)
    }

    @Test
    fun `what the person had before is counted but is no record`() {
        val start = Gain(day(10, 1), 50.0, null, entryId = Gain.startId("g"))
        val way = Way(listOf(start, Gain(day(12, 5), 5.0, "i")), 100.0, today, DayOfWeek.MONDAY, Measure(Metric.AMOUNT))
        assertEquals(55.0, way.value)
        assertEquals(5.0, way.bestOnce?.value)
    }

    @Test
    fun `milestones of a count are whole`() {
        val stones = Progress.milestones(emptyList(), 5.0, Measure(Metric.TIMES)).map { it.value }
        assertEquals(listOf(1.0, 2.0, 3.0, 4.0, 5.0), stones)
        assertEquals(1.25, Progress.milestones(emptyList(), 5.0, Measure(Metric.TIME))[1].value)
    }

    @Test
    fun `ratio is told only when it is noticeable`() {
        assertNull(Way.ratio(10.0, 12.0))
        assertNull(Way.ratio(0.0, 12.0))
        assertEquals(3.0, Way.ratio(4.0, 12.0))
    }

    @Test
    fun `a goal is reached on the day of the last bit and opens again without it`() {
        val world = World()
        val goal = Goal("g", "Цель", world.today, metric = Metric.MONEY, target = 100.0)
        world.put(goal)
        world.apply(world.editing.saveGoal(goal, 60.0))
        world.apply(world.editing.goalAmount(goal, 40.0))
        assertEquals(world.today, world.goal(goal).reachedOn)
        val entry =
            world.data.goalEntries.values
                .first { it.amount == 40.0 }
        world.apply(world.editing.goalAmount(goal, null, entry.id))
        assertNull(world.goal(goal).reachedOn)
        assertEquals(60.0, world.value(goal))
    }

    @Test
    fun `saving a goal keeps one start and makes stages in order`() {
        val world = World()
        val goal = Goal("g", "Права", world.today, metric = Metric.TIMES, target = 9.0)
        world.apply(world.editing.saveGoal(goal, 3.0))
        world.apply(world.editing.saveGoal(goal, 4.0))
        assertEquals(4.0, world.value(goal))
        world.apply(world.editing.saveGoal(goal, null))
        assertEquals(0.0, world.value(goal))
        val steps = Goal("s", "Этапы", world.today, metric = Metric.STAGES)
        world.apply(world.editing.saveGoal(steps, null, listOf("Теория", "Практика", "Экзамен")))
        assertEquals(listOf("Теория", "Практика", "Экзамен"), Progress(world.data).stages(steps).map { it.title })
        assertEquals(3.0, world.goal(steps).target)
    }

    @Test
    fun `a new goal takes ready deeds with it`() {
        val world = World()
        val deed = world.deed("Урок", Schedule(world.today))
        val goal = Goal("g", "Цель", world.today, metric = Metric.TIMES)
        world.apply(world.editing.saveGoal(goal, null, helpers = setOf(deed.id)))
        world.tap("Урок")
        assertEquals(1.0, world.value(goal))
    }

    @Test
    fun `a huge sum has only a few milestones`() {
        val stones = Progress.milestones(listOf(Gain(today, 999_999_999_999.0, null)), null, Measure(Metric.MONEY))
        assertTrue(stones.size < 60)
        assertEquals(1, stones.count { it.reachedOn == null })
    }

    @Test
    fun `a stage linked twice is one stage and an archived one stays`() {
        val world = World()
        val goal = Goal("g", "Ремонт", world.today, metric = Metric.STAGES)
        val list = Item("l", "Комнаты", world.today, ItemKind.LIST, goalId = "g")
        world.put(goal, list)
        val lines = listOf("Кухня", "Ванная").map { world.deed(it, parent = list) { copy(goalId = "g") } }
        val root = world.planner.rootOf(lines[0])
        world.apply(world.marking.tap(root, root.findItem(lines[0].id) ?: root, world.today))
        assertEquals(1.0 to 2.0, world.goal(goal).let { it.value to it.target })
        assertNull(world.goal(goal).reachedOn)
        world.apply(world.editing.archive(world.data.items.getValue(lines[0].id)))
        assertEquals(1.0 to 2.0, world.goal(goal).let { it.value to it.target })
        world.apply(world.editing.delete(list, keepLines = true))
        assertEquals(1.0 to 2.0, world.goal(goal).let { it.value to it.target })
    }

    @Test
    fun `what is counted can change only before the first entry`() {
        val world = World()
        val goal = Goal("g", "Цель", world.today, metric = Metric.MONEY)
        world.put(goal)
        assertTrue(world.editing.canRecount(goal))
        world.apply(world.editing.goalAmount(goal, 5.0))
        assertFalse(world.editing.canRecount(goal))
    }
}
