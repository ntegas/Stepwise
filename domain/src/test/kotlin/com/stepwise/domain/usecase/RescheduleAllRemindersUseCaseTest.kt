package com.stepwise.domain.usecase

import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.model.Reminder
import com.stepwise.core.model.ReminderId
import com.stepwise.core.model.ReminderOwnerKind
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeHabitRepository
import com.stepwise.domain.fake.FakeRecurrenceOccurrenceRepository
import com.stepwise.domain.fake.FakeRecurrenceRuleRepository
import com.stepwise.domain.fake.FakeReminderRepository
import com.stepwise.domain.fake.FakeReminderScheduler
import com.stepwise.domain.fake.FakeTaskRepository
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

private val ZONE = TimeZone.UTC
private val TODAY = LocalDate(2026, 11, 16)
private val NOW = LocalDateTime(TODAY, LocalTime(hour = 10, minute = 0)).toInstant(ZONE)
private val OWNER = UserId("owner-1")
private val SYNC = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null)

private fun task(id: String): Task =
    Task(
        id = TaskId(id),
        userId = OWNER,
        goalId = null,
        projectId = null,
        lifeAreaId = null,
        title = "Task $id",
        date = TODAY,
        time = LocalTime(hour = 12, minute = 0),
        deadline = null,
        durationMinutes = null,
        priority = null,
        reminderId = null,
        metricId = null,
        plannedResult = null,
        goalImpactScore = null,
        archived = false,
        createdAt = NOW,
        sync = SYNC,
    )

private fun reminder(
    id: String,
    ownerId: String,
): Reminder =
    Reminder(
        id = ReminderId(id),
        userId = OWNER,
        ownerType = ReminderOwnerKind.TASK,
        ownerId = ownerId,
        minutesBefore = 30,
        sync = SYNC,
    )

class RescheduleAllRemindersUseCaseTest {
    private val taskRepository = FakeTaskRepository()
    private val habitRepository = FakeHabitRepository()
    private val ruleRepository = FakeRecurrenceRuleRepository()
    private val occurrenceRepository = FakeRecurrenceOccurrenceRepository()
    private val reminderRepository = FakeReminderRepository()
    private val reminderScheduler = FakeReminderScheduler()
    private val scheduleReminderUseCase =
        ScheduleReminderUseCase(
            reminderRepository,
            reminderScheduler,
            taskRepository,
            habitRepository,
            ruleRepository,
            ResolveOccurrencesUseCase(ruleRepository, occurrenceRepository),
            FakeIdGenerator(),
            FakeClock(NOW),
        )
    private val useCase = RescheduleAllRemindersUseCase(reminderRepository, scheduleReminderUseCase)

    @Test
    fun `re-arms every live reminder the user owns after a reboot`() =
        runTest {
            taskRepository.seed(task("task-1"))
            taskRepository.seed(task("task-2"))
            reminderRepository.seed(reminder("reminder-1", "task-1"))
            reminderRepository.seed(reminder("reminder-2", "task-2"))

            val result = useCase.execute(OWNER, ZONE)

            assertEquals(2, result.rearmed)
            assertTrue(result.failed.isEmpty())
            assertEquals(2, reminderScheduler.scheduled.size)
        }

    @Test
    fun `a reminder whose owner no longer resolves is collected as a failure, not an abort`() =
        runTest {
            taskRepository.seed(task("task-1"))
            // task-2 was deleted - its reminder is now orphaned.
            reminderRepository.seed(reminder("reminder-1", "task-1"))
            reminderRepository.seed(reminder("reminder-2", "task-2"))

            val result = useCase.execute(OWNER, ZONE)

            assertEquals(1, result.rearmed)
            assertEquals(1, result.failed.size)
            assertEquals(ReminderId("reminder-2"), result.failed.single().id)
        }

    @Test
    fun `a tombstoned reminder is never re-armed`() =
        runTest {
            taskRepository.seed(task("task-1"))
            reminderRepository.seed(
                reminder("reminder-1", "task-1").copy(sync = SYNC.copy(deletedAt = NOW)),
            )

            val result = useCase.execute(OWNER, ZONE)

            assertEquals(0, result.rearmed)
            assertTrue(result.failed.isEmpty())
            assertTrue(reminderScheduler.scheduled.isEmpty())
        }
}
