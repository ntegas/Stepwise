package com.stepwise.domain

import com.stepwise.domain.engine.Marking
import com.stepwise.domain.engine.Progress
import com.stepwise.domain.engine.TimeSpent
import com.stepwise.domain.engine.plusDays
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.ItemKind
import com.stepwise.domain.model.ListShow
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Metric
import com.stepwise.domain.model.Repeat
import com.stepwise.domain.model.Schedule
import com.stepwise.domain.model.TimeSlot
import com.stepwise.domain.model.TimerSpec
import com.stepwise.domain.model.put
import kotlinx.datetime.LocalTime
import org.junit.jupiter.api.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MarkingTest {
    private val w = World()
    private val now = Schedule(date = day(12, 30))
    private val daily = Schedule(date = day(12, 30), repeat = Repeat.EveryDays(1))
    private val hour = TimeSlot(LocalTime(19, 0), LocalTime(20, 0))

    private fun goal(
        metric: Metric,
        target: Double? = null,
    ) = Goal(w.newId(), metric.name, w.today, metric = metric, target = target).also { w.put(it) }

    private fun seconds(title: String) = TimeSpent(w.data).ofLine(w.row(title))

    @Test
    fun `three taps go through done, partly and back`() {
        w.deed("Бокс", now)
        val states = List(3) { w.tap("Бокс").let { w.state("Бокс") } }
        assertEquals(listOf(MarkState.DONE, MarkState.PARTIAL, null), states)
    }

    @Test
    fun `the last step marks the whole and a tap on the whole marks every step`() {
        val morning = w.deed("Утро", daily)
        w.deed("Умыться", parent = morning)
        w.deed("Зарядка", parent = morning)
        w.tapStep("Утро", "Умыться")
        assertEquals(MarkState.PARTIAL, w.state("Утро"))
        w.tapStep("Утро", "Зарядка")
        assertEquals(MarkState.DONE, w.state("Утро"))
        assertEquals(
            1,
            w.data.marks.values
                .count { it.unit },
        )
        w.tap("Утро")
        assertTrue(w.data.marks.isEmpty())
        w.tap("Утро")
        assertEquals(3, w.data.marks.size)
    }

    @Test
    fun `undo brings everything back`() {
        w.deed("Бокс", now)
        val undo = w.tap("Бокс")
        w.apply(undo)
        assertNull(w.state("Бокс"))
    }

    @Test
    fun `how many times counts only done and shows partly apart`() {
        val goal = goal(Metric.TIMES, 50.0)
        w.deed("Бокс", daily) { copy(goalId = goal.id) }
        w.tap("Бокс")
        w.today = day(12, 31)
        w.tap("Бокс")
        w.tap("Бокс")
        assertEquals(1.0, w.value(goal))
        assertEquals(1, Progress(w.data).of(goal).partial)
    }

    @Test
    fun `an amount adds its usual number, takes a correction and goes back with the mark`() {
        val goal = goal(Metric.AMOUNT, 300.0)
        w.deed("Пробежка", now) { copy(goalId = goal.id, goalAmount = 5.0) }
        w.tap("Пробежка")
        assertEquals(5.0, w.value(goal))
        w.apply(w.marking.amount(w.row("Пробежка"), 7.5))
        assertEquals(7.5, w.value(goal))
        w.tap("Пробежка")
        assertEquals(7.5, w.value(goal))
        w.tap("Пробежка")
        assertEquals(0.0, w.value(goal))
    }

    @Test
    fun `every done line of a linked list adds one, also when learnt again`() {
        val goal = goal(Metric.AMOUNT, 100.0)
        val words =
            w.deed(
                "Слова",
            ) { copy(kind = ItemKind.LIST, show = ListShow.Parts(2, relearnAfter = 7), goalId = goal.id) }
        w.apply(w.editing.add("a\nb", words.id).map(::put))
        w.tapStep("Слова", "a")
        w.tapStep("Слова", "b")
        w.tapStep("Слова", "b")
        assertEquals(1.0, w.value(goal))
        w.today = day(1, 6, 2027)
        w.apply(w.marking.review(w.step("Слова", "a"), remembered = false))
        w.today = day(1, 7, 2027)
        w.tapStep("Слова", "a")
        assertEquals(1.0, w.value(goal))
    }

    @Test
    fun `a slot writes its time when done and takes it back`() {
        val goal = goal(Metric.TIME, 100.0)
        w.deed("Бокс", daily.copy(time = hour)) { copy(goalId = goal.id) }
        w.tap("Бокс")
        assertEquals(3600, seconds("Бокс"))
        assertEquals(1.0, w.value(goal))
        w.tap("Бокс")
        assertEquals(0.0, w.value(goal))
    }

    @Test
    fun `a slot over midnight lasts until the morning`() {
        w.deed("Смена", daily.copy(time = TimeSlot(LocalTime(22, 0), LocalTime(6, 0))))
        w.tap("Смена")
        assertEquals(8 * 3600, seconds("Смена"))
    }

    @Test
    fun `a plank inside an hour of boxing does not make it longer`() {
        val goal = goal(Metric.TIME, 100.0)
        val box = w.deed("Бокс", daily) { copy(goalId = goal.id, timer = TimerSpec.Up) }
        w.deed("Планка", parent = box) { copy(timer = TimerSpec.Down(40)) }
        w.deed("Спарринг", parent = box)
        val boxing = w.start("Бокс", at = w.at(19))
        w.start("Бокс", "Планка", w.at(19, 10))
        assertEquals(2, w.data.runs.size)
        w.tick(w.at(19, 20))
        assertEquals(
            listOf(boxing.id),
            w.data.runs.keys
                .toList(),
        )
        assertEquals(MarkState.DONE, w.step("Бокс", "Планка").state)
        w.finish(boxing, w.at(20))
        assertEquals(3600, seconds("Бокс"))
        assertEquals(1.0, w.value(goal))
        assertEquals(MarkState.PARTIAL, w.state("Бокс"))
    }

    @Test
    fun `time of a whole deed counts even when no step is done`() {
        val goal = goal(Metric.TIME, 100.0)
        val box = w.deed("Бокс", daily) { copy(goalId = goal.id, timer = TimerSpec.Up) }
        w.deed("Спарринг", parent = box)
        w.finish(w.start("Бокс", at = w.at(19)), w.at(20))
        assertEquals(MarkState.PARTIAL, w.state("Бокс"))
        assertEquals(1.0, w.value(goal))
    }

    @Test
    fun `after a timer that does not mark one tap means done and later taps go round as always`() {
        w.deed("Растяжка", daily) { copy(timer = TimerSpec.Down(40, markAtEnd = false)) }
        w.start("Растяжка", at = w.at(19))
        w.tick(w.at(19, 1))
        assertEquals(MarkState.PARTIAL, w.state("Растяжка"))
        val seen = List(4) { w.tap("Растяжка").let { w.state("Растяжка") } }
        assertEquals(listOf(MarkState.DONE, MarkState.PARTIAL, null, MarkState.DONE), seen)
        assertEquals(40, seconds("Растяжка"))
    }

    @Test
    fun `typed time replaces measured time`() {
        w.deed("Бокс", daily) { copy(timer = TimerSpec.Up) }
        w.finish(w.start("Бокс", at = w.at(19)), w.at(20))
        val row = w.row("Бокс")
        w.apply(w.marking.time(row, row, 1800, w.today, w::newId))
        assertEquals(1800, seconds("Бокс"))
    }

    @Test
    fun `a paused timer keeps its time and does not count the break`() {
        w.deed("Бокс", daily) { copy(timer = TimerSpec.Up) }
        var run = w.start("Бокс", at = w.at(19))
        w.apply(w.timers.pause(run, w.at(19, 30)))
        run = w.data.runs.getValue(run.id)
        w.apply(w.timers.resume(run, w.at(20)))
        run = w.data.runs.getValue(run.id)
        assertEquals(40 * 60, run.elapsed(w.at(20, 10)))
        w.finish(run, w.at(20, 10))
        assertEquals(40 * 60, seconds("Бокс"))
    }

    @Test
    fun `a forgotten timer stops an hour after the question`() {
        w.deed("Бокс", daily) { copy(timer = TimerSpec.Up) }
        w.start("Бокс", at = w.at(10))
        w.tick(w.at(13, 30))
        assertEquals(1, w.data.runs.size)
        w.tick(w.at(18))
        assertEquals(0, w.data.runs.size)
        assertEquals(4 * 3600, seconds("Бокс"))
    }

    @Test
    fun `a deed that marks itself does it once and respects the answer`() {
        w.deed("Английский", daily.copy(time = TimeSlot(LocalTime(9, 0), LocalTime(9, 30), autoMark = true)))
        w.tick(w.at(9, 20))
        assertNull(w.state("Английский"))
        w.tick(w.at(9, 31))
        assertEquals(MarkState.DONE, w.state("Английский"))
        w.tap("Английский")
        w.tap("Английский")
        w.tick(w.at(10))
        assertNull(w.state("Английский"))
    }

    @Test
    fun `days when the phone was off are marked too`() {
        w.deed("Английский", daily.copy(time = TimeSlot(LocalTime(9, 0), LocalTime(9, 30), autoMark = true)))
        w.tick(w.at(12))
        w.today = day(1, 2, 2027)
        w.tick(w.at(12))
        assertEquals(4, w.data.marks.size)
    }

    @Test
    fun `a deed done in one place is done in the attached list too`() {
        val list = w.deed("Покупки") { copy(kind = ItemKind.LIST) }
        w.deed("Хлеб", parent = list)
        w.deed("Супермаркет", now) { copy(attachedListId = list.id) }
        w.tapStep("Супермаркет", "Хлеб")
        assertEquals(MarkState.DONE, w.state("Супермаркет"))
        val bread = w.data.children(list.id).single()
        assertEquals(MarkState.DONE, w.planner.line(bread, w.planner.currentKey(bread), w.today).state)
    }

    @Test
    fun `a session of a list done whenever starts clean and adds one when finished`() {
        val goal = goal(Metric.TIMES, 50.0)
        val voice = w.deed("Голос") { copy(kind = ItemKind.LIST, show = ListShow.Anytime, goalId = goal.id) }
        w.deed("Зевок", parent = voice)
        w.deed("Мычание", parent = voice)
        w.put(w.editing.startSession(voice))
        w.tapStep("Голос", "Зевок")
        assertEquals(MarkState.PARTIAL, w.state("Голос"))
        w.tapStep("Голос", "Мычание")
        assertEquals(1.0, w.value(goal))
        assertNull(w.planner.openSession(voice))
        w.put(w.editing.startSession(voice))
        assertEquals(
            listOf(MarkState.DONE, null),
            w.planner
                .plan(w.today)
                .lines
                .map { it.state },
        )
        w.today = day(12, 31)
        assertEquals(emptyList(), w.titles())
    }

    @Test
    fun `a started list taken out of the day keeps what was done`() {
        val voice = w.deed("Голос") { copy(kind = ItemKind.LIST, show = ListShow.Anytime) }
        w.deed("Зевок", parent = voice)
        w.deed("Мычание", parent = voice)
        val untouched = w.editing.startSession(voice)
        w.put(untouched)
        w.apply(w.editing.leaveSession(untouched))
        assertEquals(0, w.data.sessions.size)
        val begun = w.editing.startSession(voice)
        w.put(begun)
        w.tapStep("Голос", "Зевок")
        w.apply(w.editing.leaveSession(begun))
        assertEquals(emptyList(), w.titles())
        assertNull(w.planner.openSession(voice))
        assertEquals(MarkState.PARTIAL, w.data.mark(voice.id, begun.key)?.state)
        w.today = w.today.plusDays(1)
        assertEquals(
            listOf("Голос"),
            w.planner
                .plan(w.today.plusDays(-1))
                .lines
                .map { it.item.title },
        )
    }

    @Test
    fun `a goal on pause takes nothing while the deed goes on`() {
        val goal = goal(Metric.TIMES, 50.0)
        w.put(goal.copy(pausedOn = w.today))
        w.deed("Бокс", daily) { copy(goalId = goal.id) }
        w.tap("Бокс")
        assertEquals(0.0, w.value(goal))
    }

    @Test
    fun `a path is found only inside its own row`() {
        w.deed("Бокс", now)
        assertNull(Marking.pathTo(w.row("Бокс"), "чужое"))
    }
}
