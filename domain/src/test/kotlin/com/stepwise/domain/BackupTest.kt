package com.stepwise.domain

import com.stepwise.domain.engine.Planner
import com.stepwise.domain.engine.Search
import com.stepwise.domain.engine.Signals
import com.stepwise.domain.engine.Tick
import com.stepwise.domain.engine.plusDays
import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.ItemKind
import com.stepwise.domain.model.ListShow
import com.stepwise.domain.model.Mark
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Move
import com.stepwise.domain.model.Pulse
import com.stepwise.domain.model.Record
import com.stepwise.domain.model.Repeat
import com.stepwise.domain.model.Schedule
import com.stepwise.domain.model.Settings
import com.stepwise.domain.model.ThemeMode
import com.stepwise.domain.model.TimeEntry
import com.stepwise.domain.model.TimeSource
import com.stepwise.domain.model.TimerRun
import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** The person's copy: everything comes back, and nothing on the phone suffers from any file. */
class BackupTest {
    private val world = World()

    private fun filled() =
        world.apply {
            put(Goal("g", "Цель", today), Settings(theme = ThemeMode.DARK))
            deed("Урок", Schedule(today, repeat = Repeat.EveryDays(1))) { copy(goalId = "g", note = "«Заметка»\n2") }
            tap("Урок")
        }

    @Test
    fun `a copy brings everything back to an empty phone`() {
        filled()
        val file = checkNotNull(Backup.read(Backup.write(world.data, world.at(10))))
        assertEquals(world.at(10), file.savedAt)
        val back = Data.EMPTY.apply(Backup.merge(Data.EMPTY, file))
        val own = world.data.settings.copy(welcomed = true)
        assertEquals((world.data.all - world.data.settings + own).toSet(), back.all.toSet())
    }

    @Test
    fun `loading twice adds nothing and changes nothing`() {
        filled()
        val file = checkNotNull(Backup.read(Backup.write(world.data, world.at(10))))
        val deed =
            world.data.items.values
                .single()
        world.put(deed.copy(title = "Новое имя"))
        assertTrue(Backup.merge(world.data, file).isEmpty())
    }

    private fun load(
        into: Data,
        vararg records: Record,
    ): Data {
        val text =
            Backup.json.encodeToString(
                Backup.File.serializer(),
                Backup.File("stepwise", 1, null, records.toList()),
            )
        return into.apply(Backup.merge(into, checkNotNull(Backup.read(text))))
    }

    private fun use(data: Data) {
        for (day in listOf(world.today, world.today.plusDays(1))) {
            Planner(data, world.today).plan(day)
        }
        Tick(data, world.at(12), world.zone).changes()
        Signals(data, world.zone).next(world.at(12))
        Search(data).find("")
        data.items.values.forEach { Planner(data, world.today).rootOf(it) }
    }

    @Test
    fun `strange records are left out and never stop the app`() {
        val good = Item("good", "Хорошее", world.today, schedule = Schedule(world.today))
        val daily = Schedule(world.today, repeat = Repeat.EveryDays(1))
        val far = LocalDate(999_999, 1, 1)
        val bad =
            listOf(
                Item("a", "x", world.today, schedule = Schedule(repeat = Repeat.EveryDays(0))),
                Item("b", "x", world.today, schedule = Schedule(world.today, repeat = Repeat.Circle(-1))),
                Item("c", "x", world.today, ItemKind.LIST, show = ListShow.Parts(-1)),
                Item("d", "x", world.today, schedule = Schedule(due = far, repeat = Repeat.EveryDays(1))),
                Item("e", "x".repeat(3_000_000), world.today),
                Item("f|g", "x", world.today),
                Mark("good", "abc", world.today, MarkState.DONE, true),
                Move("good", "нет", world.today),
                TimeEntry("t", "good", "once", "good", "once", world.today, Long.MAX_VALUE, TimeSource.MANUAL),
                TimerRun("good", "once", "good", "once", world.today, confirmedAt = world.at(1)),
                Pulse(world.at(1)),
            )
        val data = load(Data.EMPTY, good, Item("daily", "x", world.today, schedule = daily), *bad.toTypedArray())
        assertEquals(setOf("good", "daily"), data.all.map { it.id }.toSet())
        use(data)
    }

    @Test
    fun `items that hold themselves or each other stand on their own`() {
        val data =
            load(
                Data.EMPTY,
                Item("a", "a", world.today, ItemKind.LIST, "a", show = ListShow.All),
                Item("b", "b", world.today, ItemKind.LIST, "c", show = ListShow.All),
                Item("c", "c", world.today, parentId = "b", attachedListId = "b", schedule = Schedule(world.today)),
                Item("d", "d", world.today, parentId = "нет"),
            )
        use(data)
        assertNull(data.items.getValue("a").parentId)
        assertNull(data.items.getValue("d").parentId)
    }

    @Test
    fun `lists attached to deeds of each other do not go round`() {
        val today = Schedule(world.today)
        val data =
            load(
                Data.EMPTY,
                Item("l", "l", world.today, ItemKind.LIST, show = ListShow.All),
                Item("m", "m", world.today, ItemKind.LIST, show = ListShow.All),
                Item("x", "x", world.today, parentId = "l", attachedListId = "m", schedule = today),
                Item("y", "y", world.today, parentId = "m", attachedListId = "l", schedule = today),
            )
        use(data)
    }

    @Test
    fun `what was deleted comes back with its lines`() {
        val list = Item("l", "Дом", world.today, ItemKind.LIST)
        world.put(list)
        val lines = listOf(world.deed("Окна", parent = list), world.deed("Пол", parent = list))
        world.put(Mark(lines[0].id, "once", world.today, MarkState.DONE, true))
        val file = checkNotNull(Backup.read(Backup.write(world.data, world.at(10))))
        world.apply(world.editing.delete(list))
        assertNotNull(
            world.data.items
                .getValue(lines[0].id)
                .deletedOn,
        )
        world.apply(Backup.merge(world.data, file))
        assertEquals(2, world.data.children("l").size)
        assertTrue(
            world.data.items.values
                .all { it.isLive },
        )
    }

    @Test
    fun `an old move does not pull a deed away from its new day`() {
        val deed = world.deed("Врач", Schedule(world.today))
        world.put(Move(deed.id, "once", world.today.plusDays(3)))
        val file = checkNotNull(Backup.read(Backup.write(world.data, world.at(10))))
        val moved =
            world.data.items
                .getValue(deed.id)
                .let { it.copy(schedule = Schedule(world.today.plusDays(1))) }
        world.apply(world.editing.save(listOf(moved), emptySet()))
        world.apply(Backup.merge(world.data, file))
        assertTrue(world.data.moves.isEmpty())
    }

    @Test
    fun `settings of the file are taken while the own ones are untouched`() {
        val dark = Settings(theme = ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, load(Data.of(listOf(Settings(welcomed = true))), dark).settings.theme)
        val own = Data.of(listOf(Settings(theme = ThemeMode.LIGHT, welcomed = true)))
        assertEquals(ThemeMode.LIGHT, load(own, dark).settings.theme)
    }

    @Test
    fun `a wrong damaged or newer file is refused`() {
        filled()
        val text = Backup.write(world.data, world.at(10))
        assertNotNull(Backup.read(text))
        listOf("", "привет", "{}", "[1,2]", text.dropLast(5), text.replace("\"version\":1", "\"version\":99")).forEach {
            assertNull(Backup.read(it), it.take(20))
        }
    }
}
