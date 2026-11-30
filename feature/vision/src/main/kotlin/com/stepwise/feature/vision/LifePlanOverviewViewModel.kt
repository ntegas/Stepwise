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
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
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
 * sign-in, not on every Session write or screen visit. It is NOT guaranteed to be re-fetched on
 * every return to this screen - this app's nav graph does not recreate this ViewModel on every
 * back-navigation here, so a Session logged elsewhere (e.g. via the Home Screen Widget) while
 * this screen's instance stays alive will not retroactively update Attention/Execution/Trend
 * until the next sign-in - tracked as VERIFICATION DEBT (`CALCULATION_ENGINE.md`'s "Life
 * Balance" section), found at this task's own checkpoint review, not silently assumed fixed.
 *
 * [loadLifeBalance] is driven through [collectLatest], not a plain `collect` - found at this same
 * review (adversarial reviewer) to be a real cross-user data leak otherwise: a slow in-flight
 * fetch for User A, still running when a fast sign-out/sign-in to User B completes, could
 * overwrite User B's freshly-loaded [LifePlanOverviewUiState.Content] with User A's private
 * Life Balance numbers. `collectLatest` cancels a still-running load the moment a new `userId`
 * arrives, rather than letting two loads race to decide which one wins the final write.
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
                authRepository.observeUserId().collectLatest { userId -> loadLifeBalance(userId) }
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
            // Cancellation from collectLatest is the primary guard against the cross-user race
            // (see this class's own KDoc); isStillCurrentUser is defense-in-depth for the narrow
            // window between the suspend call above returning and this write landing, since
            // cancellation is only checked at suspension points, not at an arbitrary line.
            val isStillCurrentUser = authRepository.observeUserId().first() == userId
            if (result !is AppResult.Success || !isStillCurrentUser) return
            lastLifeBalance = result.value
            val current = _state.value
            if (current is LifePlanOverviewUiState.Content) {
                _state.value = current.copy(lifeBalance = result.value)
            }
        }
    }
