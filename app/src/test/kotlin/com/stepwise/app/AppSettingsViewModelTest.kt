package com.stepwise.app

import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBusImpl
import com.stepwise.core.common.FakeClock
import com.stepwise.core.model.AppTheme
import com.stepwise.core.model.Settings
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UnitSystem
import com.stepwise.core.model.UserId
import com.stepwise.core.model.WidgetDetailLevel
import com.stepwise.domain.fake.FakeAuthRepository
import com.stepwise.domain.fake.FakeSettingsRepository
import com.stepwise.domain.usecase.GetSettingsUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_000_000)
private val USER = UserId("user-1")

class AppSettingsViewModelTest {
    private val authRepository = FakeAuthRepository()
    private val settingsRepository = FakeSettingsRepository()
    private val domainEventBus = DomainEventBusImpl()
    private val getSettingsUseCase = GetSettingsUseCase(settingsRepository, FakeClock(NOW))

    @BeforeEach
    fun setMainDispatcher() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun resetMainDispatcher() = Dispatchers.resetMain()

    private fun settingsWith(theme: AppTheme) =
        Settings(
            userId = USER,
            language = "en",
            units = UnitSystem.METRIC,
            currency = "USD",
            theme = theme,
            notificationsEnabled = true,
            widgetDetailLevel = WidgetDetailLevel.FULL,
            sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
        )

    // DEV-030 review fix (design/user-flow CRITICAL): AppTheme was persisted but never read back.
    @Test
    fun `reads the signed-in user's theme on sign-in`() =
        runTest(UnconfinedTestDispatcher()) {
            settingsRepository.seed(settingsWith(AppTheme.DARK))
            val viewModel = AppSettingsViewModel(authRepository, getSettingsUseCase, domainEventBus)

            authRepository.setUserId(USER)

            assertEquals(AppTheme.DARK, viewModel.theme.value)
        }

    @Test
    fun `defaults to SYSTEM before any user is signed in`() =
        runTest(UnconfinedTestDispatcher()) {
            val viewModel = AppSettingsViewModel(authRepository, getSettingsUseCase, domainEventBus)

            assertEquals(AppTheme.SYSTEM, viewModel.theme.value)
        }

    // DEV-030 review fix (user-flow CRITICAL, widget-privacy mirror): a theme change made in
    // Settings must take effect in this same process, not only after the next cold start.
    @Test
    fun `re-reads theme when Settings publishes DomainEvent DataChanged`() =
        runTest(UnconfinedTestDispatcher()) {
            settingsRepository.seed(settingsWith(AppTheme.LIGHT))
            val viewModel = AppSettingsViewModel(authRepository, getSettingsUseCase, domainEventBus)
            authRepository.setUserId(USER)
            assertEquals(AppTheme.LIGHT, viewModel.theme.value)

            settingsRepository.seed(settingsWith(AppTheme.DARK))
            domainEventBus.publish(DomainEvent.DataChanged("Settings"))

            assertEquals(AppTheme.DARK, viewModel.theme.value)
        }

    @Test
    fun `ignores a DomainEvent for a different entity kind`() =
        runTest(UnconfinedTestDispatcher()) {
            settingsRepository.seed(settingsWith(AppTheme.LIGHT))
            val viewModel = AppSettingsViewModel(authRepository, getSettingsUseCase, domainEventBus)
            authRepository.setUserId(USER)

            settingsRepository.seed(settingsWith(AppTheme.DARK))
            domainEventBus.publish(DomainEvent.DataChanged("Session"))

            assertEquals(AppTheme.LIGHT, viewModel.theme.value)
        }
}
