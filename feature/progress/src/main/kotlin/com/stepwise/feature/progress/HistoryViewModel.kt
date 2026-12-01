package com.stepwise.feature.progress

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.paging.LoadState
import androidx.paging.LoadStates
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.Session
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.repository.SessionHistoryFilter
import com.stepwise.domain.usecase.GetSessionHistoryPageUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import javax.inject.Inject

private const val KEY_SOURCE_TYPE = "sourceType"
private const val KEY_SOURCE_ID = "sourceId"
private const val KEY_SOURCE_TITLE = "title"

/**
 * DEV-024's History list (`/PRODUCT_CANON.md` §70/§72) - a drill-down with no filter shows every
 * Session; one reached from a Progress row ([ProgressScreen]'s `onSourceClick`) carries that row's
 * [ExecutableKind]/source id as nav args, narrowing to that one source's own history
 * (`/PRODUCT_CANON.md` §72's "drill down Progress → Health → Boxing → Session History"). The
 * row's own title rides along as a plain query arg too - [sourceTitle] - purely for
 * [HistoryScreen]'s top bar to show which source this is (DEV-024 user-flow review, HIGH: without
 * it, every drill-down landed on a generically-titled "History" with no way to tell which source
 * it was filtered to).
 * [androidx.paging.cachedIn] keeps one [Pager][androidx.paging.Pager] alive across a
 * configuration change rather than restarting the whole page sequence from scratch.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HistoryViewModel
    @Inject
    constructor(
        savedStateHandle: SavedStateHandle,
        authRepository: AuthRepository,
        getSessionHistoryPageUseCase: GetSessionHistoryPageUseCase,
    ) : ViewModel() {
        val sourceTitle: String? = savedStateHandle.get<String>(KEY_SOURCE_TITLE)

        private val filter =
            SessionHistoryFilter(
                sourceType = savedStateHandle.get<String>(KEY_SOURCE_TYPE)?.let { ExecutableKind.valueOf(it) },
                sourceId = savedStateHandle.get<String>(KEY_SOURCE_ID),
            )

        private val pagedSessions: Flow<PagingData<Session>> =
            authRepository.observeUserId().flatMapLatest { userId ->
                if (userId == null) {
                    flowOf(PagingData.empty(sourceLoadStates = COMPLETE_LOAD_STATES))
                } else {
                    getSessionHistoryPageUseCase.execute(userId, filter)
                }
            }

        val sessions: Flow<PagingData<Session>> = pagedSessions.cachedIn(viewModelScope)
    }

// Without explicit LoadStates, a signed-out PagingData.empty() carries no "loading is finished"
// signal once wrapped in .cachedIn(viewModelScope) - the same gap FakeSessionRepository's own
// getHistoryPage fake had to close for DEV-024's own HistoryViewModelTest to stop hanging.
private val COMPLETE_LOAD_STATES =
    LoadStates(
        refresh = LoadState.NotLoading(endOfPaginationReached = true),
        prepend = LoadState.NotLoading(endOfPaginationReached = true),
        append = LoadState.NotLoading(endOfPaginationReached = true),
    )
