package com.stepwise.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.stepwise.app.ui.Route
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.GoalEntry
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.ItemKind
import com.stepwise.domain.model.Keys
import com.stepwise.domain.model.ListShow
import com.stepwise.domain.model.Mark
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Metric
import com.stepwise.domain.model.Repeat
import com.stepwise.domain.model.Schedule
import com.stepwise.domain.model.TimeEntry
import com.stepwise.domain.model.TimeSource
import com.stepwise.domain.model.TimerSpec
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.LocalDate
import org.junit.Test
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** The states of the design that come up less often: a paused timer, a word to remember, an undone deletion. */
class RareScreensTest : Screens() {
    private val today = Sample.today

    @Test
    fun countingUp() {
        val model = open(Route.Today)
        tapIcon("Запустить таймер: Бокс")
        screen.waitUntil {
            model.data.value!!
                .runs.size == 1
        }
        now += 24.minutes + 10.seconds
        runBlocking { model.beat() }
        await("24:10")
        screen.onAllNodes(hasText("24:10")).onLast().performClick()
        await("план 1 ч")
        shoot("Timer")
        tap("Пауза")
        await("Продолжить")
        shoot("TimerPause")
        tap("Закончить")
        await("Записано")
        shoot("TimerSave")
    }

    @Test
    fun countdown() {
        val model = open(Route.Deed("plank"))
        tap("Старт")
        screen.waitUntil {
            model.data.value!!
                .runs.size == 1
        }
        now += 14.seconds
        runBlocking { model.beat() }
        await("0:26")
        shoot("PlankRun")
        now += 26.seconds
        runBlocking { model.beat() }
        await("Ещё раз")
        shoot("PlankEnd")
    }

    @Test
    fun markedByItself() {
        open(Route.Deed("english"))
        shoot("TaskEnglish")
    }

    @Test
    fun byADay() {
        open(Route.Deed("rent"))
        shoot("TaskDue")
    }

    @Test
    fun typedTime() {
        open(Route.Deed("box", isTime = true))
        shoot("ManualTime")
    }

    @Test
    fun joy() {
        val run = Item("jog2", "Пробежка", today, schedule = Schedule(today), goalId = "run300", goalAmount = 5.0)
        val earlier = GoalEntry("r0", "run300", LocalDate(2026, 5, 2), 2.0)
        open(records = listOf(Sample.goals[2], earlier.copy(amount = 70.0), run))
        tapIcon("Пробежка: не сделано")
        await("Уже 75 км!")
        shoot("TodayWin")
    }

    @Test
    fun wordsToRemember() {
        val list = Item("words", "Английские слова", today, ItemKind.LIST)
        val names =
            listOf("answer — отвечать", "bridge — мост", "carry — нести", "dream — мечта") + List(20) { "word $it" }
        val words =
            names.mapIndexed {
                at,
                name,
                ->
                Item("w$at", name, today, parentId = "words", position = at.toDouble())
            }
        val week = LocalDate(2026, 12, 23)
        val learnt = List(4) { Mark("w$it", Keys.ONCE, week, MarkState.DONE, true, learnedOn = week) }
        open(records = listOf(list.copy(show = ListShow.Parts(10, relearnAfter = 7))) + words + learnt)
        shoot("TodayRepeat")
    }

    @Test
    fun trainingDay() {
        now = Sample.at(13, 20, LocalDate(2027, 1, 1))
        open()
        shoot("GymToday")
    }

    @Test
    fun deletedCircle() {
        val model = open(Route.Circle("hall"))
        tapIcon("Ещё")
        tap("Удалить")
        screen.waitUntil {
            model.data.value!!
                .items["hall"]
                ?.deletedOn != null
        }
        shoot("GymAllUndo")
    }

    @Test
    fun sessionOnItsList() {
        val model = open(Route.ItemList("voice"))
        tap("Начать")
        screen.waitUntil {
            model.data.value!!
                .sessions.size == 9
        }
        screen.onNodeWithContentDescription("Дыхание животом: не сделано").performScrollTo().performClick()
        screen.waitUntil {
            model.data.value!!
                .marks.values
                .any { it.itemId == "voice0" && it.day == today }
        }
        tap("Списки")
        tap("Тренировка голоса")
        shoot("ListVoiceRun")
    }

    @Test
    fun exercise() {
        open(Route.Edit("chest", step = "chest1"))
        shoot("StepGym")
    }

    @Test
    fun circleForm() {
        open(Route.Edit("hall"))
        tap("Повтор")
        shoot("RepeatCircle")
    }

    @Test
    fun emptyDay() {
        open(Route.Calendar, listOf(Sample.goals.first()))
        tap("День")
        shoot("CalEmpty")
        tap("Списки")
        shoot("ListsEmpty")
    }

    @Test
    fun ways() {
        val home = Goal("h", "Навести порядок дома", LocalDate(2026, 11, 5))
        val deeds = List(14) { Item("d$it", "Разобрать полку $it", home.createdOn, goalId = "h") }
        val marks = List(14) { Mark("d$it", Keys.ONCE, LocalDate(2026, 12, 1 + it * 2), MarkState.DONE, true, "h") }
        open(Route.History(goalId = "h"), listOf(home) + deeds + marks)
        shoot("PathPlain")
    }

    @Test
    fun wayStart() {
        val guitar = Goal("g", "Играть на гитаре", today, metric = Metric.TIME)
        val play = Item("p", "Гитара", today, goalId = "g", timer = TimerSpec.Up)
        val time = TimeEntry("t", "p", "once", "p", "once", today, 2400, TimeSource.MANUAL, goalId = "g")
        open(Route.History(goalId = "g"), listOf(guitar, play, time, Mark("p", "once", today, MarkState.DONE, true)))
        shoot("PathStart")
    }

    @Test
    fun wayLong() {
        val start = LocalDate(2024, 1, 14)
        val name = "Подготовиться к международному экзамену по английскому языку и сдать его с первого раза"
        val hours =
            listOf(2024 to 310, 2025 to 430, 2026 to 510).flatMap { (year, sum) ->
                List(100) {
                    val day = LocalDate.fromEpochDays(LocalDate(year, 1, 14).toEpochDays() + it * 3)
                    val key = day.toString()
                    TimeEntry("l$key", "l", key, "l", key, day, sum * 36L, TimeSource.MANUAL, goalId = "e")
                }
            }
        val marks = hours.map { Mark("l", it.key, it.day, MarkState.DONE, true) }
        val learn = Item("l", "Учить", start, goalId = "e", schedule = Schedule(start, repeat = Repeat.EveryDays(1)))
        open(Route.History(goalId = "e"), listOf(Goal("e", name, start, metric = Metric.TIME), learn) + hours + marks)
        shoot("PathLong")
    }

    @Test
    fun formRows() {
        open(Route.Create())
        type("Название", "Бокс")
        tap("Напомнить")
        shoot("Remind")
        tap("Напомнить")
        tap("Повтор")
        tap("Раз в несколько дней")
        shoot("RepeatEvery")
        tap("До даты")
        shoot("RepeatEnd")
    }

    @Test
    fun goalForm() {
        open(Route.Create(2))
        listOf("Время" to "NewGoalTime", "Деньги" to "NewGoalMoney").forEach { (kind, name) ->
            tap(kind)
            shoot(name)
        }
    }

    @Test
    fun placeInTheForm() {
        open(Route.Create())
        type("Название", "Бокс")
        repeat(6) { at ->
            screen.onNodeWithText("Добавить шаг").performScrollTo().performClick()
            type("Название", "Шаг $at")
            tap("Готово")
        }
        screen.onNodeWithText("Добавить шаг").assertIsDisplayed()
    }

    @Test
    fun tapBesideTheCircle() {
        val model = open()
        tap("Отчёт для работы")
        screen.waitUntil {
            model.data.value!!
                .marks.values
                .any { it.itemId == "report" }
        }
        tapIcon("Ещё: Планка")
        shoot("RowTapStep")
        tapIcon("Ещё: Оформить страховку")
        shoot("RowTap")
        // The word is on the row of a late deed, and only there.
        screen.onNodeWithText("Перенести").assertIsDisplayed()
        tap("Подробнее")
        await("Частично")
    }
}
