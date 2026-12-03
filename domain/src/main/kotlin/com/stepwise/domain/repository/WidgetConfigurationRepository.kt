package com.stepwise.domain.repository

import com.stepwise.core.common.AppResult
import com.stepwise.core.model.WidgetConfiguration

/**
 * [WidgetConfiguration] persistence (DEV-028, `ARCHITECTURE.md` §19.10) - local-only, never
 * synced: a widget's own placement/configuration is per-device arrangement, not account data
 * with cross-device meaning, so this interface (unlike every other repository in `:domain`) has
 * no `:core:network` involvement at all, not even behind an outbox.
 *
 * [getOrDefault] never returns a missing-row error - v1 ships one implicit default
 * ([WidgetConfiguration.default], `ADR-020`) for any `appWidgetId` with no stored row, since no
 * configuration UI exists yet to have written one; it can still surface [AppResult.Failure] for
 * a genuine Room I/O error, the same as every other repository in this codebase.
 * [upsert]/[delete] exist for that future configuration screen to call - nothing in this task's
 * own render path calls either.
 */
interface WidgetConfigurationRepository {
    suspend fun getOrDefault(appWidgetId: Int): AppResult<WidgetConfiguration>

    suspend fun upsert(configuration: WidgetConfiguration): AppResult<Unit>

    suspend fun delete(appWidgetId: Int): AppResult<Unit>
}
