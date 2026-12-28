package com.stepwise.feature.activities

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.Activity
import com.stepwise.core.model.ExecutableKind
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.GetActivitiesUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The Activities list (`/ROADMAP.md` DEV-018) - reactively driven by [GetActivitiesUseCase], the
 * same "no manual re-fetch" reactivity [GoalsListViewModel] (DEV-016) already established: any
 * write through [com.stepwise.domain.usecase.CreateActivityUseCase]/
 * [com.stepwise.domain.usecase.EditActivityUseCase] reaches the same Room database this screen
 * already observes.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class ActivitiesListViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
        private val getActivitiesUseCase: GetActivitiesUseCase,
        private val history: LibraryHistory,
    ) : ViewModel() {
        private val _state = MutableStateFlow<ActivitiesListUiState>(ActivitiesListUiState.Loading)
        val state: StateFlow<ActivitiesListUiState> = _state.asStateFlow()

        init {
            viewModelScope.launch {
                authRepository
                    .observeUserId()
                    .flatMapLatest { userId ->
                        if (userId == null) {
                            flowOf(ActivitiesListUiState.SignedOut)
                        } else {
                            val data = history.observe(userId, ExecutableKind.ACTIVITY)
                            getActivitiesUseCase.execute(userId).combine(data) { result, summaries ->
                                when (result) {
                                    is AppResult.Success -> result.value.toContentState().copy(summaries = summaries)
                                    is AppResult.Failure -> ActivitiesListUiState.Error
                                }
                            }
                        }
                    }.collect { result -> _state.value = result }
            }
        }

        private fun List<Activity>.toContentState(): ActivitiesListUiState.Content =
            ActivitiesListUiState.Content(
                active = filter { !it.archived }.sortedBy { it.title },
                archived = filter { it.archived }.sortedBy { it.title },
            )
    }
