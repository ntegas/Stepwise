package com.stepwise.feature.vision

import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeAuthRepository
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.usecase.GetLifeAreasUseCase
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

private fun lifeArea(
    id: String,
    sortOrder: Int,
    archived: Boolean,
): LifeArea =
    LifeArea(
        id = LifeAreaId(id),
        userId = OWNER,
        name = id,
        icon = null,
        category = null,
        sortOrder = sortOrder,
        archived = archived,
        sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
    )

class LifeAreaListViewModelTest {
    private val lifeAreaRepository = FakeLifeAreaRepository()
    private val authRepository = FakeAuthRepository(initialUserId = OWNER)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel() = LifeAreaListViewModel(authRepository, GetLifeAreasUseCase(lifeAreaRepository))

    @Test
    fun `Life Areas are grouped into active and archived, sorted by sortOrder`() =
        runTest {
            lifeAreaRepository.seed(lifeArea("second", sortOrder = 1, archived = false))
            lifeAreaRepository.seed(lifeArea("first", sortOrder = 0, archived = false))
            lifeAreaRepository.seed(lifeArea("old", sortOrder = 2, archived = true))

            val state = viewModel().state.value

            check(state is LifeAreaListUiState.Content)
            assertEquals(listOf("first", "second"), state.active.map { it.id.value })
            assertEquals(listOf("old"), state.archived.map { it.id.value })
        }

    @Test
    fun `a signed-out user sees SignedOut`() =
        runTest {
            authRepository.setUserId(null)

            val state = viewModel().state.value

            assertEquals(LifeAreaListUiState.SignedOut, state)
        }
}
