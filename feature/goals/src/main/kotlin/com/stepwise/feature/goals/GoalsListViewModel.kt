package com.stepwise.feature.goals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.calculation.PeriodRange
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.model.Goal
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.GetGoalProgressUseCase
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetLifeAreasUseCase
import com.stepwise.domain.usecase.forecastFromProgress
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import javax.inject.Inject

/**
 * The Goals list (`/ROADMAP.md` DEV-016) — reactively driven by [GetGoalsUseCase], the same
 * "no manual re-fetch" reactivity [com.stepwise.domain.usecase.GetTodayAgendaUseCase] already
 * gives Today (DEV-014/015): any write through [com.stepwise.domain.usecase.CreateGoalUseCase]/
 * [com.stepwise.domain.usecase.EditGoalUseCase]/
 * [com.stepwise.domain.usecase.UpdateGoalStatusUseCase] reaches the same Room database this
 * screen already observes, so [state] updates itself.
 *
 * **Grouped Active/Completed/Archived, with Paused folded into Active** — `/PRODUCT_CANON.md`'s
 * own Goal lifecycle section states Paused is a first-class state, not a hidden one, so a paused
 * Goal stays visible alongside active ones (marked with a chip in [GoalsListScreen]) rather than
 * disappearing into its own rarely-checked section.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class GoalsListViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
        private val getGoalsUseCase: GetGoalsUseCase,
        private val getLifeAreasUseCase: GetLifeAreasUseCase,
        private val getGoalProgressUseCase: GetGoalProgressUseCase,
        private val clock: Clock,
    ) : ViewModel() {
        private val _state = MutableStateFlow<GoalsListUiState>(GoalsListUiState.Loading)
        val state: StateFlow<GoalsListUiState> = _state.asStateFlow()

        init {
            viewModelScope.launch {
                authRepository
                    .observeUserId()
                    .flatMapLatest { userId ->
                        if (userId == null) {
                            flowOf(GoalsListUiState.SignedOut)
                        } else {
                            combine(
                                getGoalsUseCase.execute(userId),
                                getLifeAreasUseCase.execute(userId),
                            ) { goals, areas ->
                                if (goals is AppResult.Success && areas is AppResult.Success) {
                                    goals.value.toContentState(areas.value, userId)
                                } else {
                                    GoalsListUiState.Error
                                }
                            }
                        }
                    }.collect { _state.value = it }
            }
        }

        // FB-D04 slice 4b: the same design-alignment finding slice 4a closed for Goal Detail -
        // GetGoalProgressUseCase had no UI consumer outside :feature:progress. One call per Goal,
        // run concurrently (coroutineScope/async/awaitAll - the same pattern
        // ProgressViewModel.loadGoals already uses for the identical per-goal fan-out) rather
        // than sequentially, so this list's load time doesn't grow linearly with Goal count.
        // A Failure (GoalProgressMode.MANUAL, or any other error) drops that Goal out of the map
        // entirely - never an error for the whole list, the same non-disclosure convention
        // GoalDetailUiState.Content.progress already uses.
        private suspend fun List<Goal>.toContentState(
            areas: List<LifeArea>,
            userId: UserId,
        ): GoalsListUiState.Content {
            val zone = TimeZone.currentSystemDefault()
            val today = clock.todayIn(zone)
            val period = PeriodRange.allTime(today)
            val progressResults =
                coroutineScope {
                    map { goal ->
                        async { goal to getGoalProgressUseCase.execute(userId, goal.id, period) }
                    }.awaitAll()
                }
            val progressByGoalId =
                progressResults
                    .mapNotNull { (goal, result) ->
                        (result as? AppResult.Success)?.value?.percent?.let { goal.id to it }
                    }.toMap()
            val forecasts =
                progressResults
                    .mapNotNull { (goal, result) ->
                        val progress = (result as? AppResult.Success)?.value ?: return@mapNotNull null
                        goal.id to forecastFromProgress(goal, progress.currentValue, today, zone)
                    }.toMap()
            return GoalsListUiState.Content(
                active = byStatus(LifecycleStatus.ACTIVE, LifecycleStatus.PAUSED),
                completed = byStatus(LifecycleStatus.COMPLETED),
                archived = byStatus(LifecycleStatus.ARCHIVED),
                lifeAreas =
                    areas
                        .filter { !it.archived && !it.sync.isDeleted }
                        .sortedWith(compareBy(LifeArea::sortOrder, LifeArea::name)),
                progressByGoalId = progressByGoalId,
                forecasts = forecasts,
                currentByGoalId =
                    progressResults
                        .mapNotNull { (goal, result) ->
                            (result as? AppResult.Success)?.value?.currentValue?.let { goal.id to it }
                        }.toMap(),
            )
        }

        private fun List<Goal>.byStatus(vararg statuses: LifecycleStatus): List<Goal> =
            filter { it.status in statuses }.sortedBy { it.title }
    }
