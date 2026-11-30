package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.FakeClock
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeLifeAreaRepository
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_000_000)
private val USER = UserId("user-1")
private val OTHER_USER = UserId("other-1")

private fun lifeArea(
    id: String = "area-1",
    userId: UserId = USER,
    name: String = "Health",
    archived: Boolean = false,
): LifeArea =
    LifeArea(
        id = LifeAreaId(id),
        userId = userId,
        name = name,
        icon = null,
        category = null,
        sortOrder = 0,
        archived = archived,
        sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
    )

class EditLifeAreaUseCaseTest {
    private val lifeAreaRepository = FakeLifeAreaRepository()
    private val useCase = EditLifeAreaUseCase(lifeAreaRepository, FakeClock(NOW))

    @Test
    fun `editing the name leaves other fields unchanged`() =
        runTest {
            lifeAreaRepository.seed(lifeArea())

            val result =
                useCase.execute(EditLifeAreaCommand(userId = USER, lifeAreaId = LifeAreaId("area-1"), name = "Fitness"))

            check(result is AppResult.Success)
            assertEquals("Fitness", result.value.name)
            assertEquals(false, result.value.archived)
        }

    @Test
    fun `archiving a Life Area never touches its name`() =
        runTest {
            lifeAreaRepository.seed(lifeArea())

            val result =
                useCase.execute(EditLifeAreaCommand(userId = USER, lifeAreaId = LifeAreaId("area-1"), archived = true))

            check(result is AppResult.Success)
            assertEquals("Health", result.value.name)
            assertEquals(true, result.value.archived)
        }

    @Test
    fun `an empty name is rejected`() =
        runTest {
            lifeAreaRepository.seed(lifeArea())

            val result =
                useCase.execute(EditLifeAreaCommand(userId = USER, lifeAreaId = LifeAreaId("area-1"), name = "  "))

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Validation)
        }

    @Test
    fun `editing a Life Area owned by a different user is rejected`() =
        runTest {
            lifeAreaRepository.seed(lifeArea(userId = OTHER_USER))

            val command = EditLifeAreaCommand(userId = USER, lifeAreaId = LifeAreaId("area-1"), name = "Hijacked")
            val result = useCase.execute(command)

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Auth)
        }

    @Test
    fun `editing a Life Area that does not exist is rejected`() =
        runTest {
            val result =
                useCase.execute(EditLifeAreaCommand(userId = USER, lifeAreaId = LifeAreaId("missing"), name = "X"))

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Validation)
        }
}
