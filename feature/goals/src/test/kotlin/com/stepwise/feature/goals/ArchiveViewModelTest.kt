package com.stepwise.feature.goals

import com.stepwise.core.common.DomainEventBusImpl
import com.stepwise.core.model.Activity
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.Project
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeActivityRepository
import com.stepwise.domain.fake.FakeAuthRepository
import com.stepwise.domain.fake.FakeCompositionRepository
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeHabitRepository
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.fake.FakeProjectRepository
import com.stepwise.domain.fake.FakeTaskRepository
import com.stepwise.domain.usecase.GetActivitiesUseCase
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetHabitsUseCase
import com.stepwise.domain.usecase.GetLifeAreasUseCase
import com.stepwise.domain.usecase.GetProjectsUseCase
import com.stepwise.domain.usecase.GetTasksUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

class ArchiveViewModelTest {
    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `archive separates same id across types and refreshes on restore and sign out`() =
        runTest {
            val user = UserId("me")
            val auth = FakeAuthRepository(initialUserId = user)
            val projects = FakeProjectRepository()
            val activities = FakeActivityRepository()
            val now = LocalDateTime(2026, 12, 16, 12, 0).toInstant(TimeZone.UTC)
            val sync = SyncMetadata(updatedAt = now, version = 1, deletedAt = null)
            val project = Project(ProjectId("one"), user, null, null, "List", true, sync)
            projects.seed(project)
            projects.seed(project.copy(id = ProjectId("live"), archived = false))
            projects.seed(project.copy(id = ProjectId("other"), userId = UserId("other")))
            activities.seed(Activity(ActivityId("one"), user, null, "Walk", null, true, sync))
            val state =
                ArchiveViewModel(
                    auth,
                    GetGoalsUseCase(FakeGoalRepository()),
                    GetTasksUseCase(FakeTaskRepository()),
                    GetActivitiesUseCase(activities),
                    GetHabitsUseCase(FakeHabitRepository()),
                    GetProjectsUseCase(projects),
                    GetLifeAreasUseCase(FakeLifeAreaRepository()),
                    FakeCompositionRepository(),
                    DomainEventBusImpl(),
                ).state
            val walk = ArchiveEntry(ArchiveKind.ACTIVITY, "one", "Walk")
            val list = ArchiveEntry(ArchiveKind.PROJECT, "one", "List")
            val original = ArchiveState.Content(listOf(walk, list))
            assertEquals(original, state.first { it !is ArchiveState.Loading })
            projects.seed(project.copy(archived = false))
            assertEquals(ArchiveState.Content(listOf(walk)), state.first { it != original })
            auth.setUserId(null)
            assertEquals(ArchiveState.Error, state.first { it !is ArchiveState.Content })
        }
}
