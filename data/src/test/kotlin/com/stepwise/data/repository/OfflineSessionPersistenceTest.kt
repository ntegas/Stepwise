package com.stepwise.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.FakeClock
import com.stepwise.core.database.StepwiseDatabase
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SessionIdentity
import com.stepwise.core.model.SessionMetricValue
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Instant

@RunWith(RobolectricTestRunner::class)
class OfflineSessionPersistenceTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val databaseName = "offline-session-test.db"
    private val now = Instant.parse("2026-12-04T08:00:00Z")
    private val session =
        Session(
            id = SessionId("session-a"),
            userId = UserId("local-user"),
            sourceType = ExecutableKind.ACTIVITY,
            sourceId = "walking",
            date = LocalDate(2026, 12, 4),
            status = ExecutionStatus.DONE,
            clientEventId = "event-a",
            notes = null,
            sync = SyncMetadata(updatedAt = now, version = 1, deletedAt = null),
        )

    private fun openDatabase(): StepwiseDatabase =
        Room.databaseBuilder(context, StepwiseDatabase::class.java, databaseName).allowMainThreadQueries().build()

    private suspend fun withDatabase(block: suspend (StepwiseDatabase) -> Unit) {
        val database = openDatabase()
        try {
            block(database)
        } finally {
            database.close()
        }
    }

    @After
    fun removeTestDatabase() {
        context.deleteDatabase(databaseName)
    }

    @Test
    fun `retry after reopen preserves the edited session and an independent completion`() =
        runTest {
            val edited = session.copy(notes = "Corrected distance")
            val independent = session.copy(id = SessionId("session-b"), clientEventId = "event-b")
            withDatabase { database ->
                val repository = SessionRepositoryImpl(database, FakeClock(now))
                for (entry in listOf(session, independent, edited)) {
                    assertEquals(AppResult.Success(Unit), repository.upsertSessionWithMetricValues(entry, emptyList()))
                }
            }
            withDatabase { database ->
                val repository = SessionRepositoryImpl(database, FakeClock(now))
                assertEquals(AppResult.Success(edited), repository.getByClientEventId(session.clientEventId))
                assertEquals(AppResult.Success(Unit), repository.upsertSessionWithMetricValues(edited, emptyList()))
                assertEquals(setOf(edited, independent), repository.observeAll(session.userId).first().toSet())
                assertEquals(2, database.outboxDao().count())
            }
        }

    @Test
    fun `retrying an offline metric correction after reopen keeps one completion and one metric`() =
        runTest {
            val metricId = MetricId("duration_minutes")
            val initial =
                SessionMetricValue(
                    id = SessionIdentity.deterministicMetricValueId(session.id, metricId),
                    sessionId = session.id,
                    metricId = metricId,
                    plannedValue = 60.0,
                    actualValue = 60.0,
                    sync = session.sync,
                )
            val corrected = initial.copy(actualValue = 40.0)
            withDatabase { database ->
                val repository = SessionRepositoryImpl(database, FakeClock(now))
                val initialWrite = repository.upsertSessionWithMetricValues(session, listOf(initial))
                assertEquals(AppResult.Success(Unit), initialWrite)
                val result = repository.upsertSessionWithMetricValues(session, listOf(corrected))
                assertEquals(AppResult.Success(Unit), result)
            }
            withDatabase { database ->
                val repository = SessionRepositoryImpl(database, FakeClock(now))
                val expected = AppResult.Success(listOf(corrected))
                assertEquals(expected, repository.getMetricValuesForSession(session.id))
                val result = repository.upsertSessionWithMetricValues(session, listOf(corrected))
                assertEquals(AppResult.Success(Unit), result)
                assertEquals(expected, repository.getMetricValuesForSession(session.id))
                assertEquals(listOf(session), repository.observeAll(session.userId).first())
                assertEquals(2, database.outboxDao().count())
            }
        }

    @Test
    fun `failure during queue write rolls back the edit and permits retry after reopen`() =
        runTest {
            val edited = session.copy(notes = "Updated offline")
            withDatabase { database ->
                val repository = SessionRepositoryImpl(database, FakeClock(now))
                assertEquals(AppResult.Success(Unit), repository.upsertSessionWithMetricValues(session, emptyList()))
                val queuedBeforeEdit = database.outboxDao().getAll()
                database.openHelper.writableDatabase.execSQL(
                    "CREATE TEMP TRIGGER fail_queue BEFORE INSERT ON outbox " +
                        "BEGIN SELECT RAISE(ABORT, 'simulated queue write failure'); END",
                )
                assertTrue(repository.upsertSessionWithMetricValues(edited, emptyList()) is AppResult.Failure)
                assertEquals(queuedBeforeEdit, database.outboxDao().getAll())
            }
            withDatabase { database ->
                val repository = SessionRepositoryImpl(database, FakeClock(now))
                assertEquals(AppResult.Success(session), repository.getById(session.id))
                assertEquals(AppResult.Success(Unit), repository.upsertSessionWithMetricValues(edited, emptyList()))
                assertEquals(listOf(edited), repository.observeAll(session.userId).first())
                assertEquals(1, database.outboxDao().count())
            }
        }

    @Test
    fun `deleted completion stays out of history after reopen`() =
        runTest {
            val deleted = session.copy(sync = session.sync.copy(deletedAt = now))
            withDatabase { database ->
                val repository = SessionRepositoryImpl(database, FakeClock(now))
                for (entry in listOf(session, deleted)) {
                    assertEquals(AppResult.Success(Unit), repository.upsertSessionWithMetricValues(entry, emptyList()))
                }
            }
            withDatabase { database ->
                val repository = SessionRepositoryImpl(database, FakeClock(now))
                assertEquals(emptyList<Session>(), repository.observeAll(session.userId).first())
                assertEquals(AppResult.Success(deleted), repository.getById(session.id))
                assertEquals(1, database.outboxDao().count())
            }
        }
}
