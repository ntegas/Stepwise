package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.FakeClock
import com.stepwise.core.model.Skill
import com.stepwise.core.model.SkillId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeSkillRepository
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_000_000)
private val OWNER = UserId("owner-1")
private val OTHER_USER = UserId("other-1")

private fun skill(userId: UserId = OWNER): Skill =
    Skill(
        id = SkillId("skill-1"),
        userId = userId,
        title = "Programming",
        sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
    )

class DeleteSkillUseCaseTest {
    private val skillRepository = FakeSkillRepository()
    private val useCase = DeleteSkillUseCase(skillRepository, FakeClock(NOW))

    @Test
    fun `deleting an owned Skill tombstones it`() =
        runTest {
            skillRepository.seed(skill())

            val result = useCase.execute(DeleteSkillCommand(userId = OWNER, skillId = SkillId("skill-1")))

            check(result is AppResult.Success)
            assertTrue(skillRepository.get(SkillId("skill-1"))?.sync?.isDeleted == true)
        }

    @Test
    fun `deleting a Skill owned by a different user is rejected`() =
        runTest {
            skillRepository.seed(skill(userId = OTHER_USER))

            val result = useCase.execute(DeleteSkillCommand(userId = OWNER, skillId = SkillId("skill-1")))

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Auth)
        }

    @Test
    fun `deleting a non-existent Skill is rejected`() =
        runTest {
            val result = useCase.execute(DeleteSkillCommand(userId = OWNER, skillId = SkillId("missing")))

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Validation)
        }
}
