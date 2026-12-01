package com.stepwise.domain.usecase

import androidx.paging.testing.asSnapshot
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeSessionRepository
import com.stepwise.domain.repository.SessionHistoryFilter
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_000_000)
private val USER = UserId("user-1")
private val OTHER_USER = UserId("user-2")

private fun session(
    id: String,
    date: LocalDate,
    sourceType: ExecutableKind = ExecutableKind.ACTIVITY,
    sourceId: String = "boxing",
    userId: UserId = USER,
): Session =
    Session(
        id = SessionId(id),
        userId = userId,
        sourceType = sourceType,
        sourceId = sourceId,
        date = date,
        status = ExecutionStatus.DONE,
        clientEventId = "event-$id",
        notes = null,
        sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
    )

private fun Session.tombstoned(): Session = copy(sync = sync.copy(deletedAt = NOW))

class GetSessionHistoryPageUseCaseTest {
    private val sessionRepository = FakeSessionRepository()
    private val useCase = GetSessionHistoryPageUseCase(sessionRepository)

    @Test
    fun `history is reverse-chronological and excludes another user's Sessions`() =
        runTest {
            sessionRepository.upsertSessionWithMetricValues(session("old", LocalDate(2026, 11, 1)), emptyList())
            sessionRepository.upsertSessionWithMetricValues(session("new", LocalDate(2026, 11, 20)), emptyList())
            sessionRepository.upsertSessionWithMetricValues(
                session("other-user", LocalDate(2026, 11, 15), userId = OTHER_USER),
                emptyList(),
            )

            val page = useCase.execute(USER).asSnapshot()

            assertEquals(listOf("new", "old"), page.map { it.id.value })
        }

    @Test
    fun `a tombstoned Session is excluded`() =
        runTest {
            sessionRepository.upsertSessionWithMetricValues(session("kept", LocalDate(2026, 11, 1)), emptyList())
            sessionRepository.upsertSessionWithMetricValues(
                session("removed", LocalDate(2026, 11, 2)).tombstoned(),
                emptyList(),
            )

            val page = useCase.execute(USER).asSnapshot()

            assertEquals(listOf("kept"), page.map { it.id.value })
        }

    @Test
    fun `filtering by source narrows to that source only`() =
        runTest {
            sessionRepository.upsertSessionWithMetricValues(
                session("boxing-1", LocalDate(2026, 11, 1), sourceId = "boxing"),
                emptyList(),
            )
            sessionRepository.upsertSessionWithMetricValues(
                session("running-1", LocalDate(2026, 11, 2), sourceId = "running"),
                emptyList(),
            )

            val filter = SessionHistoryFilter(sourceType = ExecutableKind.ACTIVITY, sourceId = "boxing")
            val page = useCase.execute(USER, filter).asSnapshot()

            assertEquals(listOf("boxing-1"), page.map { it.id.value })
        }

    @Test
    fun `Sessions sharing a date are tiebroken by id, descending`() =
        runTest {
            sessionRepository.upsertSessionWithMetricValues(session("a", LocalDate(2026, 11, 1)), emptyList())
            sessionRepository.upsertSessionWithMetricValues(session("b", LocalDate(2026, 11, 1)), emptyList())

            val page = useCase.execute(USER).asSnapshot()

            assertEquals(listOf("b", "a"), page.map { it.id.value })
        }

    @Test
    fun `filtering by a date range excludes Sessions outside it`() =
        runTest {
            sessionRepository.upsertSessionWithMetricValues(session("before", LocalDate(2026, 10, 25)), emptyList())
            sessionRepository.upsertSessionWithMetricValues(session("inside", LocalDate(2026, 11, 3)), emptyList())
            sessionRepository.upsertSessionWithMetricValues(session("after", LocalDate(2026, 11, 10)), emptyList())

            val filter = SessionHistoryFilter(from = LocalDate(2026, 11, 1), to = LocalDate(2026, 11, 7))
            val page = useCase.execute(USER, filter).asSnapshot()

            assertEquals(listOf("inside"), page.map { it.id.value })
        }
}
