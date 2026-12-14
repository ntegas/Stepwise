package com.stepwise.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBusImpl
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.database.StepwiseDatabase
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.RecurrencePattern
import com.stepwise.core.model.RecurrenceRule
import com.stepwise.core.model.RecurrenceRuleId
import com.stepwise.core.model.SessionIdentity
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.TaskStep
import com.stepwise.core.model.UserId
import com.stepwise.domain.usecase.CompleteOccurrenceCommand
import com.stepwise.domain.usecase.CompleteOccurrenceUseCase
import com.stepwise.domain.usecase.CompletionTarget
import com.stepwise.domain.usecase.DeleteSessionUseCase
import com.stepwise.domain.usecase.MetricResolver
import com.stepwise.domain.usecase.SetTaskStepCheckedUseCase
import com.stepwise.domain.usecase.forChecklistDay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Instant

@RunWith(RobolectricTestRunner::class)
class TaskChecklistCompletionTest {
    private val now = Instant.parse("2026-12-05T12:00:00Z")
    private val day = LocalDate(2026, 12, 5)
    private val owner = UserId("owner")
    private val taskId = TaskId("groceries")
    private val clock = FakeClock(now)
    private val events = DomainEventBusImpl()
    private val database =
        Room
            .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), StepwiseDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    private val tasks = TaskRepositoryImpl(database.taskDao())
    private val rules = RecurrenceRuleRepositoryImpl(database.recurrenceRuleDao())
    private val sessions = SessionRepositoryImpl(database, clock)
    private val completion =
        CompleteOccurrenceUseCase(
            metricResolver =
                MetricResolver(
                    tasks,
                    ActivityRepositoryImpl(database.activityDao()),
                    HabitRepositoryImpl(database.habitDao()),
                ),
            recurrenceRuleRepository = rules,
            recurrenceOccurrenceRepository = RecurrenceOccurrenceRepositoryImpl(database),
            sessionRepository = sessions,
            taskRepository = tasks,
            idGenerator = FakeIdGenerator(),
            clock = clock,
            domainEventBus = events,
        )
    private val deleteSession = DeleteSessionUseCase(sessions, clock, events)
    private val steps =
        SetTaskStepCheckedUseCase(
            tasks,
            rules,
            sessions,
            RoomCompositionBatchTransaction(database),
            completion,
            clock,
            events,
            RecurrenceOccurrenceRepositoryImpl(database),
            deleteSession,
        )

    @After
    fun closeDatabase() = database.close()

    @Test
    fun `daily marks survive a rule cutover without completing the next day or duplicating sessions`() =
        runTest {
            seedTask(listOf(TaskStep("milk", "Milk"), TaskStep("bread", "Bread")))
            val rule =
                RecurrenceRule(
                    RecurrenceRuleId("original"),
                    owner,
                    ExecutableKind.TASK,
                    taskId.value,
                    RecurrencePattern.Weekly(DayOfWeek.values().toSet()),
                    null,
                    day,
                    null,
                    SyncMetadata(updatedAt = now, version = 1, deletedAt = null),
                )
            assertTrue(rules.upsert(rule) is AppResult.Success)
            val target = CompletionTarget.Recurring(ExecutableKind.TASK, taskId.value, day, rule.id)
            val done = CompleteOccurrenceCommand(owner, target, ExecutionStatus.DONE)
            assertTrue(completion.execute(done) is AppResult.Failure)
            for (id in listOf("milk", "bread", "bread")) {
                assertTrue(steps.execute(owner, taskId, id, true, TimeZone.UTC, day) is AppResult.Success)
            }
            val tomorrow = LocalDate(2026, 12, 6)
            val next =
                rule.copy(
                    id = RecurrenceRuleId("replacement"),
                    startsOn = tomorrow,
                    pattern = RecurrencePattern.Weekly(setOf(tomorrow.dayOfWeek)),
                )
            assertTrue(rules.upsert(rule.copy(endsOn = day)) is AppResult.Success)
            assertTrue(rules.upsert(next) is AppResult.Success)
            clock.advanceTo(Instant.parse("2026-12-06T12:00:00Z"))
            assertTrue(steps.execute(owner, taskId, "milk", false, TimeZone.UTC, day) is AppResult.Failure)
            assertTrue(steps.execute(owner, taskId, "bread", true, TimeZone.UTC, tomorrow) is AppResult.Success)
            val task = tasks.observeAll(owner).first().single()
            assertTrue(task.forChecklistDay(day).steps.all { it.checked })
            assertEquals(listOf(false, true), task.forChecklistDay(tomorrow).steps.map { it.checked })
            assertTrue(task.steps.none { it.checked })
            assertEquals(
                day,
                sessions
                    .observeAll(owner)
                    .first()
                    .single()
                    .date,
            )
        }

    @Test
    fun `outbox failure rolls back the final step and its execution`() =
        runTest {
            seedTask(listOf(TaskStep("milk", "Milk"), TaskStep("bread", "Bread")))
            assertTrue(steps.execute(owner, taskId, "milk", true, TimeZone.UTC) is AppResult.Success)
            val executionId = SessionIdentity.deterministicId(ExecutableKind.TASK, taskId.value, day)
            database.openHelper.writableDatabase.execSQL(
                """
                CREATE TRIGGER reject_checklist_session BEFORE INSERT ON outbox
                WHEN NEW.entityId = '${executionId.value}'
                BEGIN SELECT RAISE(ABORT, 'fixture outbox failure'); END
                """.trimIndent(),
            )

            assertTrue(steps.execute(owner, taskId, "bread", true, TimeZone.UTC) is AppResult.Failure)

            val saved = tasks.observeAll(owner).first().single()
            assertTrue(saved.steps[0].checked)
            assertFalse(saved.steps[1].checked)
            assertNull(saved.checklistCompletedOn)
            assertTrue(sessions.observeAll(owner).first().isEmpty())
            assertEquals(0, database.outboxDao().count())
        }

    @Test
    fun `checking does not overwrite existing recorded execution`() =
        runTest {
            seedTask(emptyList())
            val target = CompletionTarget.OneOff(ExecutableKind.TASK, taskId.value, day)
            val command = CompleteOccurrenceCommand(owner, target, ExecutionStatus.PARTIAL, notes = "Original")
            assertTrue(completion.execute(command) is AppResult.Success)
            val before = sessions.observeAll(owner).first().single()
            seedTask(listOf(TaskStep("milk", "Milk")))

            assertTrue(steps.execute(owner, taskId, "milk", true, TimeZone.UTC) is AppResult.Failure)

            assertEquals(before, sessions.observeAll(owner).first().single())
            assertFalse(
                tasks
                    .observeAll(owner)
                    .first()
                    .single()
                    .steps
                    .single()
                    .checked,
            )
        }

    @Test
    fun `a legacy move marker on the current date permits finishing the checklist`() =
        runTest {
            val planned = listOf(TaskStep("milk", "Milk"), TaskStep("bread", "Bread"))
            seedTask(planned)
            assertTrue(steps.execute(owner, taskId, "milk", true, TimeZone.UTC) is AppResult.Success)
            val nextDay = LocalDate(2026, 12, 6)
            val original = CompletionTarget.OneOff(ExecutableKind.TASK, taskId.value, day)
            val moved = CompletionTarget.OneOff(ExecutableKind.TASK, taskId.value, nextDay)
            val out =
                CompleteOccurrenceCommand(owner, original, ExecutionStatus.RESCHEDULED, rescheduledToDate = nextDay)
            val back = CompleteOccurrenceCommand(owner, moved, ExecutionStatus.RESCHEDULED, rescheduledToDate = day)
            assertTrue(completion.execute(out) is AppResult.Success)
            assertTrue(completion.execute(back) is AppResult.Success)

            assertTrue(steps.execute(owner, taskId, "bread", true, TimeZone.UTC) is AppResult.Success)

            val saved = tasks.observeAll(owner).first().single()
            val completed = sessions.observeAll(owner).first().single { it.status == ExecutionStatus.DONE }
            assertEquals(planned.map { it.copy(checked = true) }, saved.steps)
            assertEquals(day, completed.date)
        }

    @Test
    fun `unchecking a one-off checklist after completion deletes the session and re-checking restores it`() =
        runTest {
            seedTask(listOf(TaskStep("milk", "Milk")))
            assertTrue(steps.execute(owner, taskId, "milk", true, TimeZone.UTC) is AppResult.Success)
            val firstSession = sessions.observeAll(owner).first().single()
            val firstSessionId = firstSession.id

            val reopened = steps.execute(owner, taskId, "milk", false, TimeZone.UTC)
            assertTrue(reopened is AppResult.Success)
            val reopenedStep = (reopened as AppResult.Success).value.steps.single()
            assertFalse(reopenedStep.checked)
            assertNull(reopened.value.checklistCompletedOn)
            // observeAll excludes tombstones (SessionDao's query filters deletedAt IS NULL) -
            // getById is the unfiltered read the use case itself relies on to resurrect this row.
            val tombstoned = (sessions.getById(firstSessionId) as AppResult.Success).value
            assertTrue(checkNotNull(tombstoned).sync.isDeleted)

            val recompleted = steps.execute(owner, taskId, "milk", true, TimeZone.UTC)
            assertTrue(recompleted is AppResult.Success)
            val session = sessions.observeAll(owner).first().single()
            assertEquals(firstSessionId, session.id)
            assertFalse(session.sync.isDeleted)
            assertEquals(ExecutionStatus.DONE, session.status)
        }

    // §61 EDIT/DELETE RECOMPUTATION's downstream Goal/Progress recompute depends on this exact
    // event - the same assertion shape CompleteOccurrenceUseCaseTest/DeleteSessionUseCaseTest
    // already carry for their own write paths.
    @Test
    fun `reopening a completed one-off checklist publishes DomainEvent DataChanged`() =
        runTest {
            seedTask(listOf(TaskStep("milk", "Milk")))
            assertTrue(steps.execute(owner, taskId, "milk", true, TimeZone.UTC) is AppResult.Success)
            val received = mutableListOf<DomainEvent>()
            val collector = launch { events.events.toList(received) }
            runCurrent()

            val result = steps.execute(owner, taskId, "milk", false, TimeZone.UTC)
            runCurrent()

            assertTrue(result is AppResult.Success)
            assertEquals(listOf(DomainEvent.DataChanged("Session")), received)
            collector.cancel()
        }

    @Test
    fun `checking a step never silently resurrects a tombstoned session that carries manual details`() =
        runTest {
            // Simulate a session deleted by some path other than this use case's own
            // reopenOneOff - zero steps lets a direct completion through, independent of the
            // checklist guard below, so the planted row isn't itself this use case's doing.
            seedTask(emptyList())
            val target = CompletionTarget.OneOff(ExecutableKind.TASK, taskId.value, day)
            val manual = CompleteOccurrenceCommand(owner, target, ExecutionStatus.DONE, notes = "Manual note")
            val planted = completion.execute(manual)
            assertTrue(planted is AppResult.Success)
            val plantedId = (planted as AppResult.Success).value.id
            assertTrue(deleteSession.execute(owner, plantedId) is AppResult.Success)

            seedTask(listOf(TaskStep("milk", "Milk")))

            assertTrue(steps.execute(owner, taskId, "milk", true, TimeZone.UTC) is AppResult.Failure)

            // observeAll excludes tombstones - getById is the unfiltered read that proves the
            // planted row itself was never touched by the rejected check.
            val untouched = (sessions.getById(plantedId) as AppResult.Success).value
            assertTrue(checkNotNull(untouched).sync.isDeleted)
            assertEquals("Manual note", untouched.notes)
            assertFalse(
                tasks
                    .observeAll(owner)
                    .first()
                    .single()
                    .steps
                    .single()
                    .checked,
            )
        }

    @Test
    fun `unchecking a recurring checklist day after completion unlinks the occurrence`() =
        runTest {
            seedTask(listOf(TaskStep("milk", "Milk")))
            val rule =
                RecurrenceRule(
                    RecurrenceRuleId("daily"),
                    owner,
                    ExecutableKind.TASK,
                    taskId.value,
                    RecurrencePattern.Weekly(DayOfWeek.values().toSet()),
                    null,
                    day,
                    null,
                    SyncMetadata(updatedAt = now, version = 1, deletedAt = null),
                )
            assertTrue(rules.upsert(rule) is AppResult.Success)
            assertTrue(steps.execute(owner, taskId, "milk", true, TimeZone.UTC, day) is AppResult.Success)
            val firstSession = sessions.observeAll(owner).first().single()
            val firstSessionId = firstSession.id

            val reopened = steps.execute(owner, taskId, "milk", false, TimeZone.UTC, day)
            assertTrue(reopened is AppResult.Success)
            val task = (reopened as AppResult.Success).value
            assertNull(task.forChecklistDay(day).checklistCompletedOn)
            // observeAll excludes tombstones - getById is the unfiltered read the use case itself
            // relies on to resurrect this row.
            val tombstoned = (sessions.getById(firstSessionId) as AppResult.Success).value
            assertTrue(checkNotNull(tombstoned).sync.isDeleted)

            assertTrue(steps.execute(owner, taskId, "milk", true, TimeZone.UTC, day) is AppResult.Success)
            val recompleted = tasks.observeAll(owner).first().single()
            val recompletedStep = recompleted.forChecklistDay(day).steps.single()
            assertTrue(recompletedStep.checked)
            val session = sessions.observeAll(owner).first().single()
            assertFalse(session.sync.isDeleted)
            assertEquals(ExecutionStatus.DONE, session.status)
        }

    private suspend fun seedTask(steps: List<TaskStep>) {
        val task =
            Task(
                id = taskId,
                userId = owner,
                goalId = null,
                projectId = null,
                lifeAreaId = null,
                title = "Groceries",
                date = day,
                time = null,
                deadline = null,
                durationMinutes = null,
                priority = null,
                reminderId = null,
                metricId = null,
                plannedResult = null,
                goalImpactScore = null,
                archived = false,
                createdAt = now,
                sync = SyncMetadata(updatedAt = now, version = 1, deletedAt = null),
                steps = steps,
            )
        assertTrue(tasks.upsert(task) is AppResult.Success)
    }
}
