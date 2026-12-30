package com.stepwise.app

import com.stepwise.domain.engine.plusDays
import com.stepwise.domain.model.Area
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.GoalEntry
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.ItemKind
import com.stepwise.domain.model.Keys
import com.stepwise.domain.model.ListShow
import com.stepwise.domain.model.Mark
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Metric
import com.stepwise.domain.model.Record
import com.stepwise.domain.model.Remind
import com.stepwise.domain.model.Repeat
import com.stepwise.domain.model.Schedule
import com.stepwise.domain.model.Session
import com.stepwise.domain.model.TimeEntry
import com.stepwise.domain.model.TimeSlot
import com.stepwise.domain.model.TimeSource
import com.stepwise.domain.model.TimerRun
import com.stepwise.domain.model.TimerSpec
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** The person from the design: the same deeds, lists and goals as on the approved screens. */
object Sample {
    val zone = TimeZone.of("Europe/Rome")
    val today = LocalDate(2026, 12, 30)
    private val start = LocalDate(2026, 4, 14)

    fun at(
        hour: Int,
        minute: Int = 0,
        day: LocalDate = today,
    ): Instant = LocalDateTime(day, LocalTime(hour, minute)).toInstant(zone)

    private val daily = Repeat.EveryDays(1)

    private fun deed(
        id: String,
        title: String,
        schedule: Schedule = Schedule(),
        parentId: String? = null,
        position: Double = 0.0,
        change: Item.() -> Item = { this },
    ) = Item(id, title, start, parentId = parentId, position = position, schedule = schedule).change()

    private fun list(
        id: String,
        title: String,
        position: Double,
    ) = Item(id, title, start, ItemKind.LIST, position = position)

    val goals =
        listOf(
            Goal("box100", "100 часов бокса", start, Area.HEALTH, metric = Metric.TIME, target = 100.0, position = 0.0),
            Goal(
                "eng120",
                "120 уроков английского",
                start,
                Area.EDUCATION,
                metric = Metric.TIMES,
                target = 120.0,
                position = 1.0,
            ),
            Goal(
                "run300",
                "Пробежать 300 км",
                start,
                Area.HEALTH,
                metric = Metric.AMOUNT,
                target = 300.0,
                unit = "км",
                position = 2.0,
            ),
            Goal(
                "save",
                "Накопить €10 000",
                start,
                Area.MONEY,
                metric = Metric.MONEY,
                target = 10_000.0,
                position = 3.0,
            ),
            Goal(
                "job",
                "Сменить работу",
                start,
                Area.CAREER,
                metric = Metric.STAGES,
                deadline = LocalDate(2027, 6, 30),
                position = 4.0,
            ),
            Goal("health", "Пройти обследование", start, Area.HEALTH, deadline = LocalDate(2027, 3, 1), position = 5.0),
            Goal(
                "vocabulary",
                "Выучить 100 слов",
                LocalDate(2026, 12, 20),
                Area.EDUCATION,
                metric = Metric.AMOUNT,
                target = 100.0,
                unit = "слов",
                position = 6.0,
            ),
            Goal("guitar", "Играть на гитаре", today, metric = Metric.TIME, position = 7.0),
            Goal("ten", "Пробежать 10 км", start, Area.HEALTH, reachedOn = LocalDate(2026, 10, 12), position = 8.0),
            Goal(
                "box50",
                "50 часов бокса",
                LocalDate(2025, 9, 1),
                Area.HEALTH,
                metric = Metric.TIME,
                target = 50.0,
                reachedOn = LocalDate(2026, 3, 2),
                position = 9.0,
            ),
        )

    private val plan: List<Record> =
        listOf(
            deed("morning", "Утро", Schedule(start, repeat = daily, time = null), position = 0.0),
            deed("wash", "Умыться", parentId = "morning", position = 0.0),
            deed("gym", "Зарядка", parentId = "morning", position = 1.0),
            deed("plank", "Планка", Schedule(repeat = daily), "morning", 2.0) { copy(timer = TimerSpec.Down(40)) },
            deed("shave", "Бритьё", Schedule(LocalDate(2026, 12, 27), repeat = Repeat.EveryDays(3)), "morning", 3.0),
            deed("mask", "Маска для лица", Schedule(repeat = Repeat.Weekdays(setOf(DayOfWeek.SUNDAY))), "morning", 4.0),
            deed(
                "english",
                "Английский",
                Schedule(start, repeat = daily, time = TimeSlot(LocalTime(9, 0), LocalTime(9, 30), autoMark = true)),
                position = 1.0,
            ) { copy(goalId = "eng120") },
            deed(
                "report",
                "Отчёт для работы",
                Schedule(today, time = TimeSlot(LocalTime(13, 0), LocalTime(14, 0))),
                position = 2.0,
            ) {
                copy(note = "Взять цифры за ноябрь из общей таблицы. Отправить Марине до 15:00.")
            },
            deed("milk", "Молоко", Schedule(today), "shop", 0.0),
            deed(
                "box",
                "Бокс",
                Schedule(
                    start,
                    time = TimeSlot(LocalTime(19, 0), LocalTime(20, 0)),
                    repeat = Repeat.Weekdays(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)),
                    remind = Remind.Before(30),
                ),
                position = 4.0,
            ) { copy(timer = TimerSpec.Up, goalId = "box100", note = "Взять бинты и капу.") },
            deed("warm", "Разминка", parentId = "box", position = 0.0),
            deed("spar", "Спарринг", Schedule(repeat = Repeat.Weekdays(setOf(DayOfWeek.WEDNESDAY))), "box", 1.0),
            deed(
                "bag",
                "Работа на мешке",
                Schedule(repeat = Repeat.Weekdays(setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY))),
                "box",
                2.0,
            ) {
                copy(timer = TimerSpec.Down(1200))
            },
            deed("insure", "Оформить страховку", Schedule(today.plusDays(-1)), position = 5.0),
            deed(
                "rent",
                "Заплатить за квартиру",
                Schedule(due = LocalDate(2027, 1, 1), repeat = Repeat.Dates(setOf(LocalDate(2027, 1, 1)), true)),
                "home",
                0.0,
            ),
            deed(
                "jog",
                "Пробежка",
                Schedule(
                    LocalDate(2026, 12, 26),
                    repeat = Repeat.Weekdays(setOf(DayOfWeek.TUESDAY, DayOfWeek.SATURDAY)),
                ),
            ) {
                copy(goalId = "run300", goalAmount = 5.0)
            },
        )

    private val lists: List<Record> =
        listOf(
            list("shop", "Покупки", 10.0),
            list("home", "Дом", 11.0),
            deed("bread", "Хлеб", parentId = "shop", position = 1.0),
            deed("cat", "Корм для кота", Schedule(LocalDate(2027, 1, 6), repeat = Repeat.EveryDays(14)), "shop", 2.0),
            deed("gift", "Подарок маме", Schedule(due = LocalDate(2027, 1, 10)), "shop", 3.0),
            deed("tap", "Починить кран", parentId = "home", position = 1.0),
        )

    private fun mark(
        id: String,
        key: String,
        day: LocalDate = today,
        state: MarkState = MarkState.DONE,
        goalId: String? = null,
        unit: Boolean = true,
    ) = Mark(id, key, day, state, unit, goalId)

    private fun slot(
        id: String,
        day: LocalDate,
        minutes: Long,
        from: Int,
        goalId: String? = null,
    ) = TimeEntry(
        "$id|$day",
        id,
        day.toString(),
        id,
        day.toString(),
        day,
        minutes * 60,
        TimeSource.SLOT,
        at(from, 0, day),
        goalId,
    )

    private val done: List<Record> =
        listOf(
            mark("wash", today.toString(), unit = false),
            mark("gym", today.toString(), unit = false),
            mark("morning", today.toString(), state = MarkState.PARTIAL),
            mark("english", today.toString(), goalId = "eng120"),
            slot("english", today, 30, 9),
            mark("milk", "once"),
        )

    /** Boxing every Monday and Friday since April, an hour each time. */
    private val past: List<Record> =
        generateSequence(start) { it.plusDays(1) }
            .takeWhile { it < today }
            .filter { it.dayOfWeek == DayOfWeek.MONDAY || it.dayOfWeek == DayOfWeek.FRIDAY }
            .flatMap { day ->
                listOf(mark("box", day.toString(), day, goalId = "box100"), slot("box", day, 58, 19, "box100"))
            }.toList() +
            listOf(GoalEntry("r1", "run300", start, 2.0), GoalEntry("r2", "run300", LocalDate(2026, 11, 1), 118.0))

    private val voice: List<Record> =
        listOf(list("voice", "Тренировка голоса", 14.0).copy(show = ListShow.Anytime)) +
            listOf(
                "Дыхание животом" to "2 мин",
                "Зевок" to "5 раз",
                "Губы: «брр»" to "1 мин",
                "Мычание" to "2 мин",
            ).mapIndexed {
                at,
                (name, note),
                ->
                deed("voice$at", name, parentId = "voice", position = at.toDouble()) { copy(note = note) }
            } +
            listOf(3 to 11, 11 to 11, 19 to 11, 28 to 11, 9 to 12, 18 to 12, 22 to 12, 27 to 12).flatMapIndexed {
                at,
                (day, month),
                ->
                val date = LocalDate(2026, month, day)
                val key = "s:v$at"
                val isPart = date == LocalDate(2026, 12, 22)
                listOf(
                    Session("v$at", "voice", date),
                    mark("voice", key, date, if (isPart) MarkState.PARTIAL else MarkState.DONE),
                ) +
                    List(if (isPart) 2 else 4) { mark("voice$it", key, date, unit = false) }
            }

    private val words: List<Record> =
        listOf(
            list("words", "Английские слова", 12.0).copy(
                show = ListShow.Parts(10),
                goalId = "vocabulary",
                goalAmount = 1.0,
            ),
        ) +
            List(100) { deed("word$it", "word ${it + 1} — слово", parentId = "words", position = it.toDouble()) } +
            List(33) {
                mark(
                    "word$it",
                    Keys.ONCE,
                    if (it <
                        30
                    ) {
                        today.plusDays(-1)
                    } else {
                        today
                    },
                    goalId = "vocabulary",
                ).copy(amount = 1.0)
            }

    private val hallDays = listOf("back" to "Спина", "chest" to "Грудь", "legs" to "Ноги", "arms" to "Плечи")

    /** "Зал": four days in a circle, two circles behind, "Спина" is next. */
    private val hall: List<Record> =
        listOf<Record>(
            deed(
                "hall",
                "Зал",
                Schedule(
                    today.plusDays(1),
                    time = TimeSlot(LocalTime(18, 0), LocalTime(19, 0)),
                    repeat = Repeat.Circle(2),
                ),
                position = 8.0,
            ) {
                copy(area = Area.HEALTH)
            },
        ) +
            hallDays.flatMapIndexed { at, (id, name) ->
                listOf(deed(id, name, parentId = "hall", position = at.toDouble())) +
                    listOf(
                        "Разминка" to "10 мин",
                        "Жим лёжа" to "4 подхода",
                        "Разводка гантелей" to "3 подхода",
                    ).mapIndexed {
                        index,
                        (title, note),
                        ->
                        deed("$id$index", title, parentId = id, position = index.toDouble()) { copy(note = note) }
                    } + deed("${id}3", "Планка", parentId = id, position = 3.0) { copy(timer = TimerSpec.Down(40)) }
            } +
            listOf(19, 20, 21, 22, 25, 26, 27, 28).flatMapIndexed { at, day ->
                val id = hallDays[at % 4].first
                val date = LocalDate(2026, 12, day)
                val isPart = day == 26
                listOf(mark(id, date.toString(), date, if (isPart) MarkState.PARTIAL else MarkState.DONE)) +
                    List(if (isPart) 3 else 4) { mark("$id$it", date.toString(), date, unit = false) }
            }

    private val stages: List<Record> =
        listOf("Обновить резюме", "Собрать портфолио", "Написать знакомым", "Откликнуться на 10 мест", "Собеседования")
            .mapIndexed { at, title ->
                deed("stage$at", title, position = at.toDouble()) { copy(goalId = "job") }
            } +
            listOf(LocalDate(2026, 11, 2), LocalDate(2026, 12, 20)).mapIndexed { at, day ->
                mark("stage$at", Keys.ONCE, day, goalId = "job")
            }

    /** Money put aside every month, lessons since September and a run every week. */
    private val added: List<Record> =
        listOf(6 to 1000, 7 to 500, 8 to 600, 9 to 500, 10 to 400, 11 to 200, 12 to 200).map { (month, sum) ->
            GoalEntry("s$month", "save", LocalDate(2026, month, 1), sum.toDouble())
        } +
            generateSequence(LocalDate(2026, 11, 17)) { it.plusDays(1) }
                .takeWhile { it < today }
                .map { mark("english", it.toString(), it, goalId = "eng120") } +
            listOf(28 to 11, 5 to 12, 12 to 12, 19 to 12, 26 to 12).map { (day, month) ->
                val date = LocalDate(2026, month, day)
                mark("jog", date.toString(), date, goalId = "run300").copy(amount = 5.0)
            }

    /** The plank of the morning, 14 seconds after its start. */
    val plankRun =
        TimerRun(
            itemId = "plank",
            key = today.toString(),
            unitId = "morning",
            unitKey = today.toString(),
            day = today,
            target = 40,
            runningSince = at(13, 20) - 14.seconds,
            confirmedAt = at(13, 20) - 14.seconds,
        )

    val all: List<Record> = goals + plan + lists + done + past + voice + words + hall + stages + added
}
