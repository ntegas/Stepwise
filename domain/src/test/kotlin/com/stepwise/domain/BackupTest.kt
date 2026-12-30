package com.stepwise.domain

import com.stepwise.domain.model.Data
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.Repeat
import com.stepwise.domain.model.Schedule
import com.stepwise.domain.model.Settings
import com.stepwise.domain.model.ThemeMode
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
        assertEquals(world.data.all.toSet(), back.all.toSet())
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
