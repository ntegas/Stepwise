package com.stepwise.core.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Adds the `outbox` table (DEV-008, [OutboxEntryEntity]) — additive only, no existing table
 * touched, so no data-loss risk on this one. Column list/types/primary key hand-written here
 * must match Room's own generated schema for [OutboxEntryEntity] exactly (`attemptCount`'s
 * Kotlin default of `0` is a construction-time default only — Room does not emit a SQL-level
 * `DEFAULT` clause for it, so none is written here either).
 *
 * Declared before [STEPWISE_DATABASE_MIGRATIONS] below, not just as a style choice — Kotlin
 * initializes top-level properties in a file in textual order, so [STEPWISE_DATABASE_MIGRATIONS]
 * referencing this one before its own declaration is a real compile error ("Variable
 * 'MIGRATION_1_2' must be initialized"), caught by CI, not a flake (fixed during DEV-008 by
 * reordering rather than by any other workaround).
 *
 * **Not yet independently verified against Room's real generated schema** — this sandbox has no
 * Android SDK and cannot run KSP to produce `core/database/schemas/2.json` locally (the CI
 * artifact-upload step added this round is meant to let a future session capture and commit it,
 * so a real `MigrationTestHelper` test becomes possible — that test does not exist yet; tracked
 * explicitly in `/PROJECT_STATE.md`'s VERIFICATION DEBT rather than claimed here as already done).
 */
val MIGRATION_1_2 =
    object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `outbox` (
                    `tableName` TEXT NOT NULL,
                    `entityId` TEXT NOT NULL,
                    `payload` TEXT NOT NULL,
                    `expectedVersion` INTEGER,
                    `isProgressAffecting` INTEGER NOT NULL,
                    `ownerUserId` TEXT NOT NULL,
                    `createdAt` INTEGER NOT NULL,
                    `attemptCount` INTEGER NOT NULL,
                    `lastError` TEXT,
                    PRIMARY KEY(`tableName`, `entityId`)
                )
                """.trimIndent(),
            )
        }
    }

/**
 * Adds a unique index on `goal_activity_links(sourceType, sourceId, goalId, metricId)` (DEV-012,
 * [GoalActivityLinkEntity]'s own `indices` list) — mirrors Postgres's own
 * `goal_activity_links_unique` constraint locally, a backstop against the exact duplicate-link
 * TOCTOU race the adversarial review found ([GoalActivityLinkRepositoryImpl.insertIfNotDuplicate]'s
 * own KDoc has the full exploit/fix). Additive only (an index, not a column), no data-loss risk;
 * `IF NOT EXISTS` matches Room's own generated-index idiom.
 */
val MIGRATION_2_3 =
    object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS " +
                    "`index_goal_activity_links_sourceType_sourceId_goalId_metricId` " +
                    "ON `goal_activity_links` (`sourceType`, `sourceId`, `goalId`, `metricId`)",
            )
        }
    }

/**
 * Adds a composite index on `sessions(userId, date)` (DEV-024, [SessionEntity]'s own `indices`
 * list) — `/ARCHITECTURE.md` §22 names this exact index for the new paginated History query
 * ([SessionDao.pagedHistory]), which filters by `userId` and sorts/filters by `date` together for
 * the first time. Additive only (an index, not a column), no data-loss risk; `IF NOT EXISTS`
 * matches Room's own generated-index idiom, same as [MIGRATION_2_3] above.
 */
val MIGRATION_3_4 =
    object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_sessions_userId_date` ON `sessions` (`userId`, `date`)",
            )
        }
    }

/**
 * Adds the nullable `startedAt`/`pausedAt` columns to `sessions` (DEV-026, [SessionEntity]'s own
 * new fields) — closing the gap found while scoping Timer: `ADR-012`/`ARCHITECTURE.md` §19.8
 * already assumed `startedAt` existed on `Session`, but no migration had ever added it.
 * Additive-only (two nullable `INTEGER` columns, Room's own [Converters.instantToEpochMillis]
 * representation for `Instant?`), so every pre-existing row reads back `null` for both — no
 * data-loss risk, matching every other migration in this file.
 */
val MIGRATION_4_5 =
    object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `sessions` ADD COLUMN `startedAt` INTEGER")
            db.execSQL("ALTER TABLE `sessions` ADD COLUMN `pausedAt` INTEGER")
        }
    }

/**
 * Adds the `reminders` table ([ReminderEntity]) and the nullable `reminderId` column on `habits`
 * (DEV-027, `ADR-019`) - `Task.reminderId` already existed on `tasks` since DEV-013's own
 * schema, but DEV-027's scoping pass found `Habit` had never actually gained the matching field
 * `/DATA_MODEL.md`'s `reminders.owner_type (task|habit)` sketch always implied it should have.
 * Additive-only (a new table; one new nullable `TEXT` column on an existing table), so every
 * pre-existing `habits` row reads back `reminderId = null` - no data-loss risk, matching every
 * other migration in this file.
 */
val MIGRATION_5_6 =
    object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `reminders` (
                    `id` TEXT NOT NULL,
                    `userId` TEXT NOT NULL,
                    `ownerType` TEXT NOT NULL,
                    `ownerId` TEXT NOT NULL,
                    `minutesBefore` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL,
                    `version` INTEGER NOT NULL,
                    `deletedAt` INTEGER,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_reminders_userId` ON `reminders` (`userId`)")
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_reminders_ownerType_ownerId` " +
                    "ON `reminders` (`ownerType`, `ownerId`)",
            )
            db.execSQL("ALTER TABLE `habits` ADD COLUMN `reminderId` TEXT")
        }
    }

/**
 * Adds the `widget_configurations` table ([WidgetConfigurationEntity], DEV-028,
 * `ARCHITECTURE.md` §19.10) - a brand-new table, so this migration touches nothing existing;
 * no data-loss risk, matching every other migration in this file. No `sync`/`version`/
 * `deletedAt` columns, unlike [MIGRATION_5_6]'s `reminders` table above - a widget placement is
 * local-only and never synced, so it carries none of the usual sync-metadata columns at all.
 */
val MIGRATION_6_7 =
    object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `widget_configurations` (
                    `appWidgetId` INTEGER NOT NULL,
                    `scope` TEXT NOT NULL,
                    `scopeEntityId` TEXT,
                    `itemCount` INTEGER NOT NULL,
                    `markDoneEnabled` INTEGER NOT NULL,
                    `startTimerEnabled` INTEGER NOT NULL,
                    PRIMARY KEY(`appWidgetId`)
                )
                """.trimIndent(),
            )
        }
    }

/**
 * `settings` (`ADR-021`, DEV-030) - unlike [MIGRATION_6_7]'s `widget_configurations`, this one
 * DOES carry the usual sync-metadata columns (`updatedAt`/`version`/`deletedAt`): a Settings row
 * syncs via the already-decided "low-risk scalar metadata" last-write-wins tier
 * (`/ARCHITECTURE.md` §9), it just never actually gets `deletedAt` set in practice (no
 * soft-delete concept of its own, `/DATA_MODEL.md`'s `settings` section) - the column still
 * exists so this entity needs no special-cased mapper shape.
 */
val MIGRATION_7_8 =
    object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `settings` (
                    `userId` TEXT NOT NULL,
                    `language` TEXT NOT NULL,
                    `units` TEXT NOT NULL,
                    `currency` TEXT NOT NULL,
                    `theme` TEXT NOT NULL,
                    `notificationsEnabled` INTEGER NOT NULL,
                    `widgetDetailLevel` TEXT NOT NULL,
                    `updatedAt` INTEGER NOT NULL,
                    `version` INTEGER NOT NULL,
                    `deletedAt` INTEGER,
                    PRIMARY KEY(`userId`)
                )
                """.trimIndent(),
            )
        }
    }

/** Adds local composition history without rewriting any existing execution data (ADR-023). */
val MIGRATION_8_9 =
    object : Migration(8, 9) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `compositions` (
                    `userId` TEXT NOT NULL,
                    `id` TEXT NOT NULL,
                    `kind` TEXT NOT NULL,
                    PRIMARY KEY(`userId`, `id`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `composition_revisions` (
                    `userId` TEXT NOT NULL,
                    `compositionId` TEXT NOT NULL,
                    `effectiveOn` INTEGER NOT NULL,
                    `title` TEXT NOT NULL,
                    PRIMARY KEY(`userId`, `compositionId`, `effectiveOn`),
                    FOREIGN KEY(`userId`, `compositionId`) REFERENCES `compositions`(`userId`, `id`) ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `composition_placements` (
                    `userId` TEXT NOT NULL,
                    `compositionId` TEXT NOT NULL,
                    `effectiveOn` INTEGER NOT NULL,
                    `id` TEXT NOT NULL,
                    `position` INTEGER NOT NULL,
                    `sourceType` TEXT NOT NULL,
                    `sourceId` TEXT NOT NULL,
                    `recurrenceRuleId` TEXT,
                    `pattern` TEXT,
                    `startsOn` INTEGER,
                    `endsOn` INTEGER,
                    `time` INTEGER,
                    PRIMARY KEY(`userId`, `compositionId`, `effectiveOn`, `id`),
                    FOREIGN KEY(`userId`, `compositionId`, `effectiveOn`)
                        REFERENCES `composition_revisions`(`userId`, `compositionId`, `effectiveOn`) ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE UNIQUE INDEX IF NOT EXISTS `index_composition_placement_order`
                ON `composition_placements` (`userId`, `compositionId`, `effectiveOn`, `position`)
                """.trimIndent(),
            )
        }
    }

/** Records local bulk undo eligibility without changing existing Session or occurrence rows. */
val MIGRATION_9_10 =
    object : Migration(9, 10) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `composition_undo` (
                    `userId` TEXT NOT NULL,
                    `batchId` TEXT NOT NULL,
                    `sessionId` TEXT NOT NULL,
                    `occurrenceId` TEXT,
                    `occurrenceExisted` INTEGER NOT NULL,
                    `invalidated` INTEGER NOT NULL,
                    `undone` INTEGER NOT NULL,
                    PRIMARY KEY(`userId`, `batchId`, `sessionId`)
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_composition_undo_userId_sessionId` " +
                    "ON `composition_undo` (`userId`, `sessionId`)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_composition_undo_occurrenceId` " +
                    "ON `composition_undo` (`occurrenceId`)",
            )
        }
    }

/**
 * Seeds the 6 canonical [Metric][com.stepwise.core.model.Metric] catalog rows for an existing
 * install upgrading from an older schema version - see [seedCanonicalMetrics]'s own KDoc
 * (`CanonicalMetricSeed.kt`) for why this table was always empty locally and why this is the
 * correct fix. No column/table shape changes - purely a data backfill into an already-existing
 * table, so no risk to any other row.
 */
val MIGRATION_10_11 =
    object : Migration(10, 11) {
        override fun migrate(db: SupportSQLiteDatabase) {
            seedCanonicalMetrics(db)
        }
    }

val MIGRATION_11_12 =
    object : Migration(11, 12) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE tasks ADD COLUMN stepsJson TEXT")
        }
    }

/** `skills`/`skill_sources` (`ADR-029`) - `DATA_MODEL.md` §105's shape, never built until now. */
val MIGRATION_12_13 =
    object : Migration(12, 13) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `skills` (
                    `id` TEXT NOT NULL,
                    `userId` TEXT NOT NULL,
                    `title` TEXT NOT NULL,
                    `updatedAt` INTEGER NOT NULL,
                    `version` INTEGER NOT NULL,
                    `deletedAt` INTEGER,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_skills_userId` ON `skills` (`userId`)")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `skill_sources` (
                    `id` TEXT NOT NULL,
                    `skillId` TEXT NOT NULL,
                    `sourceKind` TEXT NOT NULL,
                    `sourceId` TEXT NOT NULL,
                    `updatedAt` INTEGER NOT NULL,
                    `version` INTEGER NOT NULL,
                    `deletedAt` INTEGER,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_skill_sources_skillId` ON `skill_sources` (`skillId`)")
        }
    }

/** Older placements retain their schedule and start with time recording disabled. */
val MIGRATION_13_14 =
    object : Migration(13, 14) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE composition_placements ADD COLUMN timeTracking TEXT NOT NULL DEFAULT 'NONE'")
            db.execSQL("ALTER TABLE composition_placements ADD COLUMN plannedMinutes INTEGER")
        }
    }

val MIGRATION_14_15 =
    object : Migration(14, 15) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE compositions ADD COLUMN archived INTEGER NOT NULL DEFAULT 0")
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS routine_archive_periods (
                    userId TEXT NOT NULL,
                    compositionId TEXT NOT NULL,
                    archivedFrom INTEGER NOT NULL,
                    resumedOn INTEGER,
                    PRIMARY KEY(userId, compositionId, archivedFrom),
                    FOREIGN KEY(userId, compositionId) REFERENCES compositions(userId, id)
                        ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS routine_day_moves (
                    userId TEXT NOT NULL,
                    compositionId TEXT NOT NULL,
                    fromDate INTEGER NOT NULL,
                    toDate INTEGER NOT NULL,
                    title TEXT NOT NULL,
                    stepsJson TEXT NOT NULL,
                    PRIMARY KEY(userId, compositionId, fromDate),
                    FOREIGN KEY(userId, compositionId) REFERENCES compositions(userId, id)
                        ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )
            db.execSQL(
                "CREATE UNIQUE INDEX IF NOT EXISTS index_routine_day_moves_userId_compositionId_toDate " +
                    "ON routine_day_moves (userId, compositionId, toDate)",
            )
        }
    }

/** NAVIGATION_FIX_PROMPTS.md Block 2: a display-only Goal/List shortcut, set only at creation. */
val MIGRATION_15_16 =
    object : Migration(15, 16) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE compositions ADD COLUMN goalId TEXT DEFAULT NULL")
            db.execSQL("ALTER TABLE compositions ADD COLUMN projectId TEXT DEFAULT NULL")
        }
    }

/**
 * Every schema change from here on gets one named [Migration] appended to this array —
 * never a version bump with no matching migration, and never
 * [androidx.room.RoomDatabase.Builder.fallbackToDestructiveMigration] in a shipped build
 * (that would silently drop a user's local data on upgrade, forbidden by this project's
 * offline-first/no-data-loss posture, `/ARCHITECTURE.md` §8).
 */
val STEPWISE_DATABASE_MIGRATIONS: Array<Migration> =
    arrayOf(
        MIGRATION_1_2,
        MIGRATION_2_3,
        MIGRATION_3_4,
        MIGRATION_4_5,
        MIGRATION_5_6,
        MIGRATION_6_7,
        MIGRATION_7_8,
        MIGRATION_8_9,
        MIGRATION_9_10,
        MIGRATION_10_11,
        MIGRATION_11_12,
        MIGRATION_12_13,
        MIGRATION_13_14,
        MIGRATION_14_15,
        MIGRATION_15_16,
    )
