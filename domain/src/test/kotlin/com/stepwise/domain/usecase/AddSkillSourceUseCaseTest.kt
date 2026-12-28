package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.model.Activity
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.GoalProgressMode
import com.stepwise.core.model.GoalType
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.Skill
import com.stepwise.core.model.SkillId
import com.stepwise.core.model.SkillSourceKind
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeActivityRepository
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeSkillRepository
import com.stepwise.domain.fake.FakeSkillSourceRepository
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_000_000)
private val OWNER = UserId("owner-1")
private val OTHER_USER = UserId("other-1")
private val LIVE_SYNC = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null)
private val DELETED_SYNC = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = NOW)

private fun skill(): Skill = Skill(id = SkillId("skill-1"), userId = OWNER, title = "Programming", sync = LIVE_SYNC)

private fun activity(
    userId: UserId = OWNER,
    sync: SyncMetadata = LIVE_SYNC,
): Activity =
    Activity(
        id = ActivityId("activity-1"),
        userId = userId,
        lifeAreaId = null,
        title = "Coding",
        icon = null,
        archived = false,
        sync = sync,
    )

private fun goal(
    userId: UserId = OWNER,
    sync: SyncMetadata = LIVE_SYNC,
): Goal =
    Goal(
        id = GoalId("goal-1"),
        userId = userId,
        lifeAreaId = null,
        projectId = null,
        title = "Ship it",
        type = GoalType.DISTANCE,
        progressMode = GoalProgressMode.METRIC,
        targetValue = null,
        unit = null,
        deadline = null,
        priority = null,
        category = null,
        description = null,
        status = LifecycleStatus.ACTIVE,
        createdAt = NOW,
        sync = sync,
    )

class AddSkillSourceUseCaseTest {
    private val skillRepository = FakeSkillRepository()
    private val skillSourceRepository = FakeSkillSourceRepository()
    private val activityRepository = FakeActivityRepository()
    private val goalRepository = FakeGoalRepository()
    private val useCase =
        AddSkillSourceUseCase(
            skillRepository,
            skillSourceRepository,
            activityRepository,
            goalRepository,
            FakeIdGenerator(),
            FakeClock(NOW),
        )

    @Test
    fun `adding an owned Activity source succeeds`() =
        runTest {
            skillRepository.seed(skill())
            activityRepository.seed(activity())

            val result =
                useCase.execute(
                    AddSkillSourceCommand(OWNER, SkillId("skill-1"), SkillSourceKind.ACTIVITY, "activity-1"),
                )

            check(result is AppResult.Success)
        }

    @Test
    fun `adding an owned Goal source succeeds`() =
        runTest {
            skillRepository.seed(skill())
            goalRepository.seed(goal())

            val result =
                useCase.execute(AddSkillSourceCommand(OWNER, SkillId("skill-1"), SkillSourceKind.GOAL, "goal-1"))

            check(result is AppResult.Success)
        }

    @Test
    fun `adding a source to a Skill owned by a different user is rejected`() =
        runTest {
            skillRepository.seed(skill().copy(userId = OTHER_USER))
            activityRepository.seed(activity())

            val result =
                useCase.execute(
                    AddSkillSourceCommand(OWNER, SkillId("skill-1"), SkillSourceKind.ACTIVITY, "activity-1"),
                )

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Auth)
        }

    @Test
    fun `adding an Activity owned by a different user is rejected`() =
        runTest {
            skillRepository.seed(skill())
            activityRepository.seed(activity(userId = OTHER_USER))

            val result =
                useCase.execute(
                    AddSkillSourceCommand(OWNER, SkillId("skill-1"), SkillSourceKind.ACTIVITY, "activity-1"),
                )

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Auth)
        }

    @Test
    fun `adding a Goal owned by a different user is rejected`() =
        runTest {
            skillRepository.seed(skill())
            goalRepository.seed(goal(userId = OTHER_USER))

            val result =
                useCase.execute(AddSkillSourceCommand(OWNER, SkillId("skill-1"), SkillSourceKind.GOAL, "goal-1"))

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Auth)
        }

    @Test
    fun `adding a non-existent Activity is rejected`() =
        runTest {
            skillRepository.seed(skill())

            val result =
                useCase.execute(
                    AddSkillSourceCommand(OWNER, SkillId("skill-1"), SkillSourceKind.ACTIVITY, "missing"),
                )

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Validation)
        }

    @Test
    fun `adding a tombstoned Goal is rejected`() =
        runTest {
            skillRepository.seed(skill())
            goalRepository.seed(goal(sync = DELETED_SYNC))

            val result =
                useCase.execute(AddSkillSourceCommand(OWNER, SkillId("skill-1"), SkillSourceKind.GOAL, "goal-1"))

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Domain)
        }

    @Test
    fun `an exact-duplicate source is rejected`() =
        runTest {
            skillRepository.seed(skill())
            activityRepository.seed(activity())
            val command = AddSkillSourceCommand(OWNER, SkillId("skill-1"), SkillSourceKind.ACTIVITY, "activity-1")

            val first = useCase.execute(command)
            val second = useCase.execute(command)

            check(first is AppResult.Success)
            check(second is AppResult.Failure)
            assertTrue(second.error is AppError.Validation)
        }

    @Test
    fun `re-adding after a removal succeeds, a tombstoned source is not treated as a duplicate`() =
        runTest {
            skillRepository.seed(skill())
            activityRepository.seed(activity())
            val command = AddSkillSourceCommand(OWNER, SkillId("skill-1"), SkillSourceKind.ACTIVITY, "activity-1")
            val firstAdd = useCase.execute(command)
            check(firstAdd is AppResult.Success)
            val tombstoned = firstAdd.value.copy(sync = firstAdd.value.sync.copy(deletedAt = NOW))
            skillSourceRepository.seed(tombstoned)

            val result = useCase.execute(command)

            check(result is AppResult.Success)
        }
}
