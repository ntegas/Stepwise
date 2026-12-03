package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.model.AppTheme
import com.stepwise.core.model.Settings
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UnitSystem
import com.stepwise.core.model.UserId
import com.stepwise.core.model.WidgetDetailLevel
import com.stepwise.domain.repository.SettingsRepository

private const val DEFAULT_SYNC_VERSION = 0

/**
 * Reads a user's [Settings], defaulting rather than failing when no row exists yet (`ADR-021`)
 * - every account has Settings conceptually from the moment it's created, even before anything
 * ever calls [UpdateSettingsUseCase]. Defaulting needs [Clock], so it lives here rather than in
 * [SettingsRepository] itself, matching this project's existing `:data` (thin persistence) /
 * `:domain` (policy) split.
 */
class GetSettingsUseCase(
    private val settingsRepository: SettingsRepository,
    private val clock: Clock,
) {
    suspend fun execute(userId: UserId): AppResult<Settings> =
        settingsRepository.getByUserId(userId).map { it ?: defaultSettings(userId) }

    private fun defaultSettings(userId: UserId) =
        Settings(
            userId = userId,
            language = Settings.DEFAULT_LANGUAGE,
            units = UnitSystem.METRIC,
            currency = Settings.DEFAULT_CURRENCY,
            theme = AppTheme.SYSTEM,
            notificationsEnabled = true,
            widgetDetailLevel = WidgetDetailLevel.FULL,
            sync = SyncMetadata(updatedAt = clock.now(), version = DEFAULT_SYNC_VERSION, deletedAt = null),
        )
}

/**
 * Writes a user's [Settings] - preserves the existing row's own `sync.version` unchanged (only
 * [SyncMetadata.updatedAt] is refreshed), the same convention [EditSessionUseCase] already
 * applies: `version` only ever legitimately advances via a server-confirmed push, never a local
 * guess.
 */
class UpdateSettingsUseCase(
    private val settingsRepository: SettingsRepository,
    private val clock: Clock,
    private val domainEventBus: DomainEventBus,
) {
    suspend fun execute(settings: Settings): AppResult<Unit> =
        settingsRepository
            .upsert(settings.copy(sync = settings.sync.copy(updatedAt = clock.now())))
            .onSuccess { domainEventBus.publish(DomainEvent.DataChanged(entityKind = "Settings")) }
}
