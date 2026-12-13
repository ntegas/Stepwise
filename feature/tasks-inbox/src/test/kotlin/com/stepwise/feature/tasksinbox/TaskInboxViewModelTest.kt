package com.stepwise.feature.tasksinbox

import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.DirectCompositionBatchTransaction
import com.stepwise.domain.fake.FakeAuthRepository
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.fake.FakeProjectRepository
import com.stepwise.domain.fake.FakeRecurrenceRuleRepository
import com.stepwise.domain.fake.FakeReminderRepository
import com.stepwise.domain.fake.FakeReminderScheduler
import com.stepwise.domain.fake.FakeSessionRepository
import com.stepwise.domain.fake.FakeTaskRepository
import com.stepwise.domain.usecase.CancelReminderUseCase
import com.stepwise.domain.usecase.CreateTaskUseCase
import com.stepwise.domain.usecase.DeleteTaskUseCase
import com.stepwise.domain.usecase.EditTaskUseCase
import com.stepwise.domain.usecase.GetTaskInboxUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

private val NOW = LocalDateTime(2026, 11, 15, 12, 0).toInstant(TimeZone.UTC)
private val OWNER = UserId("owner-1")

private fun task(id: String): Task =
    Task(
        id = TaskId(id),
        userId = OWNER,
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

class TaskInboxViewModelTest {
    private val taskRepository = FakeTaskRepository()
    private val goalRepository = FakeGoalRepository()
    private val projectRepository = FakeProjectRepository()
    private val lifeAreaRepository = FakeLifeAreaRepository()
    private val authRepository = FakeAuthRepository(initialUserId = OWNER)
    private val clock = FakeClock(NOW)
    private val editTaskUseCase =
        EditTaskUseCase(
            taskRepository,
            goalRepository,
            projectRepository,
            lifeAreaRepository,
            clock,
            DirectCompositionBatchTransaction,
            FakeRecurrenceRuleRepository(),
        )
    private val reminderRepository = FakeReminderRepository()
    private val reminderScheduler = FakeReminderScheduler()
    private val cancelReminderUseCase = CancelReminderUseCase(reminderRepository, reminderScheduler, clock)
    private val deleteTaskUseCase = DeleteTaskUseCase(taskRepository, cancelReminderUseCase, clock)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() =
        TaskInboxViewModel(
            authRepository,
            GetTaskInboxUseCase(taskRepository, FakeSessionRepository()),
            editTaskUseCase,
            deleteTaskUseCase,
            CreateTaskUseCase(
                taskRepository,
                goalRepository,
                projectRepository,
                lifeAreaRepository,
                FakeIdGenerator(),
                clock,
            ),
        )

    @Test
    fun `inline capture creates one undated action and clears the draft`() =
        runTest {
            val vm = viewModel()
            vm.onCaptureTitleChanged("  ")
            vm.onCapture()
            assertEquals(emptyList<Task>(), (vm.state.value as TaskInboxUiState.Content).tasks.map { it.task })

            vm.onCaptureTitleChanged("  Buy batteries  ")
            vm.onCapture()
            vm.onCapture()

            val state = vm.state.value as TaskInboxUiState.Content
            val captured = state.tasks.single().task
            assertEquals("Buy batteries", captured.title)
            assertEquals(OWNER, captured.userId)
            assertNull(captured.date)
            assertEquals("", state.captureTitle)
        }

    @Test
    fun `the Inbox lists only undated Tasks for the signed-in user`() =
        runTest {
            taskRepository.seed(task("mine"))
            taskRepository.seed(task("dated").copy(date = LocalDate(2026, 12, 1)))
            taskRepository.seed(task("theirs").copy(userId = UserId("someone-else")))

            val state = viewModel().state.value

            check(state is TaskInboxUiState.Content)
            assertEquals(listOf("mine"), state.tasks.map { it.task.id.value })
        }

    @Test
    fun `a signed-out user sees SignedOut`() =
        runTest {
            authRepository.setUserId(null)

            val state = viewModel().state.value

            assertEquals(TaskInboxUiState.SignedOut, state)
        }

    @Test
    fun `archiving a Task removes it from the Inbox`() =
        runTest {
            taskRepository.seed(task("mine"))
            val vm = viewModel()

            vm.onArchiveClicked(TaskId("mine"))

            val state = vm.state.value
            check(state is TaskInboxUiState.Content)
            assertEquals(emptyList<String>(), state.tasks.map { it.task.id.value })
        }

    @Test
    fun `confirming a delete removes the Task from the Inbox`() =
        runTest {
            taskRepository.seed(task("mine"))
            val vm = viewModel()

            vm.onDeleteClicked(TaskId("mine"))
            vm.onDeleteConfirmed()

            val state = vm.state.value
            check(state is TaskInboxUiState.Content)
            assertEquals(emptyList<String>(), state.tasks.map { it.task.id.value })
            assertNull(state.taskPendingDeleteId)
        }

    @Test
    fun `dismissing a pending delete leaves the Task in the Inbox`() =
        runTest {
            taskRepository.seed(task("mine"))
            val vm = viewModel()

            vm.onDeleteClicked(TaskId("mine"))
            vm.onDeleteDismissed()

            val state = vm.state.value
            check(state is TaskInboxUiState.Content)
            assertEquals(listOf("mine"), state.tasks.map { it.task.id.value })
            assertNull(state.taskPendingDeleteId)
        }
}
