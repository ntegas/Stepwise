package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeTaskRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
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
    deleted: Boolean = false,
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
        sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = if (deleted) NOW else null),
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

class GetTaskInboxUseCaseTest {
    private val taskRepository = FakeTaskRepository()
    private val useCase = GetTaskInboxUseCase(taskRepository)

    @Test
    fun `Inbox is undated, unarchived, undeleted Tasks only`() =
        runTest {
            taskRepository.seed(task("undated", "Buy insurance", date = null))
            taskRepository.seed(task("dated", "Scheduled", date = LocalDate(2026, 12, 1)))
            taskRepository.seed(task("archived", "Shelved", date = null, archived = true))
            taskRepository.seed(task("deleted", "Gone", date = null, deleted = true))

            val result = useCase.execute(OWNER)

            val tasks = (result.first() as AppResult.Success).value
            assertEquals(listOf("undated"), tasks.map { it.id.value })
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
