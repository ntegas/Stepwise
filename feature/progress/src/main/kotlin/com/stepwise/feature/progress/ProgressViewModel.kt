package com.stepwise.feature.progress

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.calculation.PeriodKind
import com.stepwise.core.calculation.PeriodRange
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.GetActivitiesUseCase
import com.stepwise.domain.usecase.GetActivityStatsUseCase
import com.stepwise.domain.usecase.GetGoalProgressUseCase
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetHabitsUseCase
import com.stepwise.domain.usecase.GetLifeBalanceUseCase
import com.stepwise.domain.usecase.GetLifetimePracticeHoursUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import javax.inject.Inject

/**
 * The Progress tab (`/ROADMAP.md` DEV-024, `/PRODUCT_CANON.md` §72) - every number here comes
 * from an already-existing, already-reviewed Use Case ([GetGoalProgressUseCase]/
 * [GetActivityStatsUseCase]/[GetLifeBalanceUseCase], DEV-019/DEV-022), never recomputed here.
 * [GetGoalProgressUseCase]/[GetActivityStatsUseCase] had no UI-facing caller before this task -
 * both Use Cases' own KDoc disclosed that gap explicitly rather than claim coverage that didn't
 * exist.
 *
 * The execution summary shares its single load with Life Areas. Only the selected category
 * needs additional per-row work - a per-row suspend call
 * ([GetGoalProgressUseCase.execute]/[GetActivityStatsUseCase.execute]) fanned out over every one
 * of a user's Goals/Activities/Habits would mean loading all four categories' worth of these on
 * first launch, most of which the user may never look at in a given session.
 */
@HiltViewModel
@Suppress("TooManyFunctions") // One load/handler pair per category this screen shows, plus the lifetime-hours section.
class ProgressViewModel
    @Inject
    @Suppress("LongParameterList") // One repository/Use Case per category this screen can show - see its own KDoc.
    constructor(
        private val authRepository: AuthRepository,
        private val getGoalsUseCase: GetGoalsUseCase,
        private val getGoalProgressUseCase: GetGoalProgressUseCase,
        private val getActivitiesUseCase: GetActivitiesUseCase,
        private val getHabitsUseCase: GetHabitsUseCase,
        private val getActivityStatsUseCase: GetActivityStatsUseCase,
        private val getLifeBalanceUseCase: GetLifeBalanceUseCase,
        private val getLifetimePracticeHoursUseCase: GetLifetimePracticeHoursUseCase,
        private val clock: Clock,
        domainEventBus: DomainEventBus,
    ) : ViewModel() {
        private val _state = MutableStateFlow<ProgressUiState>(ProgressUiState.Loading)
        val state: StateFlow<ProgressUiState> = _state.asStateFlow()

        // Cancelling the previous reload before starting the next one - a Week->Month->Year or
        // Goals->Activities rapid-tap sequence launched one independent coroutine per tap before
        // this fix, with no guarantee a slower earlier load wouldn't finish after a newer one and
        // overwrite it with stale rows (DEV-024 logic review, MEDIUM).
        private var reloadJob: Job? = null
        private var lifetimeHoursJob: Job? = null

        init {
            viewModelScope.launch {
                domainEventBus.events
                    .filterIsInstance<DomainEvent.DataChanged>()
                    .filter { it.entityKind == "Session" }
                    .collect {
                        val current = _state.value as? ProgressUiState.Content ?: return@collect
                        reload(current.category, current.period)
                        // FB-W10 user-flow review (HIGH): every other section on this screen
                        // already goes stale-and-refreshes on this same event (that's what
                        // `reload` above does) - Lifetime Hours was the one silent exception,
                        // since `reload`/`loadCategory` never touches it. A Timer stop publishes
                        // exactly this event, so without this, a value checked before starting a
                        // Timer stayed wrong after returning, with no visible difference from a
                        // real bug.
                        if (current.lifetimeHoursExpanded) loadLifetimeHours()
                    }
            }
            reloadJob =
                viewModelScope.launch {
                    val userId = authRepository.observeUserId().first()
                    if (userId == null) {
                        _state.value = ProgressUiState.SignedOut
                        return@launch
                    }
                    _state.value = ProgressUiState.Content()
                    loadCategory(userId, PeriodKind.WEEK, ProgressCategory.GOALS)
                }
        }

        fun onPeriodChanged(period: PeriodKind) {
            val current = _state.value as? ProgressUiState.Content ?: return
            _state.value = current.copy(period = period, execution = null, recordedMinutes = null)
            reload(current.category, period)
        }

        fun onCategoryChanged(category: ProgressCategory) {
            val current = _state.value as? ProgressUiState.Content ?: return
            // Lifetime hours are Activities-only (Timer is Activity-only) - collapsed and
            // discarded on leaving that category rather than kept stale in the background.
            // Cancelling any in-flight load too (FB-W10 logic review, MEDIUM): without this, a
            // load started just before leaving Activities could complete after the user already
            // switched categories, silently repopulating lifetimeHours in the background and
            // leaving isLoadingLifetimeHours stuck true, blocking a later legitimate load's own
            // `!isLoadingLifetimeHours` guard.
            lifetimeHoursJob?.cancel()
            _state.value =
                current.copy(
                    category = category,
                    lifetimeHoursExpanded = false,
                    isLoadingLifetimeHours = false,
                    lifetimeHours = emptyList(),
                )
            reload(category, current.period)
        }

        /**
         * `ADR-025` decision 5/`ARCHITECTURE.md` P11 ("secondary map/optional controls") - never
         * loaded on first render of the Activities category, only once the user actually expands
         * this section, and never reloaded on a later toggle once loaded once this session.
         */
        fun onLifetimeHoursToggled() {
            val current = _state.value as? ProgressUiState.Content ?: return
            if (current.category != ProgressCategory.ACTIVITIES) return
            val expanding = !current.lifetimeHoursExpanded
            _state.value = current.copy(lifetimeHoursExpanded = expanding)
            if (expanding && current.lifetimeHours.isEmpty() && !current.isLoadingLifetimeHours) {
                loadLifetimeHours()
            }
        }

        private fun loadLifetimeHours() {
            updateContent { it.copy(isLoadingLifetimeHours = true) }
            lifetimeHoursJob =
                viewModelScope.launch {
                    val userId = authRepository.observeUserId().first() ?: return@launch
                    val result = getLifetimePracticeHoursUseCase.execute(userId)
                    val entries = (result as? AppResult.Success)?.value.orEmpty()
                    // Titles are resolved in the UI layer against `activities`, not baked in here
                    // (FB-W10 logic review, MEDIUM) - this load and `loadActivities` are two
                    // independent coroutines with no ordering guarantee between them, so
                    // resolving a title once at this moment could permanently freeze a raw id if
                    // this one happened to finish first.
                    updateContent { it.copy(isLoadingLifetimeHours = false, lifetimeHours = entries) }
                }
        }

        private fun reload(
            category: ProgressCategory,
            period: PeriodKind,
        ) {
            reloadJob?.cancel()
            reloadJob =
                viewModelScope.launch {
                    val userId = authRepository.observeUserId().first() ?: return@launch
                    loadCategory(userId, period, category)
                }
        }

        private suspend fun loadCategory(
            userId: UserId,
            periodKind: PeriodKind,
            category: ProgressCategory,
        ) {
            updateContent { it.copy(isLoadingCategory = true) }
            val today = clock.todayIn(TimeZone.currentSystemDefault())
            val period = periodKind.toPeriodRange(today)
            coroutineScope {
                launch { loadLifeAreas(userId, period) }
                when (category) {
                    ProgressCategory.GOALS -> loadGoals(userId, period)
                    ProgressCategory.ACTIVITIES -> loadActivities(userId, period)
                    ProgressCategory.HABITS -> loadHabits(userId, period)
                    ProgressCategory.LIFE_AREAS -> Unit
                }
            }
            updateContent { it.copy(isLoadingCategory = false) }
        }

        private suspend fun loadGoals(
            userId: UserId,
            period: PeriodRange,
        ) {
            val goals = (getGoalsUseCase.execute(userId).first() as? AppResult.Success)?.value.orEmpty()
            val rows =
                coroutineScope {
                    val deferredRows =
                        goals.map { goal ->
                            async {
                                val result = getGoalProgressUseCase.execute(userId, goal.id, period)
                                GoalProgressRow(goal.id, goal.title, (result as? AppResult.Success)?.value?.percent)
                            }
                        }
                    deferredRows.awaitAll()
                }
            updateContent { it.copy(goals = rows) }
        }

        private suspend fun loadActivities(
            userId: UserId,
            period: PeriodRange,
        ) {
            val activities = (getActivitiesUseCase.execute(userId).first() as? AppResult.Success)?.value.orEmpty()
            val rows =
                coroutineScope {
                    val deferredRows =
                        activities.map { activity ->
                            async {
                                sourceStatsRow(
                                    userId,
                                    ExecutableKind.ACTIVITY,
                                    activity.id.value,
                                    activity.title,
                                    period,
                                )
                            }
                        }
                    deferredRows.awaitAll()
                }
            updateContent { it.copy(activities = rows) }
        }

        private suspend fun loadHabits(
            userId: UserId,
            period: PeriodRange,
        ) {
            val habits = (getHabitsUseCase.execute(userId).first() as? AppResult.Success)?.value.orEmpty()
            val rows =
                coroutineScope {
                    val deferredRows =
                        habits.map { habit ->
                            async {
                                sourceStatsRow(userId, ExecutableKind.HABIT, habit.id.value, habit.title, period)
                            }
                        }
                    deferredRows.awaitAll()
                }
            updateContent { it.copy(habits = rows) }
        }

        private suspend fun sourceStatsRow(
            userId: UserId,
            sourceType: ExecutableKind,
            sourceId: String,
            title: String,
            period: PeriodRange,
        ): SourceStatsRow {
            val result = getActivityStatsUseCase.execute(userId, sourceType, sourceId, period)
            val stats = (result as? AppResult.Success)?.value
            return SourceStatsRow(sourceType, sourceId, title, stats?.executionRate, stats?.trend)
        }

        private suspend fun loadLifeAreas(
            userId: UserId,
            period: PeriodRange,
        ) {
            val overview = (getLifeBalanceUseCase.execute(userId, period) as? AppResult.Success)?.value
            val rows =
                overview?.areas.orEmpty().mapNotNull { balance ->
                    val area = balance.lifeArea ?: return@mapNotNull null
                    LifeAreaBalanceRow(
                        lifeAreaId = area.id,
                        name = area.name,
                        attentionMinutes = balance.attentionMinutes,
                        executionRate = balance.executionRate,
                        trendPercent = balance.attentionTrendPercent,
                    )
                }
            updateContent {
                it.copy(lifeAreas = rows, execution = overview?.execution, recordedMinutes = overview?.recordedMinutes)
            }
        }

        private fun updateContent(transform: (ProgressUiState.Content) -> ProgressUiState.Content) {
            val current = _state.value
            if (current is ProgressUiState.Content) {
                _state.value = transform(current)
            }
        }
    }

private fun PeriodKind.toPeriodRange(today: LocalDate): PeriodRange =
    when (this) {
        PeriodKind.WEEK -> PeriodRange.week(today)
        PeriodKind.MONTH -> PeriodRange.month(today)
        PeriodKind.YEAR -> PeriodRange.year(today)
        PeriodKind.ALL_TIME -> PeriodRange.allTime(today)
    }
