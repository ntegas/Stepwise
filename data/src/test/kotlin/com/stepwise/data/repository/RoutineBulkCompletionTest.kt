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
import com.stepwise.core.model.Metric
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.OccurrenceIdentity
import com.stepwise.core.model.RecurrenceOccurrence
import com.stepwise.core.model.RecurrencePattern
import com.stepwise.core.model.RecurrenceRuleId
import com.stepwise.core.model.RoutineTimeTracking
import com.stepwise.core.model.SessionIdentity
import com.stepwise.core.model.SessionMetricValue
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
import com.stepwise.domain.usecase.ManageRoutineScheduleUseCase
import com.stepwise.domain.usecase.MarkRoutineChildCommand
import com.stepwise.domain.usecase.MarkRoutineChildUseCase
import com.stepwise.domain.usecase.MetricResolver
import com.stepwise.domain.usecase.ResolveOccurrencesUseCase
import com.stepwise.domain.usecase.RoutineDay
import com.stepwise.domain.usecase.RoutineDayRelocation
import com.stepwise.domain.usecase.RoutinePlannedTime
import com.stepwise.domain.usecase.SaveRoutineCommand
import com.stepwise.domain.usecase.SaveRoutineUseCase
import com.stepwise.domain.usecase.ShiftRoutineScheduleUseCase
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
    private val metrics = MetricRepositoryImpl(database.metricDao())
    private val plannedTime = RoutinePlannedTime(metrics)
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
    private val shiftCommand = ShiftRoutineScheduleUseCase(compositions, transaction, clock, events)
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
            plannedTime,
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
    fun `shifting future routine days preserves order gaps and prior execution`() =
        runTest {
            val before = dated("walking").copy(pattern = RecurrencePattern.EveryNDays(2))
            val cutover = LocalDate(2026, 12, 6)
            val later = dated("reading").copy(startsOn = LocalDate(2026, 12, 9))
            seedRoutine(listOf(before, later))
            record("walking", ExecutionStatus.PARTIAL)
            val historicalFact = sessions.observeAll(owner).first().single()
            val unrelated =
                SaveCompositionRevisionCommand(
                    owner,
                    "other-routine",
                    CompositionKind.ROUTINE,
                    "Other",
                    listOf(later),
                    TimeZone.UTC,
                )
            val other = compositions.saveNextRevision(unrelated)
            check(other is AppResult.Success)
            val shift = ShiftRoutineScheduleUseCase(compositions, transaction, clock, events)
            val outcome = GetCompositionOutcomeUseCase(compositionDay, sessions, clock)
            val agenda = GetRoutineDaysUseCase(compositions, compositionDay, outcome, clock)
            val preview = checkNotNull(routineOn(agenda, date).shiftPreview)
            assertEquals(LocalDate(2026, 12, 7), preview.firstDate)
            assertEquals(LocalDate(2026, 12, 8), preview.shiftedDate)

            assertEquals(AppResult.Success(Unit), shift.execute(owner, "routine", TimeZone.UTC, preview))
            assertTrue(shift.execute(owner, "routine", TimeZone.UTC, preview) is AppResult.Failure)

            val original = compositions.getRevisionAtDate(owner, "routine", date)
            val updated = compositions.getRevisionAtDate(owner, "routine", cutover)
            check(original is AppResult.Success && updated is AppResult.Success)
            assertEquals(listOf(before, later), checkNotNull(original.value).revision.placements)
            val shifted = checkNotNull(updated.value).revision.placements
            assertEquals(listOf(before.id, later.id), shifted.map { it.id })
            assertEquals(listOf(LocalDate(2026, 12, 8), LocalDate(2026, 12, 10)), shifted.map { it.startsOn })
            assertEquals(before.pattern, shifted.first().pattern)
            assertEquals(listOf(historicalFact), sessions.observeAll(owner).first())
            val untouched = compositions.getRevisionAtDate(owner, "other-routine", cutover)
            check(untouched is AppResult.Success)
            assertEquals(other.value, checkNotNull(untouched.value).revision)
        }

    @Test
    fun `an identical daily routine keeps its schedule when asked to shift`() =
        runTest {
            val placements = listOf("walking", "reading").map { dated(it).copy(pattern = RecurrencePattern.Daily) }
            seedRoutine(placements)
            val shift = ShiftRoutineScheduleUseCase(compositions, transaction, clock, events)

            assertTrue(shift.execute(owner, "routine", TimeZone.UTC) is AppResult.Failure)

            val nextDay = compositions.getRevisionAtDate(owner, "routine", LocalDate(2026, 12, 6))
            check(nextDay is AppResult.Success)
            assertEquals(date, checkNotNull(nextDay.value).revision.effectiveOn)
            assertEquals(0, events.published)
        }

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
            val due = routineOn(agenda, date).children.single()
            val mark =
                MarkRoutineChildUseCase(
                    compositionDay,
                    completion,
                    sessions,
                    receipts,
                    transaction,
                    events,
                    plannedTime,
                )
            val command =
                MarkRoutineChildCommand(owner, saved.value.id, date, due.child.target, ExecutionStatus.PARTIAL)
            assertEquals(AppResult.Success(Unit), mark.execute(command))
            assertEquals(AppResult.Success(Unit), mark.execute(command))
            assertEquals(2, events.published)
            val marked = routineOn(agenda, date).children.single()
            assertEquals(ExecutionStatus.PARTIAL, marked.status)
            val offDay = routineOn(agenda, LocalDate(2026, 12, 6))
            val later = routineOn(agenda, LocalDate(2026, 12, 7))
            assertTrue(offDay.children.isEmpty())
            assertEquals(
                local,
                later.children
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

    private suspend fun routineOn(
        agenda: GetRoutineDaysUseCase,
        date: LocalDate,
    ): RoutineDay {
        val result = agenda.execute(owner, date, TimeZone.UTC)
        check(result is AppResult.Success)
        return result.value.single()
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
    fun `bulk done credits only a planned activity and undo removes that credit`() =
        runTest {
            val duration = MetricId("duration")
            check(metrics.upsert(Metric(duration, "duration_minutes", "min")) is AppResult.Success)
            val planned = dated("walking").copy(timeTracking = RoutineTimeTracking.PLANNED, plannedMinutes = 60)
            seedRoutine(listOf(planned, dated("reading")))

            val done = batch.execute(owner, "routine", TimeZone.UTC)
            check(done is AppResult.Success)
            assertEquals(2, done.value.created.size)
            val plannedId = SessionIdentity.deterministicId(ExecutableKind.ACTIVITY, "walking", date)
            val untimedId = SessionIdentity.deterministicId(ExecutableKind.ACTIVITY, "reading", date)
            val credit = sessions.getMetricValuesForSession(plannedId)
            check(credit is AppResult.Success)
            assertEquals(1, credit.value.size)
            assertEquals(duration, credit.value.single().metricId)
            assertEquals(60.0, credit.value.single().plannedValue)
            assertEquals(0.0, credit.value.single().actualValue, 0.0)
            assertEquals(
                AppResult.Success(emptyList<SessionMetricValue>()),
                sessions.getMetricValuesForSession(untimedId),
            )

            val retried = batch.execute(owner, "routine", TimeZone.UTC)
            check(retried is AppResult.Success)
            assertTrue(retried.value.created.isEmpty())
            assertEquals(credit, sessions.getMetricValuesForSession(plannedId))

            val reverted = undo.execute(owner, checkNotNull(done.value.undoBatchId))
            check(reverted is AppResult.Success)
            assertEquals(done.value.created.toSet(), reverted.value.undone.toSet())
            assertTrue(sessions.observeAll(owner).first().isEmpty())
            assertEquals(
                AppResult.Success(emptyList<SessionMetricValue>()),
                sessions.getMetricValuesForSession(plannedId),
            )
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

    @Test
    fun `replacing today moves both workouts without changing the later cycle`() =
        runTest {
            val displaced = LocalDate(2026, 12, 6)
            val chosen = LocalDate(2026, 12, 7)
            val later = LocalDate(2026, 12, 8)
            seedRoutine(
                listOf(
                    dated("walking"),
                    dated("reading").copy(startsOn = chosen),
                    dated("jogging").copy(startsOn = later),
                ),
            )
            val manager =
                ManageRoutineScheduleUseCase(
                    compositions,
                    compositionDay,
                    sessions,
                    transaction,
                    clock,
                    events,
                    shiftCommand,
                )
            val moves =
                listOf(RoutineDayRelocation("routine", date, displaced), RoutineDayRelocation("routine", chosen, date))

            assertTrue(manager.move(owner, moves, TimeZone.UTC) is AppResult.Success)
            assertEquals(listOf("reading"), routineSourcesOn(date))
            assertEquals(listOf("walking"), routineSourcesOn(displaced))
            assertEquals(emptyList<String>(), routineSourcesOn(chosen))
            assertEquals(listOf("jogging"), routineSourcesOn(later))
            assertEquals(emptyList<com.stepwise.core.model.Session>(), sessions.observeAll(owner).first())
        }

    @Test
    fun `shifting from today moves the current workout and keeps the remaining gaps`() =
        runTest {
            val tomorrow = LocalDate(2026, 12, 6)
            val dayAfter = LocalDate(2026, 12, 7)
            val later = LocalDate(2026, 12, 8)
            val walking = dated("walking").copy(pattern = RecurrencePattern.EveryNDays(2))
            val reading = dated("reading").copy(startsOn = tomorrow)
            seedRoutine(listOf(walking, reading))
            val agenda =
                GetRoutineDaysUseCase(
                    compositions,
                    compositionDay,
                    GetCompositionOutcomeUseCase(compositionDay, sessions, clock),
                    clock,
                )
            val preview = checkNotNull(routineOn(agenda, date).shiftPreview)
            val manager =
                ManageRoutineScheduleUseCase(
                    compositions,
                    compositionDay,
                    sessions,
                    transaction,
                    clock,
                    events,
                    shiftCommand,
                )

            assertTrue(manager.shiftFromToday(owner, "routine", TimeZone.UTC, preview) is AppResult.Success)
            assertEquals(emptyList<String>(), routineSourcesOn(date))
            assertEquals(listOf("walking"), routineSourcesOn(tomorrow))
            assertEquals(listOf("reading"), routineSourcesOn(dayAfter))
            assertEquals(listOf("walking"), routineSourcesOn(later))
        }

    @Test
    fun `a workout can move repeatedly and return to its original date`() =
        runTest {
            seedRoutine(listOf(dated("walking")))
            val manager =
                ManageRoutineScheduleUseCase(
                    compositions,
                    compositionDay,
                    sessions,
                    transaction,
                    clock,
                    events,
                    shiftCommand,
                )
            var source = date
            for (day in 6..18) {
                val destination = LocalDate(2026, 12, day)
                val move = RoutineDayRelocation("routine", source, destination)
                assertTrue(manager.move(owner, listOf(move), TimeZone.UTC) is AppResult.Success)
                assertEquals(emptyList<String>(), routineSourcesOn(source))
                assertEquals(listOf("walking"), routineSourcesOn(destination))
                source = destination
            }

            val back = RoutineDayRelocation("routine", source, date)
            assertTrue(manager.move(owner, listOf(back), TimeZone.UTC) is AppResult.Success)
            val stored = compositions.routineDayMoves(owner)
            check(stored is AppResult.Success)
            assertTrue(stored.value.isEmpty())
            assertEquals(emptyList<String>(), routineSourcesOn(source))
            assertEquals(listOf("walking"), routineSourcesOn(date))

            record("walking", ExecutionStatus.PARTIAL)
            val marked = RoutineDayRelocation("routine", date, source)
            assertTrue(manager.move(owner, listOf(marked), TimeZone.UTC) is AppResult.Failure)
            assertEquals(stored, compositions.routineDayMoves(owner))
        }

    @Test
    fun `archiving preserves a marked routine day and restores agenda access`() =
        runTest {
            seedRoutine(listOf(dated("walking").copy(pattern = RecurrencePattern.Daily)))
            record("walking", ExecutionStatus.PARTIAL)
            val before = sessions.observeAll(owner).first()
            val manager =
                ManageRoutineScheduleUseCase(
                    compositions,
                    compositionDay,
                    sessions,
                    transaction,
                    clock,
                    events,
                    shiftCommand,
                )
            val move = RoutineDayRelocation("routine", date, LocalDate(2026, 12, 6))

            assertTrue(manager.move(owner, listOf(move), TimeZone.UTC) is AppResult.Failure)
            assertEquals(listOf("walking"), routineSourcesOn(date))
            assertTrue(manager.archive(owner, "routine", true, TimeZone.UTC) is AppResult.Success)
            assertEquals(AppResult.Success(emptyList<String>()), compositions.getRoutineIds(owner))
            assertEquals(listOf("walking"), routineSourcesOn(date))
            assertEquals(before, sessions.observeAll(owner).first())
            val archivedDate = LocalDate(2026, 12, 6)
            assertEquals(emptyList<String>(), routineSourcesOn(archivedDate))
            clock.advanceTo(Instant.parse("2026-12-07T12:00:00Z"))
            assertTrue(manager.archive(owner, "routine", false, TimeZone.UTC) is AppResult.Success)
            assertEquals(emptyList<String>(), routineSourcesOn(archivedDate))
            assertEquals(listOf("walking"), routineSourcesOn(LocalDate(2026, 12, 7)))
            assertEquals(AppResult.Success(listOf("routine")), compositions.getRoutineIds(owner))
        }

    private suspend fun routineSourcesOn(day: LocalDate): List<String> {
        val result = compositionDay.execute(owner, "routine", day)
        check(result is AppResult.Success)
        return result.value
            ?.scheduledChildren
            .orEmpty()
            .map { it.placement.sourceId }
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
