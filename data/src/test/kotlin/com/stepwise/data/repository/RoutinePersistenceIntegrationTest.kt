package com.stepwise.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.database.ActivityEntity
import com.stepwise.core.database.StepwiseDatabase
import com.stepwise.core.database.SyncColumns
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SessionIdentity
import com.stepwise.core.model.UserId
import com.stepwise.domain.usecase.CompleteCompositionDayUseCase
import com.stepwise.domain.usecase.CompleteOccurrenceUseCase
import com.stepwise.domain.usecase.GetCompositionDayUseCase
import com.stepwise.domain.usecase.GetCompositionOutcomeUseCase
import com.stepwise.domain.usecase.GetRoutineDaysUseCase
import com.stepwise.domain.usecase.MetricResolver
import com.stepwise.domain.usecase.ResolveOccurrencesUseCase
import com.stepwise.domain.usecase.RoutineDay
import com.stepwise.domain.usecase.RoutinePlannedTime
import com.stepwise.domain.usecase.SaveRoutineCommand
import com.stepwise.domain.usecase.SaveRoutineUseCase
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Instant

/**
 * R-AC7's named strategy (`ARCHITECTURE.md` §606): "Offline completion survives restart and
 * failed bulk write never reports false success." The "never reports false success" half is
 * already proven, within one open connection, by `RoutineBulkCompletionTest`'s own
 * `a late outbox error rolls back an earlier session and its occurrence association` - this file
 * adds the one angle neither that test nor `CompositionRepositoryTest` exercises: a disk-backed
 * database closed and reopened (the same `withDatabase`/`databaseBuilder` pattern
 * `OfflineSessionPersistenceTest` already established for standalone Sessions), applied to
 * `CompleteCompositionDayUseCase`'s bulk write.
 */
@RunWith(RobolectricTestRunner::class)
class RoutinePersistenceIntegrationTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val databaseName = "routine-persistence-test.db"
    private val savedAt = Instant.parse("2026-12-04T12:00:00Z")

    // CompositionRepositoryImpl.saveNextRevision always sets effectiveOn = today + 1 (there is no
    // "effective immediately" path, even for a brand-new composition) - this placements' date
    // must be the day AFTER savedAt's day for the very first revision to ever be active for it,
    // matching RoutineHistoryRecomputeTest/ProgrammeHistoryTest's own date choice.
    private val date = LocalDate(2026, 12, 5)
    private val owner = UserId("owner")

    private fun openDatabase(): StepwiseDatabase =
        Room.databaseBuilder(context, StepwiseDatabase::class.java, databaseName).allowMainThreadQueries().build()

    private suspend fun withStack(block: suspend (RoutineStack) -> Unit) {
        val database = openDatabase()
        try {
            block(RoutineStack(database, FakeClock(savedAt), owner))
        } finally {
            database.close()
        }
    }

    @After
    fun removeTestDatabase() {
        context.deleteDatabase(databaseName)
    }

    @Test
    fun `bulk-completed routine children survive a close and reopen intact`() =
        runTest {
            var routineId = ""
            withStack { stack ->
                stack.seedActivities("walking", "reading")
                val saved = stack.editor.execute(stack.saveCommand(null, date, "walking", "reading"))
                check(saved is AppResult.Success)
                routineId = saved.value.id

                // saveNextRevision always sets effectiveOn = today + 1 - advance past that
                // cutover before bulk-completing, or the brand-new revision isn't active yet.
                stack.clock.advanceTo(Instant.parse("2026-12-05T06:00:00Z"))
                val result = stack.batch.execute(owner, routineId, TimeZone.UTC)
                check(result is AppResult.Success)
                assertEquals(2, result.value.created.size)
            }

            withStack { stack ->
                val day = stack.routineOn(routineId, date)
                assertEquals(2, day.children.size)
                assertTrue(day.children.all { it.status == ExecutionStatus.DONE })
                assertEquals(2, stack.database.outboxDao().count())
            }
        }

    @Test
    fun `a failed bulk write leaves nothing behind across a reopen, and retry then succeeds cleanly`() =
        runTest {
            var routineId = ""
            withStack { stack ->
                stack.seedActivities("walking", "reading")
                val saved = stack.editor.execute(stack.saveCommand(null, date, "walking", "reading"))
                check(saved is AppResult.Success)
                routineId = saved.value.id
                val readingId = stack.sessionIdFor("reading", date)
                stack.database.openHelper.writableDatabase.execSQL(
                    """
                    CREATE TEMP TRIGGER fail_reading BEFORE INSERT ON outbox
                    WHEN NEW.entityId = '${readingId.value}'
                    BEGIN SELECT RAISE(ABORT, 'fixture outbox failure'); END
                    """.trimIndent(),
                )

                stack.clock.advanceTo(Instant.parse("2026-12-05T06:00:00Z"))
                val failed = stack.batch.execute(owner, routineId, TimeZone.UTC)

                val sessionsAfterFailure = stack.sessions
                assertTrue(failed is AppResult.Failure)
                assertTrue(sessionsAfterFailure.observeAll(owner).first().isEmpty())
                assertEquals(0, stack.database.outboxDao().count())
            }

            withStack { stack ->
                val sessions = stack.sessions
                assertTrue(sessions.observeAll(owner).first().isEmpty())
                assertEquals(0, stack.database.outboxDao().count())

                stack.clock.advanceTo(Instant.parse("2026-12-05T06:00:00Z"))
                val retried = stack.batch.execute(owner, routineId, TimeZone.UTC)

                check(retried is AppResult.Success)
                assertEquals(2, retried.value.created.size)
                assertEquals(2, sessions.observeAll(owner).first().size)
                assertEquals(2, stack.database.outboxDao().count())
            }
        }

    /** Bundles one disk-backed [database]'s full Routine stack, rebuilt fresh on every reopen. */
    private class RoutineStack(
        val database: StepwiseDatabase,
        val clock: FakeClock,
        private val owner: UserId,
    ) {
        val sessions = SessionRepositoryImpl(database, clock)
        private val compositions = CompositionRepositoryImpl(database, clock)
        private val rules = RecurrenceRuleRepositoryImpl(database.recurrenceRuleDao())
        private val occurrences = RecurrenceOccurrenceRepositoryImpl(database)
        private val tasks = TaskRepositoryImpl(database.taskDao())
        private val activities = ActivityRepositoryImpl(database.activityDao())
        private val habits = HabitRepositoryImpl(database.habitDao())
        private val ids = FakeIdGenerator()
        private val events: DomainEventBus =
            object : DomainEventBus {
                override val events = MutableSharedFlow<DomainEvent>()

                override suspend fun publish(event: DomainEvent) = Unit
            }
        private val completion =
            CompleteOccurrenceUseCase(
                metricResolver = MetricResolver(tasks, activities, habits),
                recurrenceRuleRepository = rules,
                recurrenceOccurrenceRepository = occurrences,
                sessionRepository = sessions,
                taskRepository = tasks,
                idGenerator = ids,
                clock = clock,
                domainEventBus = events,
            )
        private val compositionDay =
            GetCompositionDayUseCase(compositions, ResolveOccurrencesUseCase(rules, occurrences))
        private val outcome = GetCompositionOutcomeUseCase(compositionDay, sessions, clock)
        private val agenda = GetRoutineDaysUseCase(compositions, compositionDay, outcome, clock)
        val editor = SaveRoutineUseCase(compositions, ids, events)
        val batch =
            CompleteCompositionDayUseCase(
                compositionDay,
                completion,
                sessions,
                RoomCompositionBatchTransaction(database),
                clock,
                events,
                occurrences,
                RoomCompositionUndoRepository(database.compositionUndoDao()),
                ids,
                RoutinePlannedTime(MetricRepositoryImpl(database.metricDao())),
            )

        suspend fun seedActivities(vararg sourceIds: String) {
            val sync = SyncColumns(Instant.fromEpochMilliseconds(0), 1, null)
            for (id in sourceIds) {
                database.activityDao().upsert(ActivityEntity(id, owner.value, null, id, null, false, sync))
            }
        }

        fun saveCommand(
            routineId: String?,
            date: LocalDate,
            vararg sourceIds: String,
        ): SaveRoutineCommand {
            val children = sourceIds.map { dated(it, date) }
            return SaveRoutineCommand(owner, routineId, "Morning", children, TimeZone.UTC)
        }

        private fun dated(
            sourceId: String,
            date: LocalDate,
        ): CompositionPlacement =
            CompositionPlacement("placement-$sourceId", ExecutableKind.ACTIVITY, sourceId, null, null, date, null, null)

        // Every placement this stack saves has ruleId = null (see `dated`), so each child's
        // identity is the plain one-off scheme - computed directly here since
        // CompletionTarget.sessionId() is internal to :domain and this test lives in :data.
        fun sessionIdFor(
            sourceId: String,
            date: LocalDate,
        ): SessionId = SessionIdentity.deterministicId(ExecutableKind.ACTIVITY, sourceId, date)

        suspend fun routineOn(
            routineId: String,
            date: LocalDate,
        ): RoutineDay {
            val result = agenda.execute(owner, date, TimeZone.UTC)
            check(result is AppResult.Success)
            return result.value.single { it.day.compositionId == routineId }
        }
    }
}
