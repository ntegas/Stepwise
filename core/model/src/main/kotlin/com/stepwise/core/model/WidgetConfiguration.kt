package com.stepwise.core.model

/**
 * What one placed Home Screen Widget instance shows (`/ARCHITECTURE.md` §19.10, DEV-028) — keyed
 * by Android's own `appWidgetId`, never synced to the backend: a widget's placement is per-device
 * arrangement, not account data with cross-device meaning (a widget on a tablet and one on a
 * phone are physically different placements). **Not** [SyncMetadata]-bearing for exactly that
 * reason - this is the one entity in this codebase with no `sync`/`version`/`updatedAt` at all.
 *
 * **v1 ships a single implicit default** (`scope = `[WidgetScope.Today]`, `[itemCount]`/`
 * [enabledQuickActions]` at their own defaults) **with no configuration UI** (`ADR-020`) - every
 * field below is real, stored schema, not a placeholder, so a future configuration screen needs
 * no migration to start writing real per-instance values; it just starts calling
 * [com.stepwise.domain.repository.WidgetConfigurationRepository.upsert] where nothing does today.
 */
data class WidgetConfiguration(
    val appWidgetId: Int,
    val scope: WidgetScope,
    val itemCount: Int,
    val enabledQuickActions: Set<WidgetQuickAction>,
) {
    companion object {
        const val DEFAULT_ITEM_COUNT = 5

        /** v1's one implicit default (`ADR-020`) - never written to Room, only returned when no row exists yet. */
        fun default(appWidgetId: Int): WidgetConfiguration =
            WidgetConfiguration(
                appWidgetId = appWidgetId,
                scope = WidgetScope.Today,
                itemCount = DEFAULT_ITEM_COUNT,
                enabledQuickActions = WidgetQuickAction.entries.toSet(),
            )
    }
}

/**
 * `/ARCHITECTURE.md` §19.10's own four named scopes - [ForActivity]/[ForGoal] exist here as real,
 * storable schema per that section's "the schema already supports per-instance configuration"
 * requirement, even though no configuration UI constructs either in v1 (`ADR-020`); only
 * [Today] is ever actually read by `:feature:widget`'s render step this task builds.
 */
sealed class WidgetScope {
    data object Today : WidgetScope()

    data object FocusOnly : WidgetScope()

    data class ForActivity(
        val activityId: ActivityId,
    ) : WidgetScope()

    data class ForGoal(
        val goalId: GoalId,
    ) : WidgetScope()
}

/** The Widget's own `ActionCallback` set (DEV-028) - the same Use Cases the App's own tap targets call. */
enum class WidgetQuickAction {
    MARK_DONE,
    START_TIMER,
}
