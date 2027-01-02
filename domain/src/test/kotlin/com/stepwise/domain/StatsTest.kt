package com.stepwise.domain

import com.stepwise.domain.engine.Past
import com.stepwise.domain.engine.Period
import com.stepwise.domain.engine.Proud
import com.stepwise.domain.engine.Stats
import com.stepwise.domain.engine.plusDays
import com.stepwise.domain.model.Area
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Mark
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Metric
import com.stepwise.domain.model.Repeat
import com.stepwise.domain.model.Schedule
import com.stepwise.domain.model.TimerSpec
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** "Статистика" and the history of one deed. */
class StatsTest {
    private val world = World()
    private val daily = Schedule(world.today.plusDays(-60), repeat = Repeat.EveryDays(1))

    private fun stats(period: Period = Period.WEEK) = Stats(world.data, world.today, period)

    private fun done(
        item: Item,
        daysAgo: Int,
        state: MarkState = MarkState.DONE,
    ) {
        val day = world.today.plusDays(-daysAgo)
        world.put(Mark(item.id, day.toString(), day, state, unit = true, goalId = item.goalId))
    }

    @Test
    fun `nothing done means nothing to show`() {
        assertNull(stats().since)
        assertTrue(stats().proud.isEmpty())
    }

    @Test
    fun `a week is seven days with today last`() {
        val deed = world.deed("Урок", daily)
        listOf(0, 1, 6, 7, 13, 14).forEach { done(deed, it) }
        done(deed, 2, MarkState.PARTIAL)
        val stats = stats()
        assertEquals(3 to 1, stats.done to stats.partial)
        // The deed was written down today, so the other days are not missed.
        assertEquals(4, stats.total)
        assertEquals(listOf(1, 0, 0, 0, 0, 1, 1), stats.bars.map { it.done })
        assertEquals(world.today, stats.bars.last().to)
    }

    @Test
    fun `bars of every period hold every deed once`() {
        val deed = world.deed("Урок", daily)
        repeat(40) { done(deed, it) }
        Period.entries.forEach { period ->
            val stats = stats(period)
            assertEquals(stats.done, stats.bars.sumOf { it.done }, period.name)
        }
        assertEquals(listOf(7, 30, 40), Period.entries.map { stats(it).done })
    }

    @Test
    fun `missed days count, what is ahead today does not`() {
        val deed = world.deed("Урок", daily) { copy(createdOn = world.today.plusDays(-60)) }
        world.deed("Страховка", Schedule(world.today.plusDays(-1)))
        listOf(1, 2, 10).forEach { done(deed, it) }
        val stats = stats()
        assertEquals(2 to 7, stats.done to stats.total)
        assertEquals(listOf(1, 1, 1, 1, 1, 2, 0), stats.bars.map { it.total })
        val row = stats.deeds.first()
        assertEquals("Урок" to 7, row.item.title to row.days.size)
        assertEquals(2 to 6, row.done to row.total)
        assertEquals(10, stats(Period.MONTH).deeds.first().total)
    }

    @Test
    fun `days of a circle are one row`() {
        val gym = world.deed("Зал", Schedule(world.today, repeat = Repeat.Circle(0)))
        listOf("А", "Б").forEach { world.deed(it, parent = gym) }
        world.tap("А")
        world.today = world.today.plusDays(2)
        world.tap("А")
        val row = stats().deeds.single()
        assertEquals(Triple("Зал", 2, 3), Triple(row.item.title, row.done, row.total))
    }

    @Test
    fun `the sphere comes from the goal first`() {
        world.put(Goal("g", "Цель", world.today, Area.EDUCATION, metric = Metric.TIMES))
        done(world.deed("Урок", daily) { copy(goalId = "g", area = Area.HEALTH) }, 0)
        done(world.deed("Мама", daily) { copy(area = Area.FAMILY) }, 0)
        done(world.deed("Мусор", daily), 0)
        val stats = stats()
        assertEquals(mapOf(Area.EDUCATION to 1, Area.FAMILY to 1), stats.byArea.filterValues { it > 0 })
        assertEquals(1, stats.withoutArea)
    }

    @Test
    fun `time of a step belongs to its deed and is counted once`() {
        val box = world.deed("Бокс", daily)
        world.deed("Планка", Schedule(), box) { copy(timer = TimerSpec.Up) }
        val run = world.start("Бокс", "Планка", world.at(10))
        world.finish(run, world.at(10, 20))
        val stats = stats()
        assertEquals(1200L, stats.seconds)
        assertEquals(listOf("Бокс" to 1200L), stats.timeByItem.map { it.first.title to it.second })
    }

    @Test
    fun `one goal is praised once and a reached goal comes first`() {
        world.put(Goal("g", "Цель", world.today, metric = Metric.TIMES, target = 10.0, position = 1.0))
        world.put(Goal("r", "Готово", world.today, reachedOn = world.today, position = 2.0))
        val deed = world.deed("Урок", daily) { copy(goalId = "g") }
        repeat(6) { done(deed, it) }
        val proud = stats().proud
        assertEquals(1, (proud.first() as Proud.Reached).count)
        assertEquals(1, proud.drop(1).size)
        assertEquals(5.0, (proud[1] as Proud.Passed).value)
    }

    @Test
    fun `a deed done in part is told apart from done`() {
        val deed = world.deed("Урок", daily)
        done(deed, 0)
        done(deed, 1, MarkState.PARTIAL)
        val past = Past(world.data, deed)
        assertEquals(1 to 1, past.done to past.partial)
        assertEquals(1.0, past.gains.sumOf { it.value })
    }

    @Test
    fun `one timed run does not hide the times before it`() {
        val deed = world.deed("Зарядка", daily) { copy(timer = TimerSpec.Up) }
        repeat(5) { done(deed, it + 1) }
        world.finish(world.start("Зарядка", at = world.at(10)), world.at(10, 20))
        val past = Past(world.data, deed)
        assertEquals(Metric.TIMES to 6.0, past.measure.metric to past.gains.sumOf { it.value })
    }

    @Test
    fun `steps marked before a deed became a circle are not trainings`() {
        val gym = world.deed("Зал", daily)
        val step = world.deed("Жим", Schedule(), gym)
        done(gym, 3)
        val day = world.today.plusDays(-3)
        world.put(Mark(step.id, day.toString(), day, MarkState.DONE, unit = false))
        val circle = gym.copy(schedule = daily.copy(repeat = Repeat.Circle(1)))
        world.put(circle)
        assertEquals(1, Past(world.data, circle).marks.size)
    }
}
