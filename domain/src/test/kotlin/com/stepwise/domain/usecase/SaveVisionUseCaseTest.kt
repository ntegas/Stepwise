package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.core.model.Vision
import com.stepwise.core.model.VisionId
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.fake.FakeVisionRepository
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_000_000)
private val USER = UserId("user-1")
private val OTHER_USER = UserId("other-1")

class SaveVisionUseCaseTest {
    private val visionRepository = FakeVisionRepository()
    private val lifeAreaRepository = FakeLifeAreaRepository()
    private val useCase = SaveVisionUseCase(visionRepository, lifeAreaRepository, FakeIdGenerator(), FakeClock(NOW))

    @Test
    fun `creating a whole-life Vision (no visionId, no lifeAreaId) succeeds`() =
        runTest {
            val result = useCase.execute(SaveVisionCommand(userId = USER, content = "Live fully"))

            check(result is AppResult.Success)
            assertEquals(null, result.value.lifeAreaId)
            assertEquals("Live fully", result.value.content)
            assertEquals(result.value, visionRepository.get(result.value.id))
        }

    @Test
    fun `creating a per-area Vision attached to a lifeArea the caller does not own is rejected`() =
        runTest {
            lifeAreaRepository.seed(
                LifeArea(
                    id = LifeAreaId("area-1"),
                    userId = OTHER_USER,
                    name = "Health",
                    icon = null,
                    category = null,
                    sortOrder = 0,
                    archived = false,
                    sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
                ),
            )

            val result =
                useCase.execute(
                    SaveVisionCommand(userId = USER, lifeAreaId = LifeAreaId("area-1"), content = "Be strong"),
                )

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Auth)
        }

    @Test
    fun `editing an existing Vision updates its content, leaving lifeAreaId fixed`() =
        runTest {
            val existing =
                Vision(
                    id = VisionId("vision-1"),
                    userId = USER,
                    lifeAreaId = null,
                    content = "Old content",
                    sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
                )
            visionRepository.seed(existing)

            val result =
                useCase.execute(
                    SaveVisionCommand(userId = USER, visionId = VisionId("vision-1"), content = "New content"),
                )

            check(result is AppResult.Success)
            assertEquals("New content", result.value.content)
            assertEquals(null, result.value.lifeAreaId)
        }

    @Test
    fun `editing a Vision owned by a different user is rejected`() =
        runTest {
            visionRepository.seed(
                Vision(
                    id = VisionId("vision-1"),
                    userId = OTHER_USER,
                    lifeAreaId = null,
                    content = "Not yours",
                    sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
                ),
            )

            val result =
                useCase.execute(
                    SaveVisionCommand(userId = USER, visionId = VisionId("vision-1"), content = "Hijacked"),
                )

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Auth)
        }
}
