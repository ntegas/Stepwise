package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeLifeAreaRepository
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_000_000)
private val USER = UserId("user-1")

class CreateLifeAreaUseCaseTest {
    private val lifeAreaRepository = FakeLifeAreaRepository()
    private val useCase = CreateLifeAreaUseCase(lifeAreaRepository, FakeIdGenerator(), FakeClock(NOW))

    @Test
    fun `creating the first Life Area succeeds, not archived, sortOrder 0`() =
        runTest {
            val result = useCase.execute(CreateLifeAreaCommand(userId = USER, name = "Health"))

            check(result is AppResult.Success)
            assertEquals("Health", result.value.name)
            assertFalse(result.value.archived)
            assertEquals(0, result.value.sortOrder)
            assertEquals(result.value, lifeAreaRepository.get(result.value.id))
        }

    @Test
    fun `a second Life Area is appended after the first's sortOrder`() =
        runTest {
            val first = useCase.execute(CreateLifeAreaCommand(userId = USER, name = "Health"))
            check(first is AppResult.Success)

            val second = useCase.execute(CreateLifeAreaCommand(userId = USER, name = "Career"))

            check(second is AppResult.Success)
            assertEquals(1, second.value.sortOrder)
        }

    @Test
    fun `a new Life Area continues past an archived one's sortOrder rather than reusing its slot`() =
        runTest {
            lifeAreaRepository.seed(
                LifeArea(
                    id = LifeAreaId("old-area"),
                    userId = USER,
                    name = "Retired hobby",
                    icon = null,
                    category = null,
                    sortOrder = 5,
                    archived = true,
                    sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
                ),
            )

            val result = useCase.execute(CreateLifeAreaCommand(userId = USER, name = "Health"))

            check(result is AppResult.Success)
            assertEquals(6, result.value.sortOrder)
        }

    @Test
    fun `a blank name is rejected`() =
        runTest {
            val result = useCase.execute(CreateLifeAreaCommand(userId = USER, name = "   "))

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Validation)
        }
}
