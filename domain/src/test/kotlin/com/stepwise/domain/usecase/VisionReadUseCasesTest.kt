package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.core.model.Vision
import com.stepwise.core.model.VisionId
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.fake.FakeVisionRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_000_000)
private val USER = UserId("user-1")
private val OTHER_USER = UserId("other-1")
private val SYNC = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null)

class GetVisionsUseCaseTest {
    private val visionRepository = FakeVisionRepository()
    private val useCase = GetVisionsUseCase(visionRepository)

    @Test
    fun `returns every Vision the caller owns, whole-life and per-area alike`() =
        runTest {
            visionRepository.seed(Vision(VisionId("v1"), USER, lifeAreaId = null, content = "A", sync = SYNC))
            visionRepository.seed(
                Vision(VisionId("v2"), USER, lifeAreaId = LifeAreaId("area-1"), content = "B", sync = SYNC),
            )
            visionRepository.seed(Vision(VisionId("v3"), OTHER_USER, lifeAreaId = null, content = "C", sync = SYNC))

            val result = useCase.execute(USER).first()

            check(result is AppResult.Success)
            assertEquals(2, result.value.size)
        }
}

class GetLifeAreaByIdUseCaseTest {
    private val lifeAreaRepository = FakeLifeAreaRepository()
    private val useCase = GetLifeAreaByIdUseCase(lifeAreaRepository)

    @Test
    fun `returns the Life Area when owned by the caller`() =
        runTest {
            lifeAreaRepository.seed(
                LifeArea(LifeAreaId("area-1"), USER, "Health", null, null, 0, archived = false, sync = SYNC),
            )

            val result = useCase.execute(USER, LifeAreaId("area-1"))

            check(result is AppResult.Success)
            assertEquals("Health", result.value.name)
        }

    @Test
    fun `a Life Area owned by a different user is rejected`() =
        runTest {
            lifeAreaRepository.seed(
                LifeArea(LifeAreaId("area-1"), OTHER_USER, "Health", null, null, 0, archived = false, sync = SYNC),
            )

            val result = useCase.execute(USER, LifeAreaId("area-1"))

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Auth)
        }

    @Test
    fun `a Life Area that does not exist is rejected`() =
        runTest {
            val result = useCase.execute(USER, LifeAreaId("missing"))

            check(result is AppResult.Failure)
            assertTrue(result.error is AppError.Validation)
        }
}
