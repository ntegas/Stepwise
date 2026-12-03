package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBusImpl
import com.stepwise.core.common.FakeClock
import com.stepwise.core.model.AppTheme
import com.stepwise.core.model.Settings
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UnitSystem
import com.stepwise.core.model.UserId
import com.stepwise.core.model.WidgetDetailLevel
import com.stepwise.domain.fake.FakeSettingsRepository
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_000_000)
private val LATER = Instant.fromEpochMilliseconds(2_000_000)
private val USER = UserId("user-1")

class SettingsUseCasesTest {
    private val settingsRepository = FakeSettingsRepository()
    private val clock = FakeClock(NOW)
    private val domainEventBus = DomainEventBusImpl()
    private val getSettings = GetSettingsUseCase(settingsRepository, clock)
    private val updateSettings = UpdateSettingsUseCase(settingsRepository, clock, domainEventBus)

    @Test
    fun `reading Settings for a user with no stored row returns the default rather than failing`() =
        runTest {
            val result = getSettings.execute(USER)

            check(result is AppResult.Success)
            assertEquals(UnitSystem.METRIC, result.value.units)
            assertEquals(AppTheme.SYSTEM, result.value.theme)
            assertEquals(WidgetDetailLevel.FULL, result.value.widgetDetailLevel)
            assertEquals(true, result.value.notificationsEnabled)
        }

    @Test
    fun `reading Settings after it was written returns the stored values, not the default`() =
        runTest {
            val stored =
                Settings(
                    userId = USER,
                    language = "ru",
                    units = UnitSystem.METRIC,
                    currency = "RUB",
                    theme = AppTheme.DARK,
                    notificationsEnabled = false,
                    widgetDetailLevel = WidgetDetailLevel.HIDE_SENSITIVE_VALUES,
                    sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
                )
            settingsRepository.seed(stored)

            val result = getSettings.execute(USER)

            check(result is AppResult.Success)
            assertEquals(stored, result.value)
        }

    @Test
    fun `updating Settings refreshes updatedAt but preserves the existing sync version unchanged`() =
        runTest {
            val stored =
                Settings(
                    userId = USER,
                    language = "en",
                    units = UnitSystem.METRIC,
                    currency = "USD",
                    theme = AppTheme.SYSTEM,
                    notificationsEnabled = true,
                    widgetDetailLevel = WidgetDetailLevel.FULL,
                    sync = SyncMetadata(updatedAt = NOW, version = 3, deletedAt = null),
                )
            settingsRepository.seed(stored)
            clock.advanceTo(LATER)
            val edited = stored.copy(theme = AppTheme.DARK)

            val result = updateSettings.execute(edited)

            check(result is AppResult.Success)
            val reloaded = (getSettings.execute(USER) as AppResult.Success).value
            assertEquals(AppTheme.DARK, reloaded.theme)
            assertEquals(LATER, reloaded.sync.updatedAt)
            assertEquals(3, reloaded.sync.version)
        }

    // DEV-030 review fix: the Home Screen Widget's privacy toggle (WidgetDetailLevel) only
    // redraws in reaction to this event (WidgetRefreshCoordinator) - without it, a user's
    // privacy choice wouldn't take effect until the widget's own periodic update.
    @Test
    fun `updating Settings publishes DomainEvent DataChanged`() =
        runTest {
            val stored =
                Settings(
                    userId = USER,
                    language = "en",
                    units = UnitSystem.METRIC,
                    currency = "USD",
                    theme = AppTheme.SYSTEM,
                    notificationsEnabled = true,
                    widgetDetailLevel = WidgetDetailLevel.FULL,
                    sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
                )
            settingsRepository.seed(stored)
            val received = mutableListOf<DomainEvent>()
            val collector = launch { domainEventBus.events.toList(received) }
            runCurrent()

            val edited = stored.copy(widgetDetailLevel = WidgetDetailLevel.HIDE_SENSITIVE_VALUES)
            val result = updateSettings.execute(edited)
            runCurrent()

            check(result is AppResult.Success)
            assertEquals(listOf(DomainEvent.DataChanged("Settings")), received)
            collector.cancel()
        }
}
