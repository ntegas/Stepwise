package com.stepwise.feature.vision

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.calculation.PeriodRange
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.GetLifeBalanceUseCase
import com.stepwise.domain.usecase.GetLifePlanOverviewUseCase
import com.stepwise.domain.usecase.LifeBalanceOverview
import com.stepwise.domain.usecase.LifePlanOverview
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import javax.inject.Inject

/**
 * The Life Plan overview (`/ROADMAP.md` DEV-021, extended at DEV-022 with Life Balance) —
 * [overview][LifePlanOverviewUiState.Content.overview] is reactively driven by
 * [GetLifePlanOverviewUseCase], the same "no manual re-fetch" reactivity
 * [com.stepwise.feature.goals.GoalsListViewModel] already established: any write through
 * [com.stepwise.domain.usecase.SaveVisionUseCase]/[com.stepwise.domain.usecase.CreateLifeAreaUseCase]/
 * [com.stepwise.domain.usecase.EditLifeAreaUseCase] reaches the same Room tables this screen
 * already observes, so that part of [state] updates itself.
 *
 * [lifeBalance][LifePlanOverviewUiState.Content.lifeBalance] is deliberately NOT part of that
 * same reactivity - [GetLifeBalanceUseCase] is a one-shot `suspend fun`, not a `Flow`
 * (`CALCULATION_ENGINE.md`'s own disclosed scope limitation), so it is re-fetched once per
 * sign-in rather than on every Session write. Returning to this screen after logging a Session
 * elsewhere recreates this ViewModel and so re-fetches it - the same "refreshes when you come
 * back to it, not while you stare at it" scope DEV-022 settled for.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LifePlanOverviewViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
        private val getLifePlanOverviewUseCase: GetLifePlanOverviewUseCase,
        private val getLifeBalanceUseCase: GetLifeBalanceUseCase,
        private val clock: Clock,
    ) : ViewModel() {
        private val _state = MutableStateFlow<LifePlanOverviewUiState>(LifePlanOverviewUiState.Loading)
        val state: StateFlow<LifePlanOverviewUiState> = _state.asStateFlow()

        private var lastLifeBalance: LifeBalanceOverview? = null

        init {
            viewModelScope.launch {
                authRepository
                    .observeUserId()
                    .flatMapLatest { userId ->
                        if (userId == null) {
                            flowOf<AppResult<LifePlanOverview>?>(null)
                        } else {
                            getLifePlanOverviewUseCase.execute(userId)
                        }
                    }.collect { result -> applyOverview(result) }
            }
            viewModelScope.launch {
                authRepository.observeUserId().collect { userId -> loadLifeBalance(userId) }
            }
        }

        private fun applyOverview(result: AppResult<LifePlanOverview>?) {
            _state.value =
                when (result) {
                    null -> {
                        lastLifeBalance = null
                        LifePlanOverviewUiState.SignedOut
                    }
                    is AppResult.Success -> LifePlanOverviewUiState.Content(result.value, lastLifeBalance)
                    is AppResult.Failure -> LifePlanOverviewUiState.Error
                }
        }

        private suspend fun loadLifeBalance(userId: UserId?) {
            if (userId == null) {
                lastLifeBalance = null
                return
            }
            val period = PeriodRange.week(clock.todayIn(TimeZone.currentSystemDefault()))
            val result = getLifeBalanceUseCase.execute(userId, period)
            if (result !is AppResult.Success) return
            lastLifeBalance = result.value
            val current = _state.value
            if (current is LifePlanOverviewUiState.Content) {
                _state.value = current.copy(lifeBalance = result.value)
            }
        }
    }
