package com.stepwise.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stepwise.data.Store
import com.stepwise.domain.Backup
import com.stepwise.domain.engine.Line
import com.stepwise.domain.engine.Period
import com.stepwise.domain.engine.Stats
import com.stepwise.domain.engine.TimeSpent
import com.stepwise.domain.engine.plusDays
import com.stepwise.domain.model.Area
import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Repeat
import com.stepwise.domain.model.Schedule
import com.stepwise.domain.model.TimerSpec
import com.stepwise.domain.model.Until
import com.stepwise.domain.model.put
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Six weeks of a training plan from a copy file: deeds on their weekdays with steps and timers, day by day. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35], qualifiers = "ru", application = android.app.Application::class)
class TrainingTest {
    private val monday = LocalDate(2027, 1, 4)
    private val last = LocalDate(2027, 2, 14)
    private val sizes = mapOf(0 to 15, 1 to 15, 3 to 16, 5 to 17)
    private var now: Instant = Sample.at(9, 0, monday.plusDays(-4))
    private val store = Store.open(ApplicationProvider.getApplicationContext<Context>())
    private val model = AppModel(store, CoroutineScope(Dispatchers.Unconfined), { now }, { Sample.zone })

    private fun plan(): List<Item> =
        sizes.flatMap { (at, size) ->
            val day = monday.plusDays(at)
            val repeat = Repeat.Weekdays(setOf(DayOfWeek.entries[at]))
            val deed =
                Item(
                    "day$at",
                    "Тренировка $at",
                    monday.plusDays(-4),
                    area = Area.HEALTH,
                    schedule = Schedule(day, repeat = repeat, until = Until.Date(last)),
                )
            listOf(deed) +
                List(size) { step ->
                    // The last but one is done on each side, so the person marks it; the last one marks itself.
                    val timer = TimerSpec.Down(40, markAtEnd = step == size - 1).takeIf { step >= size - 2 }
                    Item("day$at-$step", "Шаг $step", deed.createdOn, parentId = deed.id, position = step.toDouble())
                        .copy(timer = timer)
                }
        }

    private val data: Data get() = checkNotNull(store.data.value)

    private fun plan(day: LocalDate): List<Line> = Moment(data, now, Sample.zone).planner.plan(day).counted

    private fun training(): Line = plan(model.today).single()

    private fun ref(
        root: Line,
        line: Line,
    ) = refOf(root, line, model.today)

    private fun settle() = runBlocking { model.settled() }

    private fun load() =
        runBlocking {
            store.load()
            val text = Backup.write(Data.EMPTY.apply(plan().map(::put)), now)
            model.actions.load(checkNotNull(Backup.read(text)))
            model.settled()
        }

    @Test
    fun comesOnItsDaysAndEnds() {
        load()
        val planned = (0..60).map { monday.plusDays(it) }.associateWith { day -> plan(day).map { it.item.id } }
        planned.forEach { (day, ids) ->
            val at = day.dayOfWeek.ordinal
            assertEquals("$day", if (at in sizes && day <= last) listOf("day$at") else emptyList<String>(), ids)
        }
        assertEquals(24, planned.values.sumOf { it.size })
        now = Sample.at(9, 0, monday)
        assertEquals((0..14).map { "day0-$it" }, training().steps.map { it.item.id })
    }

    @Test
    fun sixWeeksDayByDay() {
        load()
        repeat(42) { week ->
            now = Sample.at(18, 0, monday.plusDays(week))
            runBlocking { model.beat() }
            val root = plan(model.today).singleOrNull() ?: return@repeat
            assertNull("A new day starts clean", root.state)
            root.steps.forEachIndexed { at, step ->
                model.actions.tap(ref(root, step))
                settle()
                val isAll = at == root.steps.lastIndex
                assertEquals(if (isAll) MarkState.DONE else MarkState.PARTIAL, training().state)
                assertEquals(at + 1, training().stepsDone)
            }
        }
        val stats = Stats(data, model.today, Period.YEAR)
        assertEquals(24, stats.done)
        assertEquals(0, stats.partial)
        assertEquals(24, stats.byArea[Area.HEALTH])
        assertEquals(0L, stats.seconds)
    }

    private fun run(line: Line) {
        model.actions.startTimer(ref(training(), line))
        settle()
        now += 41.seconds
        runBlocking { model.beat() }
        settle()
    }

    @Test
    fun timers() {
        load()
        now = Sample.at(18, 0, monday)
        runBlocking { model.beat() }
        val (bySide, byItself) = training().steps.takeLast(2)
        run(byItself)
        assertEquals(MarkState.DONE, training().steps.last().state)
        // One side is over: it is partly done, and the second one adds its time.
        run(bySide)
        assertEquals(MarkState.PARTIAL, training().steps[13].state)
        run(bySide)
        assertEquals(MarkState.PARTIAL, training().steps[13].state)
        model.actions.tap(ref(training(), training().steps[13]))
        settle()
        assertEquals(MarkState.DONE, training().steps[13].state)
        assertEquals(120L, TimeSpent(data).ofLine(training()))
        assertEquals(120L, Stats(data, model.today, Period.WEEK).seconds)
        assertTrue(data.runs.isEmpty())
    }

    @Test
    fun markingEndsItsTimer() {
        load()
        now = Sample.at(18, 0, monday)
        runBlocking { model.beat() }
        val step = training().steps[13]
        model.actions.startTimer(ref(training(), step))
        settle()
        now += 10.seconds
        model.actions.toggleRun(step.id)
        settle()
        model.actions.tap(ref(training(), step))
        settle()
        assertTrue(data.runs.isEmpty())
        assertEquals(MarkState.DONE, training().steps[13].state)
        assertEquals(10L, TimeSpent(data).ofLine(training()))
        // Marking the whole deed ends the timer of its step as well.
        model.actions.startTimer(ref(training(), training().steps[14]))
        settle()
        now += 5.seconds
        model.actions.tap(ref(training(), training()))
        settle()
        assertTrue(data.runs.isEmpty())
        assertEquals(MarkState.DONE, training().state)
    }

    @Test
    fun tapOnTheWholeCanBeTakenBack() {
        load()
        now = Sample.at(18, 0, monday)
        runBlocking { model.beat() }
        repeat(2) {
            model.actions.tap(ref(training(), training().steps[it]))
            settle()
        }
        assertNull(model.notice.value)
        model.actions.tap(ref(training(), training()))
        settle()
        assertEquals(15, training().stepsDone)
        model.undo()
        settle()
        assertEquals(2, training().stepsDone)
        repeat(2) {
            model.actions.tap(ref(training(), training()))
            settle()
        }
        assertEquals(0, training().stepsDone)
        model.undo()
        settle()
        assertEquals(15, training().stepsDone)
    }

    @Test
    fun movedForOneWeekOnly() {
        load()
        now = Sample.at(9, 0, monday)
        runBlocking { model.beat() }
        val root = training()
        model.actions.move(ref(root, root), monday.plusDays(2))
        settle()
        assertEquals(emptyList<String>(), plan(monday).map { it.item.id })
        assertEquals(listOf("day0"), plan(monday.plusDays(2)).map { it.item.id })
        assertEquals(listOf("day0"), plan(monday.plusDays(7)).map { it.item.id })
        now += 2.days
        runBlocking { model.beat() }
        assertEquals(15, training().steps.size)
        model.undo()
        settle()
        assertEquals(emptyList<String>(), plan(monday.plusDays(2)).map { it.item.id })
    }
}
