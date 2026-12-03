package com.stepwise.core.model

/**
 * A user's own preferences (`/PRODUCT_CANON.md` §58, `ADR-021`, DEV-030) — exactly one row per
 * [UserId], never a separate client-generated id, since this entity is always 1:1 with the
 * account (`settings.user_id` *is* the `auth.users.id` on the Postgres side, `/DATA_MODEL.md`). Syncs
 * via the already-decided "low-risk scalar metadata" last-write-wins tier (`/ARCHITECTURE.md`
 * §9) - **CANONICAL** except [sync]. [sync] carries no meaningful [SyncMetadata.deletedAt]
 * state of its own (a `settings` row has no soft-delete concept - there is no "delete my
 * settings but keep my account"); it is removed only by cascade when the owning account is
 * hard-deleted (`ADR-021`'s account-deletion mechanism).
 *
 * §58 names ten items; only the eight genuinely stored here. "Account" (Sign Out / Delete
 * Account) is an action, not state, and "Backup/Sync configuration" is a read-only display of
 * `:core:sync`'s own existing state - neither is a field on this entity (see `ADR-021`).
 */
data class Settings(
    val userId: UserId,
    val language: String,
    val units: UnitSystem,
    val currency: String,
    val theme: AppTheme,
    val notificationsEnabled: Boolean,
    val widgetDetailLevel: WidgetDetailLevel,
    val sync: SyncMetadata,
) {
    companion object {
        const val DEFAULT_LANGUAGE = "en"
        const val DEFAULT_CURRENCY = "USD"
    }
}

/**
 * Display/measurement unit preference (§58) - converts stored canonical units
 * (`/DATA_MODEL.md` §69) at the UI boundary only.
 */
enum class UnitSystem {
    METRIC,
    IMPERIAL,
}

/** App-wide theme preference (§58). [SYSTEM] follows the OS day/night setting rather than a fixed choice. */
enum class AppTheme {
    LIGHT,
    DARK,
    SYSTEM,
}

/**
 * How much detail the Home Screen Widget shows (`/ARCHITECTURE.md` §19.11, deferred at DEV-028
 * by `ADR-020`, closed here) - a coarse per-account default, not per-Goal: hiding a sensitive
 * Goal's exact numbers (e.g. a Financial or Weight Goal) even though the same data is fully
 * visible inside the authenticated App.
 */
enum class WidgetDetailLevel {
    FULL,
    HIDE_SENSITIVE_VALUES,
}
