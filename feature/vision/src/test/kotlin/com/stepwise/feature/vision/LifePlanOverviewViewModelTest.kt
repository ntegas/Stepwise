package com.stepwise.feature.vision

import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeAuthRepository
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.fake.FakeVisionRepository
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetLifeAreasUseCase
import com.stepwise.domain.usecase.GetLifePlanOverviewUseCase
import com.stepwise.domain.usecase.GetVisionsUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

private val NOW = LocalDateTime(2026, 11, 15, 12, 0).toInstant(TimeZone.UTC)
private val OWNER = UserId("owner-1")

class LifePlanOverviewViewModelTest {
    private val visionRepository = FakeVisionRepository()
    private val lifeAreaRepository = FakeLifeAreaRepository()
    private val goalRepository = FakeGoalRepository()
    private val authRepository = FakeAuthRepository(initialUserId = OWNER)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() =
        LifePlanOverviewViewModel(
            authRepository,
            GetLifePlanOverviewUseCase(
                GetVisionsUseCase(visionRepository),
                GetLifeAreasUseCase(lifeAreaRepository),
                GetGoalsUseCase(goalRepository),
            ),
        )

    @Test
    fun `a signed-out user sees SignedOut, not Content or an error`() =
        runTest {
            authRepository.setUserId(null)

            val state = viewModel().state.value

            assertEquals(LifePlanOverviewUiState.SignedOut, state)
        }

    @Test
    fun `a signed-in user with no Life Areas yet sees Content with an empty area list`() =
        runTest {
            val state = viewModel().state.value

            check(state is LifePlanOverviewUiState.Content)
            assertEquals(emptyList<LifeArea>(), state.overview.areas.map { it.lifeArea })
        }

    @Test
    fun `an added Life Area reactively appears in Content without re-fetching`() =
        runTest {
            val vm = viewModel()

            lifeAreaRepository.seed(
                LifeArea(
                    id = LifeAreaId("area-1"),
                    userId = OWNER,
                    name = "Health",
                    icon = null,
                    category = null,
                    sortOrder = 0,
                    archived = false,
                    sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
                ),
            )

            val state = vm.state.value
            check(state is LifePlanOverviewUiState.Content)
            assertEquals(1, state.overview.areas.size)
        }
}
