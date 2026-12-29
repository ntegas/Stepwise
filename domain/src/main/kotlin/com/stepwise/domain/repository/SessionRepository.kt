package com.stepwise.domain.repository

import androidx.paging.PagingData
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SessionMetricValue
import com.stepwise.core.model.UserId
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate

/**
 * [SessionRepository.getHistoryPage]'s query shape - every field independently optional (a plain
 * History view passes all four null; a drill-down into one Activity/Habit/Task passes
 * [sourceType]/[sourceId]; a Progress-tab period passes [from]/[to]). Lives alongside the
 * Repository interface it parameterizes, not in the `usecase` package, so this file doesn't
 * reverse the usual usecase-depends-on-repository direction.
 */
data class SessionHistoryFilter(
    val sourceType: ExecutableKind? = null,
    val sourceId: String? = null,
    val from: LocalDate? = null,
    val to: LocalDate? = null,
)

interface SessionRepository {
    fun observeAll(userId: UserId): Flow<List<Session>>

    fun observeInRange(
        userId: UserId,
        range: ClosedRange<LocalDate>,
    ): Flow<List<Session>>

    fun observeForSource(
        sourceType: ExecutableKind,
        sourceId: String,
    ): Flow<List<Session>>

    /**
     * DEV-024's History list — `/ARCHITECTURE.md` §22's "Paging 3 (via Room)" rule, not loading
     * full history into memory. Always scoped to [userId] (the query this backs filters on it
     * directly), so this can never leak another user's Sessions regardless of what [filter]'s
     * optional [SessionHistoryFilter.sourceId] names - the same non-disclosure
     * [GetMilestonesUseCase][com.stepwise.domain.usecase.GetMilestonesUseCase]'s own KDoc already
     * states for a differently-shaped case (a source that doesn't exist and one that isn't the
     * caller's own both read back as "empty," not distinguished).
     */
    fun getHistoryPage(
        userId: UserId,
        filter: SessionHistoryFilter,
    ): Flow<PagingData<Session>>

    suspend fun getByClientEventId(clientEventId: String): AppResult<Session?>

    /**
     * Added at DEV-009 — the Canonical Execution Engine needs to look up a Session by its own
     * (possibly deterministically-derived, `/core/model/.../SessionIdentity.kt`) id before
     * upserting, to tell "first-ever completion" apart from "idempotent re-completion/edit of an
     * existing row" and to carry its current `sync.version` forward unchanged rather than ever
     * fabricating one locally (`enforce_sync_metadata()`'s job, not this layer's).
     */
    suspend fun getById(id: SessionId): AppResult<Session?>

    suspend fun getMetricValuesForSession(sessionId: SessionId): AppResult<List<SessionMetricValue>>

    suspend fun getMetricValuesForSessions(
        userId: UserId,
        sessionIds: Set<SessionId>,
    ): AppResult<Map<SessionId, List<SessionMetricValue>>>

    /**
     * The one multi-entity write this layer demonstrates (`/ROADMAP.md` DEV-006's
     * "transaction coordination") — delegates straight to `SessionDao`'s own `@Transaction`
     * method (`/core/database/.../SessionEntities.kt`), so the Session row and every one of
     * its metric values still commit together or not at all; this repository method adds
     * nothing but the domain↔entity mapping and [AppError.Database] wrapping, it does not
     * re-implement the transaction boundary that already exists at the Room layer.
     */
    suspend fun upsertSessionWithMetricValues(
        session: Session,
        metricValues: List<SessionMetricValue>,
    ): AppResult<Unit>
}
