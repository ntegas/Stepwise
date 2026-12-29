package com.stepwise.feature.activities

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.Habit
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.GetHabitsUseCase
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

/** The Habits list (`/ROADMAP.md` DEV-018) - mirrors [ActivitiesListViewModel] exactly. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HabitsListViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
        private val getHabitsUseCase: GetHabitsUseCase,
        private val history: LibraryHistory,
    ) : ViewModel() {
        private val _state = MutableStateFlow<HabitsListUiState>(HabitsListUiState.Loading)
        val state: StateFlow<HabitsListUiState> = _state.asStateFlow()

        init {
            viewModelScope.launch {
                authRepository
                    .observeUserId()
                    .flatMapLatest { userId ->
                        if (userId == null) {
                            flowOf(HabitsListUiState.SignedOut)
                        } else {
                            val data = history.observe(userId, ExecutableKind.HABIT)
                            getHabitsUseCase.execute(userId).combine(data) { result, summaries ->
                                when (result) {
                                    is AppResult.Success -> result.value.toContentState().copy(summaries = summaries)
                                    is AppResult.Failure -> HabitsListUiState.Error
                                }
                            }
                        }
                    }.collect { result -> _state.value = result }
            }
        }

        private fun List<Habit>.toContentState(): HabitsListUiState.Content =
            HabitsListUiState.Content(
                active = filter { !it.archived }.sortedBy { it.title },
                archived = filter { it.archived }.sortedBy { it.title },
            )
    }
