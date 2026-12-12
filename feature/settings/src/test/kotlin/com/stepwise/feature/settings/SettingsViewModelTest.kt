package com.stepwise.feature.settings

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEventBusImpl
import com.stepwise.core.common.FakeClock
import com.stepwise.core.model.AppTheme
import com.stepwise.core.model.Settings
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UnitSystem
import com.stepwise.core.model.UserId
import com.stepwise.core.model.WidgetDetailLevel
import com.stepwise.domain.fake.FakeActivityRepository
import com.stepwise.domain.fake.FakeAuthRepository
import com.stepwise.domain.fake.FakeCompositionRepository
import com.stepwise.domain.fake.FakeGoalActivityLinkRepository
import com.stepwise.domain.fake.FakeGoalRepository
import com.stepwise.domain.fake.FakeHabitRepository
import com.stepwise.domain.fake.FakeLifeAreaRepository
import com.stepwise.domain.fake.FakeLocalDataEraser
import com.stepwise.domain.fake.FakeMilestoneRepository
import com.stepwise.domain.fake.FakeProjectRepository
import com.stepwise.domain.fake.FakeRecurrenceOccurrenceRepository
import com.stepwise.domain.fake.FakeRecurrenceRuleRepository
import com.stepwise.domain.fake.FakeReminderRepository
import com.stepwise.domain.fake.FakeSessionRepository
import com.stepwise.domain.fake.FakeSettingsRepository
import com.stepwise.domain.fake.FakeTaskRepository
import com.stepwise.domain.fake.FakeVisionRepository
import com.stepwise.domain.usecase.DeleteAccountUseCase
import com.stepwise.domain.usecase.ExportUserDataUseCase
import com.stepwise.domain.usecase.GetSettingsUseCase
import com.stepwise.domain.usecase.UpdateSettingsUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_000_000)
private val USER = UserId("user-1")
private val DEFAULT_SETTINGS =
    Settings(
        userId = USER,
        language = "en",
        units = UnitSystem.METRIC,
        currency = "USD",
        theme = AppTheme.SYSTEM,
        notificationsEnabled = true,
        widgetDetailLevel = WidgetDetailLevel.FULL,
        sync = SyncMetadata(updatedAt = NOW, version = 0, deletedAt = null),
    )

class SettingsViewModelTest {
    private val authRepository = FakeAuthRepository(initialUserId = USER)
    private val settingsRepository = FakeSettingsRepository()
    private val localDataEraser = FakeLocalDataEraser()
    private val clock = FakeClock(NOW)

    private val getSettingsUseCase = GetSettingsUseCase(settingsRepository, clock)
    private val updateSettingsUseCase = UpdateSettingsUseCase(settingsRepository, clock, DomainEventBusImpl())
    private val exportUserDataUseCase =
        ExportUserDataUseCase(
            FakeVisionRepository(),
            FakeLifeAreaRepository(),
            FakeGoalRepository(),
            FakeMilestoneRepository(),
            FakeProjectRepository(),
            FakeActivityRepository(),
            FakeHabitRepository(),
            FakeTaskRepository(),
            FakeRecurrenceRuleRepository(),
            FakeRecurrenceOccurrenceRepository(),
            FakeSessionRepository(),
            FakeGoalActivityLinkRepository(),
            FakeReminderRepository(),
            settingsRepository,
            clock,
            FakeCompositionRepository(),
        )
    private val deleteAccountUseCase = DeleteAccountUseCase(authRepository, localDataEraser)

    private fun viewModel() =
        SettingsViewModel(
            authRepository,
            getSettingsUseCase,
            updateSettingsUseCase,
            exportUserDataUseCase,
            deleteAccountUseCase,
        )

    @BeforeEach
    fun setMainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun resetMainDispatcher() = Dispatchers.resetMain()

    @Test
    fun `a signed-in user with no stored row loads the default Settings as Content`() =
        runTest {
            val vm = viewModel()

            val state = vm.state.value
            check(state is SettingsUiState.Content)
            assertEquals(DEFAULT_SETTINGS, state.settings)
        }

    @Test
    fun `a signed-out user lands on the SignedOut state, not Loading or Content`() =
        runTest {
            authRepository.setUserId(null)

            val state = viewModel().state.value

            assertEquals(SettingsUiState.SignedOut, state)
        }

    @Test
    fun `changing the theme persists through UpdateSettingsUseCase and updates state immediately`() =
        runTest {
            val vm = viewModel()

            vm.onThemeChanged(AppTheme.DARK)

            val state = vm.state.value
            check(state is SettingsUiState.Content)
            assertEquals(AppTheme.DARK, state.settings.theme)
            assertFalse(state.isSaving)
            val stored = (settingsRepository.getByUserId(USER) as AppResult.Success).value
            assertEquals(AppTheme.DARK, stored?.theme)
        }

    @Test
    fun `a failed field save surfaces errorMessage without discarding the optimistic value`() =
        runTest {
            val vm = viewModel()
            settingsRepository.upsertResult = AppResult.Failure(AppError.Database(message = "disk full"))

            vm.onNotificationsEnabledChanged(false)

            val state = vm.state.value
            check(state is SettingsUiState.Content)
            assertEquals(false, state.settings.notificationsEnabled)
            assertEquals("disk full", state.errorMessage)
        }

    @Test
    fun `exporting emits ExportReady with a JSON string naming the exported settings`() =
        // UnconfinedTestDispatcher for the test body itself, not just setMain - same reasoning
        // TodayViewModelTest's own CompletionFailed test gives for why a bare runTest { } loses
        // a SharedFlow emission that races a plain launch { } collector.
        runTest(UnconfinedTestDispatcher()) {
            val vm = viewModel()
            var receivedEvent: SettingsEvent? = null
            val job = launch { receivedEvent = vm.events.first() }

            vm.onExportDataClick()

            check(receivedEvent is SettingsEvent.ExportReady)
            val content = vm.state.value
            check(content is SettingsUiState.Content)
            assertFalse(content.isExporting)
            val parsed = Json.parseToJsonElement((receivedEvent as SettingsEvent.ExportReady).json).jsonObject
            assertTrue(parsed.containsKey("exportedAt"))
            assertTrue(parsed.containsKey("settings"))
            job.cancel()
        }

    @Test
    fun `sign out on success calls AuthRepository exactly once and leaves no error message`() =
        runTest {
            val vm = viewModel()

            vm.onSignOutClick()

            assertEquals(1, authRepository.signOutCallCount)
            val state = vm.state.value
            check(state is SettingsUiState.Content)
            assertEquals(null, state.errorMessage)
        }

    @Test
    fun `a failed sign out surfaces errorMessage rather than failing silently`() =
        runTest {
            val vm = viewModel()
            authRepository.signOutResult = AppResult.Failure(AppError.Network(message = "offline"))

            vm.onSignOutClick()

            val state = vm.state.value
            check(state is SettingsUiState.Content)
            assertEquals("offline", state.errorMessage)
        }

    @Test
    fun `delete account click shows confirmation, dismiss hides it without deleting anything`() =
        runTest {
            val vm = viewModel()

            vm.onDeleteAccountClick()
            check((vm.state.value as SettingsUiState.Content).showDeleteAccountConfirmation)

            vm.onDeleteAccountDismissed()

            val state = vm.state.value
            check(state is SettingsUiState.Content)
            assertFalse(state.showDeleteAccountConfirmation)
            assertEquals(0, authRepository.deleteAccountCallCount)
        }

    @Test
    fun `confirming delete account calls DeleteAccountUseCase and clears isDeletingAccount on success`() =
        runTest {
            val vm = viewModel()
            vm.onDeleteAccountClick()

            vm.onDeleteAccountConfirmed()

            val state = vm.state.value
            check(state is SettingsUiState.Content)
            assertFalse(state.isDeletingAccount)
            assertFalse(state.showDeleteAccountConfirmation)
            assertEquals(1, authRepository.deleteAccountCallCount)
            assertEquals(1, localDataEraser.eraseAllCallCount)
        }

    @Test
    fun `a failed account deletion surfaces errorMessage and never erases local data`() =
        runTest {
            val vm = viewModel()
            authRepository.deleteAccountResult = AppResult.Failure(AppError.Network(message = "offline"))
            vm.onDeleteAccountClick()

            vm.onDeleteAccountConfirmed()

            val state = vm.state.value
            check(state is SettingsUiState.Content)
            assertEquals("offline", state.errorMessage)
            assertEquals(0, localDataEraser.eraseAllCallCount)
        }

    // DEV-030 review fix (adversarial reviewer, MEDIUM): two click events delivered before
    // Compose recomposes the disabled button must still only run the irreversible action once.
    // StandardTestDispatcher (not the suite's default Unconfined) so the launched coroutine is
    // genuinely still pending, not already finished, when the second call's guard runs.
    @Test
    fun `a double-tap on Delete Account confirm only calls DeleteAccountUseCase once`() =
        runTest {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            val vm = viewModel()
            // Lets the ViewModel's own init{} load Settings (Loading -> Content) before any
            // click handler runs - otherwise every one of them hits the `as? Content ?: return`
            // guard and does nothing, since StandardTestDispatcher queues rather than runs it.
            runCurrent()
            vm.onDeleteAccountClick()

            vm.onDeleteAccountConfirmed()
            vm.onDeleteAccountConfirmed()
            advanceUntilIdle()

            assertEquals(1, authRepository.deleteAccountCallCount)
        }

    @Test
    fun `a double-tap on Sign Out only calls AuthRepository signOut once`() =
        runTest {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            val vm = viewModel()
            runCurrent()

            vm.onSignOutClick()
            vm.onSignOutClick()
            advanceUntilIdle()

            assertEquals(1, authRepository.signOutCallCount)
        }

    @Test
    fun `a double-tap on Export only emits ExportReady once`() =
        runTest {
            Dispatchers.setMain(StandardTestDispatcher(testScheduler))
            val vm = viewModel()
            val received = mutableListOf<SettingsEvent>()
            val job = launch { vm.events.toList(received) }
            runCurrent()

            vm.onExportDataClick()
            vm.onExportDataClick()
            advanceUntilIdle()

            assertEquals(1, received.size)
            job.cancel()
        }
}
