package com.stepwise.feature.tasksinbox

import androidx.lifecycle.SavedStateHandle
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.GoalProgressMode
import com.stepwise.core.model.GoalType
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.Project
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeAuthRepository
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.fake.FakeProjectRepository
import com.stepwise.domain.fake.FakeTaskRepository
import com.stepwise.domain.usecase.CreateTaskUseCase
import com.stepwise.domain.usecase.EditTaskUseCase
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetProjectsUseCase
import com.stepwise.domain.usecase.GetTaskByIdUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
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
        EditTaskUseCase(taskRepository, goalRepository, projectRepository, lifeAreaRepository, clock)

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
        )

    private suspend fun storedTask(id: String): Task? = (taskRepository.getById(TaskId(id)) as AppResult.Success).value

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
}
