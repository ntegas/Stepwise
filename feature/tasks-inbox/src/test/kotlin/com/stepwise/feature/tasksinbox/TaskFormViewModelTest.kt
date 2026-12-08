package com.stepwise.feature.tasksinbox

import androidx.lifecycle.SavedStateHandle
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEventBusImpl
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.GoalProgressMode
import com.stepwise.core.model.GoalType
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.Project
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.Reminder
import com.stepwise.core.model.ReminderId
import com.stepwise.core.model.ReminderOwnerKind
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.DirectCompositionBatchTransaction
import com.stepwise.domain.fake.FakeActivityRepository
import com.stepwise.domain.fake.FakeAuthRepository
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeHabitRepository
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.fake.FakeProjectRepository
import com.stepwise.domain.fake.FakeRecurrenceOccurrenceRepository
import com.stepwise.domain.fake.FakeRecurrenceRuleRepository
import com.stepwise.domain.fake.FakeReminderRepository
import com.stepwise.domain.fake.FakeReminderScheduler
import com.stepwise.domain.fake.FakeSessionRepository
import com.stepwise.domain.fake.FakeTaskRepository
import com.stepwise.domain.usecase.CancelReminderUseCase
import com.stepwise.domain.usecase.CompleteOccurrenceUseCase
import com.stepwise.domain.usecase.CreateTaskUseCase
import com.stepwise.domain.usecase.EditTaskUseCase
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetProjectsUseCase
import com.stepwise.domain.usecase.GetTaskByIdUseCase
import com.stepwise.domain.usecase.MetricResolver
import com.stepwise.domain.usecase.ResolveOccurrencesUseCase
import com.stepwise.domain.usecase.ScheduleReminderUseCase
import com.stepwise.domain.usecase.SetTaskStepCheckedUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

private val NOW = LocalDateTime(2026, 11, 15, 12, 0).toInstant(TimeZone.UTC)
private val OWNER = UserId("owner-1")

private fun existingTask(
    date: LocalDate? = LocalDate(2026, 12, 1),
    goalId: GoalId? = null,
    projectId: ProjectId? = null,
): Task =
    Task(
        id = TaskId("task-1"),
        userId = OWNER,
        goalId = goalId,
        projectId = projectId,
        lifeAreaId = null,
        title = "Buy insurance",
        date = date,
        time = null,
        deadline = null,
        durationMinutes = null,
        priority = 2,
        reminderId = null,
        metricId = null,
        plannedResult = null,
        goalImpactScore = null,
        archived = false,
        createdAt = NOW,
        sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
    )

private fun existingGoal(id: GoalId): Goal =
    Goal(
        id = id,
        userId = OWNER,
        lifeAreaId = null,
        projectId = null,
        title = "Launch Stepwise",
        type = GoalType.CUMULATIVE,
        progressMode = GoalProgressMode.MILESTONES,
        targetValue = null,
        unit = null,
        deadline = null,
        priority = null,
        category = null,
        description = null,
        status = LifecycleStatus.ACTIVE,
        createdAt = NOW,
        sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
    )

private fun existingProject(id: ProjectId): Project =
    Project(
        id = id,
        userId = OWNER,
        goalId = null,
        lifeAreaId = null,
        title = "Launch Stepwise",
        archived = false,
        sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
    )

class TaskFormViewModelTest {
    private val taskRepository = FakeTaskRepository()
    private val goalRepository = FakeGoalRepository()
    private val projectRepository = FakeProjectRepository()
    private val lifeAreaRepository = FakeLifeAreaRepository()
    private val authRepository = FakeAuthRepository(initialUserId = OWNER)
    private val idGenerator = FakeIdGenerator()
    private val clock = FakeClock(NOW)
    private val createTaskUseCase =
        CreateTaskUseCase(taskRepository, goalRepository, projectRepository, lifeAreaRepository, idGenerator, clock)
    private val editTaskUseCase =
        EditTaskUseCase(
            taskRepository,
            goalRepository,
            projectRepository,
            lifeAreaRepository,
            clock,
            DirectCompositionBatchTransaction,
        )
    private val habitRepository = FakeHabitRepository()
    private val recurrenceRuleRepository = FakeRecurrenceRuleRepository()
    private val recurrenceOccurrenceRepository = FakeRecurrenceOccurrenceRepository()
    private val resolveOccurrencesUseCase =
        ResolveOccurrencesUseCase(recurrenceRuleRepository, recurrenceOccurrenceRepository)
    private val reminderRepository = FakeReminderRepository()
    private val reminderScheduler = FakeReminderScheduler()
    private val scheduleReminderUseCase =
        ScheduleReminderUseCase(
            reminderRepository,
            reminderScheduler,
            taskRepository,
            habitRepository,
            recurrenceRuleRepository,
            resolveOccurrencesUseCase,
            idGenerator,
            clock,
        )
    private val cancelReminderUseCase = CancelReminderUseCase(reminderRepository, reminderScheduler, clock)
    private val sessions = FakeSessionRepository()
    private val events = DomainEventBusImpl()
    private val setTaskStepChecked =
        SetTaskStepCheckedUseCase(
            taskRepository,
            recurrenceRuleRepository,
            sessions,
            DirectCompositionBatchTransaction,
            CompleteOccurrenceUseCase(
                MetricResolver(taskRepository, FakeActivityRepository(), habitRepository),
                recurrenceRuleRepository,
                recurrenceOccurrenceRepository,
                sessions,
                taskRepository,
                idGenerator,
                clock,
                events,
            ),
            clock,
            events,
        )

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(savedStateHandle: SavedStateHandle = SavedStateHandle()) =
        TaskFormViewModel(
            savedStateHandle,
            authRepository,
            GetGoalsUseCase(goalRepository),
            GetProjectsUseCase(projectRepository),
            GetTaskByIdUseCase(taskRepository),
            createTaskUseCase,
            editTaskUseCase,
            reminderRepository,
            scheduleReminderUseCase,
            cancelReminderUseCase,
            idGenerator,
            setTaskStepChecked,
        )

    private suspend fun storedTask(id: String): Task? = (taskRepository.getById(TaskId(id)) as AppResult.Success).value

    private suspend fun storedReminder(id: ReminderId): Reminder? =
        (reminderRepository.getById(id) as AppResult.Success).value

    @Test
    fun `checking the last saved step completes the action exactly once`() =
        runTest {
            val vm = viewModel()
            vm.onTitleChanged("Groceries")
            vm.addStep()
            vm.addStep()
            val steps = vm.state.value.steps
            vm.renameStep(steps[0].id, "Milk")
            vm.renameStep(steps[1].id, "Bread")
            vm.save()
            val created = taskRepository.observeAll(OWNER).first().single()

            val editHandle = SavedStateHandle(mapOf("taskId" to created.id.value))
            val edit = viewModel(editHandle)
            edit.checkStep(steps[0].id, true)
            assertTrue(sessions.observeAll(OWNER).first().isEmpty())
            edit.checkStep(steps[1].id, true)
            assertEquals(
                ExecutionStatus.DONE,
                sessions
                    .observeAll(OWNER)
                    .first()
                    .single()
                    .status,
            )
            assertTrue(edit.state.value.stepsLocked)
            assertTrue(
                viewModel(editHandle)
                    .state.value.steps
                    .all { it.checked },
            )
            edit.checkStep(steps[1].id, true)
            assertEquals(1, sessions.observeAll(OWNER).first().size)
        }

    @Test
    fun `steps retain their order and identities when reopened and edited`() =
        runTest {
            val vm = viewModel()
            vm.onTitleChanged("Groceries")
            vm.addStep()
            vm.addStep()
            val ids =
                vm.state.value.steps
                    .map { it.id }
            vm.renameStep(ids[0], "Milk")
            vm.renameStep(ids[1], "Bread")
            vm.save()

            val created = taskRepository.observeAll(OWNER).first().single()
            val edit = viewModel(SavedStateHandle(mapOf("taskId" to created.id.value)))
            val stale = viewModel(SavedStateHandle(mapOf("taskId" to created.id.value)))
            assertEquals(
                listOf("Milk", "Bread"),
                edit.state.value.steps
                    .map { it.title },
            )
            assertEquals(
                ids,
                edit.state.value.steps
                    .map { it.id },
            )

            edit.renameStep(ids[0], "")
            edit.save()
            assertTrue(edit.state.value.showStepErrors)
            assertEquals(created.steps, storedTask(created.id.value)?.steps)

            edit.removeStep(ids[0])
            edit.renameStep(ids[1], "Rye bread")
            edit.save()
            stale.onTitleChanged("Groceries for dinner")
            stale.save()

            val saved = checkNotNull(storedTask(created.id.value)).steps.single()
            assertEquals(ids[1], saved.id)
            assertEquals("Rye bread", saved.title)
        }

    @Test
    fun `saving with a blank title shows an inline error and does not persist`() =
        runTest {
            val vm = viewModel()

            vm.save()

            assertTrue(vm.state.value.titleError)
            assertTrue(taskRepository.observeAll(OWNER).first().isEmpty())
        }

    @Test
    fun `saving with just a title creates an Inbox Task`() =
        runTest {
            val vm = viewModel()
            vm.onTitleChanged("Buy insurance")

            vm.save()

            assertTrue(vm.state.value.saved)
            val created = storedTask("id-1")
            assertEquals("Buy insurance", created?.title)
            assertNull(created?.date)
        }

    @Test
    fun `an invalid date shows an inline error and does not persist`() =
        runTest {
            val vm = viewModel()
            vm.onTitleChanged("Buy insurance")
            vm.onDateChanged("not-a-date")

            vm.save()

            assertTrue(vm.state.value.dateError)
            assertTrue(taskRepository.observeAll(OWNER).first().isEmpty())
        }

    @Test
    fun `an invalid priority shows an inline error and does not persist`() =
        runTest {
            val vm = viewModel()
            vm.onTitleChanged("Buy insurance")
            vm.onPriorityChanged("urgent")

            vm.save()

            assertTrue(vm.state.value.priorityError)
            assertTrue(taskRepository.observeAll(OWNER).first().isEmpty())
        }

    @Test
    fun `edit mode pre-fills fields from the existing Task`() =
        runTest {
            taskRepository.seed(existingTask())
            val savedStateHandle = SavedStateHandle(mapOf("taskId" to "task-1"))

            val state = viewModel(savedStateHandle).state.value

            assertEquals("Buy insurance", state.title)
            assertEquals("2026-12-01", state.date)
            assertEquals("2", state.priority)
        }

    @Test
    fun `clearing the date field in edit mode moves the Task back to Inbox`() =
        runTest {
            taskRepository.seed(existingTask())
            val savedStateHandle = SavedStateHandle(mapOf("taskId" to "task-1"))
            val vm = viewModel(savedStateHandle)

            vm.onDateChanged("")
            vm.save()

            assertNull(storedTask("task-1")?.date)
        }

    @Test
    fun `selecting None for an attached Goal and Project in edit mode actually detaches them`() =
        runTest {
            val goalId = GoalId("goal-1")
            val projectId = ProjectId("project-1")
            goalRepository.seed(existingGoal(goalId))
            projectRepository.seed(existingProject(projectId))
            taskRepository.seed(existingTask(goalId = goalId, projectId = projectId))
            val savedStateHandle = SavedStateHandle(mapOf("taskId" to "task-1"))
            val vm = viewModel(savedStateHandle)

            vm.onGoalSelected(null)
            vm.onProjectSelected(null)
            vm.save()

            val updated = storedTask("task-1")
            assertNull(updated?.goalId)
            assertNull(updated?.projectId)
        }

    @Test
    fun `editing a Task belonging to another user does not populate the form`() =
        runTest {
            taskRepository.seed(existingTask().copy(userId = UserId("someone-else")))
            val savedStateHandle = SavedStateHandle(mapOf("taskId" to "task-1"))

            val state = viewModel(savedStateHandle).state.value

            assertEquals("", state.title)
            assertTrue(state.hasError)
        }

    @Test
    fun `saving with a time and reminder picked creates and attaches a Reminder`() =
        runTest {
            val vm = viewModel()
            vm.onTitleChanged("Buy insurance")
            vm.onDateChanged("2026-12-01")
            vm.onTimeChanged("09:00")
            vm.onReminderMinutesBeforeSelected(30)

            vm.save()

            val created = storedTask("id-1")
            val reminder = created?.reminderId?.let { storedReminder(it) }
            assertEquals(30, reminder?.minutesBefore)
            assertEquals(ReminderOwnerKind.TASK, reminder?.ownerType)
            assertEquals(1, reminderScheduler.scheduled.size)
        }

    @Test
    fun `saving when the reminder's fire time has already passed still saves the Task`() =
        runTest {
            val vm = viewModel()
            vm.onTitleChanged("Buy insurance")
            vm.onDateChanged("2026-11-15")
            vm.onTimeChanged("08:00")
            vm.onReminderMinutesBeforeSelected(10)

            vm.save()

            assertTrue(vm.state.value.saved)
            val created = storedTask("id-1")
            assertEquals("Buy insurance", created?.title)
            assertNull(created?.reminderId)
        }

    @Test
    fun `saving without picking a reminder does not create one`() =
        runTest {
            val vm = viewModel()
            vm.onTitleChanged("Buy insurance")
            vm.onDateChanged("2026-12-01")
            vm.onTimeChanged("09:00")

            vm.save()

            val created = storedTask("id-1")
            assertNull(created?.reminderId)
            assertTrue(reminderScheduler.scheduled.isEmpty())
        }

    @Test
    fun `clearing a previously-set reminder in edit mode cancels it`() =
        runTest {
            val reminderId = ReminderId("reminder-1")
            val reminder =
                Reminder(
                    id = reminderId,
                    userId = OWNER,
                    ownerType = ReminderOwnerKind.TASK,
                    ownerId = "task-1",
                    minutesBefore = 30,
                    sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
                )
            reminderRepository.seed(reminder)
            taskRepository.seed(existingTask().copy(time = LocalTime(hour = 9, minute = 0), reminderId = reminderId))
            val savedStateHandle = SavedStateHandle(mapOf("taskId" to "task-1"))
            val vm = viewModel(savedStateHandle)

            vm.onReminderMinutesBeforeSelected(null)
            vm.save()

            val updated = storedTask("task-1")
            assertNull(updated?.reminderId)
            assertTrue(reminderScheduler.cancelled.contains(reminderId))
        }
}
