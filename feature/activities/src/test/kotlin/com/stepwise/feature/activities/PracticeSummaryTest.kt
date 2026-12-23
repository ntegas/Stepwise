package com.stepwise.feature.activities

import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SyncMetadata
import com.stepwise.core.model.UserId
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PracticeSummaryTest {
    private val today = LocalDate(2026, 12, 8)
    private val now = today.atStartOfDayIn(TimeZone.UTC)

    private fun session(
        date: LocalDate,
        status: ExecutionStatus,
    ) = Session(
        id = SessionId("$date-$status"),
        userId = UserId("owner"),
        sourceType = ExecutableKind.HABIT,
        sourceId = "habit",
        date = date,
        status = status,
        clientEventId = "$date-$status",
        notes = null,
        sync = SyncMetadata(updatedAt = now, version = 1, deletedAt = null),
    )

    @Test
    fun `week starts Monday and rolling seven days retain partial results without counting active timers`() {
        val sunday = LocalDate(2026, 12, 6)
        val rows =
            listOf(
                session(LocalDate(2026, 11, 30), ExecutionStatus.DONE),
                session(sunday, ExecutionStatus.PARTIAL),
                session(today, ExecutionStatus.DONE),
                session(today, ExecutionStatus.IN_PROGRESS),
                session(today, ExecutionStatus.CANCELLED),
            )
        val summary = rows.practiceSummary(today)
        assertEquals(1, summary.week)
        assertEquals(2, summary.month)
        assertEquals(3, summary.total)
        assertEquals(7, summary.recent.size)
        assertEquals(setOf(ExecutionStatus.PARTIAL), summary.recent[sunday])
        assertEquals(setOf(ExecutionStatus.DONE), summary.recent[today])
    }
}
