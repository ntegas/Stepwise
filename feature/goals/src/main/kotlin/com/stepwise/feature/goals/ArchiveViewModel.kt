package com.stepwise.feature.goals

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.HabitId
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.repository.CompositionRepository
import com.stepwise.domain.usecase.EditActivityCommand
import com.stepwise.domain.usecase.EditActivityUseCase
import com.stepwise.domain.usecase.EditHabitCommand
import com.stepwise.domain.usecase.EditHabitUseCase
import com.stepwise.domain.usecase.EditLifeAreaCommand
import com.stepwise.domain.usecase.EditLifeAreaUseCase
import com.stepwise.domain.usecase.EditProjectCommand
import com.stepwise.domain.usecase.EditProjectUseCase
import com.stepwise.domain.usecase.EditTaskCommand
import com.stepwise.domain.usecase.EditTaskUseCase
import com.stepwise.domain.usecase.GetActivitiesUseCase
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetHabitsUseCase
import com.stepwise.domain.usecase.GetLifeAreasUseCase
import com.stepwise.domain.usecase.GetProjectsUseCase
import com.stepwise.domain.usecase.GetTasksUseCase
import com.stepwise.domain.usecase.ManageRoutineScheduleUseCase
import com.stepwise.domain.usecase.UpdateGoalStatusUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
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
// One existing read use case per archived entity, plus one existing restore mechanism per kind.
@Suppress("LongParameterList")
@HiltViewModel
class ArchiveViewModel
    @Inject
    constructor(
        private val auth: AuthRepository,
        private val goals: GetGoalsUseCase,
        private val tasks: GetTasksUseCase,
        private val activities: GetActivitiesUseCase,
        private val habits: GetHabitsUseCase,
        private val projects: GetProjectsUseCase,
        private val areas: GetLifeAreasUseCase,
        private val compositions: CompositionRepository,
        private val events: DomainEventBus,
        private val updateGoalStatus: UpdateGoalStatusUseCase,
        private val editTask: EditTaskUseCase,
        private val editActivity: EditActivityUseCase,
        private val editHabit: EditHabitUseCase,
        private val editProject: EditProjectUseCase,
        private val editLifeArea: EditLifeAreaUseCase,
        private val routineSchedule: ManageRoutineScheduleUseCase,
    ) : ViewModel() {
        private val zone = TimeZone.currentSystemDefault()
        private val restoreFailedEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        internal val restoreFailed: SharedFlow<Unit> = restoreFailedEvents.asSharedFlow()
        private val restoreSucceededEvents = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        internal val restoreSucceeded: SharedFlow<Unit> = restoreSucceededEvents.asSharedFlow()
        private val restoringIdsState = MutableStateFlow<Set<String>>(emptySet())
        internal val restoringKeys: StateFlow<Set<String>> = restoringIdsState.asStateFlow()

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

        /**
         * NAVIGATION_FIX_PROMPTS.md Block 9 (D8): no new unarchive mechanism - every branch below
         * calls the exact use case/repository method that already writes `archived = false` (or
         * the equivalent status) for that kind, just reached directly from the archive row instead
         * of requiring a detour through the entity's own screen first. For GOAL/ACTIVITY/HABIT/
         * ROUTINE that's the same call a dedicated "Вернуть"/reopen button already makes elsewhere
         * ([GoalDetailViewModel.reopen], [ActivityDetailViewModel.toggleArchived],
         * [HabitDetailViewModel.toggleArchived], [CompositionHistoryViewModel.restoreRoutine]).
         * TASK/PROJECT/AREA have no dedicated reopen button anywhere yet - only a checkbox inside
         * that entity's own edit form feeding into its full save(); for those three this reaches
         * the same underlying field through the same Edit*UseCase that form's save already calls,
         * not a second, independently-invented write path. [rows] already refreshes reactively
         * once the write commits, since every read use case above observes its repository's own
         * Flow. [restoringKeys] guards against a double-tap firing the same restore twice while the
         * first write is still in flight - each underlying write is independently idempotent, so
         * this isn't a correctness fix, just avoided wasted/duplicate work.
         */
        fun restore(
            kind: ArchiveKind,
            id: String,
        ) {
            // Keyed on kind+id, not the bare id: the same raw id can legitimately belong to two
            // different kinds at once (see ArchiveViewModelTest's own "separates same id across
            // types" case) - a bare-id key would disable an unrelated row's button by mistake.
            val key = "$kind:$id"
            if (key in restoringIdsState.value) return
            restoringIdsState.update { it + key }
            viewModelScope.launch {
                try {
                    val owner = auth.observeUserId().first()
                    val restored = owner != null && restoreEntry(owner, kind, id)
                    if (restored) restoreSucceededEvents.emit(Unit) else restoreFailedEvents.emit(Unit)
                } finally {
                    restoringIdsState.update { it - key }
                }
            }
        }

        private suspend fun restoreEntry(
            owner: UserId,
            kind: ArchiveKind,
            id: String,
        ): Boolean =
            when (kind) {
                ArchiveKind.GOAL -> updateGoalStatus.execute(owner, GoalId(id), LifecycleStatus.ACTIVE)
                ArchiveKind.TASK ->
                    editTask.execute(
                        EditTaskCommand(userId = owner, taskId = TaskId(id), archived = false),
                    )
                ArchiveKind.ACTIVITY ->
                    editActivity.execute(
                        EditActivityCommand(userId = owner, activityId = ActivityId(id), archived = false),
                    )
                ArchiveKind.HABIT ->
                    editHabit.execute(EditHabitCommand(userId = owner, habitId = HabitId(id), archived = false))
                ArchiveKind.PROJECT ->
                    editProject.execute(EditProjectCommand(userId = owner, projectId = ProjectId(id), archived = false))
                ArchiveKind.AREA ->
                    editLifeArea.execute(
                        EditLifeAreaCommand(userId = owner, lifeAreaId = LifeAreaId(id), archived = false),
                    )
                ArchiveKind.ROUTINE -> routineSchedule.archive(owner, id, archived = false, zone)
            }.let { it !is AppResult.Failure }
    }

private fun <T> Flow<AppResult<List<T>>>.archived(entry: (T) -> ArchiveEntry?): Flow<List<ArchiveEntry>?> =
    map { result ->
        when (result) {
            is AppResult.Failure -> null
            is AppResult.Success -> result.value.mapNotNull(entry).sortedBy(ArchiveEntry::title)
        }
    }
