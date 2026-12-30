package com.stepwise.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.stepwise.domain.model.Change
import com.stepwise.domain.model.Goal
import com.stepwise.domain.model.Item
import com.stepwise.domain.model.Mark
import com.stepwise.domain.model.MarkState
import com.stepwise.domain.model.Record
import com.stepwise.domain.model.Repeat
import com.stepwise.domain.model.Schedule
import com.stepwise.domain.model.Settings
import com.stepwise.domain.model.drop
import com.stepwise.domain.model.put
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class StoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, StepwiseDb::class.java).build()
    private val day = LocalDate(2026, 12, 30)
    private val deed = Item("a", "Бокс", day, schedule = Schedule(date = day, repeat = Repeat.EveryDays(2)))

    @After
    fun close() = db.close()

    @Test
    fun `everything saved is there after a restart`() =
        runTest {
            val records: List<Record> =
                listOf(
                    deed,
                    Goal("g", "100 часов", day),
                    Mark("a", "2026-12-30", day, MarkState.DONE, unit = true),
                    Settings(currency = "$"),
                )
            Store(db.records()).update { records.map(::put) }
            assertEquals(records.toSet(), Store(db.records()).load().all.toSet())
        }

    @Test
    fun `what update returns undoes it`() =
        runTest {
            val store = Store(db.records())
            store.update { listOf(put(deed)) }
            val undo = store.update { listOf(put(deed.copy(title = "Плавание")), put(deed.copy(id = "b"))) }
            store.update { undo }
            assertEquals(listOf(deed), Store(db.records()).load().all)
        }

    @Test
    fun `quick changes one after another are all kept`() =
        runTest {
            val store = Store(db.records())
            store.update { listOf(put(deed.copy(title = ""))) }
            (1..50)
                .map {
                    async {
                        store.update { data ->
                            listOf(
                                put(
                                    data.items.getValue("a").let {
                                        it.copy(
                                            title =
                                                it.title + "x",
                                        )
                                    },
                                ),
                            )
                        }
                    }
                }.awaitAll()
            assertEquals(
                50,
                Store(db.records())
                    .load()
                    .items
                    .getValue("a")
                    .title.length,
            )
        }

    @Test
    fun `the last of two changes to one record wins`() =
        runTest {
            Store(db.records()).update { listOf(put(deed), drop(deed)) }
            assertTrue(Store(db.records()).load().all.isEmpty())
            Store(db.records()).update { listOf(Change.Drop(Item::class, "a"), put(deed)) }
            assertEquals(1, Store(db.records()).load().all.size)
        }

    @Test
    fun `a damaged row does not take the others with it`() =
        runTest {
            Store(db.records()).update { listOf(put(deed)) }
            db.records().put(listOf(RecordRow("item", "bad", "{")))
            assertEquals(listOf(deed), Store(db.records()).load().all)
        }
}
