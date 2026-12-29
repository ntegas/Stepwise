package com.stepwise.feature.search

import androidx.lifecycle.SavedStateHandle
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.Activity
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.GoalProgressMode
import com.stepwise.core.model.GoalType
import com.stepwise.core.model.Habit
import com.stepwise.core.model.HabitId
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.Project
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeActivityRepository
import com.stepwise.domain.fake.FakeAuthRepository
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeHabitRepository
import com.stepwise.domain.fake.FakeProjectRepository
import com.stepwise.domain.fake.FakeTaskRepository
import com.stepwise.domain.repository.ActivityRepository
import com.stepwise.domain.repository.TaskRepository
import com.stepwise.domain.usecase.GetActivitiesUseCase
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetHabitsUseCase
import com.stepwise.domain.usecase.GetProjectsUseCase
import com.stepwise.domain.usecase.GetTasksUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

private val NOW = LocalDateTime(2026, 11, 15, 12, 0).toInstant(TimeZone.UTC)
private val OWNER = UserId("owner-1")
private val SYNC = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null)

private fun goal(title: String): Goal =
    Goal(
        id = GoalId(title),
        userId = OWNER,
        lifeAreaId = null,
        projectId = null,
        title = title,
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
        sync = SYNC,
    )

private fun activity(title: String): Activity =
    Activity(
        id = ActivityId(title),
        userId = OWNER,
        lifeAreaId = null,
        title = title,
        icon = null,
        archived = false,
        sync = SYNC,
    )

private fun habit(title: String): Habit =
    Habit(
        id = HabitId(title),
        userId = OWNER,
        activityId = null,
        title = title,
        targetValue = 1.0,
        metricId = MetricId("metric-1"),
        reminderId = null,
        archived = false,
        sync = SYNC,
    )

private fun project(title: String): Project =
    Project(
        id = ProjectId(title),
        userId = OWNER,
        goalId = null,
        lifeAreaId = null,
        title = title,
        archived = false,
        sync = SYNC,
    )

private fun task(title: String): Task =
    Task(
        id = TaskId(title),
        userId = OWNER,
        goalId = null,
        projectId = null,
        lifeAreaId = null,
        title = title,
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
        sync = SYNC,
    )

class SearchViewModelTest {
    private val goalRepository = FakeGoalRepository()
    private val activityRepository = FakeActivityRepository()
    private val habitRepository = FakeHabitRepository()
    private val projectRepository = FakeProjectRepository()
    private val taskRepository = FakeTaskRepository()
    private val authRepository = FakeAuthRepository(initialUserId = OWNER)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() =
        SearchViewModel(
            authRepository,
            GetGoalsUseCase(goalRepository),
            GetActivitiesUseCase(activityRepository),
            GetHabitsUseCase(habitRepository),
            GetProjectsUseCase(projectRepository),
            GetTasksUseCase(taskRepository),
        )

    @Test
    fun `a blank query shows no results`() =
        runTest {
            goalRepository.seed(goal("Run a marathon"))

            val state = viewModel().state.value

            check(state is SearchUiState.Content)
            assertTrue(state.results.isEmpty())
        }

    @Test
    fun `a query matches titles across every entity type, case-insensitively`() =
        runTest {
            goalRepository.seed(goal("Run a MARATHON"))
            activityRepository.seed(activity("Boxing"))
            habitRepository.seed(habit("Marathon training"))
            projectRepository.seed(project("Launch Stepwise"))
            taskRepository.seed(task("Buy marathon shoes"))
            val vm = viewModel()

            vm.onQueryChanged("marathon")

            val state = vm.state.value
            check(state is SearchUiState.Content)
            assertEquals(3, state.results.size)
            assertTrue(state.results.any { it is SearchResult.GoalResult })
            assertTrue(state.results.any { it is SearchResult.HabitResult })
            assertTrue(state.results.any { it is SearchResult.TaskResult })
        }

    @Test
    fun `a query matching nothing returns no results`() =
        runTest {
            goalRepository.seed(goal("Run a marathon"))
            val vm = viewModel()

            vm.onQueryChanged("nonexistent")

            val state = vm.state.value
            check(state is SearchUiState.Content)
            assertTrue(state.results.isEmpty())
        }

    @Test
    fun `a signed-out user sees SignedOut`() =
        runTest {
            authRepository.setUserId(null)

            val state = viewModel().state.value

            assertEquals(SearchUiState.SignedOut, state)
        }

    @Test
    fun `switching users mid-session shows only the new user's results, never a mix`() =
        runTest {
            val otherUser = UserId("owner-2")
            goalRepository.seed(goal("Marathon A"))
            goalRepository.seed(goal("Marathon B").copy(userId = otherUser))
            val vm = viewModel()
            vm.onQueryChanged("marathon")
            val beforeSwitch = vm.state.value as SearchUiState.Content
            assertEquals(listOf("Marathon A"), beforeSwitch.results.map { it.title })

            authRepository.setUserId(otherUser)

            val state = vm.state.value
            check(state is SearchUiState.Content)
            assertEquals(listOf("Marathon B"), state.results.map { it.title })
        }

    @Test
    fun `activitiesOnly mode finds only active activities, never archived ones or other entity types`() =
        runTest {
            activityRepository.seed(activity("Boxing"))
            activityRepository.seed(activity("Boxing camp").copy(archived = true))
            habitRepository.seed(habit("Boxing habit"))
            val vm =
                SearchViewModel(
                    authRepository,
                    GetGoalsUseCase(goalRepository),
                    GetActivitiesUseCase(activityRepository),
                    GetHabitsUseCase(habitRepository),
                    GetProjectsUseCase(projectRepository),
                    GetTasksUseCase(taskRepository),
                    SavedStateHandle(mapOf("activitiesOnly" to true)),
                )

            vm.onQueryChanged("boxing")

            val state = vm.state.value
            check(state is SearchUiState.Content)
            assertEquals(listOf("Boxing"), state.results.map { it.title })
            assertTrue(state.results.all { it is SearchResult.ActivityResult })
        }

    @Test
    fun `activitiesOnly mode picks up a restored activity reactively`() =
        runTest {
            activityRepository.seed(activity("Boxing camp").copy(archived = true))
            val vm =
                SearchViewModel(
                    authRepository,
                    GetGoalsUseCase(goalRepository),
                    GetActivitiesUseCase(activityRepository),
                    GetHabitsUseCase(habitRepository),
                    GetProjectsUseCase(projectRepository),
                    GetTasksUseCase(taskRepository),
                    SavedStateHandle(mapOf("activitiesOnly" to true)),
                )
            vm.onQueryChanged("boxing")
            check((vm.state.value as SearchUiState.Content).results.isEmpty())

            activityRepository.seed(activity("Boxing camp").copy(archived = false))

            val state = vm.state.value
            check(state is SearchUiState.Content)
            assertEquals(listOf("Boxing camp"), state.results.map { it.title })
        }

    @Test
    fun `activitiesOnly mode surfaces a failing activities source as Error too`() =
        runTest {
            val vm =
                SearchViewModel(
                    authRepository,
                    GetGoalsUseCase(goalRepository),
                    GetActivitiesUseCase(ThrowingActivityRepository()),
                    GetHabitsUseCase(habitRepository),
                    GetProjectsUseCase(projectRepository),
                    GetTasksUseCase(taskRepository),
                    SavedStateHandle(mapOf("activitiesOnly" to true)),
                )

            val state = vm.state.value

            assertEquals(SearchUiState.Error, state)
        }

    @Test
    fun `a failing source surfaces as Error, not a partial result list`() =
        runTest {
            goalRepository.seed(goal("Run a marathon"))
            val vm =
                SearchViewModel(
                    authRepository,
                    GetGoalsUseCase(goalRepository),
                    GetActivitiesUseCase(activityRepository),
                    GetHabitsUseCase(habitRepository),
                    GetProjectsUseCase(projectRepository),
                    GetTasksUseCase(ThrowingTaskRepository()),
                )

            val state = vm.state.value

            assertEquals(SearchUiState.Error, state)
        }
}

private class ThrowingTaskRepository : TaskRepository {
    override fun observeAll(userId: UserId): Flow<List<Task>> = flow { throw IllegalStateException("boom") }

    override fun observeInbox(userId: UserId): Flow<List<Task>> = flowOf(emptyList())

    override suspend fun getById(id: TaskId): AppResult<Task?> = AppResult.Success(null)

    override suspend fun upsert(task: Task): AppResult<Unit> = AppResult.Success(Unit)
}

private class ThrowingActivityRepository : ActivityRepository {
    override fun observeAll(userId: UserId): Flow<List<Activity>> = flow { throw IllegalStateException("boom") }

    override fun observeById(id: ActivityId): Flow<Activity?> = flowOf(null)

    override suspend fun getById(id: ActivityId): AppResult<Activity?> = AppResult.Success(null)

    override suspend fun upsert(activity: Activity): AppResult<Unit> = AppResult.Success(Unit)
}
