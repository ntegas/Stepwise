package com.stepwise.feature.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.GetActivitiesUseCase
import com.stepwise.domain.usecase.GetLifetimePracticeHoursUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.launch
import javax.inject.Inject

internal sealed interface PersonalHistoryState {
    data object Loading : PersonalHistoryState

    data object Error : PersonalHistoryState

    data class Content(
        val years: Map<Int, List<LifetimeHoursRow>>,
    ) : PersonalHistoryState
}

@HiltViewModel
class PersonalHistoryViewModel
    @Inject
    constructor(
        private val auth: AuthRepository,
        private val activities: GetActivitiesUseCase,
        private val practice: GetLifetimePracticeHoursUseCase,
    ) : ViewModel() {
        private val current = MutableStateFlow<PersonalHistoryState>(PersonalHistoryState.Loading)
        internal val state = current.asStateFlow()
        private var request: Job? = null

        @OptIn(ExperimentalCoroutinesApi::class)
        fun refresh() {
            request?.cancel()
            request =
                viewModelScope.launch {
                    auth
                        .observeUserId()
                        .mapLatest { user ->
                            current.value = PersonalHistoryState.Loading
                            if (user == null) return@mapLatest PersonalHistoryState.Error
                            val names = activities.execute(user).first()
                            val history = practice.byYear(user)
                            if (names is AppResult.Success && history is AppResult.Success) {
                                val titles = names.value.associate { it.id.value to it.title }
                                val years =
                                    history.value.associate { year ->
                                        year.year to
                                            year.entries.mapNotNull { entry ->
                                                titles[entry.sourceId]?.let {
                                                    LifetimeHoursRow(
                                                        entry.sourceId,
                                                        it,
                                                        entry.totalMinutes,
                                                    )
                                                }
                                            }
                                    }
                                PersonalHistoryState.Content(years.filterValues { it.isNotEmpty() })
                            } else {
                                PersonalHistoryState.Error
                            }
                        }.catch { emit(PersonalHistoryState.Error) }
                        .collect { current.value = it }
                }
        }
    }
