package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.FakeClock
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Project
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionIdentity
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.TaskStatus
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.DirectCompositionBatchTransaction
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.fake.FakeProjectRepository
import com.stepwise.domain.fake.FakeRecurrenceRuleRepository
import com.stepwise.domain.fake.FakeSessionRepository
import com.stepwise.domain.fake.FakeTaskRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_000_000)
private val OWNER = UserId("owner-1")
private val OTHER_USER = UserId("other-1")

private fun task(
    id: String,
    title: String,
    date: LocalDate? = null,
    archived: Boolean = false,
    userId: UserId = OWNER,
): Task =
    Task(
        id = TaskId(id),
        userId = userId,
        goalId = null,
        projectId = null,
        lifeAreaId = null,
        title = title,
        date = date,
        time = null,
        deadline = null,
        durationMinutes = null,
        priority = null,
        reminderId = null,
        metricId = null,
        plannedResult = null,
        goalImpactScore = null,
        archived = archived,
        createdAt = NOW,
        sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
    )

class GetTasksUseCaseTest {
    private val taskRepository = FakeTaskRepository()
    private val useCase = GetTasksUseCase(taskRepository)

    @Test
    fun `returns every one of the caller's own Tasks, excluding another user's and tombstoned ones`() =
        runTest {
            taskRepository.seed(task("mine", "Buy insurance"))
            taskRepository.seed(task("gone", "Removed").copy(sync = SyncMetadata(NOW, 1, NOW)))
            taskRepository.seed(task("theirs", "Not mine", userId = OTHER_USER))

            val result = useCase.execute(OWNER)

            val tasks = (result.first() as AppResult.Success).value
            assertEquals(listOf("mine"), tasks.map { it.id.value })
        }
}

class ScheduleListTasksUseCaseTest {
    private val taskRepository = FakeTaskRepository()
    private val projectRepository = FakeProjectRepository()
    private val clock = FakeClock(NOW)
    private val listId = ProjectId("list")
    private val useCase =
        ScheduleListTasksUseCase(
            projectRepository,
            GetTaskInboxUseCase(taskRepository, FakeSessionRepository()),
            EditTaskUseCase(
                taskRepository,
                FakeGoalRepository(),
                projectRepository,
                FakeLifeAreaRepository(),
                clock,
                DirectCompositionBatchTransaction,
                FakeRecurrenceRuleRepository(),
            ),
            DirectCompositionBatchTransaction,
            clock,
        )

    @Test
    fun `a stale dated selection is rejected before any task is written`() =
        runTest {
            projectRepository.seed(Project(listId, OWNER, null, null, "Home", false, SyncMetadata(NOW, 1, null)))
            val undated = task("undated", "Paint").copy(projectId = listId)
            val dated = task("dated", "Call", date = LocalDate(2027, 1, 15)).copy(projectId = listId)
            taskRepository.seed(undated)
            taskRepository.seed(dated)

            val result = useCase.forToday(OWNER, listId, setOf(undated.id, dated.id), TimeZone.UTC)

            assertTrue(result is AppResult.Failure)
            assertEquals(listOf(undated, dated), taskRepository.observeAll(OWNER).first())
        }

    @Test
    fun `retrying an already-applied selection succeeds instead of erroring`() =
        runTest {
            projectRepository.seed(Project(listId, OWNER, null, null, "Home", false, SyncMetadata(NOW, 1, null)))
            val task = task("solo", "Paint").copy(projectId = listId)
            taskRepository.seed(task)
            val today = clock.todayIn(TimeZone.UTC)

            val first = useCase.forToday(OWNER, listId, setOf(task.id), TimeZone.UTC)
            assertTrue(first is AppResult.Success)

            val retry = useCase.forToday(OWNER, listId, setOf(task.id), TimeZone.UTC)

            assertTrue(retry is AppResult.Success)
            assertEquals(today, (taskRepository.getById(task.id) as AppResult.Success).value?.date)
        }
}

class GetTaskInboxUseCaseTest {
    private val taskRepository = FakeTaskRepository()
    private val sessions = FakeSessionRepository()
    private val useCase = GetTaskInboxUseCase(taskRepository, sessions)

    @Test
    fun `list totals match detail and separate repeats from one-off completions`() =
        runTest {
            val home = ProjectId("home")
            val work = ProjectId("work")
            val day = LocalDate(2026, 12, 1)
            taskRepository.seed(task("done", "Paint", day).copy(projectId = home))
            taskRepository.seed(task("open", "Bolts").copy(projectId = home))
            taskRepository.seed(task("repeat", "Walk").copy(projectId = home))
            taskRepository.seed(task("file", "File").copy(projectId = work))
            taskRepository.seed(task("private", "Private", userId = OTHER_USER).copy(projectId = home))
            taskRepository.seed(task("old", "Old", archived = true).copy(projectId = home))
            taskRepository.seed(task("removed", "Gone").copy(projectId = home, sync = SyncMetadata(NOW, 1, NOW)))
            taskRepository.seed(task("free", "Inbox"))
            sessions.upsertSessionWithMetricValues(
                Session(
                    id = SessionIdentity.deterministicId(ExecutableKind.TASK, "done", day),
                    userId = OWNER,
                    sourceType = ExecutableKind.TASK,
                    sourceId = "done",
                    date = day,
                    status = ExecutionStatus.DONE,
                    clientEventId = "completed",
                    notes = null,
                    sync = SyncMetadata(NOW, 1, null),
                ),
                emptyList(),
            )
            val all = (useCase.forLists(OWNER).first() as AppResult.Success).value
            val detail = (useCase.forProject(OWNER, home).first() as AppResult.Success).value
            val repeats = setOf(TaskId("repeat"))
            assertEquals(4, all.size)
            assertEquals(all.filter { it.task.projectId == home }, detail)
            assertEquals(TaskListCounts(1, 2, 1), detail.countsByList(repeats)[home])
            assertEquals(TaskListCounts(0, 1, 0), all.countsByList(repeats)[work])
        }

    @Test
    fun `Inbox is undated, unarchived, undeleted Tasks only`() =
        runTest {
            taskRepository.seed(task("undated", "Buy insurance", date = null))
            taskRepository.seed(task("dated", "Scheduled", date = LocalDate(2026, 12, 1)))
            taskRepository.seed(task("archived", "Shelved", date = null, archived = true))
            taskRepository.seed(task("deleted", "Gone", date = null).copy(sync = SyncMetadata(NOW, 1, NOW)))

            val result = useCase.execute(OWNER)

            val tasks = (result.first() as AppResult.Success).value
            assertEquals(listOf("undated"), tasks.map { it.task.id.value })
        }

    @Test
    fun `clearing a plain action date keeps its recorded status in Inbox`() =
        runTest {
            val date = LocalDate(2026, 12, 1)
            taskRepository.seed(task("moved", "Buy insurance"))
            val execution =
                Session(
                    id = SessionIdentity.deterministicId(ExecutableKind.TASK, "moved", date),
                    userId = OWNER,
                    sourceType = ExecutableKind.TASK,
                    sourceId = "moved",
                    date = date,
                    status = ExecutionStatus.DONE,
                    clientEventId = "recorded",
                    notes = null,
                    sync = SyncMetadata(NOW, 1, null),
                )
            sessions.upsertSessionWithMetricValues(execution, emptyList())
            val result = useCase.execute(OWNER).first() as AppResult.Success
            assertEquals(TaskStatus.DONE, result.value.single().status)
        }
}

class GetTaskByIdUseCaseTest {
    private val taskRepository = FakeTaskRepository()
    private val useCase = GetTaskByIdUseCase(taskRepository)

    @Test
    fun `loads a Task the caller owns`() =
        runTest {
            taskRepository.seed(task("mine", "Buy insurance"))

            val result = useCase.execute(OWNER, TaskId("mine"))

            assertEquals("Buy insurance", (result as AppResult.Success).value.title)
        }

    @Test
    fun `another user's Task reads back as not found`() =
        runTest {
            taskRepository.seed(task("theirs", "Not mine", userId = OTHER_USER))

            val result = useCase.execute(OWNER, TaskId("theirs"))

            assertTrue(result is AppResult.Failure)
        }
}
