package com.stepwise.feature.vision

import androidx.lifecycle.SavedStateHandle
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.core.model.Vision
import com.stepwise.core.model.VisionId
import com.stepwise.domain.fake.FakeAuthRepository
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.fake.FakeVisionRepository
import com.stepwise.domain.usecase.GetLifeAreaByIdUseCase
import com.stepwise.domain.usecase.GetVisionsUseCase
import com.stepwise.domain.usecase.SaveVisionUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

private val NOW = LocalDateTime(2026, 11, 15, 12, 0).toInstant(TimeZone.UTC)
private val OWNER = UserId("owner-1")
private val SYNC = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null)

class VisionFormViewModelTest {
    private val visionRepository = FakeVisionRepository()
    private val lifeAreaRepository = FakeLifeAreaRepository()
    private val authRepository = FakeAuthRepository(initialUserId = OWNER)
    private val saveVisionUseCase =
        SaveVisionUseCase(visionRepository, lifeAreaRepository, FakeIdGenerator(), FakeClock(NOW))

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(savedStateHandle: SavedStateHandle = SavedStateHandle()) =
        VisionFormViewModel(
            savedStateHandle,
            authRepository,
            GetVisionsUseCase(visionRepository),
            GetLifeAreaByIdUseCase(lifeAreaRepository),
            saveVisionUseCase,
        )

    @Test
    fun `with no lifeAreaId, a new whole-life Vision is created on save`() =
        runTest {
            val vm = viewModel()
            vm.onContentChanged("Live fully")

            vm.save()

            assertTrue(vm.state.value.saved)
            val saved = visionRepository.get(VisionId("id-1"))
            check(saved != null)
            assertNull(saved.lifeAreaId)
            assertEquals("Live fully", saved.content)
        }

    @Test
    fun `an existing whole-life Vision pre-fills content and edits in place rather than duplicating`() =
        runTest {
            visionRepository.seed(Vision(VisionId("v1"), OWNER, lifeAreaId = null, content = "Old", sync = SYNC))
            val vm = viewModel()

            assertEquals("Old", vm.state.value.content)
            vm.onContentChanged("New")
            vm.save()

            assertEquals("New", visionRepository.get(VisionId("v1"))?.content)
            assertEquals(1, visionRepository.observeAll(OWNER).first().size)
        }

    @Test
    fun `a lifeAreaId arg loads that area's name and scopes the saved Vision to it`() =
        runTest {
            lifeAreaRepository.seed(
                LifeArea(LifeAreaId("area-1"), OWNER, "Health", null, null, 0, archived = false, sync = SYNC),
            )
            val savedStateHandle = SavedStateHandle(mapOf("lifeAreaId" to "area-1"))
            val vm = viewModel(savedStateHandle)
            vm.onContentChanged("Be strong")

            vm.save()

            assertEquals("Health", vm.state.value.lifeAreaName)
            val saved = visionRepository.get(VisionId("id-1"))
            check(saved != null)
            assertEquals(LifeAreaId("area-1"), saved.lifeAreaId)
        }
}
