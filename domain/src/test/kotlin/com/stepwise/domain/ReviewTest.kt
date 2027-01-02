package com.stepwise.domain

import com.stepwise.domain.engine.Circle
import com.stepwise.domain.engine.Tick
import com.stepwise.domain.engine.TimeSpent
import com.stepwise.domain.engine.plusDays
import com.stepwise.domain.model.Area
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.ItemKind
import com.stepwise.domain.model.ListShow
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Metric
import com.stepwise.domain.model.Pulse
import com.stepwise.domain.model.Repeat
import com.stepwise.domain.model.Schedule
import com.stepwise.domain.model.TimeSlot
import com.stepwise.domain.model.put
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.toInstant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Mistakes found by the review of 30 December 2026; each test is one of them. */
class ReviewTest {
    private val world = World()
    private val today get() = world.today
    private val slot = TimeSlot(LocalTime(9, 0), LocalTime(10, 0), autoMark = true)
    private val daily = Repeat.EveryDays(1)

    private fun at(
        hour: Int,
        minute: Int = 0,
        day: LocalDate = today,
    ): Instant = LocalDateTime(day, LocalTime(hour, minute)).toInstant(world.zone)

    private fun beat(now: Instant) = world.apply(Tick(world.data, now, world.zone).changes())

    private fun timeGoal() =
        Goal("g", "Часы", today, Area.HEALTH, metric = Metric.TIME, target = 10.0).also {
            world.put(it)
        }

    @Test
    fun `switching the marking on does not touch days behind`() {
        val deed =
            world.deed(
                "Английский",
                Schedule(today.plusDays(-20), time = slot.copy(autoMark = false), repeat = daily),
            )
        world.put(Pulse(at(8, day = today.plusDays(-20))))
        beat(at(11))
        world.put(deed.copy(schedule = deed.schedule.copy(time = slot)))
        beat(at(11, 1))
        assertEquals(0, world.data.marks.size)
    }

    @Test
    fun `a mark made by hand and taken back is not put again`() {
        world.deed("Английский", Schedule(today, time = slot))
        world.put(Pulse(at(8, 30)))
        world.tap("Английский")
        beat(at(10, 1))
        world.apply(world.row("Английский").let { world.marking.set(it, it, null, today) })
        beat(at(10, 2))
        assertNull(world.row("Английский").state)
    }

    @Test
    fun `a circle goes on by itself while the phone is off`() {
        val from = today.plusDays(-3)
        val gym = world.deed("Зал", Schedule(from, time = slot, repeat = Repeat.Circle(0)))
        listOf("A", "B", "C").forEach { world.deed(it, parent = gym) { copy(createdOn = from) } }
        world.put(Pulse(at(0, 1, from)))
        beat(at(8))
        val marked =
            world.data.marks.values
                .sortedBy { it.day }
                .map { world.data.items[it.itemId]?.title }
        assertEquals(listOf("A", "B", "C"), marked)
    }

    @Test
    fun `a deed whose time was made longer can still be moved`() {
        world.deed("Отчёт", Schedule(today, time = slot))
        world.apply(world.editing.extend(world.row("Отчёт"), today, LocalTime(11, 0)))
        world.apply(world.editing.move(world.row("Отчёт"), today.plusDays(3)))
        assertEquals(emptyList<String>(), world.titles())
        assertEquals(listOf("Отчёт"), world.titles(today.plusDays(3)))
    }

    @Test
    fun `a new deadline wins over an earlier move`() {
        val deed = world.deed("Подарок", Schedule(due = today))
        world.apply(world.editing.move(world.row("Подарок"), today.plusDays(2)))
        world.apply(world.editing.save(listOf(deed.copy(schedule = Schedule(due = today.plusDays(20)))), emptySet()))
        assertEquals(today.plusDays(20), world.planner.nextDay(world.data.items.getValue(deed.id), today))
    }

    @Test
    fun `a moved monthly deadline waits until it is answered`() {
        world.deed("Квартира", Schedule(due = today, repeat = Repeat.Dates(setOf(today), monthly = true)))
        world.apply(world.editing.move(world.row("Квартира"), today.plusDays(1)))
        world.today = today.plusDays(3)
        assertEquals(
            listOf("Квартира"),
            world.planner
                .plan(today)
                .overdue
                .map { it.item.title },
        )
        assertEquals(today.plusDays(-2), world.row("Квартира").planned)
    }

    @Test
    fun `a circle on a list shown whole gives only the day that comes`() {
        val list = world.deed("Спорт") { copy(kind = ItemKind.LIST, show = ListShow.All) }
        val gym = world.deed("Зал", Schedule(today, repeat = Repeat.Circle(0)), list)
        listOf("A", "B").forEach { world.deed(it, parent = gym) }
        assertEquals(listOf("A"), world.row("Спорт").steps.map { it.item.title })
    }

    @Test
    fun `time typed the next day replaces what was measured before`() {
        val goal = timeGoal()
        val deed = world.deed("Проект", Schedule(today)) { copy(goalId = goal.id) }
        val step = world.deed("Часть", parent = deed)
        val root = world.row("Проект")
        world.apply(world.timers.start(root, checkNotNull(root.findItem(step.id)), today, at(9)))
        world.apply(
            world.timers.finish(
                world.data.runs.values
                    .single(),
                root,
                at(10),
            ),
        )
        world.today = today.plusDays(1)
        val again = world.planner.rootOf(deed)
        world.apply(world.marking.time(again, again, 7200, today, world::newId))
        assertEquals(2.0, world.goal(goal).value, 1e-6)
    }

    @Test
    fun `a step taken back leaves the whole not done`() {
        val deed = world.deed("День", Schedule(today, repeat = daily))
        val step = world.deed("Жим", parent = deed)
        world.deed("Тяга", parent = deed)
        val root = world.row("День")
        world.apply(world.timers.start(root, checkNotNull(root.findItem(step.id)), today, at(9)))
        world.apply(
            world.timers.finish(
                world.data.runs.values
                    .single(),
                root,
                at(10),
            ),
        )
        assertEquals(MarkState.PARTIAL, world.row("День").state)
        val now = world.row("День")
        world.apply(world.marking.set(now, world.step("День", "Жим"), null, today))
        assertNull(world.row("День").state)
        assertEquals(0L, TimeSpent(world.data).ofLine(world.row("День")))
    }

    @Test
    fun `deleting the last open step finishes the deed`() {
        val deed = world.deed("Утро", Schedule(today))
        world.deed("А", parent = deed)
        val open = world.deed("Б", parent = deed)
        world.apply(world.marking.tap(world.row("Утро"), world.step("Утро", "А"), today))
        world.apply(world.editing.delete(open))
        world.apply(world.marking.settle(world.planner.rootOf(deed), today))
        assertEquals(MarkState.DONE, world.data.mark(deed.id, "once")?.state)
    }

    @Test
    fun `a line of a list shown whole marks itself and gives its time`() {
        val goal = timeGoal()
        val list = world.deed("Дом") { copy(kind = ItemKind.LIST, show = ListShow.All) }
        world.deed("Уборка", Schedule(today, time = slot), list) { copy(goalId = goal.id) }
        world.put(Pulse(at(8)))
        beat(at(10, 1))
        assertEquals(1.0, world.goal(goal).value, 1e-6)
    }

    @Test
    fun `a longer training that was missed does not come twice`() {
        val gym = world.deed("Зал", Schedule(today, time = slot, repeat = Repeat.Circle(0)))
        listOf("A", "B").forEach { world.deed(it, parent = gym) }
        world.apply(world.editing.extend(world.row("A"), today, LocalTime(11, 0)))
        world.today = today.plusDays(1)
        assertEquals(listOf("B"), Circle(world.data, gym, today).on(today).map { it.step.title })
    }

    @Test
    fun `a short timer inside a slot does not depend on the order of actions`() {
        val goal = timeGoal()
        val deed = world.deed("Бокс", Schedule(today, time = slot)) { copy(goalId = goal.id) }
        val step = world.deed("Планка", parent = deed)
        val root = world.row("Бокс")
        world.apply(world.timers.start(root, checkNotNull(root.findItem(step.id)), today, at(9, 10)))
        world.apply(
            world.timers.finish(
                world.data.runs.values
                    .single(),
                root,
                at(9, 11),
            ),
        )
        assertEquals(1.0, world.goal(goal).value, 1e-6)
    }

    @Test
    fun `a stage done and then deleted still counts`() {
        val goal = Goal("s", "Работа", today, Area.CAREER, metric = Metric.STAGES)
        world.put(goal)
        val stage = world.deed("Резюме", Schedule(today)) { copy(goalId = goal.id) }
        world.deed("Отклики") { copy(goalId = goal.id) }
        world.tap("Резюме")
        world.apply(world.editing.delete(stage))
        assertEquals(1.0, world.goal(goal).value)
        assertEquals(2.0, world.goal(goal).target)
    }

    @Test
    fun `ten times six minutes are an hour`() {
        val goal = Goal("h", "Час", today, Area.HEALTH, metric = Metric.TIME, target = 1.0)
        world.put(goal)
        repeat(10) { at ->
            val title = "Дело $at"
            world.deed(title, Schedule(today)) { copy(goalId = goal.id) }
            world.apply(world.row(title).let { world.marking.time(it, it, 360, today, world::newId) })
        }
        assertEquals(true, world.goal(goal).isComplete)
    }

    @Test
    fun `a night slot ends at its own hour when the clocks change`() {
        world.today = LocalDate(2026, 10, 24)
        world.deed("Сон", Schedule(today, time = TimeSlot(LocalTime(23, 0), LocalTime(7, 0))))
        assertEquals(at(7, day = today.plusDays(1)), Tick.slotEnd(today, world.row("Сон"), world.zone))
    }

    @Test
    fun `a timer finished after its line was marked the next day keeps the time`() {
        val list = world.deed("Дом") { copy(kind = ItemKind.LIST, show = ListShow.All) }
        val line = world.deed("Уборка", parent = list)
        val root = world.row("Дом")
        world.apply(world.timers.start(root, root.steps.single(), today, at(23)))
        world.today = today.plusDays(1)
        world.apply(world.marking.tap(world.row("Дом"), world.row("Дом").steps.single(), today))
        val run =
            world.data.runs.values
                .single()
        world.apply(
            world.timers.finish(
                run,
                checkNotNull(Tick.rootOf(world.data, run)),
                at(23, day = today.plusDays(-1)) + 90.minutes,
            ),
        )
        assertEquals(
            1.5.hours.inWholeSeconds,
            world.data.entries.values
                .filter { it.itemId == line.id }
                .sumOf { it.seconds },
        )
    }

    @Test
    fun `a list attached to its own line does not go round forever`() {
        val list = world.deed("Покупки") { copy(kind = ItemKind.LIST) }
        val line = world.deed("Магазин", Schedule(today), list) { copy(attachedListId = list.id) }
        assertEquals(listOf("Магазин"), world.titles())
        assertEquals(
            line.id,
            world.planner
                .rootOf(line)
                .item.id,
        )
    }

    @Test
    fun `a deed without a day stays in today after it is marked`() {
        val deed = world.deed("Позвонить")
        assertEquals(emptyList<String>(), world.titles())
        val root = world.planner.rootOf(deed)
        world.apply(world.marking.tap(root, root, today))
        assertEquals(listOf("Позвонить"), world.titles())
    }

    @Test
    fun `an occurrence is known to be over when the repeat changes`() {
        val deed: Item = world.deed("Звонок", Schedule(today))
        assertEquals(true, world.planner.isKeyOf(deed, "once"))
        val next = deed.copy(schedule = Schedule(today, repeat = daily))
        world.apply(listOf(put(next)))
        assertEquals(false, world.planner.isKeyOf(next, "once"))
        assertEquals(true, world.planner.isKeyOf(next, today.toString()))
    }
}
