package com.stepwise.core.database

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.RecurrencePattern
import com.stepwise.core.model.RoutineTimeTracking
import com.stepwise.core.model.TaskStep
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class CompositionMigrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val databaseName = "composition-migration-test.db"

    companion object {
        private const val FRESH_INSTALL_DATABASE_NAME = "fresh-install-metric-seed-test.db"
    }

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
    fun removeDatabase() {
        context.deleteDatabase(databaseName)
        context.deleteDatabase(FRESH_INSTALL_DATABASE_NAME)
    }

    @Test
    fun `a fresh install seeds the canonical Metric catalog via onCreate`() =
        runTest {
            val database =
                Room
                    .databaseBuilder(context, StepwiseDatabase::class.java, FRESH_INSTALL_DATABASE_NAME)
                    .addMigrations(*STEPWISE_DATABASE_MIGRATIONS)
                    .addCallback(CanonicalMetricSeedCallback())
                    .allowMainThreadQueries()
                    .build()
            try {
                val seededMetrics = database.metricDao().observeAll().first()
                val seededKeys = seededMetrics.map { it.key }.toSet()
                assertEquals(CANONICAL_METRIC_KEYS, seededKeys)
            } finally {
                database.close()
            }
        }

    @Test
    fun `v8 upgrades in place and keeps standalone execution after reopening`() =
        runTest {
            createV8Database()

            withDatabase { database ->
                assertEquals(16, database.openHelper.writableDatabase.version)
                assertEquals("standalone", database.sessionSyncDao().getById("session-1")?.sourceId)
                val metric = database.sessionDao().getMetricValuesForSession("session-1").single()
                assertEquals(40.0, metric.actualValue, 0.0)
                assertNull(database.compositionDao().revisionFor("owner", "routine", LocalDate(2026, 12, 4)))
                // MIGRATION_10_11 seeds the canonical Metric catalog (CanonicalMetricSeed.kt) -
                // an upgrading install must end up with all 6 rows, not just a fresh one.
                val seededMetrics = database.metricDao().observeAll().first()
                val seededKeys = seededMetrics.map { it.key }.toSet()
                assertEquals(CANONICAL_METRIC_KEYS, seededKeys)
            }
            withDatabase { database ->
                assertEquals("event-1", database.sessionSyncDao().getById("session-1")?.clientEventId)
            }
        }

    @Test
    fun `legacy Task starts without steps and retains added steps after reopening`() =
        runTest {
            createV8Database()
            val steps = listOf(TaskStep("first", "Milk"), TaskStep("second", "Bread"))
            withDatabase { database ->
                val dao = database.taskDao()
                val existing = checkNotNull(dao.getById("task-1")).toDomain()
                assertEquals("Groceries", existing.title)
                assertTrue(existing.steps.isEmpty())
                dao.upsert(existing.copy(steps = steps).toEntity())
            }
            withDatabase { database ->
                assertEquals(
                    steps,
                    database
                        .taskDao()
                        .getById("task-1")
                        ?.toDomain()
                        ?.steps,
                )
            }
        }

    @Test
    fun `undo receipt survives reopening and stays scoped to its owner`() =
        runTest {
            createV8Database()
            val receipt = CompositionUndoEntity("owner", "batch", "session-1", null, false, false)
            withDatabase { database ->
                database.compositionUndoDao().insert(listOf(receipt))
            }
            withDatabase { database ->
                val dao = database.compositionUndoDao()
                assertEquals(listOf(receipt), dao.entries("owner", "batch"))
                assertTrue(dao.entries("another-owner", "batch").isEmpty())
                dao.consume("owner", "batch", "session-1")
            }
            withDatabase { database ->
                val dao = database.compositionUndoDao()
                assertTrue(dao.entries("owner", "batch").isEmpty())
                assertTrue(dao.wasUndone("owner", "session-1"))
                assertTrue(!dao.wasUndone("another-owner", "session-1"))
            }
        }

    @Test
    fun `a failed pending replacement rolls back its title and placements`() =
        runTest {
            val today = LocalDate(2026, 12, 4)
            val pending = CompositionRevisionEntity("owner", "routine", LocalDate(2026, 12, 5), "Pending routine")
            val original = placement(pending, "original", position = 0)
            withDatabase { database ->
                val dao = database.compositionDao()
                dao.insertComposition(CompositionEntity("owner", "routine", CompositionKind.ROUTINE))
                dao.savePendingRevision(today, pending, listOf(original))
                val invalid = listOf(placement(pending, "one", position = 0), placement(pending, "two", position = 0))
                val failure =
                    runCatching {
                        dao.savePendingRevision(today, pending.copy(title = "Invalid replacement"), invalid)
                    }.exceptionOrNull()
                assertTrue(failure is SQLiteConstraintException)
            }
            withDatabase { database ->
                val dao = database.compositionDao()
                assertEquals(pending, dao.revisionFor("owner", "routine", pending.effectiveOn))
                assertEquals(listOf(original), dao.placementsFor("owner", "routine", pending.effectiveOn))
            }
        }

    @Test
    fun `new revisions take effect on the next day and preserve earlier ordered schedules`() =
        runTest {
            val day = LocalDate(2026, 12, 4)
            val tomorrow = LocalDate(2026, 12, 5)
            val initial = CompositionRevisionEntity("owner", "routine", day, "Old routine")
            val revised = initial.copy(effectiveOn = tomorrow, title = "Revised routine")
            val first = placement(initial, "first", position = 0)
            val second = placement(initial, "second", position = 1)
            val replacement =
                placement(revised, "replacement", position = 0).copy(recurrenceRuleId = null, pattern = null)
            val onDemand =
                placement(revised, "optional", position = 1).copy(
                    recurrenceRuleId = null,
                    pattern = null,
                    startsOn = null,
                )
            withDatabase { database ->
                val dao = database.compositionDao()
                dao.insertComposition(CompositionEntity("owner", "routine", CompositionKind.ROUTINE))
                dao.savePendingRevision(LocalDate(2026, 12, 3), initial, listOf(second, first))
                dao.savePendingRevision(day, revised, listOf(onDemand, replacement))
            }
            withDatabase { database ->
                val dao = database.compositionDao()
                assertEquals(initial, dao.revisionFor("owner", "routine", day))
                assertEquals(listOf(first, second), dao.placementsFor("owner", "routine", day))
                assertEquals(revised, dao.revisionFor("owner", "routine", tomorrow))
                assertEquals(listOf(replacement, onDemand), dao.placementsFor("owner", "routine", tomorrow))
                assertNull(dao.revisionFor("another-owner", "routine", tomorrow))
            }
        }

    @Test
    fun `v15 upgrade adds goalId and projectId as nullable columns without touching existing rows`() =
        runTest {
            createFixture("stepwise.roomV15Fixture") { database ->
                seedStandaloneExecution(database)
                database.execSQL("INSERT INTO compositions (userId, id, kind) VALUES ('owner', 'routine', 'ROUTINE')")
            }
            withDatabase { database ->
                assertEquals(16, database.openHelper.writableDatabase.version)
                val entity = checkNotNull(database.compositionDao().compositionFor("owner", "routine"))
                // The pre-existing columns (and the pre-existing session row from before the
                // migration) must survive untouched - the new columns being nullable doesn't by
                // itself prove the migration left the rest of the row alone.
                assertEquals(CompositionKind.ROUTINE, entity.kind)
                assertEquals(false, entity.archived)
                assertNull(entity.goalId)
                assertNull(entity.projectId)
                val metric = database.sessionDao().getMetricValuesForSession("session-1").single()
                assertEquals(40.0, metric.actualValue, 0.0)
            }
        }

    @Test
    fun `v13 keeps routine placements and recorded time while new settings persist separately`() =
        runTest {
            val day = LocalDate.fromEpochDays(20791L)
            createFixture("stepwise.roomV13Fixture", ::seedLegacyRoutine)
            withDatabase { database ->
                val dao = database.compositionDao()
                val old = dao.placementsFor("owner", "routine", day).single()
                assertEquals("standalone", old.sourceId)
                assertEquals(RecurrencePattern.Daily, old.pattern)
                assertEquals(RoutineTimeTracking.NONE, old.timeTracking)
                assertNull(old.plannedMinutes)
                val metric = database.sessionDao().getMetricValuesForSession("session-1").single()
                assertEquals(40.0, metric.actualValue, 0.0)

                val next = LocalDate.fromEpochDays(20792L)
                val revision = CompositionRevisionEntity("owner", "routine", next, "Boxing")
                val changed =
                    old.copy(
                        effectiveOn = next,
                        timeTracking = RoutineTimeTracking.PLANNED,
                        plannedMinutes = 60,
                    )
                dao.savePendingRevision(day, revision, listOf(changed))
                assertEquals(old, dao.placementsFor("owner", "routine", day).single())
                assertEquals(changed, dao.placementsFor("owner", "routine", next).single())
            }
        }

    private fun placement(
        revision: CompositionRevisionEntity,
        id: String,
        position: Int,
    ): CompositionPlacementEntity =
        CompositionPlacementEntity(
            userId = revision.userId,
            compositionId = revision.compositionId,
            effectiveOn = revision.effectiveOn,
            id = id,
            position = position,
            sourceType = ExecutableKind.ACTIVITY,
            sourceId = id,
            recurrenceRuleId = "rule-$id",
            pattern = RecurrencePattern.Daily,
            startsOn = revision.effectiveOn,
            endsOn = null,
            time = null,
        )

    private fun createV8Database() =
        createFixture("stepwise.roomV8Fixture") { database ->
            seedStandaloneExecution(database)
            database.execSQL(
                """
                INSERT INTO tasks (id, userId, title, archived, createdAt, updatedAt, version)
                VALUES ('task-1', 'owner', 'Groceries', 0, 0, 0, 1)
                """.trimIndent(),
            )
        }

    private fun createFixture(
        fixtureProperty: String,
        seed: (SQLiteDatabase) -> Unit,
    ) {
        val schemaPath = checkNotNull(System.getProperty(fixtureProperty))
        val schemaText = File(schemaPath).readText()
        val schema = JSONObject(schemaText).getJSONObject("database")
        val file = context.getDatabasePath(databaseName)
        file.parentFile?.mkdirs()
        SQLiteDatabase.openOrCreateDatabase(file.path, null).use { database ->
            val entities = schema.getJSONArray("entities")
            for (index in 0 until entities.length()) {
                val entity = entities.getJSONObject(index)
                val table = entity.getString("tableName")
                database.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                createIndices(database, entity, table)
            }
            val setup = schema.getJSONArray("setupQueries")
            for (index in 0 until setup.length()) {
                database.execSQL(setup.getString(index))
            }
            seed(database)
            database.version = schema.getInt("version")
        }
    }

    private fun seedLegacyRoutine(database: SQLiteDatabase) {
        seedStandaloneExecution(database)
        database.execSQL("INSERT INTO compositions (userId, id, kind) VALUES ('owner', 'routine', 'ROUTINE')")
        database.execSQL(
            "INSERT INTO composition_revisions (userId, compositionId, effectiveOn, title) " +
                "VALUES ('owner', 'routine', 20791, 'Evening routine')",
        )
        database.execSQL(
            """
            INSERT INTO composition_placements
                (userId, compositionId, effectiveOn, id, position, sourceType, sourceId, pattern, startsOn)
            VALUES ('owner', 'routine', 20791, 'step', 0, 'ACTIVITY', 'standalone', 'DAILY', 20791)
            """.trimIndent(),
        )
    }

    private fun createIndices(
        database: SQLiteDatabase,
        entity: JSONObject,
        table: String,
    ) {
        val indices = entity.optJSONArray("indices") ?: return
        for (index in 0 until indices.length()) {
            val sql = indices.getJSONObject(index).getString("createSql")
            database.execSQL(sql.replace("\${TABLE_NAME}", table))
        }
    }

    private fun seedStandaloneExecution(database: SQLiteDatabase) {
        database.execSQL(
            """
            INSERT INTO sessions (id, userId, sourceType, sourceId, date, status, clientEventId, updatedAt, version)
            VALUES ('session-1', 'owner', 'ACTIVITY', 'standalone', 20791, 'DONE', 'event-1', 0, 1)
            """.trimIndent(),
        )
        database.execSQL(
            """
            INSERT INTO session_metric_values (id, sessionId, metricId, actualValue, updatedAt, version)
            VALUES ('metric-1', 'session-1', 'duration_minutes', 40.0, 0, 1)
            """.trimIndent(),
        )
    }
}
