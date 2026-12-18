package com.stepwise.feature.tasksinbox

import androidx.lifecycle.SavedStateHandle
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEventBusImpl
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.GoalProgressMode
import com.stepwise.core.model.GoalType
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.Project
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.RecurrencePattern
import com.stepwise.core.model.Reminder
import com.stepwise.core.model.ReminderId
import com.stepwise.core.model.ReminderOwnerKind
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.TaskStatus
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
import com.stepwise.domain.usecase.CompleteOccurrenceCommand
import com.stepwise.domain.usecase.CompleteOccurrenceUseCase
import com.stepwise.domain.usecase.CompletionTarget
import com.stepwise.domain.usecase.CreateRecurrenceRuleUseCase
import com.stepwise.domain.usecase.CreateTaskUseCase
import com.stepwise.domain.usecase.DeleteSessionUseCase
import com.stepwise.domain.usecase.EditTaskUseCase
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetPlanRangeUseCase
import com.stepwise.domain.usecase.GetProjectsUseCase
import com.stepwise.domain.usecase.GetTaskByIdUseCase
import com.stepwise.domain.usecase.MetricResolver
import com.stepwise.domain.usecase.ResolveOccurrencesUseCase
import com.stepwise.domain.usecase.SaveTaskWeekdaysUseCase
import com.stepwise.domain.usecase.ScheduleReminderUseCase
import com.stepwise.domain.usecase.SetTaskStepCheckedUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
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
    private val recurrenceRuleRepository = FakeRecurrenceRuleRepository()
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
            recurrenceRuleRepository,
        )
    private val habitRepository = FakeHabitRepository()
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
    private val complete =
        CompleteOccurrenceUseCase(
            MetricResolver(taskRepository, FakeActivityRepository(), habitRepository),
            recurrenceRuleRepository,
            recurrenceOccurrenceRepository,
            sessions,
            taskRepository,
            idGenerator,
            clock,
            events,
        )
    private val weekdays =
        SaveTaskWeekdaysUseCase(
            taskRepository,
            recurrenceRuleRepository,
            recurrenceOccurrenceRepository,
            createTaskUseCase,
            editTaskUseCase,
            CreateRecurrenceRuleUseCase(
                taskRepository,
                FakeActivityRepository(),
                habitRepository,
                recurrenceRuleRepository,
                idGenerator,
                clock,
            ),
            DirectCompositionBatchTransaction,
            clock,
        )
    private val setTaskStepChecked =
        SetTaskStepCheckedUseCase(
            taskRepository,
            recurrenceRuleRepository,
            sessions,
            DirectCompositionBatchTransaction,
            complete,
            clock,
            events,
            recurrenceOccurrenceRepository,
            DeleteSessionUseCase(sessions, clock, events),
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
            weekdays,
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
    fun `editing weekdays preserves the past mark and updates future dates in Plan`() =
        runTest {
            val monday = LocalDate(2026, 11, 16)
            clock.advanceTo(LocalDateTime(2026, 11, 16, 12, 0).toInstant(TimeZone.UTC))
            val vm = viewModel()
            vm.onTitleChanged("Gym")
            vm.selectRepeatDay(DayOfWeek.MONDAY, true)
            vm.selectRepeatDay(DayOfWeek.WEDNESDAY, true)
            vm.save()
            val task = taskRepository.observeAll(OWNER).first().single()
            val original = recurrenceRuleRepository.observeAll(OWNER).first().single()
            assertEquals(RecurrencePattern.Weekly(setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY)), original.pattern)
            assertEquals(monday, task.date)
            val target = CompletionTarget.Recurring(ExecutableKind.TASK, task.id.value, monday, original.id)
            val saved = complete.execute(CompleteOccurrenceCommand(OWNER, target, ExecutionStatus.DONE))
            check(saved is AppResult.Success)

            val editHandle = SavedStateHandle(mapOf("taskId" to task.id.value))
            val edit = viewModel(editHandle)
            val stale = viewModel(editHandle)
            edit.selectRepeatDay(DayOfWeek.WEDNESDAY, false)
            edit.selectRepeatDay(DayOfWeek.THURSDAY, true)
            edit.save()
            stale.onTitleChanged("Gym practice")
            stale.save()

            val plan = weeklyPlan(monday, LocalDate(2026, 11, 22))
            val dates = plan.map { it.date }
            assertEquals(listOf(monday, LocalDate(2026, 11, 19)), dates)
            assertEquals(listOf(TaskStatus.DONE, TaskStatus.NOT_DONE), plan.map { it.taskStatus })
            assertEquals(original.id, plan.first().recurrenceRuleId)
            assertEquals(saved.value, sessions.observeAll(OWNER).first().single())
        }

    @Test
    fun `a stale editor cannot attach checklist steps after a repeat is assigned`() =
        runTest {
            val create = viewModel()
            create.onTitleChanged("Gym")
            create.save()
            val task = taskRepository.observeAll(OWNER).first().single()
            val handle = SavedStateHandle(mapOf("taskId" to task.id.value))
            val schedule = viewModel(handle)
            val titleEditor = viewModel(handle)
            val stale = viewModel(handle)
            schedule.selectRepeatDay(DayOfWeek.MONDAY, true)
            schedule.save()
            titleEditor.onTitleChanged("Gym practice")
            titleEditor.save()
            assertTrue(taskRepository.observeInbox(OWNER).first().isEmpty())

            stale.addStep()
            val step =
                stale.state.value.steps
                    .single()
            stale.renameStep(step.id, "Treadmill")
            stale.save()

            assertTrue(stale.state.value.hasError)
            assertTrue(
                taskRepository
                    .observeAll(OWNER)
                    .first()
                    .single()
                    .steps
                    .isEmpty(),
            )
        }

    @Test
    fun `adding weekly repeat leaves today's pending one-off action in place`() =
        runTest {
            val monday = LocalDate(2026, 11, 16)
            val wednesday = LocalDate(2026, 11, 18)
            clock.advanceTo(LocalDateTime(2026, 11, 16, 12, 0).toInstant(TimeZone.UTC))
            val create = viewModel()
            create.onTitleChanged("Gym")
            create.onDateChanged(monday.toString())
            create.save()
            val task = taskRepository.observeAll(OWNER).first().single()

            val edit = viewModel(SavedStateHandle(mapOf("taskId" to task.id.value)))
            edit.selectRepeatDay(DayOfWeek.WEDNESDAY, true)
            edit.save()

            val rows = weeklyPlan(monday, wednesday)
            assertEquals(listOf(monday, wednesday), rows.map { it.date })
            assertNull(rows.first().recurrenceRuleId)
            assertEquals(TaskStatus.NOT_DONE, rows.first().taskStatus)
        }

    private suspend fun weeklyPlan(
        start: LocalDate,
        end: LocalDate,
    ) = (
        GetPlanRangeUseCase(
            taskRepository,
            FakeActivityRepository(),
            habitRepository,
            recurrenceRuleRepository,
            sessions,
            resolveOccurrencesUseCase,
        ).execute(OWNER, start..end).first() as AppResult.Success
    ).value.days.flatMap { it.items }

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
    fun `unchecking a completed step reopens the checklist instead of staying locked`() =
        runTest {
            val vm = viewModel()
            vm.onTitleChanged("Groceries")
            vm.addStep()
            val steps = vm.state.value.steps
            vm.renameStep(steps[0].id, "Milk")
            vm.save()
            val created = taskRepository.observeAll(OWNER).first().single()

            val editHandle = SavedStateHandle(mapOf("taskId" to created.id.value))
            val edit = viewModel(editHandle)
            edit.checkStep(steps[0].id, true)
            assertTrue(edit.state.value.stepsLocked)
            val firstSession = sessions.observeAll(OWNER).first().single()
            val firstSessionId = firstSession.id

            edit.checkStep(steps[0].id, false)

            assertFalse(edit.state.value.stepsLocked)
            val reopenedState = edit.state.value
            val reopenedStep = reopenedState.steps.single()
            assertFalse(reopenedStep.checked)
            // observeAll excludes tombstones - getById is the unfiltered read the use case itself
            // relies on to resurrect this row.
            val tombstoned = (sessions.getById(firstSessionId) as AppResult.Success).value
            assertTrue(checkNotNull(tombstoned).sync.isDeleted)

            edit.checkStep(steps[0].id, true)

            assertTrue(edit.state.value.stepsLocked)
            val session = sessions.observeAll(OWNER).first().single()
            assertFalse(session.sync.isDeleted)
            assertEquals(ExecutionStatus.DONE, session.status)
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
    fun `a phrase changes only the draft after confirmation and saves through the normal form`() =
        runTest {
            val vm = viewModel()
            vm.onTitleChanged("Бокс завтра в 19:00")
            val preview = checkNotNull(vm.phraseFor(vm.state.value))
            assertEquals("Бокс завтра в 19:00", vm.state.value.title)
            assertEquals("", vm.state.value.date)
            vm.applyPhrase(preview)
            assertNull(storedTask("id-1"))
            vm.save()
            val saved = checkNotNull(storedTask("id-1"))
            assertEquals("Бокс", saved.title)
            assertEquals(preview.date, saved.date)
            assertEquals(LocalTime(19, 0), saved.time)
        }

    @Test
    fun `a stale suggestion cannot overwrite a manual date or changed title`() =
        runTest {
            val vm = viewModel()
            vm.onTitleChanged("Walk tomorrow at 9:05")
            val preview = checkNotNull(vm.phraseFor(vm.state.value))
            vm.onTitleChanged("Read tomorrow at 9:05")
            vm.applyPhrase(preview)
            assertEquals("Read tomorrow at 9:05", vm.state.value.title)
            vm.onTitleChanged("Walk tomorrow at 9:05")
            vm.onDateChanged("2027-01-03")
            vm.applyPhrase(preview)
            assertEquals("2027-01-03", vm.state.value.date)
            assertEquals("", vm.state.value.time)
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
