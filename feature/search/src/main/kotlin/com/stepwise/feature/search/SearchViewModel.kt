package com.stepwise.feature.search

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.Activity
import com.stepwise.core.model.Goal
import com.stepwise.core.model.Habit
import com.stepwise.core.model.Project
import com.stepwise.core.model.Task
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.GetActivitiesUseCase
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetHabitsUseCase
import com.stepwise.domain.usecase.GetProjectsUseCase
import com.stepwise.domain.usecase.GetTasksUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Global Search (`/ROADMAP.md` DEV-025, `/PRODUCT_CANON.md` §56) over Goal/Activity/Habit/
 * Project/Task — fans out each entity's own already-userId-scoped `Get*UseCase` and filters by
 * title substring client-side, rather than one new cross-entity query or index.
 *
 * **Deliberate, disclosed v1 scope (`/ANTI_ERROR_STANDARD.md` autonomous-decision-disclosure,
 * same class as DEV-019's MANUAL-mode precedent)**: `/ARCHITECTURE.md` §17 describes a Room
 * FTS4/FTS5 `search_index` table with triggers as the eventual design, and `/PRODUCT_CANON.md`
 * §56 itself frames Search as "needed as data grows" (сотни Goals, тысячи Tasks) rather than a
 * v1 requirement - at today's realistic per-user data volumes, five already-reactive in-memory
 * lists plus a substring filter is correct, simpler, and requires no new schema. Revisit with an
 * FTS-backed index once a real user's data volume makes this measurably slow, not speculatively.
 * Session/History is left out of this pass - see [SearchResult]'s own KDoc for why.
 *
 * `/ADR/ADR-017-search-v1-defers-fts-indexing.md` records this decision formally, per the
 * DEV-025 architecture reviewer's own question of whether this inline disclosure alone was
 * enough for a divergence from an already-written `/ARCHITECTURE.md` section.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class SearchViewModel
    @Inject
    @Suppress("LongParameterList") // One repository/Use Case per entity type this screen searches.
    constructor(
        private val authRepository: AuthRepository,
        private val getGoalsUseCase: GetGoalsUseCase,
        private val getActivitiesUseCase: GetActivitiesUseCase,
        private val getHabitsUseCase: GetHabitsUseCase,
        private val getProjectsUseCase: GetProjectsUseCase,
        private val getTasksUseCase: GetTasksUseCase,
        handle: SavedStateHandle = SavedStateHandle(),
    ) : ViewModel() {
        private val _state = MutableStateFlow<SearchUiState>(SearchUiState.Loading)
        val state: StateFlow<SearchUiState> = _state.asStateFlow()

        private var allResults: List<SearchResult> = emptyList()
        private var query: String = ""
        private val listSearch = handle.get<Boolean>("listSearch") == true

        // The Activities library's own search entry (ERR-006's library critique): active
        // activities only, not the goal/habit/project/task fan-out `combineResults` does for
        // ordinary Search - archived activities are reached through the library's archive button
        // instead, not through this search.
        private val activitiesOnly = handle.get<Boolean>("activitiesOnly") == true

        init {
            viewModelScope.launch {
                authRepository
                    .observeUserId()
                    .flatMapLatest { userId ->
                        if (userId == null) {
                            flowOf<AppResult<List<SearchResult>>?>(null)
                        } else {
                            observeAllResults(userId)
                        }
                    }.collect { result -> onResultsLoaded(result) }
            }
        }

        private fun observeAllResults(userId: UserId) =
            when {
                listSearch -> {
                    combine(getProjectsUseCase.execute(userId), getTasksUseCase.execute(userId), ::listResults)
                }
                activitiesOnly -> activeActivityResults(getActivitiesUseCase.execute(userId))
                else ->
                    combine(
                        getGoalsUseCase.execute(userId),
                        getActivitiesUseCase.execute(userId),
                        getHabitsUseCase.execute(userId),
                        getProjectsUseCase.execute(userId),
                        getTasksUseCase.execute(userId),
                    ) { goals, activities, habits, projects, tasks ->
                        combineResults(goals, activities, habits, projects, tasks)
                    }
            }

        private fun activeActivityResults(activities: Flow<AppResult<List<Activity>>>) =
            activities.map { result ->
                when (result) {
                    is AppResult.Failure -> result
                    is AppResult.Success -> {
                        val active = result.value.filterNot { it.archived }
                        AppResult.Success(active.map { SearchResult.ActivityResult(it.id, it.title) })
                    }
                }
            }

        private fun combineResults(
            goals: AppResult<List<Goal>>,
            activities: AppResult<List<Activity>>,
            habits: AppResult<List<Habit>>,
            projects: AppResult<List<Project>>,
            tasks: AppResult<List<Task>>,
        ): AppResult<List<SearchResult>> {
            val failure =
                listOf(goals, activities, habits, projects, tasks)
                    .filterIsInstance<AppResult.Failure>()
                    .firstOrNull()
            if (failure != null) return failure
            val results =
                goals.toResultsOrEmpty { SearchResult.GoalResult(it.id, it.title, it.deadline) } +
                    activities.toResultsOrEmpty { SearchResult.ActivityResult(it.id, it.title) } +
                    habits.toResultsOrEmpty { SearchResult.HabitResult(it.id, it.title) } +
                    projects.toResultsOrEmpty { SearchResult.ProjectResult(it.id, it.title) } +
                    tasks.toResultsOrEmpty { SearchResult.TaskResult(it.id, it.title, it.date) }
            return AppResult.Success(results)
        }

        private fun listResults(
            projects: AppResult<List<Project>>,
            tasks: AppResult<List<Task>>,
        ): AppResult<List<SearchResult>> {
            val error = listOf(projects, tasks).filterIsInstance<AppResult.Failure>().firstOrNull()
            if (error != null) return error
            val lists =
                (projects as? AppResult.Success)
                    ?.value
                    .orEmpty()
                    .filterNot { it.archived || it.sync.isDeleted }
                    .associate { it.id to it.title }
            val actions =
                (tasks as? AppResult.Success)
                    ?.value
                    .orEmpty()
                    .filterNot { it.archived || it.sync.isDeleted }
                    .mapNotNull { task ->
                        lists[task.projectId]?.let { SearchResult.TaskResult(task.id, task.title, task.date, it) }
                    }
            return AppResult.Success(
                lists.map { (id, title) -> SearchResult.ProjectResult(id, title, namedList = true) } + actions,
            )
        }

        private fun <T> AppResult<List<T>>.toResultsOrEmpty(map: (T) -> SearchResult): List<SearchResult> =
            (this as? AppResult.Success)?.value?.map(map).orEmpty()

        private fun onResultsLoaded(result: AppResult<List<SearchResult>>?) {
            _state.value =
                when (result) {
                    null -> SearchUiState.SignedOut
                    is AppResult.Failure -> SearchUiState.Error
                    is AppResult.Success -> {
                        allResults = result.value
                        SearchUiState.Content(query = query, results = filteredResults())
                    }
                }
        }

        fun onQueryChanged(value: String) {
            query = value
            val current = _state.value
            if (current is SearchUiState.Content) {
                _state.value = current.copy(query = value, results = filteredResults())
            }
        }

        private fun filteredResults(): List<SearchResult> =
            if (query.isBlank()) {
                emptyList()
            } else {
                allResults.filter { it.title.contains(query, ignoreCase = true) }
            }
    }
