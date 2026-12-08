package com.stepwise.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEventBusImpl
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.database.StepwiseDatabase
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.SessionIdentity
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.TaskStep
import com.stepwise.core.model.UserId
import com.stepwise.domain.usecase.CompleteOccurrenceCommand
import com.stepwise.domain.usecase.CompleteOccurrenceUseCase
import com.stepwise.domain.usecase.CompletionTarget
import com.stepwise.domain.usecase.MetricResolver
import com.stepwise.domain.usecase.SetTaskStepCheckedUseCase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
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
    private val steps =
        SetTaskStepCheckedUseCase(
            tasks,
            rules,
            sessions,
            RoomCompositionBatchTransaction(database),
            completion,
            clock,
            events,
        )

    @After
    fun closeDatabase() = database.close()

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
