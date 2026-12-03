package com.stepwise.data.repository

import com.stepwise.core.common.AppResult
import com.stepwise.core.database.WidgetConfigurationDao
import com.stepwise.core.database.toDomain
import com.stepwise.core.database.toEntity
import com.stepwise.core.model.WidgetConfiguration
import com.stepwise.data.runCatchingDatabaseCall
import com.stepwise.domain.repository.WidgetConfigurationRepository

/**
 * Local-only, no outbox enqueue at all - the one repository in this codebase with zero
 * `:core:network` involvement, matching [WidgetConfigurationRepository]'s own KDoc.
 */
class WidgetConfigurationRepositoryImpl(
    private val dao: WidgetConfigurationDao,
) : WidgetConfigurationRepository {
    override suspend fun getOrDefault(appWidgetId: Int): AppResult<WidgetConfiguration> =
        runCatchingDatabaseCall { dao.getById(appWidgetId)?.toDomain() ?: WidgetConfiguration.default(appWidgetId) }

    override suspend fun upsert(configuration: WidgetConfiguration): AppResult<Unit> =
        runCatchingDatabaseCall { dao.upsert(configuration.toEntity()) }

    override suspend fun delete(appWidgetId: Int): AppResult<Unit> = runCatchingDatabaseCall { dao.delete(appWidgetId) }
}
