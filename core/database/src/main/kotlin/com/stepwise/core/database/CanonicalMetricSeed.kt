package com.stepwise.core.database

import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * The 6 canonical [Metric][com.stepwise.core.model.Metric] catalog rows named in `DATA_MODEL.md`
 * ("A catalog of measurable dimensions... `duration_minutes, distance_km, count, pages,
 * amount_minor_units ..., weight_kg`") and already seeded server-side by
 * `supabase/migrations/0002_canonical_schema.sql`'s own `insert into metrics` statement.
 *
 * **Why this exists at all**: `metrics` is a global, unowned reference catalog (`Metric.kt`'s own
 * KDoc) with no local seeding and no sync-pull path anywhere in `:data`/`:core:network` (confirmed
 * by reading every sync mapper - only `Session`/`SessionMetricValue` have one; there is no generic
 * "pull every row changed since X" client, only `PostgrestSyncClient.fetchById`/`upsert`/
 * `insert`/`compareAndSwapUpdate`). That means a device's local `metrics` table was, until this
 * fix, *always* empty - [HabitFormViewModel.save]'s own `metricId == null` check then always
 * failed, since [MetricPicker] (`HabitFormScreen.kt`) had zero rows to ever offer, on every
 * install, with no error message explaining why (a user-reported dead end: creating a Habit with
 * any target value "just doesn't save"). Fixed by seeding these 6 rows locally - and these exact
 * same 6 ids are now also hardcoded into `supabase/migrations/0002_canonical_schema.sql`'s own
 * `insert into metrics` statement (no more `gen_random_uuid()` there), **not** independently of
 * the server side: `SessionMetricValueSyncMapper.kt` pushes a `metricId` straight through as the
 * `session_metric_values.metric_id` foreign key, with no id-translation step anywhere in `:data`,
 * so a locally-seeded Metric can only ever be referenced by a pushed Session if both sides already
 * agree on its id - there is no pull/reconciliation mechanism to reconcile two different ids after
 * the fact. Changing the Postgres migration's ids was safe (not a live-data backfill) only because
 * that migration had never run against a live Supabase project yet (`PROJECT_STATE.md`'s DEV-007
 * entry) - a real catalog table that already had live rows under different, server-assigned ids
 * would need actual reconciliation work instead, not this shortcut.
 *
 * [MIGRATION_10_11] runs this for an existing install upgrading from an older schema version;
 * [CanonicalMetricSeedCallback] runs the identical statement for a brand-new install, since Room
 * never invokes a [Migration][androidx.room.migration.Migration] when it creates a fresh database
 * at the current version - only [RoomDatabase.Callback][androidx.room.RoomDatabase.Callback]'s
 * `onCreate` fires in that case.
 */
private val CANONICAL_METRICS: List<Triple<String, String, String>> =
    listOf(
        Triple("a9bdd078-f81b-49b3-8ac8-e8fb48ff2eb2", "duration_minutes", "min"),
        Triple("33a46e7f-f44b-48fd-b9f0-a7f4c1e550ab", "distance_km", "km"),
        Triple("4a0b5889-fa1a-4064-afa1-9e143d87cfea", "count", "count"),
        Triple("e4e1b053-ddf5-4853-8e89-87ddd1f6a77c", "pages", "pages"),
        Triple("9cdfcd6f-c393-41cc-8d82-c828968759a8", "amount_minor_units", "minor_units"),
        Triple("1bb07bbe-615f-48fb-8b0f-090519057dfb", "weight_kg", "kg"),
    )

/** Exposed for tests asserting both seeding paths actually populate `metrics` (not just compile). */
internal val CANONICAL_METRIC_KEYS: Set<String> = CANONICAL_METRICS.map { it.second }.toSet()

/**
 * `INSERT OR IGNORE` (not plain `INSERT`) so this is safe to run more than once against the same
 * database - a defensive property neither of this file's two call sites currently relies on (each
 * is a once-only hook), but worth having rather than assuming.
 */
internal fun seedCanonicalMetrics(db: SupportSQLiteDatabase) {
    for ((id, key, canonicalUnit) in CANONICAL_METRICS) {
        db.execSQL(
            "INSERT OR IGNORE INTO `metrics` (`id`, `key`, `canonicalUnit`) VALUES (?, ?, ?)",
            arrayOf(id, key, canonicalUnit),
        )
    }
}

/**
 * Registered via `Room.databaseBuilder(...).addCallback(CanonicalMetricSeedCallback())`
 * ([DatabaseModule][com.stepwise.app.di] in `:app`) - `onCreate` fires exactly once, the moment
 * Room creates a brand-new database file (a fresh install), which is the one case
 * [MIGRATION_10_11] above can never cover (Room builds a fresh database directly from the
 * `@Entity` list at the current version; it never runs a [androidx.room.migration.Migration] for
 * a database that didn't already exist).
 */
class CanonicalMetricSeedCallback : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        super.onCreate(db)
        seedCanonicalMetrics(db)
    }
}
