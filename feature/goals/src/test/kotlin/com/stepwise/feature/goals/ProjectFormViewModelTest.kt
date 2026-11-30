package com.stepwise.feature.goals

import androidx.lifecycle.SavedStateHandle
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.model.Project
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeAuthRepository
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.fake.FakeProjectRepository
import com.stepwise.domain.usecase.CreateProjectUseCase
import com.stepwise.domain.usecase.EditProjectUseCase
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetLifeAreasUseCase
import com.stepwise.domain.usecase.GetProjectByIdUseCase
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
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

private val NOW = LocalDateTime(2026, 11, 15, 12, 0).toInstant(TimeZone.UTC)
private val OWNER = UserId("owner-1")

private fun existingProject(): Project =
    Project(
        id = ProjectId("project-1"),
        userId = OWNER,
        goalId = null,
        lifeAreaId = null,
        title = "Launch Stepwise",
        archived = false,
        sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
    )

class ProjectFormViewModelTest {
    private val projectRepository = FakeProjectRepository()
    private val goalRepository = FakeGoalRepository()
    private val lifeAreaRepository = FakeLifeAreaRepository()
    private val authRepository = FakeAuthRepository(initialUserId = OWNER)
    private val idGenerator = FakeIdGenerator()
    private val clock = FakeClock(NOW)
    private val createProjectUseCase =
        CreateProjectUseCase(projectRepository, goalRepository, lifeAreaRepository, idGenerator, clock)
    private val editProjectUseCase = EditProjectUseCase(projectRepository, goalRepository, lifeAreaRepository, clock)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(savedStateHandle: SavedStateHandle = SavedStateHandle()) =
        ProjectFormViewModel(
            savedStateHandle,
            authRepository,
            GetGoalsUseCase(goalRepository),
            GetLifeAreasUseCase(lifeAreaRepository),
            GetProjectByIdUseCase(projectRepository),
            createProjectUseCase,
            editProjectUseCase,
        )

    @Test
    fun `saving with a blank title shows an inline error and does not persist`() =
        runTest {
            val vm = viewModel()

            vm.save()

            assertTrue(vm.state.value.titleError)
            assertTrue(projectRepository.observeAll(OWNER).first().isEmpty())
        }

    @Test
    fun `saving with a title creates a new Project`() =
        runTest {
            val vm = viewModel()
            vm.onTitleChanged("Launch Stepwise")

            vm.save()

            assertTrue(vm.state.value.saved)
            val created = projectRepository.get(ProjectId("id-1"))
            check(created != null)
            assertEquals("Launch Stepwise", created.title)
            assertEquals(false, created.archived)
        }

    @Test
    fun `edit mode pre-fills fields from the existing Project`() =
        runTest {
            projectRepository.seed(existingProject())
            val savedStateHandle = SavedStateHandle(mapOf("projectId" to "project-1"))

            val state = viewModel(savedStateHandle).state.value

            assertEquals("Launch Stepwise", state.title)
        }

    @Test
    fun `toggling archived in edit mode persists the change`() =
        runTest {
            projectRepository.seed(existingProject())
            val savedStateHandle = SavedStateHandle(mapOf("projectId" to "project-1"))
            val vm = viewModel(savedStateHandle)

            vm.onArchivedChanged(true)
            vm.save()

            val updated = projectRepository.get(ProjectId("project-1"))
            check(updated != null)
            assertEquals(true, updated.archived)
            assertEquals("Launch Stepwise", updated.title)
        }

    @Test
    fun `editing a Project belonging to another user does not populate the form`() =
        runTest {
            projectRepository.seed(existingProject().copy(userId = UserId("someone-else")))
            val savedStateHandle = SavedStateHandle(mapOf("projectId" to "project-1"))

            val state = viewModel(savedStateHandle).state.value

            assertEquals("", state.title)
            assertTrue(state.hasError)
        }
}
