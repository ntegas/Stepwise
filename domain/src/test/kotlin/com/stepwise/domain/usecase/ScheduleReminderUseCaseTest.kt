package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.Habit
import com.stepwise.core.model.HabitId
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.OccurrenceIdentity
import com.stepwise.core.model.RecurrenceOccurrence
import com.stepwise.core.model.RecurrencePattern
import com.stepwise.core.model.RecurrenceRule
import com.stepwise.core.model.RecurrenceRuleId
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
private val TOMORROW = LocalDate(2026, 11, 17)
private val NOW = LocalDateTime(TODAY, LocalTime(hour = 10, minute = 0)).toInstant(ZONE)
private val OWNER = UserId("owner-1")
private val OTHER_USER = UserId("user-2")
private val SYNC = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null)

private fun task(
    date: LocalDate?,
    time: LocalTime?,
): Task =
    Task(
        id = TaskId("task-1"),
        userId = OWNER,
        goalId = null,
        projectId = null,
        lifeAreaId = null,
        title = "Task",
        date = date,
        time = time,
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

private fun habit(): Habit =
    Habit(
        id = HabitId("habit-1"),
        userId = OWNER,
        activityId = null,
        title = "Stretch",
        targetValue = 1.0,
        metricId = MetricId("count"),
        reminderId = null,
        archived = false,
        sync = SYNC,
    )

private fun dailyRule(time: LocalTime?): RecurrenceRule =
    RecurrenceRule(
        id = RecurrenceRuleId("rule-1"),
        userId = OWNER,
        ownerType = ExecutableKind.TASK,
        ownerId = "task-1",
        pattern = RecurrencePattern.Daily,
        time = time,
        startsOn = TODAY,
        endsOn = null,
        sync = SYNC,
    )

class ScheduleReminderUseCaseTest {
    private val taskRepository = FakeTaskRepository()
    private val habitRepository = FakeHabitRepository()
    private val ruleRepository = FakeRecurrenceRuleRepository()
    private val occurrenceRepository = FakeRecurrenceOccurrenceRepository()
    private val reminderRepository = FakeReminderRepository()
    private val reminderScheduler = FakeReminderScheduler()
    private val clock = FakeClock(NOW)
    private val resolveOccurrencesUseCase = ResolveOccurrencesUseCase(ruleRepository, occurrenceRepository)
    private val useCase =
        ScheduleReminderUseCase(
            reminderRepository,
            reminderScheduler,
            taskRepository,
            habitRepository,
            ruleRepository,
            resolveOccurrencesUseCase,
            FakeIdGenerator(),
            clock,
        )

    private fun command(
        minutesBefore: Int = 30,
        ownerType: ReminderOwnerKind = ReminderOwnerKind.TASK,
        ownerId: String = "task-1",
        existingReminderId: ReminderId? = null,
    ) = UpsertReminderCommand(
        userId = OWNER,
        ownerType = ownerType,
        ownerId = ownerId,
        minutesBefore = minutesBefore,
        timeZone = ZONE,
        existingReminderId = existingReminderId,
    )

    @Test
    fun `a one-off Task with date and time schedules 'minutesBefore' minutes early`() =
        runTest {
            taskRepository.seed(task(date = TODAY, time = LocalTime(hour = 12, minute = 0)))

            val result = useCase.execute(command(minutesBefore = 30))

            assertTrue(result is AppResult.Success)
            val expected = LocalDateTime(TODAY, LocalTime(hour = 11, minute = 30)).toInstant(ZONE)
            assertEquals(expected, reminderScheduler.scheduled.single().second)
        }

    @Test
    fun `a one-off Task with no time fails rather than defaulting to an invented hour`() =
        runTest {
            taskRepository.seed(task(date = TODAY, time = null))

            val result = useCase.execute(command())

            assertTrue(result is AppResult.Failure)
            assertTrue(reminderScheduler.scheduled.isEmpty())
        }

    @Test
    fun `a one-off Task with no date (Inbox) fails`() =
        runTest {
            taskRepository.seed(task(date = null, time = LocalTime(hour = 12, minute = 0)))

            val result = useCase.execute(command())

            assertTrue(result is AppResult.Failure)
        }

    @Test
    fun `a one-off Task whose fire instant has already passed fails`() =
        runTest {
            // Task is at 10:05, minutesBefore=30 => fires at 09:35, already before NOW (10:00).
            taskRepository.seed(task(date = TODAY, time = LocalTime(hour = 10, minute = 5)))

            val result = useCase.execute(command(minutesBefore = 30))

            assertTrue(result is AppResult.Failure)
        }

    @Test
    fun `a recurring Task anchors on the next occurrence's RecurrenceRule time`() =
        runTest {
            taskRepository.seed(task(date = null, time = null))
            ruleRepository.seed(dailyRule(time = LocalTime(hour = 12, minute = 0)))

            val result = useCase.execute(command(minutesBefore = 15))

            assertTrue(result is AppResult.Success)
            val expected = LocalDateTime(TODAY, LocalTime(hour = 11, minute = 45)).toInstant(ZONE)
            assertEquals(expected, reminderScheduler.scheduled.single().second)
        }

    @Test
    fun `a historical rule does not hide the next timed revision`() =
        runTest {
            taskRepository.seed(task(date = null, time = null))
            val historical = dailyRule(time = LocalTime(9, 0)).copy(endsOn = TODAY)
            ruleRepository.seed(historical)
            ruleRepository.seed(
                dailyRule(time = LocalTime(12, 0)).copy(id = RecurrenceRuleId("next"), startsOn = TOMORROW),
            )

            val result = useCase.execute(command(minutesBefore = 15))

            assertTrue(result is AppResult.Success)
            val expected = LocalDateTime(TOMORROW, LocalTime(11, 45)).toInstant(ZONE)
            assertEquals(expected, reminderScheduler.scheduled.single().second)
        }

    @Test
    fun `a recurring owner whose RecurrenceRule has no time fails`() =
        runTest {
            taskRepository.seed(task(date = null, time = null))
            ruleRepository.seed(dailyRule(time = null))

            val result = useCase.execute(command())

            assertTrue(result is AppResult.Failure)
        }

    @Test
    fun `a skipped occurrence is never reminded on - it rolls to the next unskipped day`() =
        runTest {
            taskRepository.seed(task(date = null, time = null))
            val rule = dailyRule(time = LocalTime(hour = 12, minute = 0))
            ruleRepository.seed(rule)
            occurrenceRepository.seed(
                RecurrenceOccurrence(
                    id = OccurrenceIdentity.deterministicId(rule.id, TODAY),
                    recurrenceRuleId = rule.id,
                    occurrenceDate = TODAY,
                    rescheduledToDate = null,
                    skipped = true,
                    sessionId = null,
                    sync = SYNC,
                ),
            )

            val result = useCase.execute(command(minutesBefore = 15))

            assertTrue(result is AppResult.Success)
            val expected = LocalDateTime(TOMORROW, LocalTime(hour = 11, minute = 45)).toInstant(ZONE)
            assertEquals(expected, reminderScheduler.scheduled.single().second)
        }

    @Test
    fun `a Habit with no live RecurrenceRule fails - it has no schedule to anchor to`() =
        runTest {
            habitRepository.seed(habit())

            val result = useCase.execute(command(ownerType = ReminderOwnerKind.HABIT, ownerId = "habit-1"))

            assertTrue(result is AppResult.Failure)
        }

    @Test
    fun `scheduling another user's Task reminder fails`() =
        runTest {
            taskRepository.seed(task(date = TODAY, time = LocalTime(hour = 12, minute = 0)))

            val result = useCase.execute(command().copy(userId = OTHER_USER))

            assertTrue(result is AppResult.Failure)
        }

    @Test
    fun `updating an existing reminder reuses its id and preserves its sync version`() =
        runTest {
            taskRepository.seed(task(date = TODAY, time = LocalTime(hour = 12, minute = 0)))
            val created = (useCase.execute(command(minutesBefore = 30)) as AppResult.Success).value
            reminderRepository.upsert(created.copy(sync = created.sync.copy(version = 5)))

            val result =
                useCase.execute(command(minutesBefore = 15, existingReminderId = created.id))

            assertTrue(result is AppResult.Success)
            val updated = (result as AppResult.Success).value
            assertEquals(created.id, updated.id)
            assertEquals(5, updated.sync.version)
        }

    @Test
    fun `reusing another user's existingReminderId fails rather than hijacking that row`() =
        runTest {
            taskRepository.seed(task(date = TODAY, time = LocalTime(hour = 12, minute = 0)))
            val created = (useCase.execute(command(minutesBefore = 30)) as AppResult.Success).value
            val otherUsersTask =
                task(date = TODAY, time = LocalTime(hour = 12, minute = 0)).copy(
                    id = TaskId("task-2"),
                    userId = OTHER_USER,
                )
            taskRepository.seed(otherUsersTask)

            val result =
                useCase.execute(
                    UpsertReminderCommand(
                        userId = OTHER_USER,
                        ownerType = ReminderOwnerKind.TASK,
                        ownerId = otherUsersTask.id.value,
                        minutesBefore = 15,
                        timeZone = ZONE,
                        existingReminderId = created.id,
                    ),
                )

            assertTrue(result is AppResult.Failure)
            assertEquals(30, (reminderRepository.getById(created.id) as AppResult.Success).value?.minutesBefore)
        }

    @Test
    fun `rearm re-resolves against the owner's current data, not what was true when first scheduled`() =
        runTest {
            taskRepository.seed(task(date = TODAY, time = LocalTime(hour = 12, minute = 0)))
            val created = (useCase.execute(command(minutesBefore = 30)) as AppResult.Success).value
            // The Task's own time changes after the reminder was first scheduled.
            taskRepository.upsert(task(date = TODAY, time = LocalTime(hour = 14, minute = 0)))

            val result = useCase.rearm(OWNER, created.id, ZONE)

            assertTrue(result is AppResult.Success)
            val expected = LocalDateTime(TODAY, LocalTime(hour = 13, minute = 30)).toInstant(ZONE)
            assertEquals(expected, reminderScheduler.scheduled.last().second)
        }
}
