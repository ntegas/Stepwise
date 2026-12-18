package com.stepwise.feature.goals
import androidx.lifecycle.SavedStateHandle
import com.stepwise.core.calculation.PaceForecastResult
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.GoalProgressMode
import com.stepwise.core.model.GoalType
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.Milestone
import com.stepwise.core.model.MilestoneId
import com.stepwise.core.model.Project
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeActivityRepository
import com.stepwise.domain.fake.FakeAuthRepository
import com.stepwise.domain.fake.FakeGoalActivityLinkRepository
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeHabitRepository
import com.stepwise.domain.fake.FakeMetricRepository
import com.stepwise.domain.fake.FakeMilestoneRepository
import com.stepwise.domain.fake.FakeProjectRepository
import com.stepwise.domain.fake.FakeSessionRepository
import com.stepwise.domain.fake.FakeTaskRepository
import com.stepwise.domain.usecase.AddMilestoneUseCase
import com.stepwise.domain.usecase.DeleteMilestoneUseCase
import com.stepwise.domain.usecase.EditMilestoneUseCase
import com.stepwise.domain.usecase.GetGoalProgressUseCase
import com.stepwise.domain.usecase.GetGoalSourcesUseCase
import com.stepwise.domain.usecase.GetMilestonesUseCase
import com.stepwise.domain.usecase.GetProjectByIdUseCase
import com.stepwise.domain.usecase.GoalSourceReader
import com.stepwise.domain.usecase.ObserveGoalUseCase
import com.stepwise.domain.usecase.UpdateGoalStatusUseCase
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
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

private val NOW = LocalDateTime(2026, 11, 15, 12, 0).toInstant(TimeZone.UTC)
private val OWNER = UserId("owner-1")
private val GOAL_ID = GoalId("goal-1")

private fun goal(
    status: LifecycleStatus = LifecycleStatus.ACTIVE,
    projectId: ProjectId? = null,
): Goal =
    Goal(
        id = GOAL_ID,
        userId = OWNER,
        lifeAreaId = null,
        projectId = projectId,
        title = "100 Hours Boxing",
        type = GoalType.CUMULATIVE,
        progressMode = GoalProgressMode.MILESTONES,
        targetValue = null,
        unit = null,
        deadline = null,
        priority = null,
        category = null,
        description = null,
        status = status,
        createdAt = NOW,
        sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
    )

class GoalDetailViewModelTest {
    private val goalRepository = FakeGoalRepository()
    private val milestoneRepository = FakeMilestoneRepository()
    private val projectRepository = FakeProjectRepository()
    private val goalActivityLinkRepository = FakeGoalActivityLinkRepository()
    private val sessionRepository = FakeSessionRepository()
    private val taskRepository = FakeTaskRepository()
    private val metricRepository = FakeMetricRepository()
    private val authRepository = FakeAuthRepository(initialUserId = OWNER)
    private val idGenerator = FakeIdGenerator()
    private val clock = FakeClock(NOW)
    private val observeGoalUseCase = ObserveGoalUseCase(goalRepository)
    private val getMilestonesUseCase = GetMilestonesUseCase(goalRepository, milestoneRepository)
    private val getProjectByIdUseCase = GetProjectByIdUseCase(projectRepository)
    private val getGoalProgressUseCase =
        GetGoalProgressUseCase(
            goalRepository,
            milestoneRepository,
            goalActivityLinkRepository,
            sessionRepository,
            taskRepository,
            metricRepository,
        )
    private val updateGoalStatusUseCase = UpdateGoalStatusUseCase(goalRepository, clock)
    private val addMilestoneUseCase = AddMilestoneUseCase(goalRepository, milestoneRepository, idGenerator, clock)
    private val editMilestoneUseCase = EditMilestoneUseCase(goalRepository, milestoneRepository, clock)
    private val deleteMilestoneUseCase = DeleteMilestoneUseCase(goalRepository, milestoneRepository, clock)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(goalId: GoalId = GOAL_ID) =
        GoalDetailViewModel(
            SavedStateHandle(mapOf("goalId" to goalId.value)),
            authRepository,
            observeGoalUseCase,
            getMilestonesUseCase,
            getProjectByIdUseCase,
            getGoalProgressUseCase,
            updateGoalStatusUseCase,
            addMilestoneUseCase,
            editMilestoneUseCase,
            deleteMilestoneUseCase,
            clock,
            GetGoalSourcesUseCase(
                goalRepository,
                goalActivityLinkRepository,
                GoalSourceReader(FakeActivityRepository(), FakeHabitRepository()),
                taskRepository,
                sessionRepository,
            ),
        )

    @Test
    fun `a dated numeric goal waits for history and loses its forecast when paused`() =
        runTest {
            goalRepository.seed(
                goal().copy(
                    progressMode = GoalProgressMode.TARGET_VALUE,
                    type = GoalType.QUANTITY,
                    targetValue = 10.0,
                    unit = "km",
                    deadline = LocalDate(2026, 12, 31),
                ),
            )
            val vm = viewModel()
            assertEquals(PaceForecastResult.NoHistoryYet, (vm.state.value as GoalDetailUiState.Content).forecast)
            vm.pause()
            assertEquals(PaceForecastResult.NotApplicable, (vm.state.value as GoalDetailUiState.Content).forecast)
        }

    @Test
    fun `a goal that doesn't exist yields NotFound`() =
        runTest {
            val state = viewModel(GoalId("no-such-goal")).state.value

            assertEquals(GoalDetailUiState.NotFound, state)
        }

    @Test
    fun `a goal belonging to another user yields NotFound, not Content`() =
        runTest {
            goalRepository.seed(goal().copy(userId = UserId("someone-else")))

            val state = viewModel().state.value

            assertEquals(GoalDetailUiState.NotFound, state)
        }

    @Test
    fun `pausing an Active goal transitions it to Paused reactively`() =
        runTest {
            goalRepository.seed(goal(LifecycleStatus.ACTIVE))
            val vm = viewModel()

            vm.pause()

            val state = vm.state.value
            check(state is GoalDetailUiState.Content)
            assertEquals(LifecycleStatus.PAUSED, state.goal.status)
        }

    @Test
    fun `adding a milestone with valid fields appends it to the Milestones list`() =
        runTest {
            goalRepository.seed(goal())
            val vm = viewModel()
            vm.onAddMilestoneClicked()
            vm.onMilestoneTitleChanged("Specification")
            vm.onMilestoneWeightChanged("1")

            vm.saveMilestone()

            val state = vm.state.value
            check(state is GoalDetailUiState.Content)
            assertEquals(1, state.milestones.size)
            assertEquals("Specification", state.milestones.single().title)
            assertFalse(state.milestoneDialogVisible)
        }

    @Test
    fun `adding a milestone with a blank title shows an inline error`() =
        runTest {
            goalRepository.seed(goal())
            val vm = viewModel()
            vm.onAddMilestoneClicked()
            vm.onMilestoneWeightChanged("1")

            vm.saveMilestone()

            val state = vm.state.value
            check(state is GoalDetailUiState.Content)
            assertTrue(state.milestoneTitleError)
            assertEquals(0, state.milestones.size)
        }

    @Test
    fun `toggling a binary milestone flips its completed flag`() =
        runTest {
            goalRepository.seed(goal())
            val milestone = milestone()
            milestoneRepository.seed(milestone)
            val vm = viewModel()

            vm.toggleMilestone(milestone)

            val state = vm.state.value
            check(state is GoalDetailUiState.Content)
            assertTrue(state.milestones.single().completed)
        }

    @Test
    fun `a Goal's attached Project is surfaced in state`() =
        runTest {
            projectRepository.seed(
                Project(
                    id = ProjectId("project-1"),
                    userId = OWNER,
                    goalId = null,
                    lifeAreaId = null,
                    title = "Launch Stepwise",
                    archived = false,
                    sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
                ),
            )
            goalRepository.seed(goal(projectId = ProjectId("project-1")))

            val state = viewModel().state.value

            check(state is GoalDetailUiState.Content)
            assertEquals("Launch Stepwise", state.project?.title)
        }

    @Test
    fun `a Goal with no attached Project surfaces a null project`() =
        runTest {
            goalRepository.seed(goal())

            val state = viewModel().state.value

            check(state is GoalDetailUiState.Content)
            assertEquals(null, state.project)
        }

    @Test
    fun `a Goal's progress is surfaced in state from GetGoalProgressUseCase`() =
        runTest {
            goalRepository.seed(goal())
            milestoneRepository.seed(milestone().copy(completed = true))

            val state = viewModel().state.value

            check(state is GoalDetailUiState.Content)
            assertEquals(100.0, state.progress?.percent)
        }

    @Test
    fun `a Goal with no milestones yet surfaces a null progress percent`() =
        runTest {
            goalRepository.seed(goal())

            val state = viewModel().state.value

            check(state is GoalDetailUiState.Content)
            assertEquals(null, state.progress?.percent)
        }

    @Test
    fun `confirming a milestone delete removes it from the list`() =
        runTest {
            goalRepository.seed(goal())
            val milestone = milestone()
            milestoneRepository.seed(milestone)
            val vm = viewModel()

            vm.onDeleteMilestoneClicked(milestone.id)
            vm.onDeleteMilestoneConfirmed()

            val state = vm.state.value
            check(state is GoalDetailUiState.Content)
            assertEquals(0, state.milestones.size)
            assertEquals(null, state.milestonePendingDeleteId)
        }

    @Test
    fun `dismissing a pending delete leaves the milestone untouched`() =
        runTest {
            goalRepository.seed(goal())
            val milestone = milestone()
            milestoneRepository.seed(milestone)
            val vm = viewModel()

            vm.onDeleteMilestoneClicked(milestone.id)
            vm.onDeleteMilestoneDismissed()

            val state = vm.state.value
            check(state is GoalDetailUiState.Content)
            assertEquals(1, state.milestones.size)
            assertEquals(null, state.milestonePendingDeleteId)
        }
}

private fun milestone(id: String = "m1"): Milestone =
    Milestone(
        id = MilestoneId(id),
        goalId = GOAL_ID,
        title = "Specification",
        sortOrder = 0,
        weight = 1.0,
        isBinary = true,
        completed = false,
        progressPercent = null,
        sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
    )
