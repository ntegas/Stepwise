package com.stepwise.domain.fake

import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SessionMetricValue
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.SessionHistoryFilter
import com.stepwise.domain.repository.SessionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate

/**
 * Stores Sessions and their metric values exactly the way DEV-008's real transaction does:
 * [upsertSessionWithMetricValues] replaces the Session row and upserts each given metric value
 * by its own id, never deleting a metric value not present in the given list (`:core:database`'s
 * `@Upsert` has the same "add or replace, never delete the rest" behavior) — so a test asserting
 * idempotent re-completion sees the same real collapsing behavior a Room-backed run would.
 */
class FakeSessionRepository : SessionRepository {
    private val sessions = MutableStateFlow<Map<String, Session>>(emptyMap())
    private val metricValues = MutableStateFlow<Map<String, SessionMetricValue>>(emptyMap())

    /** How many distinct Session rows exist right now — the idempotency assertion a test wants. */
    val sessionCount: Int get() = sessions.value.size

    /** How many times [upsertSessionWithMetricValues] has actually been called. */
    var upsertCallCount: Int = 0
        private set

    override fun observeAll(userId: UserId): Flow<List<Session>> =
        sessions.map { all -> all.values.filter { it.userId == userId && it.sync.deletedAt == null } }

    override fun observeInRange(
        userId: UserId,
        range: ClosedRange<LocalDate>,
    ): Flow<List<Session>> = observeAll(userId).map { rows -> rows.filter { it.date in range } }

    override fun observeForSource(
        sourceType: ExecutableKind,
        sourceId: String,
    ): Flow<List<Session>> =
        sessions.map { all ->
            all.values.filter {
                it.sourceType == sourceType && it.sourceId == sourceId && it.sync.deletedAt == null
            }
        }

    // PagingData.from(list) - the official, documented way to fake a Flow<PagingData<T>> for a
    // test double (androidx.paging itself ships this exact factory for non-pagination-mechanics
    // tests) - this fake asserts filtering, not Paging 3's own loading/windowing behavior, which
    // the real Room-backed PagingSource already gets that scrutiny from elsewhere. The explicit
    // LoadStates matter once a caller wraps this in .cachedIn(scope): without them, asSnapshot()
    // has no "loading is finished" signal on a flow this non-completing (DEV-024's own
    // HistoryViewModelTest hit the exact UncompletedCoroutinesError hang this fixes, confirmed
    // against Paging 3.2.1's asSnapshot()/PagingData.from() release note).
    override fun getHistoryPage(
        userId: UserId,
        filter: SessionHistoryFilter,
    ): Flow<PagingData<Session>> {
        val matching =
            sessions.value.values
                .filter { session ->
                    session.userId == userId &&
                        !session.sync.isDeleted &&
                        (filter.sourceType == null || session.sourceType == filter.sourceType) &&
                        (filter.sourceId == null || session.sourceId == filter.sourceId) &&
                        (filter.from == null || session.date >= filter.from) &&
                        (filter.to == null || session.date <= filter.to)
                }.sortedWith(compareByDescending<Session> { it.date }.thenByDescending { it.id.value })
        val loadStates =
            LoadStates(
                refresh = LoadState.NotLoading(endOfPaginationReached = true),
                prepend = LoadState.NotLoading(endOfPaginationReached = true),
                append = LoadState.NotLoading(endOfPaginationReached = true),
            )
        return flowOf(PagingData.from(matching, sourceLoadStates = loadStates))
    }

    override suspend fun getByClientEventId(clientEventId: String): AppResult<Session?> =
        AppResult.Success(sessions.value.values.firstOrNull { it.clientEventId == clientEventId })

    override suspend fun getById(id: SessionId): AppResult<Session?> = AppResult.Success(sessions.value[id.value])

    override suspend fun getMetricValuesForSession(sessionId: SessionId): AppResult<List<SessionMetricValue>> =
        AppResult.Success(metricValues.value.values.filter { it.sessionId == sessionId })

    override suspend fun getMetricValuesForSessions(
        userId: UserId,
        sessionIds: Set<SessionId>,
    ): AppResult<Map<SessionId, List<SessionMetricValue>>> {
        val ownedSessions = sessions.value.values.filter { it.userId == userId && !it.sync.isDeleted }
        val ownedIds = ownedSessions.mapTo(mutableSetOf()) { it.id }
        val values =
            metricValues.value.values.filter {
                it.sessionId in sessionIds && it.sessionId in ownedIds && !it.sync.isDeleted
            }
        return AppResult.Success(values.groupBy { it.sessionId })
    }

    override suspend fun upsertSessionWithMetricValues(
        session: Session,
        metricValues: List<SessionMetricValue>,
    ): AppResult<Unit> {
        upsertCallCount += 1
        sessions.value = sessions.value + (session.id.value to session)
        this.metricValues.value = this.metricValues.value + metricValues.associateBy { it.id.value }
        return AppResult.Success(Unit)
    }
}
