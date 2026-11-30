package com.stepwise.feature.vision

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.GetLifePlanOverviewUseCase
import com.stepwise.domain.usecase.LifePlanOverview
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The Life Plan overview (`/ROADMAP.md` DEV-021) — reactively driven by
 * [GetLifePlanOverviewUseCase], the same "no manual re-fetch" reactivity
 * [com.stepwise.feature.goals.GoalsListViewModel] already established: any write through
 * [com.stepwise.domain.usecase.SaveVisionUseCase]/[com.stepwise.domain.usecase.CreateLifeAreaUseCase]/
 * [com.stepwise.domain.usecase.EditLifeAreaUseCase] reaches the same Room tables this screen
 * already observes, so [state] updates itself.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class LifePlanOverviewViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
        private val getLifePlanOverviewUseCase: GetLifePlanOverviewUseCase,
    ) : ViewModel() {
        private val _state = MutableStateFlow<LifePlanOverviewUiState>(LifePlanOverviewUiState.Loading)
        val state: StateFlow<LifePlanOverviewUiState> = _state.asStateFlow()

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
                    }.collect { result -> _state.value = result.toUiState() }
            }
        }

        private fun AppResult<LifePlanOverview>?.toUiState(): LifePlanOverviewUiState =
            when (this) {
                null -> LifePlanOverviewUiState.SignedOut
                is AppResult.Success -> LifePlanOverviewUiState.Content(value)
                is AppResult.Failure -> LifePlanOverviewUiState.Error
            }
    }
