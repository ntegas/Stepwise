package com.stepwise.feature.goals

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEventBusImpl
import com.stepwise.core.common.FakeClock
import com.stepwise.core.model.Activity
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.Composition
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.CompositionRevision
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.GoalProgressMode
import com.stepwise.core.model.GoalType
import com.stepwise.core.model.Habit
import com.stepwise.core.model.HabitId
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.Metric
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.Project
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.Task
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.DirectCompositionBatchTransaction
import com.stepwise.domain.fake.FakeActivityRepository
import com.stepwise.domain.fake.FakeAuthRepository
import com.stepwise.domain.fake.FakeCompositionRepository
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeHabitRepository
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.fake.FakeMetricRepository
import com.stepwise.domain.fake.FakeProjectRepository
import com.stepwise.domain.fake.FakeRecurrenceOccurrenceRepository
import com.stepwise.domain.fake.FakeRecurrenceRuleRepository
import com.stepwise.domain.fake.FakeSessionRepository
import com.stepwise.domain.fake.FakeTaskRepository
import com.stepwise.domain.repository.GoalRepository
import com.stepwise.domain.usecase.EditActivityUseCase
import com.stepwise.domain.usecase.EditHabitUseCase
import com.stepwise.domain.usecase.EditLifeAreaUseCase
import com.stepwise.domain.usecase.EditProjectUseCase
import com.stepwise.domain.usecase.EditTaskUseCase
import com.stepwise.domain.usecase.GetActivitiesUseCase
import com.stepwise.domain.usecase.GetCompositionDayUseCase
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetHabitsUseCase
import com.stepwise.domain.usecase.GetLifeAreasUseCase
import com.stepwise.domain.usecase.GetProjectsUseCase
import com.stepwise.domain.usecase.GetTasksUseCase
import com.stepwise.domain.usecase.ManageRoutineScheduleUseCase
import com.stepwise.domain.usecase.ResolveOccurrencesUseCase
import com.stepwise.domain.usecase.ShiftRoutineScheduleUseCase
import com.stepwise.domain.usecase.UpdateGoalStatusUseCase
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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

private val NOW = LocalDateTime(2026, 12, 16, 12, 0).toInstant(TimeZone.UTC)

private fun sync() = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null)

class ArchiveViewModelTest {
    private val goals = FakeGoalRepository()
    private val tasks = FakeTaskRepository()
    private val projects = FakeProjectRepository()
    private val activities = FakeActivityRepository()
    private val habits = FakeHabitRepository()
    private val areas = FakeLifeAreaRepository()
    private val metrics = FakeMetricRepository()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun buildViewModel(
        auth: FakeAuthRepository,
        compositions: FakeCompositionRepository = FakeCompositionRepository(),
        updateGoalStatus: UpdateGoalStatusUseCase = UpdateGoalStatusUseCase(goals, FakeClock(NOW)),
    ): ArchiveViewModel {
        val events = DomainEventBusImpl()
        val occurrences =
            ResolveOccurrencesUseCase(FakeRecurrenceRuleRepository(), FakeRecurrenceOccurrenceRepository())
        val shift = ShiftRoutineScheduleUseCase(compositions, DirectCompositionBatchTransaction, FakeClock(NOW), events)
        return ArchiveViewModel(
            auth,
            GetGoalsUseCase(goals),
            GetTasksUseCase(tasks),
            GetActivitiesUseCase(activities),
            GetHabitsUseCase(habits),
            GetProjectsUseCase(projects),
            GetLifeAreasUseCase(areas),
            compositions,
            events,
            updateGoalStatus,
            EditTaskUseCase(
                tasks,
                goals,
                projects,
                areas,
                FakeClock(NOW),
                DirectCompositionBatchTransaction,
                FakeRecurrenceRuleRepository(),
            ),
            EditActivityUseCase(activities, areas, FakeClock(NOW)),
            EditHabitUseCase(habits, activities, metrics, FakeClock(NOW)),
            EditProjectUseCase(projects, goals, areas, FakeClock(NOW)),
            EditLifeAreaUseCase(areas, FakeClock(NOW)),
            ManageRoutineScheduleUseCase(
                compositions,
                GetCompositionDayUseCase(compositions, occurrences),
                FakeSessionRepository(),
                DirectCompositionBatchTransaction,
                FakeClock(NOW),
                events,
                shift,
            ),
        )
    }

    @Test
    fun `archive separates same id across types and refreshes on restore and sign out`() =
        runTest {
            val user = UserId("me")
            val auth = FakeAuthRepository(initialUserId = user)
            val project = Project(ProjectId("one"), user, null, null, "List", true, sync())
            projects.seed(project)
            projects.seed(project.copy(id = ProjectId("live"), archived = false))
            projects.seed(project.copy(id = ProjectId("other"), userId = UserId("other")))
            activities.seed(Activity(ActivityId("one"), user, null, "Walk", null, true, sync()))
            val state = buildViewModel(auth).state
            val walk = ArchiveEntry(ArchiveKind.ACTIVITY, "one", "Walk")
            val list = ArchiveEntry(ArchiveKind.PROJECT, "one", "List")
            val original = ArchiveState.Content(listOf(walk, list))
            assertEquals(original, state.first { it !is ArchiveState.Loading })
            projects.seed(project.copy(archived = false))
            assertEquals(ArchiveState.Content(listOf(walk)), state.first { it != original })
            auth.setUserId(null)
            assertEquals(ArchiveState.Error, state.first { it !is ArchiveState.Content })
        }

    @Test
    fun `restore reuses GoalDetailViewModel's own reopen use case and the row disappears`() =
        runTest {
            val user = UserId("me")
            val auth = FakeAuthRepository(initialUserId = user)
            val goal =
                Goal(
                    id = GoalId("g1"),
                    userId = user,
                    lifeAreaId = null,
                    projectId = null,
                    title = "Run a marathon",
                    type = GoalType.CUMULATIVE,
                    progressMode = GoalProgressMode.MILESTONES,
                    targetValue = null,
                    unit = null,
                    deadline = null,
                    priority = null,
                    category = null,
                    description = null,
                    status = LifecycleStatus.ARCHIVED,
                    createdAt = NOW,
                    sync = sync(),
                )
            goals.seed(goal)
            val viewModel = buildViewModel(auth)
            val original = ArchiveState.Content(listOf(ArchiveEntry(ArchiveKind.GOAL, "g1", "Run a marathon")))
            assertEquals(original, viewModel.state.first { it !is ArchiveState.Loading })

            var succeeded = false
            val collectorScope = CoroutineScope(Dispatchers.Unconfined)
            collectorScope.launch { viewModel.restoreSucceeded.collect { succeeded = true } }
            viewModel.restore(ArchiveKind.GOAL, "g1")

            assertEquals(ArchiveState.Content(emptyList()), viewModel.state.first { it != original })
            assertTrue(succeeded)
            collectorScope.cancel()
            assertEquals(
                LifecycleStatus.ACTIVE,
                goals
                    .observeAll(user)
                    .first()
                    .first { it.id == goal.id }
                    .status,
            )
        }

    @Test
    fun `restore reuses EditTaskUseCase and the Task becomes unarchived`() =
        runTest {
            val user = UserId("me")
            val auth = FakeAuthRepository(initialUserId = user)
            val task =
                Task(
                    id = TaskId("t1"),
                    userId = user,
                    goalId = null,
                    projectId = null,
                    lifeAreaId = null,
                    title = "Buy paint",
                    date = null,
                    time = null,
                    deadline = null,
                    durationMinutes = null,
                    priority = null,
                    reminderId = null,
                    metricId = null,
                    plannedResult = null,
                    goalImpactScore = null,
                    archived = true,
                    createdAt = NOW,
                    sync = sync(),
                )
            tasks.seed(task)
            val viewModel = buildViewModel(auth)
            val original = ArchiveState.Content(listOf(ArchiveEntry(ArchiveKind.TASK, "t1", "Buy paint")))
            assertEquals(original, viewModel.state.first { it !is ArchiveState.Loading })

            viewModel.restore(ArchiveKind.TASK, "t1")

            assertEquals(ArchiveState.Content(emptyList()), viewModel.state.first { it != original })
            assertEquals(
                false,
                tasks
                    .observeAll(user)
                    .first()
                    .first { it.id == task.id }
                    .archived,
            )
        }

    @Test
    fun `restore reuses ActivityDetailViewModel's own toggleArchived use case`() =
        runTest {
            val user = UserId("me")
            val auth = FakeAuthRepository(initialUserId = user)
            val activity = Activity(ActivityId("a1"), user, null, "Walk", null, true, sync())
            activities.seed(activity)
            val viewModel = buildViewModel(auth)
            val original = ArchiveState.Content(listOf(ArchiveEntry(ArchiveKind.ACTIVITY, "a1", "Walk")))
            assertEquals(original, viewModel.state.first { it !is ArchiveState.Loading })

            viewModel.restore(ArchiveKind.ACTIVITY, "a1")

            assertEquals(ArchiveState.Content(emptyList()), viewModel.state.first { it != original })
            assertEquals(
                false,
                activities
                    .observeAll(user)
                    .first()
                    .first { it.id == activity.id }
                    .archived,
            )
        }

    @Test
    fun `restore reuses HabitDetailViewModel's own toggleArchived use case`() =
        runTest {
            val user = UserId("me")
            val auth = FakeAuthRepository(initialUserId = user)
            metrics.seed(Metric(id = MetricId("metric-1"), key = "count", canonicalUnit = "count"))
            val habit =
                Habit(
                    id = HabitId("h1"),
                    userId = user,
                    activityId = null,
                    title = "Run 3x/week",
                    targetValue = 3.0,
                    metricId = MetricId("metric-1"),
                    reminderId = null,
                    archived = true,
                    sync = sync(),
                )
            habits.seed(habit)
            val viewModel = buildViewModel(auth)
            val original = ArchiveState.Content(listOf(ArchiveEntry(ArchiveKind.HABIT, "h1", "Run 3x/week")))
            assertEquals(original, viewModel.state.first { it !is ArchiveState.Loading })

            viewModel.restore(ArchiveKind.HABIT, "h1")

            assertEquals(ArchiveState.Content(emptyList()), viewModel.state.first { it != original })
            assertEquals(
                false,
                habits
                    .observeAll(user)
                    .first()
                    .first { it.id == habit.id }
                    .archived,
            )
        }

    @Test
    fun `restore reaches Project's own EditProjectUseCase, the same write its edit form already uses`() =
        runTest {
            val user = UserId("me")
            val auth = FakeAuthRepository(initialUserId = user)
            val project = Project(ProjectId("p1"), user, null, null, "Renovation", true, sync())
            projects.seed(project)
            val viewModel = buildViewModel(auth)
            val original = ArchiveState.Content(listOf(ArchiveEntry(ArchiveKind.PROJECT, "p1", "Renovation")))
            assertEquals(original, viewModel.state.first { it !is ArchiveState.Loading })

            viewModel.restore(ArchiveKind.PROJECT, "p1")

            assertEquals(ArchiveState.Content(emptyList()), viewModel.state.first { it != original })
            assertEquals(
                false,
                projects
                    .observeAll(user)
                    .first()
                    .first { it.id == project.id }
                    .archived,
            )
        }

    @Test
    fun `restore reaches LifeArea's own EditLifeAreaUseCase, the same write its edit form already uses`() =
        runTest {
            val user = UserId("me")
            val auth = FakeAuthRepository(initialUserId = user)
            val area = LifeArea(LifeAreaId("area1"), user, "Health", null, null, 0, true, sync())
            areas.seed(area)
            val viewModel = buildViewModel(auth)
            val original = ArchiveState.Content(listOf(ArchiveEntry(ArchiveKind.AREA, "area1", "Health")))
            assertEquals(original, viewModel.state.first { it !is ArchiveState.Loading })

            viewModel.restore(ArchiveKind.AREA, "area1")

            assertEquals(ArchiveState.Content(emptyList()), viewModel.state.first { it != original })
            assertEquals(
                false,
                areas
                    .observeAll(user)
                    .first()
                    .first { it.id == area.id }
                    .archived,
            )
        }

    @Test
    fun `restore reuses CompositionHistoryViewModel's own restoreRoutine use case for a Routine`() =
        runTest {
            val user = UserId("me")
            val auth = FakeAuthRepository(initialUserId = user)
            val routine =
                Composition(
                    id = "r1",
                    kind = CompositionKind.ROUTINE,
                    revisions = listOf(CompositionRevision(LocalDate(2026, 1, 1), "Morning stretch", emptyList())),
                    archived = true,
                )
            val compositions = FakeCompositionRepository(byOwner = mapOf(user to listOf(routine)))
            val viewModel = buildViewModel(auth, compositions)
            val original = ArchiveState.Content(listOf(ArchiveEntry(ArchiveKind.ROUTINE, "r1", "Morning stretch")))
            assertEquals(original, viewModel.state.first { it !is ArchiveState.Loading })

            viewModel.restore(ArchiveKind.ROUTINE, "r1")

            assertEquals(ArchiveState.Content(emptyList()), viewModel.state.first { it != original })
            assertEquals(false, compositions.getAll(user).let { (it as AppResult.Success).value.single().archived })
        }

    @Test
    fun `a repeated tap for the same key while the first restore is still in flight is ignored`() =
        runTest {
            val user = UserId("me")
            val auth = FakeAuthRepository(initialUserId = user)
            val goal =
                Goal(
                    id = GoalId("g1"),
                    userId = user,
                    lifeAreaId = null,
                    projectId = null,
                    title = "Run a marathon",
                    type = GoalType.CUMULATIVE,
                    progressMode = GoalProgressMode.MILESTONES,
                    targetValue = null,
                    unit = null,
                    deadline = null,
                    priority = null,
                    category = null,
                    description = null,
                    status = LifecycleStatus.ARCHIVED,
                    createdAt = NOW,
                    sync = sync(),
                )
            goals.seed(goal)

            // Gate the underlying write so restore() for g1 stays "in flight" until the test lets
            // it finish - the only way to actually observe the restoringKeys guard doing anything,
            // rather than just trusting it reads right from a synchronous, single-threaded trace.
            val gate = CompletableDeferred<Unit>()
            var upsertCount = 0
            val gatedGoals =
                object : GoalRepository by goals {
                    override suspend fun upsert(goal: Goal): AppResult<Unit> {
                        gate.await()
                        upsertCount++
                        return goals.upsert(goal)
                    }
                }
            val viewModel = buildViewModel(auth, updateGoalStatus = UpdateGoalStatusUseCase(gatedGoals, FakeClock(NOW)))
            viewModel.state.first { it !is ArchiveState.Loading }

            viewModel.restore(ArchiveKind.GOAL, "g1")
            assertTrue("${ArchiveKind.GOAL}:g1" in viewModel.restoringKeys.value)

            // Repeated tap while the first write is still gated: must not start a second write.
            viewModel.restore(ArchiveKind.GOAL, "g1")
            assertEquals(0, upsertCount)

            gate.complete(Unit)

            assertEquals(1, upsertCount)
            assertTrue("${ArchiveKind.GOAL}:g1" !in viewModel.restoringKeys.value)
            assertEquals(
                LifecycleStatus.ACTIVE,
                goals
                    .observeAll(user)
                    .first()
                    .first { it.id == goal.id }
                    .status,
            )
        }

    @Test
    fun `restoring a Task that no longer exists reports failure instead of silently doing nothing`() =
        runTest {
            val user = UserId("me")
            val auth = FakeAuthRepository(initialUserId = user)
            val viewModel = buildViewModel(auth)
            viewModel.state.first { it !is ArchiveState.Loading }

            var failed = false
            // Dispatchers.Unconfined (not backgroundScope's own deferred test scheduler) so this
            // collector is actually subscribed before restore()'s synchronous emit below - restore()
            // runs on viewModelScope's Dispatchers.Main, itself set to an Unconfined test dispatcher.
            val collectorScope = CoroutineScope(Dispatchers.Unconfined)
            collectorScope.launch { viewModel.restoreFailed.collect { failed = true } }
            viewModel.restore(ArchiveKind.TASK, TaskId("missing").value)
            assertTrue(failed)
            collectorScope.cancel()
        }
}
