package com.stepwise.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.database.ActivityEntity
import com.stepwise.core.database.RecurrenceRuleEntity
import com.stepwise.core.database.StepwiseDatabase
import com.stepwise.core.database.SyncColumns
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.OccurrenceIdentity
import com.stepwise.core.model.RecurrenceOccurrence
import com.stepwise.core.model.RecurrencePattern
import com.stepwise.core.model.RecurrenceRuleId
import com.stepwise.core.model.SessionIdentity
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.SaveCompositionRevisionCommand
import com.stepwise.domain.usecase.CompleteCompositionDayUseCase
import com.stepwise.domain.usecase.CompleteOccurrenceCommand
import com.stepwise.domain.usecase.CompleteOccurrenceUseCase
import com.stepwise.domain.usecase.CompletionTarget
import com.stepwise.domain.usecase.DeleteSessionUseCase
import com.stepwise.domain.usecase.EditSessionCommand
import com.stepwise.domain.usecase.EditSessionUseCase
import com.stepwise.domain.usecase.GetCompositionDayUseCase
import com.stepwise.domain.usecase.GetCompositionOutcomeUseCase
import com.stepwise.domain.usecase.GetRoutineDaysUseCase
import com.stepwise.domain.usecase.MarkRoutineChildCommand
import com.stepwise.domain.usecase.MarkRoutineChildUseCase
import com.stepwise.domain.usecase.MetricResolver
import com.stepwise.domain.usecase.ResolveOccurrencesUseCase
import com.stepwise.domain.usecase.SaveRoutineCommand
import com.stepwise.domain.usecase.SaveRoutineUseCase
import com.stepwise.domain.usecase.UndoCompositionCompletionUseCase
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

@RunWith(RobolectricTestRunner::class)
class RoutineBulkCompletionTest {
    private val savedAt = Instant.parse("2026-12-04T12:00:00Z")
    private val date = LocalDate(2026, 12, 5)
    private val clock = FakeClock(savedAt)
    private val owner = UserId("owner")
    private val ruleId = RecurrenceRuleId("walking-rule")
    private val database =
        Room
            .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), StepwiseDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    private val sessions = SessionRepositoryImpl(database, clock)
    private val compositions = CompositionRepositoryImpl(database, clock)
    private val rules = RecurrenceRuleRepositoryImpl(database.recurrenceRuleDao())
    private val occurrences = RecurrenceOccurrenceRepositoryImpl(database)
    private val tasks = TaskRepositoryImpl(database.taskDao())
    private val events = RecordingEventBus()
    private val transaction = RoomCompositionBatchTransaction(database)
    private val receipts = RoomCompositionUndoRepository(database.compositionUndoDao())
    private val ids = FakeIdGenerator()
    private val completion =
        CompleteOccurrenceUseCase(
            metricResolver =
                MetricResolver(
                    tasks,
                    ActivityRepositoryImpl(database.activityDao()),
                    HabitRepositoryImpl(database.habitDao()),
                ),
            recurrenceRuleRepository = rules,
            recurrenceOccurrenceRepository = occurrences,
            sessionRepository = sessions,
            taskRepository = tasks,
            idGenerator = ids,
            clock = clock,
            domainEventBus = events,
        )
    private val compositionDay = GetCompositionDayUseCase(compositions, ResolveOccurrencesUseCase(rules, occurrences))
    private val batch =
        CompleteCompositionDayUseCase(
            compositionDay,
            completion,
            sessions,
            transaction,
            clock,
            events,
            occurrences,
            receipts,
            ids,
        )
    private val undo =
        UndoCompositionCompletionUseCase(
            receipts,
            DeleteSessionUseCase(sessions, clock, events),
            sessions,
            occurrences,
            transaction,
            clock,
            events,
        )

    @After
    fun closeDatabase() = database.close()

    @Test
    fun `editor schedule appears on both dates and marks use the shared execution fact`() =
        runTest {
            val activity =
                ActivityEntity("walking", owner.value, null, "Walking", null, false, SyncColumns(savedAt, 1, null))
            database.activityDao().upsert(activity)
            val local = dated("walking").copy(pattern = RecurrencePattern.EveryNDays(2))
            val editor = SaveRoutineUseCase(compositions, ids, events)
            val saved = editor.execute(SaveRoutineCommand(owner, null, "Morning", listOf(local), TimeZone.UTC))
            check(saved is AppResult.Success)
            assertEquals(date, saved.value.revision.effectiveOn)

            val agenda =
                GetRoutineDaysUseCase(
                    compositions,
                    compositionDay,
                    GetCompositionOutcomeUseCase(compositionDay, sessions, clock),
                    clock,
                )
            val due = agenda.execute(owner, date, TimeZone.UTC)
            check(due is AppResult.Success)
            val target =
                due.value
                    .single()
                    .children
                    .single()
                    .child.target
            val mark = MarkRoutineChildUseCase(compositionDay, completion, sessions, receipts, transaction, events)
            val command = MarkRoutineChildCommand(owner, saved.value.id, date, target, ExecutionStatus.PARTIAL)
            assertEquals(AppResult.Success(Unit), mark.execute(command))
            assertEquals(AppResult.Success(Unit), mark.execute(command))
            assertEquals(2, events.published)
            val marked = agenda.execute(owner, date, TimeZone.UTC)
            check(marked is AppResult.Success)
            assertEquals(
                ExecutionStatus.PARTIAL,
                marked.value
                    .single()
                    .children
                    .single()
                    .status,
            )
            val offDay = agenda.execute(owner, LocalDate(2026, 12, 6), TimeZone.UTC)
            val later = agenda.execute(owner, LocalDate(2026, 12, 7), TimeZone.UTC)
            check(offDay is AppResult.Success && later is AppResult.Success)
            assertTrue(
                offDay.value
                    .single()
                    .children
                    .isEmpty(),
            )
            assertEquals(
                local,
                later.value
                    .single()
                    .children
                    .single()
                    .child.placement,
            )
            val fact = sessions.observeAll(owner).first().single()
            val detailed = EditSessionUseCase(sessions, clock, events)
            check(detailed.execute(EditSessionCommand(owner, fact.id, notes = "Actual detail")) is AppResult.Success)
            assertTrue(mark.execute(command.copy(status = ExecutionStatus.MISSED)) is AppResult.Failure)
            val retained = sessions.observeAll(owner).first().single()
            assertEquals(ExecutionStatus.PARTIAL, retained.status)
            assertEquals("Actual detail", retained.notes)
        }

    @Test
    fun `bulk done preserves partial and missed facts and retry creates nothing`() =
        runTest {
            seedRoutine(listOf(dated("reading"), dated("stretching"), dated("walking")))
            record("reading", ExecutionStatus.PARTIAL)
            record("stretching", ExecutionStatus.MISSED)
            val newId = SessionIdentity.deterministicId(ExecutableKind.ACTIVITY, "walking", date)

            val first = batch.execute(owner, "routine", TimeZone.UTC)
            val retry = batch.execute(owner, "routine", TimeZone.UTC)

            check(first is AppResult.Success && retry is AppResult.Success)
            assertEquals(listOf(newId), first.value.created)
            assertEquals(2, first.value.preserved.size)
            assertTrue(retry.value.created.isEmpty())
            val statusBySource = sessions.observeAll(owner).first().associate { it.sourceId to it.status }
            assertEquals(
                mapOf(
                    "reading" to ExecutionStatus.PARTIAL,
                    "stretching" to ExecutionStatus.MISSED,
                    "walking" to ExecutionStatus.DONE,
                ),
                statusBySource,
            )
            assertEquals(3, database.outboxDao().count())
            assertEquals(3, events.published)
        }

    @Test
    fun `undo restores a prior occurrence association and preserves a later session edit`() =
        runTest {
            val recurring = dated("walking").copy(ruleId = ruleId, pattern = RecurrencePattern.Daily)
            seedRoutine(listOf(recurring, dated("reading")))
            val occurrenceId = OccurrenceIdentity.deterministicId(ruleId, date)
            val prior =
                RecurrenceOccurrence(
                    id = occurrenceId,
                    recurrenceRuleId = ruleId,
                    occurrenceDate = date,
                    rescheduledToDate = null,
                    skipped = false,
                    sessionId = null,
                    sync = SyncMetadata(savedAt, 1, null),
                )
            assertEquals(AppResult.Success(Unit), occurrences.upsert(prior))
            val completed = batch.execute(owner, "routine", TimeZone.UTC)
            check(completed is AppResult.Success)
            val batchId = checkNotNull(completed.value.undoBatchId)
            val reading = SessionIdentity.deterministicId(ExecutableKind.ACTIVITY, "reading", date)
            val edit = EditSessionUseCase(sessions, clock, events)
            val edited = edit.execute(EditSessionCommand(owner, reading, notes = "Later edit"))
            check(edited is AppResult.Success)

            val foreign = undo.execute(UserId("another-owner"), batchId)
            val result = undo.execute(owner, batchId)
            val retry = undo.execute(owner, batchId)

            check(foreign is AppResult.Success && result is AppResult.Success && retry is AppResult.Success)
            assertTrue(foreign.value.undone.isEmpty())
            assertEquals(listOf(SessionIdentity.deterministicId(occurrenceId)), result.value.undone)
            assertEquals(listOf(reading), result.value.preserved)
            assertTrue(retry.value.undone.isEmpty())
            val restored = occurrences.getById(occurrenceId)
            check(restored is AppResult.Success)
            assertEquals(prior.copy(sync = prior.sync.copy(updatedAt = clock.now())), restored.value)
            assertEquals(listOf(edited.value), sessions.observeAll(owner).first())
            assertEquals(3, events.published)
        }

    @Test
    fun `on-demand completion reuses the standalone fact and is excluded from bulk done`() =
        runTest {
            val optional = dated("reading").copy(startsOn = null)
            seedRoutine(listOf(dated("walking"), optional))
            val completed = batch.execute(owner, "routine", TimeZone.UTC)
            check(completed is AppResult.Success)
            assertEquals(1, completed.value.created.size)
            assertEquals(listOf("walking"), sessions.observeAll(owner).first().map { it.sourceId })

            val day = compositionDay.execute(owner, "routine", date)
            check(day is AppResult.Success)
            val optionalChild = checkNotNull(day.value).onDemandChildren.single()
            assertEquals(optional, optionalChild.placement)
            val command = CompleteOccurrenceCommand(owner, optionalChild.target, ExecutionStatus.DONE)
            assertTrue(completion.execute(command) is AppResult.Success)
            record("reading", ExecutionStatus.DONE)
            val facts = sessions.observeAll(owner).first()
            assertEquals(2, facts.size)
            val reading = facts.single { it.sourceId == "reading" }
            assertEquals(SessionIdentity.deterministicId(ExecutableKind.ACTIVITY, "reading", date), reading.id)
        }

    @Test
    fun `dated and recurring actions can be completed again after Undo`() =
        runTest {
            val recurring = dated("walking").copy(ruleId = ruleId, pattern = RecurrencePattern.Daily)
            seedRoutine(listOf(recurring, dated("reading")))
            val occurrenceId = OccurrenceIdentity.deterministicId(ruleId, date)
            val first = batch.execute(owner, "routine", TimeZone.UTC)
            check(first is AppResult.Success)
            val batchId = checkNotNull(first.value.undoBatchId)

            val reverted = undo.execute(owner, batchId)
            check(reverted is AppResult.Success)
            assertEquals(first.value.created.toSet(), reverted.value.undone.toSet())
            assertTrue(sessions.observeAll(owner).first().isEmpty())
            val deleted = occurrences.getById(occurrenceId)
            check(deleted is AppResult.Success)
            assertTrue(checkNotNull(deleted.value).sync.isDeleted)

            val repeated = batch.execute(owner, "routine", TimeZone.UTC)
            check(repeated is AppResult.Success)
            assertEquals(first.value.created.toSet(), repeated.value.created.toSet())
            assertEquals(2, sessions.observeAll(owner).first().size)
            val restored = occurrences.getById(occurrenceId)
            check(restored is AppResult.Success)
            val occurrence = checkNotNull(restored.value)
            assertTrue(!occurrence.sync.isDeleted)
            assertEquals(SessionIdentity.deterministicId(occurrenceId), occurrence.sessionId)
            assertEquals(3, events.published)
        }

    @Test
    fun `a late outbox error rolls back an earlier session and its occurrence association`() =
        runTest {
            val recurring = dated("walking").copy(ruleId = ruleId, pattern = RecurrencePattern.Daily)
            seedRoutine(listOf(recurring, dated("reading")))
            val secondId = SessionIdentity.deterministicId(ExecutableKind.ACTIVITY, "reading", date)
            database.openHelper.writableDatabase.execSQL(
                """
                CREATE TRIGGER fail_second_composition_child BEFORE INSERT ON outbox
                WHEN NEW.entityId = '${secondId.value}'
                BEGIN SELECT RAISE(ABORT, 'fixture outbox failure'); END
                """.trimIndent(),
            )

            val result = batch.execute(owner, "routine", TimeZone.UTC)

            assertTrue(result is AppResult.Failure)
            assertTrue(sessions.observeAll(owner).first().isEmpty())
            val occurrenceId = OccurrenceIdentity.deterministicId(ruleId, date)
            assertEquals(AppResult.Success(null), occurrences.getById(occurrenceId))
            assertEquals(0, database.outboxDao().count())
            assertEquals(0, events.published)
        }

    private fun dated(id: String): CompositionPlacement =
        CompositionPlacement("placement-$id", ExecutableKind.ACTIVITY, id, null, null, date, null, null)

    private suspend fun seedRoutine(placements: List<CompositionPlacement>) {
        val sync = SyncColumns(savedAt, 1, null)
        for (placement in placements) {
            val id = placement.sourceId
            database.activityDao().upsert(ActivityEntity(id, owner.value, null, id, null, false, sync))
        }
        database.recurrenceRuleDao().upsert(
            RecurrenceRuleEntity(
                ruleId.value,
                owner.value,
                ExecutableKind.ACTIVITY,
                "walking",
                RecurrencePattern.Daily,
                null,
                date,
                null,
                sync,
            ),
        )
        val command =
            SaveCompositionRevisionCommand(
                owner,
                "routine",
                CompositionKind.ROUTINE,
                "Morning",
                placements,
                TimeZone.UTC,
            )
        check(compositions.saveNextRevision(command) is AppResult.Success)
        clock.advanceTo(Instant.parse("2026-12-05T12:00:00Z"))
    }

    private suspend fun record(
        sourceId: String,
        status: ExecutionStatus,
    ) {
        val target = CompletionTarget.OneOff(ExecutableKind.ACTIVITY, sourceId, date)
        check(completion.execute(CompleteOccurrenceCommand(owner, target, status)) is AppResult.Success)
    }

    private class RecordingEventBus : DomainEventBus {
        override val events = MutableSharedFlow<DomainEvent>()
        var published: Int = 0
            private set

        override suspend fun publish(event: DomainEvent) {
            published++
        }
    }
}
