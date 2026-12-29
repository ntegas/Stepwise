package com.stepwise.feature.activities

import com.stepwise.core.calculation.PeriodRange
import com.stepwise.core.calculation.sessionsExcludedFromCount
import com.stepwise.core.common.Clock
import com.stepwise.core.common.minusDays
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Session
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.SessionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import javax.inject.Inject

private const val WEEK_DAYS = 7

data class PracticeSummary(
    val week: Int,
    val month: Int,
    val total: Int,
    val year: Int,
    val recent: Map<LocalDate, Set<ExecutionStatus>>,
)

internal fun List<Session>.practiceSummary(today: LocalDate): PracticeSummary {
    val week = PeriodRange.week(today)
    val month = PeriodRange.month(today)
    val year = PeriodRange.year(today)
    val records = filter { !it.sync.isDeleted && it.date <= today && it.status !in sessionsExcludedFromCount }
    val byDate = records.groupBy { it.date }
    val recent =
        (WEEK_DAYS - 1 downTo 0).associate { offset ->
            val day = today.minusDays(offset)
            val matching = byDate[day].orEmpty()
            day to matching.mapTo(mutableSetOf()) { it.status }
        }
    return PracticeSummary(
        week = records.count { it.date in week },
        month = records.count { it.date in month },
        year = records.count { it.date in year },
        total = records.size,
        recent = recent,
    )
}

// Subscribe once per library rather than issuing one query per row.
class LibraryHistory
    @Inject
    constructor(
        private val sessions: SessionRepository,
        private val clock: Clock,
    ) {
        internal fun observe(
            owner: UserId,
            type: ExecutableKind,
        ): Flow<Map<String, PracticeSummary>> =
            sessions
                .observeAll(owner)
                .map { rows ->
                    if (rows.isEmpty()) {
                        emptyMap()
                    } else {
                        withContext(Dispatchers.Default) {
                            val today = clock.todayIn(TimeZone.currentSystemDefault())
                            val relevant = rows.filter { it.userId == owner && it.sourceType == type }
                            relevant.groupBy { it.sourceId }.mapValues { it.value.practiceSummary(today) }
                        }
                    }
                }.catch { emit(emptyMap()) }
    }
