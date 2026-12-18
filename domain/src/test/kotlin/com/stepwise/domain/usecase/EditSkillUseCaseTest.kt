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

private fun skill(
    userId: UserId = OWNER,
    deleted: Boolean = false,
): Skill =
    Skill(
        id = SkillId("skill-1"),
        userId = userId,
        title = "Programming",
        sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = if (deleted) NOW else null),
    )

class EditSkillUseCaseTest {
    private val skillRepository = FakeSkillRepository()
    private val useCase = EditSkillUseCase(skillRepository, FakeClock(NOW))

    @Test
    fun `renaming an owned Skill succeeds`() =
        runTest {
            skillRepository.seed(skill())

            val result = useCase.execute(EditSkillCommand(userId = OWNER, skillId = SkillId("skill-1"), title = "Dev"))

            check(result is AppResult.Success)
            assertTrue(result.value.title == "Dev")
        }

    @Test
    fun `renaming a Skill owned by a different user is rejected`() =
        runTest {
            skillRepository.seed(skill(userId = OTHER_USER))

            val result = useCase.execute(EditSkillCommand(userId = OWNER, skillId = SkillId("skill-1"), title = "Dev"))

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Auth)
        }

    @Test
    fun `renaming a non-existent Skill is rejected`() =
        runTest {
            val result = useCase.execute(EditSkillCommand(userId = OWNER, skillId = SkillId("missing"), title = "Dev"))

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Validation)
        }

    @Test
    fun `renaming a tombstoned Skill is rejected`() =
        runTest {
            skillRepository.seed(skill(deleted = true))

            val result = useCase.execute(EditSkillCommand(userId = OWNER, skillId = SkillId("skill-1"), title = "Dev"))

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Domain)
        }

    @Test
    fun `renaming to a blank title is rejected`() =
        runTest {
            skillRepository.seed(skill())

            val result = useCase.execute(EditSkillCommand(userId = OWNER, skillId = SkillId("skill-1"), title = "  "))

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Validation)
        }
}
