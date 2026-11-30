package com.stepwise.feature.goals

import com.stepwise.core.model.Project
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeAuthRepository
import com.stepwise.domain.fake.FakeProjectRepository
import com.stepwise.domain.usecase.GetProjectsUseCase
import kotlinx.coroutines.Dispatchers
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

private val NOW = LocalDateTime(2026, 11, 15, 12, 0).toInstant(TimeZone.UTC)
private val OWNER = UserId("owner-1")

private fun project(
    id: String,
    title: String,
    archived: Boolean,
    deleted: Boolean = false,
): Project =
    Project(
        id = ProjectId(id),
        userId = OWNER,
        goalId = null,
        lifeAreaId = null,
        title = title,
        archived = archived,
        sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = if (deleted) NOW else null),
    )

class ProjectListViewModelTest {
    private val projectRepository = FakeProjectRepository()
    private val authRepository = FakeAuthRepository(initialUserId = OWNER)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() = ProjectListViewModel(authRepository, GetProjectsUseCase(projectRepository))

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
}
