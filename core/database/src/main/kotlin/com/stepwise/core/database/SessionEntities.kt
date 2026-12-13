package com.stepwise.core.database

import androidx.paging.PagingSource
import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SessionMetricValue
import com.stepwise.core.model.SessionMetricValueId
import com.stepwise.core.model.UserId
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate
import kotlin.time.Instant

@Entity(
    tableName = "sessions",
    indices = [
        Index("userId"),
        Index(value = ["sourceType", "sourceId"]),
        Index("clientEventId", unique = true),
        // DEV-024: ARCHITECTURE.md §22 names this exact composite index ("DB indexes on
        // (user_id, date) for sessions/tasks") for the History list's own date-range/pagination
        // query below - added now because this is the first query that actually filters and
        // sorts by (userId, date) together, not speculatively ahead of a real consumer.
        Index(value = ["userId", "date"]),
    ],
)
data class SessionEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val sourceType: ExecutableKind,
    val sourceId: String,
    val date: LocalDate,
    val status: ExecutionStatus,
    // A defense-in-depth submission marker, unique per user (concept §60) - NOT the idempotency
    // key (that's `id`, decision B4/ARCHITECTURE.md §19.4 - corrected here at DEV-009, see
    // Session.kt's own KDoc for the full reasoning).
    val clientEventId: String,
    val notes: String?,
    // Timer-only (DEV-026, ADR-012/ADR-018) - non-null only while status = IN_PROGRESS; see
    // Session.kt's own KDoc for the full field contract.
    val startedAt: Instant? = null,
    val pausedAt: Instant? = null,
    @Embedded val sync: SyncColumns,
)

fun SessionEntity.toDomain(): Session =
    Session(
        id = SessionId(id),
        userId = UserId(userId),
        sourceType = sourceType,
        sourceId = sourceId,
        date = date,
        status = status,
        clientEventId = clientEventId,
        notes = notes,
        startedAt = startedAt,
        pausedAt = pausedAt,
        sync = sync.toDomain(),
    )

fun Session.toEntity(): SessionEntity =
    SessionEntity(
        id = id.value,
        userId = userId.value,
        sourceType = sourceType,
        sourceId = sourceId,
        date = date,
        status = status,
        clientEventId = clientEventId,
        notes = notes,
        startedAt = startedAt,
        pausedAt = pausedAt,
        sync = sync.toColumns(),
    )

@Entity(tableName = "session_metric_values", indices = [Index("sessionId"), Index("metricId")])
data class SessionMetricValueEntity(
    @PrimaryKey val id: String,
    val sessionId: String,
    val metricId: String,
    val plannedValue: Double?,
    val actualValue: Double,
    @Embedded val sync: SyncColumns,
)

fun SessionMetricValueEntity.toDomain(): SessionMetricValue =
    SessionMetricValue(
        id = SessionMetricValueId(id),
        sessionId = SessionId(sessionId),
        metricId = MetricId(metricId),
        plannedValue = plannedValue,
        actualValue = actualValue,
        sync = sync.toDomain(),
    )

fun SessionMetricValue.toEntity(): SessionMetricValueEntity =
    SessionMetricValueEntity(
        id = id.value,
        sessionId = sessionId.value,
        metricId = metricId.value,
        plannedValue = plannedValue,
        actualValue = actualValue,
        sync = sync.toColumns(),
    )

@Dao
interface SessionDao {
    @Upsert
    suspend fun upsertSession(session: SessionEntity)

    @Upsert
    suspend fun upsertMetricValues(values: List<SessionMetricValueEntity>)

    /**
     * The one multi-entity write this module demonstrates (`/ROADMAP.md` DEV-005's
     * "transactions"): a Session's own row and every one of its metric readings commit
     * together or not at all — matching `/ARCHITECTURE.md` §9.0's transaction-boundary
     * rule that a Session's canonical write must never leave metric values partially
     * applied. The full canonical-write orchestration (outbox enqueue, local
     * recalculation) is DEV-006/DEV-009's job, layered on top of this.
     */
    @Transaction
    suspend fun upsertSessionWithMetricValues(
        session: SessionEntity,
        metricValues: List<SessionMetricValueEntity>,
    ) {
        upsertSession(session)
        upsertMetricValues(metricValues)
    }

    @Query("SELECT * FROM sessions WHERE userId = :userId AND deletedAt IS NULL")
    fun observeAll(userId: String): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE userId = :userId AND deletedAt IS NULL AND date BETWEEN :start AND :endDate")
    fun observeInRange(
        userId: String,
        start: LocalDate,
        endDate: LocalDate,
    ): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE sourceType = :sourceType AND sourceId = :sourceId AND deletedAt IS NULL")
    fun observeForSource(
        sourceType: ExecutableKind,
        sourceId: String,
    ): Flow<List<SessionEntity>>

    @Query("SELECT * FROM sessions WHERE clientEventId = :clientEventId LIMIT 1")
    suspend fun getByClientEventId(clientEventId: String): SessionEntity?

    /**
     * DEV-024's History list — the one query this task adds, per `/ARCHITECTURE.md` §22's own
     * "Paging 3 (via Room) for History/Session lists" rule rather than loading full history into
     * memory. The date column is a non-null epoch day. The full SQLite INTEGER range represents
     * open date bounds so SQLite can seek into the existing (userId, date) index. Source filters
     * are independently optional. Results remain reverse-chronological with an ID tie-breaker.
     */
    @Query(
        """
        SELECT * FROM sessions
        WHERE userId = :userId AND deletedAt IS NULL
        AND (:sourceType IS NULL OR sourceType = :sourceType)
        AND (:sourceId IS NULL OR sourceId = :sourceId)
        AND date >= COALESCE(:fromDate, -9223372036854775808)
        AND date <= COALESCE(:toDate, 9223372036854775807)
        ORDER BY date DESC, id DESC
        """,
    )
    fun pagedHistory(
        userId: String,
        sourceType: ExecutableKind?,
        sourceId: String?,
        fromDate: LocalDate?,
        toDate: LocalDate?,
    ): PagingSource<Int, SessionEntity>

    @Query("SELECT * FROM session_metric_values WHERE sessionId = :sessionId AND deletedAt IS NULL")
    suspend fun getMetricValuesForSession(sessionId: String): List<SessionMetricValueEntity>
}

/**
 * The sync write path's own queries (DEV-008), split out of [SessionDao] rather than added to it
 * directly — detekt's `TooManyFunctions` flagged [SessionDao] at exactly its 11-function
 * threshold once these 4 were added, and every other DAO in this module sits well under that
 * bar (`ActivityHabitEntities.kt`'s is 5, `GoalEntities.kt`'s is 7), so [SessionDao] was the one
 * genuinely overgrown interface, not a threshold worth loosening project-wide for one file.
 * `SessionRepositoryImpl` is the only caller of both DAOs together, same as any repository
 * spanning more than one DAO.
 *
 * The repository needs the row's own prior local state (to decide a blind upsert vs. a real
 * compare-and-swap) and a way to record the version the server actually confirmed after a
 * successful push — see `SessionRepositoryImpl`/`OutboxDrainer`'s own KDoc for the full reasoning
 * (DEV-008 review, architecture + security reviewers, HIGH: a hardcoded null expectedVersion made
 * the CAS path unreachable and let a stale device's blind upsert resurrect a tombstone).
 */
@Dao
interface SessionSyncDao {
    @Query("SELECT * FROM sessions WHERE id = :id")
    suspend fun getById(id: String): SessionEntity?

    @Query("UPDATE sessions SET version = :version WHERE id = :id")
    suspend fun updateConfirmedVersion(
        id: String,
        version: Int,
    )

    @Query("SELECT * FROM session_metric_values WHERE id = :id")
    suspend fun getMetricValueById(id: String): SessionMetricValueEntity?

    @Query("UPDATE session_metric_values SET version = :version WHERE id = :id")
    suspend fun updateMetricValueConfirmedVersion(
        id: String,
        version: Int,
    )
}

@Dao
interface SessionAnalyticsDao {
    @Query(
        """
        SELECT metrics.* FROM session_metric_values AS metrics
        JOIN sessions ON sessions.id = metrics.sessionId
        WHERE sessions.userId = :userId AND sessions.deletedAt IS NULL
        AND metrics.sessionId IN (:sessionIds) AND metrics.deletedAt IS NULL
        """,
    )
    suspend fun getMetricValues(
        userId: String,
        sessionIds: List<String>,
    ): List<SessionMetricValueEntity>
}
