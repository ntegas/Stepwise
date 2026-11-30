package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.FakeClock
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.GoalProgressMode
import com.stepwise.core.model.GoalType
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.Milestone
import com.stepwise.core.model.MilestoneId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeMilestoneRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_000_000)
private val OWNER = UserId("owner-1")
private val OTHER_USER = UserId("other-1")
private val GOAL_ID = GoalId("goal-1")
private val OTHER_GOAL_ID = GoalId("goal-2")
private val MILESTONE_ID = MilestoneId("milestone-1")
private val SYNC = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null)

private fun milestonesGoal(
    id: GoalId = GOAL_ID,
    userId: UserId = OWNER,
): Goal =
    Goal(
        id = id,
        userId = userId,
        lifeAreaId = null,
        projectId = null,
        title = "Launch a product",
        type = GoalType.PERCENTAGE,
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

private fun milestone(goalId: GoalId = GOAL_ID): Milestone =
    Milestone(
        id = MILESTONE_ID,
        goalId = goalId,
        title = "Design done",
        sortOrder = 0,
        weight = 50.0,
        isBinary = true,
        completed = false,
        progressPercent = null,
        sync = SYNC,
    )

class DeleteMilestoneUseCaseTest {
    private val goalRepository = FakeGoalRepository()
    private val milestoneRepository = FakeMilestoneRepository()
    private val useCase = DeleteMilestoneUseCase(goalRepository, milestoneRepository, FakeClock(NOW))

    @Test
    fun `deleting a Milestone tombstones it and removes it from its Goal's list`() =
        runTest {
            goalRepository.seed(milestonesGoal())
            milestoneRepository.seed(milestone())

            val result =
                useCase.execute(DeleteMilestoneCommand(userId = OWNER, goalId = GOAL_ID, milestoneId = MILESTONE_ID))

            check(result is AppResult.Success)
            assertTrue(milestoneRepository.get(MILESTONE_ID)!!.sync.isDeleted)
            assertEquals(emptyList<Milestone>(), milestoneRepository.observeForGoal(GOAL_ID).first())
        }

    @Test
    fun `deleting a Milestone owned by a different user's Goal is rejected`() =
        runTest {
            goalRepository.seed(milestonesGoal())
            milestoneRepository.seed(milestone())

            val result =
                useCase.execute(
                    DeleteMilestoneCommand(userId = OTHER_USER, goalId = GOAL_ID, milestoneId = MILESTONE_ID),
                )

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Auth)
        }

    @Test
    fun `a Milestone that belongs to a different Goal is rejected`() =
        runTest {
            goalRepository.seed(milestonesGoal())
            goalRepository.seed(milestonesGoal(id = OTHER_GOAL_ID))
            milestoneRepository.seed(milestone(goalId = OTHER_GOAL_ID))

            val result =
                useCase.execute(DeleteMilestoneCommand(userId = OWNER, goalId = GOAL_ID, milestoneId = MILESTONE_ID))

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Validation)
        }

    @Test
    fun `deleting a non-existent Milestone is rejected`() =
        runTest {
            goalRepository.seed(milestonesGoal())

            val result =
                useCase.execute(
                    DeleteMilestoneCommand(userId = OWNER, goalId = GOAL_ID, milestoneId = MilestoneId("missing")),
                )

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Validation)
        }
}
