package com.stepwise.feature.goals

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
import com.stepwise.core.model.RecurrenceRule
import com.stepwise.core.model.RecurrenceRuleId
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionIdentity
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeAuthRepository
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeProjectRepository
import com.stepwise.domain.fake.FakeRecurrenceRuleRepository
import com.stepwise.domain.fake.FakeSessionRepository
import com.stepwise.domain.fake.FakeTaskRepository
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetProjectsUseCase
import com.stepwise.domain.usecase.GetTaskInboxUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

private val NOW = LocalDateTime(2026, 11, 15, 12, 0).toInstant(TimeZone.UTC)
private val OWNER = UserId("owner-1")
private val SYNC = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null)

private fun project(
    id: String,
    title: String,
    archived: Boolean,
    deleted: Boolean = false,
    goalId: GoalId? = null,
): Project =
    Project(
        id = ProjectId(id),
        userId = OWNER,
        goalId = goalId,
        lifeAreaId = null,
        title = title,
        archived = archived,
        sync = SYNC.copy(deletedAt = if (deleted) NOW else null),
    )

private fun goal(
    id: String,
    title: String,
): Goal =
    Goal(
        id = GoalId(id),
        userId = OWNER,
        lifeAreaId = null,
        projectId = null,
        title = title,
        type = GoalType.FREQUENCY,
        progressMode = GoalProgressMode.TASKS,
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

private fun task(
    id: String,
    projectId: ProjectId,
    date: LocalDate? = null,
): Task =
    Task(
        id = TaskId(id),
        userId = OWNER,
        goalId = null,
        projectId = projectId,
        lifeAreaId = null,
        title = id,
        date = date,
        time = null,
        deadline = null,
        durationMinutes = null,
        priority = null,
        reminderId = null,
        metricId = null,
        plannedResult = null,
        goalImpactScore = null,
        archived = false,
        steps = emptyList(),
        stepChecksByDate = emptyMap(),
        checklistCompletedOn = null,
        createdAt = NOW,
        sync = SYNC,
    )

class ProjectListViewModelTest {
    private val projectRepository = FakeProjectRepository()
    private val goalRepository = FakeGoalRepository()
    private val taskRepository = FakeTaskRepository()
    private val sessionRepository = FakeSessionRepository()
    private val ruleRepository = FakeRecurrenceRuleRepository()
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
        ProjectListViewModel(
            authRepository,
            GetProjectsUseCase(projectRepository),
            GetGoalsUseCase(goalRepository),
            GetTaskInboxUseCase(taskRepository, sessionRepository),
            ruleRepository,
        )

    @Test
    fun `Projects are grouped into active and archived, sorted by title`() =
        runTest {
            projectRepository.seed(project("second", title = "Launch", archived = false))
            projectRepository.seed(project("first", title = "Design", archived = false))
            projectRepository.seed(project("old", title = "Old", archived = true))

            val state = viewModel().state.value

            check(state is ProjectListUiState.Content)
            assertEquals(listOf("first", "second"), state.active.map { it.id.value })
            assertEquals(listOf("old"), state.archived.map { it.id.value })
        }

    @Test
    fun `a tombstoned Project is excluded from both sections`() =
        runTest {
            projectRepository.seed(project("kept", title = "Launch", archived = false))
            projectRepository.seed(project("removed", title = "Gone", archived = false, deleted = true))

            val state = viewModel().state.value

            check(state is ProjectListUiState.Content)
            assertEquals(listOf("kept"), state.active.map { it.id.value })
            assertEquals(emptyList<String>(), state.archived.map { it.id.value })
        }

    @Test
    fun `a signed-out user sees SignedOut`() =
        runTest {
            authRepository.setUserId(null)

            val state = viewModel().state.value

            assertEquals(ProjectListUiState.SignedOut, state)
        }

    @Test
    fun `a Project's linked Goal title and task done-total counts are surfaced`() =
        runTest {
            val goalId = GoalId("launch-goal")
            val day = LocalDate(2026, 1, 1)
            goalRepository.seed(goal(goalId.value, "Запуск Stepwise"))
            projectRepository.seed(project("payments", title = "Платежи", archived = false, goalId = goalId))
            taskRepository.seed(task("done-1", ProjectId("payments"), date = day))
            taskRepository.seed(task("todo-1", ProjectId("payments")))
            sessionRepository.upsertSessionWithMetricValues(
                Session(
                    id = SessionIdentity.deterministicId(ExecutableKind.TASK, "done-1", day),
                    userId = OWNER,
                    sourceType = ExecutableKind.TASK,
                    sourceId = "done-1",
                    date = day,
                    status = ExecutionStatus.DONE,
                    clientEventId = "done-1-completed",
                    notes = null,
                    sync = SYNC,
                ),
                emptyList(),
            )

            val state = viewModel().state.value

            check(state is ProjectListUiState.Content)
            assertEquals("Запуск Stepwise", state.goalTitles[goalId])
            val counts = state.counts[ProjectId("payments")]
            assertEquals(1, counts?.done)
            assertEquals(2, counts?.oneOff)
            assertEquals(0, counts?.repeating)
        }

    @Test
    fun `a recurring Task counts as repeating, not one-off`() =
        runTest {
            projectRepository.seed(project("home", title = "Home", archived = false))
            taskRepository.seed(task("recurring-1", ProjectId("home")))
            ruleRepository.seed(
                RecurrenceRule(
                    id = RecurrenceRuleId("rule-1"),
                    userId = OWNER,
                    ownerType = ExecutableKind.TASK,
                    ownerId = "recurring-1",
                    pattern = RecurrencePattern.Weekly(setOf(DayOfWeek.MONDAY)),
                    time = null,
                    startsOn = LocalDate(2026, 1, 1),
                    endsOn = null,
                    sync = SYNC,
                ),
            )

            val state = viewModel().state.value

            check(state is ProjectListUiState.Content)
            val counts = state.counts[ProjectId("home")]
            assertEquals(0, counts?.oneOff)
            assertEquals(1, counts?.repeating)
        }
}
