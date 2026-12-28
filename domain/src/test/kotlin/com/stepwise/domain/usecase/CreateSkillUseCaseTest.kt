package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeSkillRepository
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_000_000)
private val OWNER = UserId("owner-1")

class CreateSkillUseCaseTest {
    private val skillRepository = FakeSkillRepository()
    private val useCase = CreateSkillUseCase(skillRepository, FakeIdGenerator(), FakeClock(NOW))

    @Test
    fun `creating a Skill with a non-blank title succeeds`() =
        runTest {
            val result = useCase.execute(CreateSkillCommand(userId = OWNER, title = "Programming"))

            check(result is AppResult.Success)
            assertTrue(result.value.title == "Programming")
            assertTrue(result.value.userId == OWNER)
            assertTrue(!result.value.sync.isDeleted)
        }

    @Test
    fun `creating a Skill with a blank title is rejected`() =
        runTest {
            val result = useCase.execute(CreateSkillCommand(userId = OWNER, title = "   "))

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Validation)
        }
}
