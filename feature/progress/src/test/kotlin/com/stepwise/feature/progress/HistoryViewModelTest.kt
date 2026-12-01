package com.stepwise.feature.progress

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import androidx.paging.testing.asSnapshot
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import com.stepwise.domain.fake.FakeAuthRepository
import com.stepwise.domain.fake.FakeSessionRepository
import com.stepwise.domain.usecase.GetSessionHistoryPageUseCase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.LocalDate
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import kotlin.time.Instant

private val NOW = Instant.fromEpochMilliseconds(1_000_000)
private val USER = UserId("user-1")

private fun session(
    id: String,
    date: LocalDate,
    sourceType: ExecutableKind = ExecutableKind.ACTIVITY,
    sourceId: String = "boxing",
): Session =
    Session(
        id = SessionId(id),
        userId = USER,
        sourceType = sourceType,
        sourceId = sourceId,
        date = date,
        status = ExecutionStatus.DONE,
        clientEventId = "event-$id",
        notes = null,
        sync = SyncMetadata(updatedAt = NOW, version = 1, deletedAt = null),
    )

class HistoryViewModelTest {
    // Shared with runTest below rather than each constructing its own TestDispatcher - viewModelScope
    // resolves Dispatchers.Main.immediate to this instance, so it and the test body's own coroutine
    // advance the same TestCoroutineScheduler instead of two unsynchronized ones.
    private val testDispatcher = UnconfinedTestDispatcher()
    private val authRepository = FakeAuthRepository(initialUserId = USER)
    private val sessionRepository = FakeSessionRepository()

    @BeforeEach
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @AfterEach
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun viewModel(savedStateHandle: SavedStateHandle = SavedStateHandle()) =
        HistoryViewModel(savedStateHandle, authRepository, GetSessionHistoryPageUseCase(sessionRepository))

    // .cachedIn(viewModelScope) shares the Pager for as long as the ViewModel lives - a real
    // Activity/Fragment cancels that scope in onCleared(), but nothing does that for a ViewModel
    // built directly in a test, so the sharing coroutine runTest launched never finishes and
    // UncompletedCoroutinesError fails the test. Cancelling viewModelScope once the snapshot is
    // in hand reproduces that same teardown.
    private suspend fun snapshotOf(viewModel: HistoryViewModel): List<Session> {
        val page = viewModel.sessions.asSnapshot()
        viewModel.viewModelScope.cancel()
        return page
    }

    @Test
    fun `with no source filter, every Session for the signed-in user is shown`() =
        runTest(testDispatcher) {
            sessionRepository.upsertSessionWithMetricValues(
                session("boxing-1", LocalDate(2026, 11, 1), sourceId = "boxing"),
                emptyList(),
            )
            sessionRepository.upsertSessionWithMetricValues(
                session("running-1", LocalDate(2026, 11, 2), sourceId = "running"),
                emptyList(),
            )

            val page = snapshotOf(viewModel())

            assertEquals(setOf("boxing-1", "running-1"), page.map { it.id.value }.toSet())
        }

    @Test
    fun `a sourceType and sourceId nav arg narrows to that source`() =
        runTest(testDispatcher) {
            sessionRepository.upsertSessionWithMetricValues(
                session("boxing-1", LocalDate(2026, 11, 1), sourceId = "boxing"),
                emptyList(),
            )
            sessionRepository.upsertSessionWithMetricValues(
                session("running-1", LocalDate(2026, 11, 2), sourceId = "running"),
                emptyList(),
            )
            val savedStateHandle =
                SavedStateHandle(mapOf("sourceType" to ExecutableKind.ACTIVITY.name, "sourceId" to "boxing"))

            val page = snapshotOf(viewModel(savedStateHandle))

            assertEquals(listOf("boxing-1"), page.map { it.id.value })
        }

    @Test
    fun `a signed-out user sees no Sessions`() =
        runTest(testDispatcher) {
            authRepository.setUserId(null)
            sessionRepository.upsertSessionWithMetricValues(session("boxing-1", LocalDate(2026, 11, 1)), emptyList())

            val page = snapshotOf(viewModel())

            assertEquals(emptyList<String>(), page.map { it.id.value })
        }
}
