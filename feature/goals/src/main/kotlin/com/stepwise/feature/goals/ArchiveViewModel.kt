package com.stepwise.feature.goals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.repository.CompositionRepository
import com.stepwise.domain.usecase.GetActivitiesUseCase
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetHabitsUseCase
import com.stepwise.domain.usecase.GetLifeAreasUseCase
import com.stepwise.domain.usecase.GetProjectsUseCase
import com.stepwise.domain.usecase.GetTasksUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

enum class ArchiveKind { GOAL, TASK, ACTIVITY, HABIT, PROJECT, AREA, ROUTINE }

internal data class ArchiveEntry(
    val kind: ArchiveKind,
    val id: String,
    val title: String,
)

internal sealed interface ArchiveState {
    data object Loading : ArchiveState

    data object Error : ArchiveState

    data class Content(
        val rows: List<ArchiveEntry>,
    ) : ArchiveState
}

@OptIn(ExperimentalCoroutinesApi::class)
@Suppress("LongParameterList") // One existing read use case per archived entity.
@HiltViewModel
class ArchiveViewModel
    @Inject
    constructor(
        auth: AuthRepository,
        private val goals: GetGoalsUseCase,
        private val tasks: GetTasksUseCase,
        private val activities: GetActivitiesUseCase,
        private val habits: GetHabitsUseCase,
        private val projects: GetProjectsUseCase,
        private val areas: GetLifeAreasUseCase,
        private val compositions: CompositionRepository,
        private val events: DomainEventBus,
    ) : ViewModel() {
        internal val state: StateFlow<ArchiveState> =
            auth
                .observeUserId()
                .flatMapLatest { owner ->
                    if (owner == null) {
                        flowOf(ArchiveState.Error)
                    } else {
                        observeArchive(owner).onStart { emit(ArchiveState.Loading) }
                    }
                }.stateIn(viewModelScope, SharingStarted.Eagerly, ArchiveState.Loading)

        private fun observeArchive(owner: UserId): Flow<ArchiveState> =
            combine(
                goals.execute(owner).archived {
                    val visible = it.status == LifecycleStatus.ARCHIVED && !it.sync.isDeleted
                    if (visible) ArchiveEntry(ArchiveKind.GOAL, it.id.value, it.title) else null
                },
                tasks.execute(owner).archived {
                    val visible = it.archived && !it.sync.isDeleted
                    if (visible) ArchiveEntry(ArchiveKind.TASK, it.id.value, it.title) else null
                },
                activities.execute(owner).archived {
                    val visible = it.archived && !it.sync.isDeleted
                    if (visible) ArchiveEntry(ArchiveKind.ACTIVITY, it.id.value, it.title) else null
                },
                habits.execute(owner).archived {
                    val visible = it.archived && !it.sync.isDeleted
                    if (visible) ArchiveEntry(ArchiveKind.HABIT, it.id.value, it.title) else null
                },
                projects.execute(owner).archived {
                    val visible = it.archived && !it.sync.isDeleted
                    if (visible) ArchiveEntry(ArchiveKind.PROJECT, it.id.value, it.title) else null
                },
                areas.execute(owner).archived {
                    val visible = it.archived && !it.sync.isDeleted
                    if (visible) ArchiveEntry(ArchiveKind.AREA, it.id.value, it.name) else null
                },
                archivedRoutines(owner),
            ) { groups ->
                if (groups.any { it == null }) {
                    ArchiveState.Error
                } else {
                    ArchiveState.Content(groups.filterNotNull().flatten())
                }
            }

        private fun archivedRoutines(owner: UserId): Flow<List<ArchiveEntry>?> =
            events.events.onStart { emit(DomainEvent.DataChanged("Composition")) }.map {
                when (val result = compositions.getAll(owner)) {
                    is AppResult.Failure -> null
                    is AppResult.Success ->
                        result.value
                            .mapNotNull { routine ->
                                val title = routine.revisions.maxByOrNull { it.effectiveOn }?.title
                                if (routine.kind == CompositionKind.ROUTINE && routine.archived && title != null) {
                                    ArchiveEntry(ArchiveKind.ROUTINE, routine.id, title)
                                } else {
                                    null
                                }
                            }.sortedBy(ArchiveEntry::title)
                }
            }
    }

private fun <T> Flow<AppResult<List<T>>>.archived(entry: (T) -> ArchiveEntry?): Flow<List<ArchiveEntry>?> =
    map { result ->
        when (result) {
            is AppResult.Failure -> null
            is AppResult.Success -> result.value.mapNotNull(entry).sortedBy(ArchiveEntry::title)
        }
    }
