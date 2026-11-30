package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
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
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_000_000)
private val OWNER = UserId("owner-1")
private val GOAL_ID = GoalId("goal-1")
private val SYNC = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null)

private fun milestonesGoal(): Goal =
    Goal(
        id = GOAL_ID,
        userId = OWNER,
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

private fun milestone(
    id: String,
    sortOrder: Int,
    deleted: Boolean = false,
): Milestone =
    Milestone(
        id = MilestoneId(id),
        goalId = GOAL_ID,
        title = id,
        sortOrder = sortOrder,
        weight = 50.0,
        isBinary = true,
        completed = false,
        progressPercent = null,
        sync = SYNC.copy(deletedAt = if (deleted) NOW else null),
    )

class GetMilestonesUseCaseTest {
    private val goalRepository = FakeGoalRepository()
    private val milestoneRepository = FakeMilestoneRepository()
    private val useCase = GetMilestonesUseCase(goalRepository, milestoneRepository)

    @Test
    fun `a tombstoned Milestone is excluded from the emitted list`() =
        runTest {
            goalRepository.seed(milestonesGoal())
            milestoneRepository.seed(milestone("kept", sortOrder = 0))
            milestoneRepository.seed(milestone("removed", sortOrder = 1, deleted = true))

            val result = useCase.execute(OWNER, GOAL_ID).first()

            check(result is AppResult.Success)
            assertEquals(listOf(MilestoneId("kept")), result.value.map { it.id })
        }

    @Test
    fun `Milestones are emitted in sortOrder regardless of insertion order`() =
        runTest {
            goalRepository.seed(milestonesGoal())
            milestoneRepository.seed(milestone("second", sortOrder = 1))
            milestoneRepository.seed(milestone("first", sortOrder = 0))

            val result = useCase.execute(OWNER, GOAL_ID).first()

            check(result is AppResult.Success)
            assertEquals(listOf(MilestoneId("first"), MilestoneId("second")), result.value.map { it.id })
        }
}
