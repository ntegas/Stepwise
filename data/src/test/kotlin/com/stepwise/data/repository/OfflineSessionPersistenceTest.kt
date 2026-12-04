package com.stepwise.data.repository

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.FakeClock
import com.stepwise.core.database.STEPWISE_DATABASE_MIGRATIONS
import com.stepwise.core.database.StepwiseDatabase
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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

    @Suppress("SpreadOperator")
    private fun openDatabase(): StepwiseDatabase =
        Room
            .databaseBuilder(context, StepwiseDatabase::class.java, databaseName)
            .addMigrations(*STEPWISE_DATABASE_MIGRATIONS)
            .allowMainThreadQueries()
            .build()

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
    fun `upgrade from reconstructed version seven preserves sessions and pending writes`() =
        runTest {
            withDatabase { database ->
                val repository = SessionRepositoryImpl(database, FakeClock(now))
                assertEquals(AppResult.Success(Unit), repository.upsertSessionWithMetricValues(session, emptyList()))
            }

            val path = context.getDatabasePath(databaseName)
            val oldDatabase = SQLiteDatabase.openDatabase(path.path, null, SQLiteDatabase.OPEN_READWRITE)
            try {
                // The only schema delta in 7 → 8 was adding Settings. Drop Room's current identity
                // so the fixture cannot be mistaken for an already-validated version eight database.
                oldDatabase.execSQL("DROP TABLE settings")
                oldDatabase.execSQL("DROP TABLE room_master_table")
                oldDatabase.version = 7
            } finally {
                oldDatabase.close()
            }

            withDatabase { database ->
                val repository = SessionRepositoryImpl(database, FakeClock(now))
                assertEquals(AppResult.Success(session), repository.getById(session.id))
                assertEquals(1, database.outboxDao().count())
                assertNull(database.settingsDao().getByUserId(session.userId.value))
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
