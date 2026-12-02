package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.FakeClock
import com.stepwise.core.model.Reminder
import com.stepwise.core.model.ReminderId
import com.stepwise.core.model.ReminderOwnerKind
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeReminderRepository
import com.stepwise.domain.fake.FakeReminderScheduler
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
    reminderId: ReminderId? = null,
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
        reminderId = reminderId,
        metricId = null,
        plannedResult = null,
        goalImpactScore = null,
        archived = false,
        createdAt = NOW,
        sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
    )

class DeleteTaskUseCaseTest {
    private val taskRepository = FakeTaskRepository()
    private val reminderRepository = FakeReminderRepository()
    private val reminderScheduler = FakeReminderScheduler()
    private val clock = FakeClock(NOW)
    private val cancelReminderUseCase = CancelReminderUseCase(reminderRepository, reminderScheduler, clock)
    private val useCase = DeleteTaskUseCase(taskRepository, cancelReminderUseCase, clock)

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
    fun `deleting a Task with a Reminder also cancels it - no stale notification for deleted data`() =
        runTest {
            val reminderId = ReminderId("reminder-1")
            reminderRepository.seed(
                Reminder(
                    id = reminderId,
                    userId = OWNER,
                    ownerType = ReminderOwnerKind.TASK,
                    ownerId = "mine",
                    minutesBefore = 30,
                    sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
                ),
            )
            taskRepository.seed(task("mine", reminderId = reminderId))

            val result = useCase.execute(OWNER, TaskId("mine"))

            assertTrue(result is AppResult.Success)
            val reminder = (reminderRepository.getById(reminderId) as AppResult.Success).value
            assertTrue(reminder?.sync?.isDeleted == true)
            assertTrue(reminderScheduler.cancelled.contains(reminderId))
        }

    @Test
    fun `deleting a Task with no Reminder succeeds without touching the scheduler`() =
        runTest {
            taskRepository.seed(task("mine"))

            val result = useCase.execute(OWNER, TaskId("mine"))

            assertTrue(result is AppResult.Success)
            assertTrue(reminderScheduler.cancelled.isEmpty())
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
