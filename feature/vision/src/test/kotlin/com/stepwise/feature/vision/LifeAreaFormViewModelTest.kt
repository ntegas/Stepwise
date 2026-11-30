package com.stepwise.feature.vision

import androidx.lifecycle.SavedStateHandle
import com.stepwise.core.common.FakeClock
import com.stepwise.core.common.FakeIdGenerator
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeAuthRepository
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.usecase.CreateLifeAreaUseCase
import com.stepwise.domain.usecase.EditLifeAreaUseCase
import com.stepwise.domain.usecase.GetLifeAreaByIdUseCase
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
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

private val NOW = LocalDateTime(2026, 11, 15, 12, 0).toInstant(TimeZone.UTC)
private val OWNER = UserId("owner-1")

private fun existingLifeArea(): LifeArea =
    LifeArea(
        id = LifeAreaId("area-1"),
        userId = OWNER,
        name = "Health",
        icon = "heart",
        category = "Wellbeing",
        sortOrder = 0,
        archived = false,
        sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
    )

class LifeAreaFormViewModelTest {
    private val lifeAreaRepository = FakeLifeAreaRepository()
    private val authRepository = FakeAuthRepository(initialUserId = OWNER)
    private val idGenerator = FakeIdGenerator()
    private val clock = FakeClock(NOW)
    private val createLifeAreaUseCase = CreateLifeAreaUseCase(lifeAreaRepository, idGenerator, clock)
    private val editLifeAreaUseCase = EditLifeAreaUseCase(lifeAreaRepository, clock)

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(savedStateHandle: SavedStateHandle = SavedStateHandle()) =
        LifeAreaFormViewModel(
            savedStateHandle,
            authRepository,
            GetLifeAreaByIdUseCase(lifeAreaRepository),
            createLifeAreaUseCase,
            editLifeAreaUseCase,
        )

    @Test
    fun `saving with a blank name shows an inline error and does not persist`() =
        runTest {
            val vm = viewModel()

            vm.save()

            assertTrue(vm.state.value.nameError)
            assertTrue(lifeAreaRepository.observeAll(OWNER).first().isEmpty())
        }

    @Test
    fun `saving with a name creates a new Life Area`() =
        runTest {
            val vm = viewModel()
            vm.onNameChanged("Health")

            vm.save()

            assertTrue(vm.state.value.saved)
            val created = lifeAreaRepository.get(LifeAreaId("id-1"))
            check(created != null)
            assertEquals("Health", created.name)
            assertEquals(false, created.archived)
        }

    @Test
    fun `edit mode pre-fills fields from the existing Life Area`() =
        runTest {
            lifeAreaRepository.seed(existingLifeArea())
            val savedStateHandle = SavedStateHandle(mapOf("lifeAreaId" to "area-1"))

            val state = viewModel(savedStateHandle).state.value

            assertEquals("Health", state.name)
            assertEquals("heart", state.icon)
            assertEquals("Wellbeing", state.category)
        }

    @Test
    fun `toggling archived in edit mode persists the change`() =
        runTest {
            lifeAreaRepository.seed(existingLifeArea())
            val savedStateHandle = SavedStateHandle(mapOf("lifeAreaId" to "area-1"))
            val vm = viewModel(savedStateHandle)

            vm.onArchivedChanged(true)
            vm.save()

            val updated = lifeAreaRepository.get(LifeAreaId("area-1"))
            check(updated != null)
            assertEquals(true, updated.archived)
            assertEquals("Health", updated.name)
        }

    @Test
    fun `editing a Life Area belonging to another user does not populate the form`() =
        runTest {
            lifeAreaRepository.seed(existingLifeArea().copy(userId = UserId("someone-else")))
            val savedStateHandle = SavedStateHandle(mapOf("lifeAreaId" to "area-1"))

            val state = viewModel(savedStateHandle).state.value

            assertEquals("", state.name)
            assertTrue(state.hasError)
        }
}
