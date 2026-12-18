package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.FakeClock
import com.stepwise.core.model.Skill
import com.stepwise.core.model.SkillId
import com.stepwise.core.model.SkillSource
import com.stepwise.core.model.SkillSourceId
import com.stepwise.core.model.SkillSourceKind
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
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

private fun skill(userId: UserId = OWNER): Skill =
    Skill(id = SkillId("skill-1"), userId = userId, title = "Programming", sync = LIVE_SYNC)

private fun otherSkill(): Skill = Skill(id = SkillId("skill-2"), userId = OWNER, title = "Design", sync = LIVE_SYNC)

private fun source(skillId: SkillId = SkillId("skill-1")): SkillSource =
    SkillSource(
        id = SkillSourceId("source-1"),
        skillId = skillId,
        sourceKind = SkillSourceKind.ACTIVITY,
        sourceId = "activity-1",
        sync = LIVE_SYNC,
    )

class RemoveSkillSourceUseCaseTest {
    private val skillRepository = FakeSkillRepository()
    private val skillSourceRepository = FakeSkillSourceRepository()
    private val useCase = RemoveSkillSourceUseCase(skillRepository, skillSourceRepository, FakeClock(NOW))

    @Test
    fun `removing an owned source tombstones it`() =
        runTest {
            skillRepository.seed(skill())
            skillSourceRepository.seed(source())

            val result =
                useCase.execute(RemoveSkillSourceCommand(OWNER, SkillId("skill-1"), SkillSourceId("source-1")))

            check(result is AppResult.Success)
            assertTrue(skillSourceRepository.get(SkillSourceId("source-1"))?.sync?.isDeleted == true)
        }

    @Test
    fun `removing a source from a Skill owned by a different user is rejected`() =
        runTest {
            skillRepository.seed(skill(userId = OTHER_USER))
            skillSourceRepository.seed(source())

            val result =
                useCase.execute(RemoveSkillSourceCommand(OWNER, SkillId("skill-1"), SkillSourceId("source-1")))

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Auth)
        }

    @Test
    fun `removing a non-existent source is rejected`() =
        runTest {
            skillRepository.seed(skill())

            val result =
                useCase.execute(RemoveSkillSourceCommand(OWNER, SkillId("skill-1"), SkillSourceId("missing")))

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Validation)
        }

    @Test
    fun `removing a source that belongs to a different Skill is rejected`() =
        runTest {
            skillRepository.seed(skill())
            skillRepository.seed(otherSkill())
            skillSourceRepository.seed(source(skillId = SkillId("skill-2")))

            val result =
                useCase.execute(RemoveSkillSourceCommand(OWNER, SkillId("skill-1"), SkillSourceId("source-1")))

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Validation)
        }
}
