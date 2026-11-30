package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.FakeClock
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.GoalProgressMode
import com.stepwise.core.model.GoalType
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.Project
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.fake.FakeProjectRepository
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_000_000)
private val USER = UserId("user-1")
private val OTHER_USER = UserId("other-1")
private val SYNC = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null)

private fun project(
    id: String = "project-1",
    userId: UserId = USER,
    title: String = "Launch Stepwise",
    archived: Boolean = false,
): Project =
    Project(
        id = ProjectId(id),
        userId = userId,
        goalId = null,
        lifeAreaId = null,
        title = title,
        archived = archived,
        sync = SYNC,
    )

private fun goal(
    id: String,
    userId: UserId,
): Goal =
    Goal(
        id = GoalId(id),
        userId = userId,
        lifeAreaId = null,
        projectId = null,
        title = id,
        type = GoalType.CUMULATIVE,
        progressMode = GoalProgressMode.MANUAL,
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

private fun lifeArea(
    id: String,
    userId: UserId,
): LifeArea =
    LifeArea(
        id = LifeAreaId(id),
        userId = userId,
        name = id,
        icon = null,
        category = null,
        sortOrder = 0,
        archived = false,
        sync = SYNC,
    )

class EditProjectUseCaseTest {
    private val projectRepository = FakeProjectRepository()
    private val goalRepository = FakeGoalRepository()
    private val lifeAreaRepository = FakeLifeAreaRepository()
    private val useCase = EditProjectUseCase(projectRepository, goalRepository, lifeAreaRepository, FakeClock(NOW))

    @Test
    fun `editing the title leaves archived unchanged`() =
        runTest {
            projectRepository.seed(project())

            val result =
                useCase.execute(
                    EditProjectCommand(userId = USER, projectId = ProjectId("project-1"), title = "Ship Stepwise"),
                )

            check(result is AppResult.Success)
            assertEquals("Ship Stepwise", result.value.title)
            assertEquals(false, result.value.archived)
        }

    @Test
    fun `archiving a Project never touches its title`() =
        runTest {
            projectRepository.seed(project())

            val result =
                useCase.execute(
                    EditProjectCommand(userId = USER, projectId = ProjectId("project-1"), archived = true),
                )

            check(result is AppResult.Success)
            assertEquals("Launch Stepwise", result.value.title)
            assertEquals(true, result.value.archived)
        }

    @Test
    fun `a blank title is rejected`() =
        runTest {
            projectRepository.seed(project())

            val result =
                useCase.execute(EditProjectCommand(userId = USER, projectId = ProjectId("project-1"), title = "  "))

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Validation)
        }

    @Test
    fun `editing a Project owned by a different user is rejected`() =
        runTest {
            projectRepository.seed(project(userId = OTHER_USER))

            val result =
                useCase.execute(
                    EditProjectCommand(userId = USER, projectId = ProjectId("project-1"), title = "Hijacked"),
                )

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Auth)
        }

    @Test
    fun `editing a Project that does not exist is rejected`() =
        runTest {
            val result = useCase.execute(EditProjectCommand(userId = USER, projectId = ProjectId("missing")))

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Validation)
        }

    @Test
    fun `re-pointing goalId to another user's Goal is rejected`() =
        runTest {
            projectRepository.seed(project())
            goalRepository.seed(goal("goal-1", userId = OTHER_USER))

            val result =
                useCase.execute(
                    EditProjectCommand(userId = USER, projectId = ProjectId("project-1"), goalId = GoalId("goal-1")),
                )

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Auth)
        }

    @Test
    fun `re-pointing lifeAreaId to another user's Life Area is rejected`() =
        runTest {
            projectRepository.seed(project())
            lifeAreaRepository.seed(lifeArea("area-1", userId = OTHER_USER))

            val result =
                useCase.execute(
                    EditProjectCommand(
                        userId = USER,
                        projectId = ProjectId("project-1"),
                        lifeAreaId = LifeAreaId("area-1"),
                    ),
                )

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Auth)
        }

    @Test
    fun `editing an already-deleted Project is rejected`() =
        runTest {
            projectRepository.seed(project().copy(sync = SYNC.copy(deletedAt = NOW)))

            val result =
                useCase.execute(EditProjectCommand(userId = USER, projectId = ProjectId("project-1"), title = "X"))

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Domain)
        }
}
