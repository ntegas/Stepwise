package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.GoalProgressMode
import com.stepwise.core.model.GoalType
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.fake.FakeProjectRepository
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_000_000)
private val USER = UserId("user-1")
private val OTHER_USER = UserId("other-1")
private val SYNC = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null)

private fun lifeArea(
    id: String,
    userId: UserId = USER,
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

private fun goal(
    id: String,
    userId: UserId = USER,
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

class CreateProjectUseCaseTest {
    private val projectRepository = FakeProjectRepository()
    private val goalRepository = FakeGoalRepository()
    private val lifeAreaRepository = FakeLifeAreaRepository()
    private val useCase =
        CreateProjectUseCase(projectRepository, goalRepository, lifeAreaRepository, FakeIdGenerator(), FakeClock(NOW))

    @Test
    fun `creating a Project with no attachments succeeds, not archived`() =
        runTest {
            val result = useCase.execute(CreateProjectCommand(userId = USER, title = "Launch Stepwise"))

            check(result is AppResult.Success)
            assertEquals("Launch Stepwise", result.value.title)
            assertFalse(result.value.archived)
            assertEquals(null, result.value.goalId)
            assertEquals(null, result.value.lifeAreaId)
        }

    @Test
    fun `creating a Project attached to the caller's own Goal and Life Area succeeds`() =
        runTest {
            goalRepository.seed(goal("goal-1"))
            lifeAreaRepository.seed(lifeArea("area-1"))

            val result =
                useCase.execute(
                    CreateProjectCommand(
                        userId = USER,
                        title = "Launch Stepwise",
                        goalId = GoalId("goal-1"),
                        lifeAreaId = LifeAreaId("area-1"),
                    ),
                )

            check(result is AppResult.Success)
            assertEquals(GoalId("goal-1"), result.value.goalId)
            assertEquals(LifeAreaId("area-1"), result.value.lifeAreaId)
        }

    @Test
    fun `a blank title is rejected`() =
        runTest {
            val result = useCase.execute(CreateProjectCommand(userId = USER, title = "   "))

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Validation)
        }

    @Test
    fun `attaching to another user's Goal is rejected`() =
        runTest {
            goalRepository.seed(goal("goal-1", userId = OTHER_USER))

            val result =
                useCase.execute(CreateProjectCommand(userId = USER, title = "X", goalId = GoalId("goal-1")))

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Auth)
        }

    @Test
    fun `attaching to another user's Life Area is rejected`() =
        runTest {
            lifeAreaRepository.seed(lifeArea("area-1", userId = OTHER_USER))

            val result =
                useCase.execute(CreateProjectCommand(userId = USER, title = "X", lifeAreaId = LifeAreaId("area-1")))

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Auth)
        }
}
