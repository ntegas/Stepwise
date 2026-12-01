package com.stepwise.feature.progress

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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

/**
 * DEV-024's History list (`/PRODUCT_CANON.md` §70/§72) - a drill-down with no filter shows every
 * Session; one reached from a Progress row ([ProgressScreen]'s `onSourceClick`) carries that row's
 * [ExecutableKind]/source id as nav args, narrowing to that one source's own history
 * (`/PRODUCT_CANON.md` §72's "drill down Progress → Health → Boxing → Session History").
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
        private val filter =
            SessionHistoryFilter(
                sourceType = savedStateHandle.get<String>(KEY_SOURCE_TYPE)?.let { ExecutableKind.valueOf(it) },
                sourceId = savedStateHandle.get<String>(KEY_SOURCE_ID),
            )

        private val pagedSessions: Flow<PagingData<Session>> =
            authRepository.observeUserId().flatMapLatest { userId ->
                if (userId == null) {
                    flowOf(PagingData.empty())
                } else {
                    getSessionHistoryPageUseCase.execute(userId, filter)
                }
            }

        val sessions: Flow<PagingData<Session>> = pagedSessions.cachedIn(viewModelScope)
    }
