package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.GoalProgressMode
import com.stepwise.core.model.GoalType
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.core.model.Vision
import com.stepwise.core.model.VisionId
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.fake.FakeVisionRepository
import com.stepwise.domain.repository.VisionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_000_000)
private val USER = UserId("user-1")

private fun lifeArea(
    id: String,
    sortOrder: Int,
    archived: Boolean = false,
): LifeArea =
    LifeArea(
        id = LifeAreaId(id),
        userId = USER,
        name = id,
        icon = null,
        category = null,
        sortOrder = sortOrder,
        archived = archived,
        sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
    )

private fun goal(
    id: String,
    lifeAreaId: LifeAreaId?,
    status: LifecycleStatus,
): Goal =
    Goal(
        id = GoalId(id),
        userId = USER,
        lifeAreaId = lifeAreaId,
        projectId = null,
        title = id,
        type = GoalType.CUMULATIVE,
        progressMode = GoalProgressMode.MILESTONES,
        targetValue = null,
        unit = null,
        deadline = null,
        priority = null,
        category = null,
        description = null,
        status = status,
        createdAt = NOW,
        sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
    )

class GetLifePlanOverviewUseCaseTest {
    private val visionRepository = FakeVisionRepository()
    private val lifeAreaRepository = FakeLifeAreaRepository()
    private val goalRepository = FakeGoalRepository()
    private val useCase =
        GetLifePlanOverviewUseCase(
            GetVisionsUseCase(visionRepository),
            GetLifeAreasUseCase(lifeAreaRepository),
            GetGoalsUseCase(goalRepository),
        )

    @Test
    fun `an archived Life Area is left out of the overview`() =
        runTest {
            lifeAreaRepository.seed(lifeArea("active-area", sortOrder = 0))
            lifeAreaRepository.seed(lifeArea("archived-area", sortOrder = 1, archived = true))

            val result = useCase.execute(USER).first()

            check(result is AppResult.Success)
            assertEquals(1, result.value.areas.size)
            val activeArea = result.value.areas.single()
            assertEquals("active-area", activeArea.lifeArea.id.value)
        }

    @Test
    fun `Life Areas are sorted by sortOrder`() =
        runTest {
            lifeAreaRepository.seed(lifeArea("second", sortOrder = 1))
            lifeAreaRepository.seed(lifeArea("first", sortOrder = 0))

            val result = useCase.execute(USER).first()

            check(result is AppResult.Success)
            assertEquals(listOf("first", "second"), result.value.areas.map { it.lifeArea.id.value })
        }

    @Test
    fun `goal counts are grouped by status, scoped to that area`() =
        runTest {
            lifeAreaRepository.seed(lifeArea("area-1", sortOrder = 0))
            lifeAreaRepository.seed(lifeArea("area-2", sortOrder = 1))
            goalRepository.seed(goal("g1", LifeAreaId("area-1"), LifecycleStatus.ACTIVE))
            goalRepository.seed(goal("g2", LifeAreaId("area-1"), LifecycleStatus.ACTIVE))
            goalRepository.seed(goal("g3", LifeAreaId("area-1"), LifecycleStatus.COMPLETED))
            goalRepository.seed(goal("g4", LifeAreaId("area-2"), LifecycleStatus.ARCHIVED))

            val result = useCase.execute(USER).first()

            check(result is AppResult.Success)
            val area1 = result.value.areas.single { it.lifeArea.id.value == "area-1" }
            assertEquals(2, area1.goalCounts.active)
            assertEquals(1, area1.goalCounts.completed)
            val area2 = result.value.areas.single { it.lifeArea.id.value == "area-2" }
            assertEquals(1, area2.goalCounts.archived)
            assertEquals(0, area2.goalCounts.active)
        }

    @Test
    fun `the whole-life Vision is resolved separately from any per-area Vision`() =
        runTest {
            lifeAreaRepository.seed(lifeArea("area-1", sortOrder = 0))
            visionRepository.seed(
                Vision(VisionId("v1"), USER, lifeAreaId = null, content = "Whole life", sync = sync()),
            )
            visionRepository.seed(
                Vision(VisionId("v2"), USER, lifeAreaId = LifeAreaId("area-1"), content = "Area vision", sync = sync()),
            )

            val result = useCase.execute(USER).first()

            check(result is AppResult.Success)
            assertEquals("Whole life", result.value.wholeLifeVision?.content)
            val singleArea = result.value.areas.single()
            assertEquals("Area vision", singleArea.vision?.content)
        }

    @Test
    fun `no Vision at all is represented as null, not an error`() =
        runTest {
            lifeAreaRepository.seed(lifeArea("area-1", sortOrder = 0))

            val result = useCase.execute(USER).first()

            check(result is AppResult.Success)
            assertNull(result.value.wholeLifeVision)
            val onlyArea = result.value.areas.single()
            assertNull(onlyArea.vision)
        }

    @Test
    fun `an exception thrown by one source flow surfaces as a Failure, not a partial result`() =
        runTest {
            lifeAreaRepository.seed(lifeArea("area-1", sortOrder = 0))
            val useCaseWithThrowingVisions =
                GetLifePlanOverviewUseCase(
                    GetVisionsUseCase(ThrowingVisionRepository()),
                    GetLifeAreasUseCase(lifeAreaRepository),
                    GetGoalsUseCase(goalRepository),
                )

            val result = useCaseWithThrowingVisions.execute(USER).first()

            assertTrue(result is AppResult.Failure)
        }

    private fun sync(): SyncMetadata = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null)
}

/** A [VisionRepository] whose [observeAll] always throws — exercises [GetVisionsUseCase]'s own
 * `.catch` and, in turn, [GetLifePlanOverviewUseCase]'s `combine`/`andThen` failure propagation,
 * neither of which [FakeVisionRepository] can trigger (it never fails). */
private class ThrowingVisionRepository : VisionRepository {
    override fun observeAll(userId: UserId): Flow<List<Vision>> = flow { throw IllegalStateException("boom") }

    override suspend fun getById(id: VisionId): AppResult<Vision?> = AppResult.Success(null)

    override suspend fun upsert(vision: Vision): AppResult<Unit> = AppResult.Success(Unit)
}
