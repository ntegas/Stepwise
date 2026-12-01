package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.FakeClock
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeTaskRepository
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_000_000)
private val OWNER = UserId("owner-1")
private val OTHER_USER = UserId("other-1")

private fun task(
    id: String,
    userId: UserId = OWNER,
): Task =
    Task(
        id = TaskId(id),
        userId = userId,
        goalId = null,
        projectId = null,
        lifeAreaId = null,
        title = "Buy insurance",
        date = null,
        time = null,
        deadline = null,
        durationMinutes = null,
        priority = null,
        reminderId = null,
        metricId = null,
        plannedResult = null,
        goalImpactScore = null,
        archived = false,
        createdAt = NOW,
        sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
    )

class DeleteTaskUseCaseTest {
    private val taskRepository = FakeTaskRepository()
    private val clock = FakeClock(NOW)
    private val useCase = DeleteTaskUseCase(taskRepository, clock)

    @Test
    fun `tombstones the Task without removing it`() =
        runTest {
            taskRepository.seed(task("mine"))

            val result = useCase.execute(OWNER, TaskId("mine"))

            assertTrue(result is AppResult.Success)
            val stored = (taskRepository.getById(TaskId("mine")) as AppResult.Success).value
            assertTrue(stored?.sync?.isDeleted == true)
        }

    @Test
    fun `deleting another user's Task is rejected`() =
        runTest {
            taskRepository.seed(task("theirs", userId = OTHER_USER))

            val result = useCase.execute(OWNER, TaskId("theirs"))

            assertTrue(result is AppResult.Failure)
        }

    @Test
    fun `deleting an already-deleted Task is rejected`() =
        runTest {
            taskRepository.seed(task("gone").copy(sync = SyncMetadata(NOW, 1, NOW)))

            val result = useCase.execute(OWNER, TaskId("gone"))

            assertTrue(result is AppResult.Failure)
        }
}
