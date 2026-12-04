package com.stepwise.core.database

import androidx.paging.PagingSource
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Instant

@RunWith(RobolectricTestRunner::class)
class SessionHistoryTest {
    private val database =
        Room
            .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), StepwiseDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    private val dao = database.sessionDao()
    private val day = LocalDate(2026, 12, 4)
    private val earlier = LocalDate(2026, 12, 3)

    @After
    fun closeDatabase() {
        database.close()
    }

    @Test
    fun `history date bounds are inclusive and independently optional`() =
        runTest {
            val now = Instant.fromEpochMilliseconds(0)
            val row =
                SessionEntity(
                    id = "a",
                    userId = "owner",
                    sourceType = ExecutableKind.ACTIVITY,
                    sourceId = "walking",
                    date = day,
                    status = ExecutionStatus.DONE,
                    clientEventId = "event-a",
                    notes = null,
                    startedAt = null,
                    pausedAt = null,
                    sync = SyncColumns(now, 1, null),
                )
            dao.upsertSession(row)
            dao.upsertSession(row.copy(id = "b", clientEventId = "event-b"))
            dao.upsertSession(row.copy(id = "c", clientEventId = "event-c", date = earlier))
            dao.upsertSession(row.copy(id = "d", clientEventId = "event-d", sync = row.sync.copy(deletedAt = now)))
            dao.upsertSession(row.copy(id = "e", clientEventId = "event-e", userId = "other"))

            assertEquals(listOf("b", "a", "c"), historyIds(null, null))
            assertEquals(listOf("b", "a"), historyIds(day, null))
            assertEquals(listOf("c"), historyIds(null, earlier))
            assertEquals(listOf("b", "a"), historyIds(day, day))
            assertEquals(emptyList<String>(), historyIds(day, earlier))
        }

    private suspend fun historyIds(
        from: LocalDate?,
        to: LocalDate?,
    ): List<String> {
        val source = dao.pagedHistory("owner", null, null, from, to)
        val page = source.load(PagingSource.LoadParams.Refresh(null, 30, placeholdersEnabled = false))
        return (page as PagingSource.LoadResult.Page).data.map { it.id }
    }
}
