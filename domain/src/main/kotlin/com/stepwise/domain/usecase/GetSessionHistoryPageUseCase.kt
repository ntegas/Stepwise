package com.stepwise.domain.usecase

import androidx.paging.PagingData
import com.stepwise.core.model.Session
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.SessionHistoryFilter
import com.stepwise.domain.repository.SessionRepository
import kotlinx.coroutines.flow.Flow

/**
 * DEV-024's History list — a thin pass-through over [SessionRepository.getHistoryPage], the same
 * "ViewModel calls a Use Case, never a Repository directly" rule [GetGoalsUseCase] and its
 * siblings already follow for a plain reactive read (`/ARCHITECTURE.md`'s own layering diagram).
 * No ownership check beyond the caller's own [userId] is needed here - unlike
 * [GetSessionHistoryUseCase] (one Activity/Habit/Task's own history, where the *source* might
 * belong to someone else), this query is always scoped to [userId] directly, so a
 * [filter]-supplied `sourceId` that isn't the caller's own simply yields an empty page rather
 * than a cross-user leak.
 */
class GetSessionHistoryPageUseCase(
    private val sessionRepository: SessionRepository,
) {
    fun execute(
        userId: UserId,
        filter: SessionHistoryFilter = SessionHistoryFilter(),
    ): Flow<PagingData<Session>> = sessionRepository.getHistoryPage(userId, filter)
}
