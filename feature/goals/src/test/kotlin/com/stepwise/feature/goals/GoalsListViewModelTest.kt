package com.stepwise.feature.goals

import com.stepwise.core.calculation.PaceForecastResult
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.FakeClock
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.GoalProgressMode
import com.stepwise.core.model.GoalType
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.Milestone
import com.stepwise.core.model.MilestoneId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeAuthRepository
import com.stepwise.domain.fake.FakeGoalActivityLinkRepository
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.fake.FakeMetricRepository
import com.stepwise.domain.fake.FakeMilestoneRepository
import com.stepwise.domain.fake.FakeSessionRepository
import com.stepwise.domain.fake.FakeTaskRepository
import com.stepwise.domain.usecase.EditLifeAreaCommand
import com.stepwise.domain.usecase.EditLifeAreaUseCase
import com.stepwise.domain.usecase.GetGoalProgressUseCase
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetLifeAreasUseCase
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
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

private val NOW = LocalDateTime(2026, 11, 15, 12, 0).toInstant(TimeZone.UTC)
private val OWNER = UserId("owner-1")

private fun goal(
    id: String,
    title: String,
    status: LifecycleStatus,
): Goal =
    Goal(
        id = GoalId(id),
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
        status = status,
        createdAt = NOW,
        sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
    )

class GoalsListViewModelTest {
    private val goalRepository = FakeGoalRepository()
    private val authRepository = FakeAuthRepository(initialUserId = OWNER)
    private val getGoalsUseCase = GetGoalsUseCase(goalRepository)
    private val lifeAreaRepository = FakeLifeAreaRepository()
    private val milestoneRepository = FakeMilestoneRepository()
    private val goalActivityLinkRepository = FakeGoalActivityLinkRepository()
    private val sessionRepository = FakeSessionRepository()
    private val taskRepository = FakeTaskRepository()
    private val metricRepository = FakeMetricRepository()
    private val getGoalProgressUseCase =
        GetGoalProgressUseCase(
            goalRepository,
            milestoneRepository,
            goalActivityLinkRepository,
            sessionRepository,
            taskRepository,
            metricRepository,
        )
    private val clock = FakeClock(NOW)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() =
        GoalsListViewModel(
            authRepository,
            getGoalsUseCase,
            GetLifeAreasUseCase(lifeAreaRepository),
            getGoalProgressUseCase,
            clock,
        )

    @Test
    fun `a target past its deadline is marked due even without a percent`() =
        runTest {
            val target =
                goal("target", "Walk", LifecycleStatus.ACTIVE).copy(
                    type = GoalType.QUANTITY,
                    progressMode = GoalProgressMode.TARGET_VALUE,
                    targetValue = 12.0,
                    deadline = LocalDate(2026, 11, 12),
                )
            goalRepository.seed(target)
            val state = viewModel().state.first { it is GoalsListUiState.Content } as GoalsListUiState.Content
            assertEquals(PaceForecastResult.DeadlinePassed(12.0, null), state.forecasts[target.id])
            assertTrue(target.id !in state.progressByGoalId)
        }

    @Test
    fun `goals are grouped into active, completed, and archived, with paused folded into active`() =
        runTest {
            goalRepository.seed(goal("g1", "Active goal", LifecycleStatus.ACTIVE))
            goalRepository.seed(goal("g2", "Paused goal", LifecycleStatus.PAUSED))
            goalRepository.seed(goal("g3", "Done goal", LifecycleStatus.COMPLETED))
            goalRepository.seed(goal("g4", "Old goal", LifecycleStatus.ARCHIVED))

            val state = viewModel().state.first { it != GoalsListUiState.Loading }

            check(state is GoalsListUiState.Content)
            assertEquals(2, state.active.size)
            assertEquals(1, state.completed.size)
            assertEquals(1, state.archived.size)
        }

    @Test
    fun `goals within a group are sorted by title`() =
        runTest {
            goalRepository.seed(goal("g1", "Zebra", LifecycleStatus.ACTIVE))
            goalRepository.seed(goal("g2", "Apple", LifecycleStatus.ACTIVE))

            val state = viewModel().state.first { it != GoalsListUiState.Loading }

            check(state is GoalsListUiState.Content)
            assertEquals(listOf("Apple", "Zebra"), state.active.map { it.title })
        }

    @Test
    fun `a Goal's progress is surfaced via GetGoalProgressUseCase, keyed by GoalId`() =
        runTest {
            goalRepository.seed(goal("g1", "Active goal", LifecycleStatus.ACTIVE))
            milestoneRepository.seed(
                Milestone(
                    id = MilestoneId("m1"),
                    goalId = GoalId("g1"),
                    title = "Specification",
                    sortOrder = 0,
                    weight = 1.0,
                    isBinary = true,
                    completed = true,
                    progressPercent = null,
                    sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
                ),
            )

            val state = viewModel().state.first { it != GoalsListUiState.Loading }

            check(state is GoalsListUiState.Content)
            assertEquals(100.0, state.progressByGoalId[GoalId("g1")])
        }

    @Test
    fun `a Goal with no progress data is simply absent from the progress map`() =
        runTest {
            goalRepository.seed(goal("g1", "Active goal", LifecycleStatus.ACTIVE))

            val state = viewModel().state.first { it != GoalsListUiState.Loading }

            check(state is GoalsListUiState.Content)
            assertEquals(null, state.progressByGoalId[GoalId("g1")])
        }

    @Test
    fun `a signed-out user sees SignedOut, not Content or an error`() =
        runTest {
            authRepository.setUserId(null)

            val state = viewModel().state.first { it != GoalsListUiState.Loading }

            assertEquals(GoalsListUiState.SignedOut, state)
        }

    @Test
    fun `archiving a Goal's Life Area never removes the Goal from this list (DEV-021)`() =
        runTest {
            lifeAreaRepository.seed(
                LifeArea(
                    id = LifeAreaId("area-1"),
                    userId = OWNER,
                    name = "Health",
                    icon = null,
                    category = null,
                    sortOrder = 0,
                    archived = false,
                    sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
                ),
            )
            val marathonGoal =
                goal("g1", "Run a marathon", LifecycleStatus.ACTIVE).copy(lifeAreaId = LifeAreaId("area-1"))
            goalRepository.seed(marathonGoal)
            val stateFlow = viewModel().state
            val initial = stateFlow.first { it != GoalsListUiState.Loading }
            check(initial is GoalsListUiState.Content)
            assertEquals(listOf("Health"), initial.lifeAreas.map { it.name })

            val archiveResult =
                EditLifeAreaUseCase(lifeAreaRepository, FakeClock(NOW)).execute(
                    EditLifeAreaCommand(userId = OWNER, lifeAreaId = LifeAreaId("area-1"), archived = true),
                )
            check(archiveResult is AppResult.Success)

            val state = stateFlow.first { it != initial }

            check(state is GoalsListUiState.Content)
            assertEquals(listOf("Run a marathon"), state.active.map { it.title })
            assertTrue(state.lifeAreas.isEmpty())
        }
}
