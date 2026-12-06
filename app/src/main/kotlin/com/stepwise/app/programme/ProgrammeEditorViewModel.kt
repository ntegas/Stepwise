package com.stepwise.app.programme

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.plusDays
import com.stepwise.core.model.Activity
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.ActivityRepository
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.repository.CompositionRepository
import com.stepwise.domain.repository.LifeAreaRepository
import com.stepwise.domain.usecase.SaveProgrammeCommand
import com.stepwise.domain.usecase.SaveProgrammeUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import javax.inject.Inject

/**
 * [com.stepwise.app.routine.RoutineInterval]'s own sibling for Programme (FB-W07): only two
 * choices rather than three, since Programme's own defining difference is on-demand access
 * (§79), not a choice of recurrence cadence. [SCHEDULED] is deliberately a single calendar date
 * (the same "effective tomorrow" convention Routine already uses, ADR-023's own cutover rule) -
 * not a week/month/year date-range picker. Full staged-range UI remains open UI/design work, not
 * invented here without one; see [com.stepwise.domain.usecase.SaveProgrammeUseCase]'s own KDoc
 * and ADR-023 for the underlying model already supporting a wider range once that UI exists.
 */
internal enum class ProgrammeSchedule {
    ON_DEMAND,
    SCHEDULED,
}

internal data class ProgrammeEditorState(
    val owner: UserId? = null,
    val title: String = "",
    val activities: List<Activity> = emptyList(),
    val lifeAreas: List<LifeArea> = emptyList(),
    val ordered: List<ActivityId> = emptyList(),
    val schedules: Map<ActivityId, ProgrammeSchedule> = emptyMap(),
    val saving: Boolean = false,
    val saved: Boolean = false,
    val failed: Boolean = false,
    // FB-W07 user-flow review (LOW): distinct from [failed] (a save failure) - this Programme's
    // own revision couldn't be loaded for editing (unsupported placement, or the composition
    // isn't found), so "Could not update" would mislead the user into thinking they tried and
    // failed to save, when nothing was saved at all.
    val loadFailed: Boolean = false,
) {
    val canSave: Boolean
        get() {
            val hasDraft = title.isNotBlank() && ordered.isNotEmpty()
            val available = ordered.all { id -> activities.any { it.id == id } }
            val ready = !saving && !saved
            return hasDraft && available && ready
        }

    // Life Area name (or null for "Ungrouped") -> that group's own activities - the Library
    // grouping §79 names, read-only display logic kept out of the Composable itself
    // (/DEVELOPMENT_PROTOCOL.md's own "no business logic in UI" rule).
    //
    // FB-W07 design review (MEDIUM): groups are ordered by each Life Area's own [LifeArea.sortOrder]
    // (the user's own arrangement, the same convention LifeAreaListViewModel/
    // GetLifePlanOverviewUseCase already follow), not raw groupBy iteration order, which depended
    // on activity-creation order and could land "Ungrouped" anywhere. "Ungrouped" is placed last,
    // deterministically, and only when non-empty.
    //
    // FB-W07 design review (LOW): an activity whose Life Area is archived (so absent from [byId],
    // since [lifeAreas] is already filtered to non-archived in this ViewModel's init) is excluded
    // from the Library entirely rather than silently reclassified as "Ungrouped" - a conscious
    // choice, not an accident of the lookup.
    fun activitiesByLifeArea(): List<Pair<LifeArea?, List<Activity>>> {
        val byId = lifeAreas.associateBy { it.id }
        val visible = activities.filter { it.lifeAreaId == null || byId.containsKey(it.lifeAreaId) }
        val grouped = visible.groupBy { it.lifeAreaId?.let(byId::get) }
        val ordered = lifeAreas.sortedBy { it.sortOrder }.mapNotNull { area -> grouped[area]?.let { area to it } }
        val ungrouped = grouped[null]
        return if (ungrouped.isNullOrEmpty()) ordered else ordered + (null to ungrouped)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
internal class ProgrammeEditorViewModel
    @Inject
    @Suppress("LongParameterList") // One repository/Use Case per thing this screen loads, picks from, or saves to.
    constructor(
        auth: AuthRepository,
        activities: ActivityRepository,
        lifeAreas: LifeAreaRepository,
        private val compositions: CompositionRepository,
        private val saveProgramme: SaveProgrammeUseCase,
        private val clock: Clock,
        handle: SavedStateHandle,
    ) : ViewModel() {
        private val mutable = MutableStateFlow(ProgrammeEditorState())
        val state = mutable.asStateFlow()
        private val programmeId = handle.get<String>("programmeId")
        private var original = emptyMap<ActivityId, CompositionPlacement>()

        // FB-W07 user-flow review (HIGH): the resolved date a "Scheduled" child's own FilterChip
        // silently means - shown next to the chip itself (ProgrammeEditorScreen), not only once in
        // a banner at the top of the screen, since a user scrolled past that banner has no other
        // way to learn "Scheduled" means "starts tomorrow" rather than a date they get to pick.
        val scheduledStartsOn: LocalDate
            get() = clock.todayIn(TimeZone.currentSystemDefault()).plusDays(1)

        init {
            viewModelScope.launch {
                auth
                    .observeUserId()
                    .flatMapLatest { owner ->
                        if (owner == null) {
                            flowOf(Triple(owner, emptyList<Activity>(), emptyList<LifeArea>()))
                        } else {
                            combine(activities.observeAll(owner), lifeAreas.observeAll(owner)) { acts, areas ->
                                Triple(owner, acts.filterNot(Activity::archived), areas.filterNot(LifeArea::archived))
                            }
                        }
                    }.collect { (owner, available, areas) ->
                        if (mutable.value.owner != owner) {
                            original = emptyMap()
                            loadDraft(owner)
                        }
                        mutable.update { current -> current.copy(activities = available, lifeAreas = areas) }
                    }
            }
        }

        private suspend fun loadDraft(owner: UserId?) {
            val draft = ProgrammeEditorState(owner = owner)
            val id = programmeId
            if (owner == null || id == null) {
                mutable.value = draft
                return
            }
            val date = clock.todayIn(TimeZone.currentSystemDefault()).plusDays(1)
            val result = compositions.getRevisionAtDate(owner, id, date)
            val revision = (result as? AppResult.Success)?.value?.revision
            val placements = revision?.placements.orEmpty()
            val editable = placements.all { it.sourceType == ExecutableKind.ACTIVITY }
            val unique = placements.distinctBy { it.sourceId }.size == placements.size
            if (revision == null || !editable || !unique) {
                mutable.value = draft.copy(loadFailed = true)
                return
            }
            original = placements.associateBy { ActivityId(it.sourceId) }
            val schedules = original.mapValues { (_, placement) -> placement.schedule() }
            mutable.value = draft.copy(title = revision.title, ordered = original.keys.toList(), schedules = schedules)
        }

        fun title(value: String) {
            mutable.update { it.copy(title = value, failed = false) }
        }

        fun toggle(id: ActivityId) {
            mutable.update { current ->
                val ordered = if (id in current.ordered) current.ordered - id else current.ordered + id
                current.copy(ordered = ordered, failed = false)
            }
        }

        fun moveUp(id: ActivityId) {
            mutable.update { current ->
                val position = current.ordered.indexOf(id)
                if (position <= 0) return@update current
                val ordered = current.ordered.toMutableList()
                ordered.removeAt(position)
                ordered.add(position - 1, id)
                current.copy(ordered = ordered)
            }
        }

        fun schedule(
            id: ActivityId,
            schedule: ProgrammeSchedule,
        ) {
            mutable.update { it.copy(schedules = it.schedules + (id to schedule)) }
        }

        fun save() {
            val draft = mutable.value
            val owner = draft.owner ?: return
            if (!draft.canSave) return
            val zone = TimeZone.currentSystemDefault()
            val firstDay = clock.todayIn(zone).plusDays(1)
            val children =
                draft.ordered.map { id ->
                    val schedule = draft.schedules[id] ?: ProgrammeSchedule.ON_DEMAND
                    val previous = original[id]
                    if (previous != null && previous.schedule() == schedule) {
                        previous
                    } else {
                        val startsOn = if (schedule == ProgrammeSchedule.ON_DEMAND) null else firstDay
                        CompositionPlacement(
                            id = id.value,
                            sourceType = ExecutableKind.ACTIVITY,
                            sourceId = id.value,
                            ruleId = null,
                            pattern = null,
                            startsOn = startsOn,
                            endsOn = null,
                            time = null,
                        )
                    }
                }
            val command = SaveProgrammeCommand(owner, programmeId, draft.title, children, zone)
            mutable.value = draft.copy(saving = true, failed = false)
            viewModelScope.launch {
                val result = saveProgramme.execute(command)
                mutable.update { current ->
                    if (current.owner != owner) {
                        current
                    } else {
                        current.copy(
                            saving = false,
                            saved = result is AppResult.Success,
                            failed = result is AppResult.Failure,
                        )
                    }
                }
            }
        }

        private fun CompositionPlacement.schedule(): ProgrammeSchedule =
            if (startsOn == null) ProgrammeSchedule.ON_DEMAND else ProgrammeSchedule.SCHEDULED
    }
