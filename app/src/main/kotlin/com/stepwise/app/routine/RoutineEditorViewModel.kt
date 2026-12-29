package com.stepwise.app.routine

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.app.navigation.ROUTINE_STEP_SEPARATOR
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.plusDays
import com.stepwise.core.model.Activity
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.RecurrencePattern
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.ActivityRepository
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.repository.CompositionBatchTransaction
import com.stepwise.domain.repository.CompositionRepository
import com.stepwise.domain.usecase.CreateActivityUseCase
import com.stepwise.domain.usecase.SaveRoutineCommand
import com.stepwise.domain.usecase.SaveRoutineUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import javax.inject.Inject

internal data class RoutineEditorState(
    val owner: UserId? = null,
    val title: String = "",
    val activities: List<Activity> = emptyList(),
    val ordered: List<ActivityId> = emptyList(),
    val newSteps: Map<ActivityId, String> = emptyMap(),
    val schedules: Map<ActivityId, RecurrencePattern> = emptyMap(),
    val timeTracking: Map<ActivityId, RoutineStepTimeDraft> = emptyMap(),
    val initialSchedule: RoutineDraftSchedule = RoutineDraftSchedule(),
    val scheduleUnavailable: Boolean = false,
    val dates: RoutineCycleDates = RoutineCycleDates(),
    val futureRevision: LocalDate? = null,
    // FIX-03/04 variant C (owner's 2026-12-15 protocol): a day-sequence/cycle, e.g. a 3-day
    // workout split where each day of the cycle runs a different set of steps. No new schema -
    // a cycle day is the existing `RecurrencePattern.EveryNDays(cycleLength)` already every other
    // step here can select, phased by `CompositionPlacement.startsOn` (also a pre-existing field,
    // just not previously varied per step within one routine). `cycleDayOffsets` is this editor's
    // own bookkeeping for which 0-indexed day of the cycle a step belongs to - presence as a key
    // is what the UI/`placement()` treat as "this step is on cycle-day scheduling".
    val cycleLength: Int = DEFAULT_CYCLE_LENGTH,
    val cycleDayOffsets: Map<ActivityId, Int> = emptyMap(),
    val saving: Boolean = false,
    val saved: Boolean = false,
    // Non-null only when a brand-new routine was just saved and today isn't one of its own
    // scheduled days - Today/Plan correctly show it starting from this date already (confirmed
    // by tracing GetCompositionDayUseCase/CompositionRepositoryImpl.saveNextRevision), the owner
    // simply had no way to know that without navigating there themselves. Never set on an edit:
    // an edit always defers to tomorrow and never blanks out today's already-resolved view.
    val savedNextDueDate: LocalDate? = null,
    // Which of Plan's two existing week tabs ("this week" vs "next week" - Plan has no finer-
    // grained jump) the saved routine's own next due day falls in, so "Open in calendar" lands
    // on the correct one. Meaningless while savedCanOpenCalendar is false.
    val savedOpensNextWeek: Boolean = false,
    // False when savedNextDueDate is further out than Plan's two reachable week tabs can show
    // (a free-text future start date can do this) - the dialog must not offer a calendar link
    // that would open the wrong week.
    val savedCanOpenCalendar: Boolean = false,
    val failed: Boolean = false,
) {
    val canSave: Boolean
        get() {
            val hasDraft = title.isNotBlank() && ordered.isNotEmpty()
            val available = ordered.all { id -> id in newSteps || activities.any { it.id == id } }
            val ready = !saving && !saved
            val hasWeekdays =
                ordered.none {
                    (schedules[it] as? RecurrencePattern.Weekly)?.daysOfWeek?.isEmpty() == true
                }
            val validSchedule = hasWeekdays && !scheduleUnavailable
            val validTime = ordered.none { timeTracking[it]?.invalid == true }
            val readyToSave = hasDraft && available && ready
            return readyToSave && validSchedule && validTime
        }
}

private const val THREE_DAYS = 3
private const val DEFAULT_CYCLE_LENGTH = 3
internal const val MIN_CYCLE_LENGTH = 2
internal const val MAX_CYCLE_LENGTH = 7

internal enum class RoutineInterval(
    val days: Int,
) {
    DAILY(1),
    ALTERNATE(2),
    EVERY_THIRD(THREE_DAYS),
    ;

    fun pattern(): RecurrencePattern =
        if (this == DAILY) RecurrencePattern.Daily else RecurrencePattern.EveryNDays(days)
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
@Suppress("TooManyFunctions") // One field-setter per editable field, plus FIX-03/04's cycle scheduling sub-feature.
internal class RoutineEditorViewModel
    @Inject
    @Suppress("LongParameterList")
    constructor(
        auth: AuthRepository,
        activities: ActivityRepository,
        private val compositions: CompositionRepository,
        private val saveRoutine: SaveRoutineUseCase,
        private val clock: Clock,
        private val createActivity: CreateActivityUseCase,
        private val transaction: CompositionBatchTransaction,
        handle: SavedStateHandle,
    ) : ViewModel() {
        private val mutable = MutableStateFlow(RoutineEditorState())
        val state = mutable.asStateFlow()
        private val routineId = handle.get<String>("routineId")
        val isNewRoutine: Boolean get() = routineId == null
        private val initialTitle = handle.get<String>("actionTitle").orEmpty()
        private val scheduleSeed = if (isNewRoutine) RoutineDraftSchedule.read(handle) else RoutineDraftSchedule()

        // NAVIGATION_FIX_PROMPTS.md Block 2: carried over from the Task form's own goal/list
        // choice - a display-only shortcut on the Composition (ADR-023), only ever applied when
        // actually creating a brand-new routine, never when editing an existing one (an edit's
        // SavedStateHandle never carries these keys at all - RoutineNavGraph's `routineEdit/{id}`
        // route declares no such argument).
        private val initialGoalId = handle.get<String>("goalId")?.takeIf { isNewRoutine }?.let(::GoalId)
        private val initialProjectId = handle.get<String>("projectId")?.takeIf { isNewRoutine }?.let(::ProjectId)

        // Carried over from the Task form's own already-typed steps (`canStartStepSchedule`'s
        // relaxed gate) so upgrading a simple action to "different days for each step" never
        // discards what the user already entered - ADR-030 / owner's 2026-12-15 protocol §4.
        private val initialSteps: List<String> =
            handle
                .get<String>("actionSteps")
                .orEmpty()
                .split(ROUTINE_STEP_SEPARATOR)
                .map { it.trim() }
                .filter { it.isNotBlank() }
        private var nextDraftId = 0
        private var original = emptyMap<ActivityId, CompositionPlacement>()
        private var originalCycleOffsets = emptyMap<ActivityId, Int>()

        init {
            viewModelScope.launch {
                auth
                    .observeUserId()
                    .flatMapLatest { owner ->
                        if (owner == null) {
                            flowOf(null to emptyList())
                        } else {
                            activities.observeAll(owner).map { owner to it }
                        }
                    }.collect { (owner, available) ->
                        if (mutable.value.owner != owner) {
                            original = emptyMap()
                            originalCycleOffsets = emptyMap()
                            loadDraft(owner)
                        }
                        mutable.update { current ->
                            current.copy(activities = available)
                        }
                    }
            }
        }

        private suspend fun loadDraft(owner: UserId?) {
            val draft =
                RoutineEditorState(
                    owner = owner,
                    title = initialTitle,
                    initialSchedule = scheduleSeed,
                    dates = RoutineCycleDates(startText = scheduleSeed.start?.toString().orEmpty()),
                    scheduleUnavailable = scheduleSeed.unavailable(clock.todayIn(TimeZone.currentSystemDefault())),
                )
            val id = routineId
            if (owner == null || id == null) {
                mutable.value = seedCarriedOverSteps(draft)
                return
            }
            val date = clock.todayIn(TimeZone.currentSystemDefault()).plusDays(1)
            val result = compositions.getRevisionAtDate(owner, id, date)
            val active = (result as? AppResult.Success)?.value?.revision
            val future = if (result is AppResult.Success && active == null) futureRevision(owner, id, date) else null
            val revision = active ?: future
            val placements = revision?.placements.orEmpty()
            val editable = placements.all { it.sourceType == ExecutableKind.ACTIVITY }
            val unique = placements.distinctBy { it.sourceId }.size == placements.size
            if (revision == null || !editable || !unique) {
                mutable.value = draft.copy(failed = true)
                return
            }
            original = placements.associateBy { ActivityId(it.sourceId) }
            val patterns = original.mapNotNull { (id, placement) -> placement.pattern?.let { id to it } }.toMap()
            val (cycleLength, cycleDayOffsets) = reconstructCycle(original)
            originalCycleOffsets = cycleDayOffsets
            mutable.value =
                draft.copy(
                    title = revision.title,
                    dates = RoutineCycleDates.from(placements),
                    futureRevision = future?.effectiveOn,
                    ordered = original.keys.toList(),
                    schedules = patterns,
                    timeTracking =
                        original.mapValues { (_, placement) ->
                            RoutineStepTimeDraft(placement.timeTracking, placement.plannedMinutes?.toString().orEmpty())
                        },
                    cycleLength = cycleLength,
                    cycleDayOffsets = cycleDayOffsets,
                )
        }

        private suspend fun futureRevision(
            owner: UserId,
            id: String,
            after: LocalDate,
        ): com.stepwise.core.model.CompositionRevision? {
            val result = compositions.getAll(owner) as? AppResult.Success ?: return null
            return result.value
                .firstOrNull { it.id == id }
                ?.revisions
                .orEmpty()
                .filter { it.effectiveOn > after }
                .minByOrNull { it.effectiveOn }
        }

        /**
         * Re-derives which steps are on a FIX-03/04 variant-C cycle, and their day-within-cycle,
         * purely from already-persisted [CompositionPlacement]s - no separate "is this a cycle"
         * flag exists in storage, so an edited routine's cycle UI is reconstructed the same way a
         * fresh load of any other field would be. A cycle is only recognized when at least two
         * placements share one [RecurrencePattern.EveryNDays] interval but land on different
         * phases of it (`startsOn mod interval`) - a lone step using "every other day"/"every
         * three days" (the pre-existing, unrelated [RoutineInterval] chips) has only one phase and
         * is correctly left out, so this never mislabels those as a cycle.
         */
        private fun reconstructCycle(
            placements: Map<ActivityId, CompositionPlacement>,
        ): Pair<Int, Map<ActivityId, Int>> {
            val phased =
                placements.entries.mapNotNull { (id, placement) ->
                    val pattern = placement.pattern as? RecurrencePattern.EveryNDays ?: return@mapNotNull null
                    val startsOn = placement.startsOn ?: return@mapNotNull null
                    Triple(id, pattern.intervalDays, startsOn.toEpochDays())
                }
            val byInterval = phased.groupBy({ it.second }) { it.first to it.third }
            val (interval, members) =
                byInterval.entries
                    .firstOrNull { (interval, members) ->
                        members.map { it.second.mod(interval.toLong()) }.distinct().size >
                            1
                    }?.toPair()
                    ?: return DEFAULT_CYCLE_LENGTH to emptyMap()
            // Rebased on the group's chronologically earliest `startsOn`, not on whichever phase
            // value happens to be numerically smallest mod `interval` - that would flip day 0 and
            // day 1 depending on `today`'s own epoch-day parity on any given run.
            val baseEpochDay = members.minOf { it.second }
            val offsets =
                members.associate { (id, epochDay) ->
                    id to
                        (epochDay - baseEpochDay).mod(interval.toLong()).toInt()
                }
            return interval to offsets
        }

        fun title(value: String) {
            mutable.update { it.copy(title = value, failed = false) }
        }

        fun toggle(id: ActivityId) {
            mutable.update { current ->
                val ordered = if (id in current.ordered) current.ordered - id else current.ordered + id
                current.copy(
                    ordered = ordered,
                    newSteps = current.newSteps - id,
                    cycleDayOffsets = current.cycleDayOffsets - id,
                    timeTracking = current.timeTracking - id,
                    failed = false,
                )
            }
        }

        fun addDraftStep(title: String) {
            val name = title.trim()
            if (name.isBlank()) return
            mutable.update { current -> current.withDraftStep(name) }
        }

        private fun RoutineEditorState.withDraftStep(name: String): RoutineEditorState {
            val id = ActivityId("draft-step-${nextDraftId++}")
            return copy(ordered = ordered + id, newSteps = newSteps + (id to name), failed = false)
        }

        private fun seedCarriedOverSteps(draft: RoutineEditorState): RoutineEditorState =
            initialSteps.fold(draft) { state, title -> state.withDraftStep(title) }

        fun setTimeTracking(
            id: ActivityId,
            value: RoutineStepTimeDraft,
        ) {
            mutable.update { state ->
                if (state.saving || id !in state.ordered) {
                    state
                } else {
                    state.copy(
                        timeTracking = state.timeTracking + (id to value),
                        failed = false,
                    )
                }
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
            pattern: RecurrencePattern,
        ) {
            // Choosing one of the ordinary (Daily/Alternate/EveryThird/Weekly) chips always leaves
            // cycle-day mode, same as `enableCycleDay` always leaves it on - the two are mutually
            // exclusive per step, so there's only ever one active schedule UI for a given step.
            mutable.update {
                it.copy(
                    schedules = it.schedules + (id to pattern),
                    cycleDayOffsets =
                        it.cycleDayOffsets - id,
                )
            }
        }

        /** Puts [id] on FIX-03/04 variant-C cycle scheduling, defaulting to the cycle's first day. */
        fun enableCycleDay(id: ActivityId) {
            mutable.update { current ->
                current.copy(
                    schedules = current.schedules + (id to RecurrencePattern.EveryNDays(current.cycleLength)),
                    cycleDayOffsets = current.cycleDayOffsets + (id to 0),
                )
            }
        }

        /** Which 0-indexed day of the shared cycle [id] runs on - only meaningful once [enableCycleDay] was called. */
        fun setCycleDay(
            id: ActivityId,
            day: Int,
        ) {
            mutable.update { current ->
                current.copy(
                    cycleDayOffsets =
                        current.cycleDayOffsets + (id to day.coerceIn(0, current.cycleLength - 1)),
                )
            }
        }

        /** Changes the shared cycle length, re-phasing every step already on it so none fall outside it. */
        fun setCycleLength(length: Int) {
            val clamped = length.coerceIn(MIN_CYCLE_LENGTH, MAX_CYCLE_LENGTH)
            mutable.update { current ->
                val offsets = current.cycleDayOffsets.mapValues { (_, day) -> day.coerceAtMost(clamped - 1) }
                val schedules =
                    current.schedules.mapValues { (id, pattern) ->
                        if (id in offsets) RecurrencePattern.EveryNDays(clamped) else pattern
                    }
                current.copy(cycleLength = clamped, cycleDayOffsets = offsets, schedules = schedules)
            }
        }

        /**
         * The owner's "reusable, copyable day templates" (FIX-03/04 variant C): duplicates every
         * step currently on [sourceDay] as a new draft step on [targetDay], leaving the source
         * day's own steps untouched - a template is copied, not moved, so both days keep their
         * (now independent) steps.
         */
        fun copyCycleDay(
            sourceDay: Int,
            targetDay: Int,
        ) {
            if (sourceDay == targetDay) return
            mutable.update { current ->
                if (sourceDay !in 0 until current.cycleLength || targetDay !in 0 until current.cycleLength) {
                    return@update current
                }
                val templates =
                    current.ordered.filter { current.cycleDayOffsets[it] == sourceDay }.mapNotNull { id ->
                        val title = current.newSteps[id] ?: current.activities.firstOrNull { it.id == id }?.title
                        title?.let { it to (current.timeTracking[id] ?: RoutineStepTimeDraft()) }
                    }
                templates.fold(current) { state, (title, tracking) ->
                    val withStep = state.withDraftStep(title)
                    val newId = withStep.ordered.last()
                    withStep.copy(
                        schedules = withStep.schedules + (newId to RecurrencePattern.EveryNDays(withStep.cycleLength)),
                        cycleDayOffsets = withStep.cycleDayOffsets + (newId to targetDay),
                        timeTracking = withStep.timeTracking + (newId to tracking),
                    )
                }
            }
        }

        fun startDate(text: String) {
            mutable.update {
                it.copy(
                    dates = it.dates.copy(startText = text, startEdited = true),
                    scheduleUnavailable = false,
                )
            }
        }

        fun endDate(text: String) {
            mutable.update {
                it.copy(
                    dates = it.dates.copy(endText = text, endEdited = true),
                    scheduleUnavailable = false,
                )
            }
        }

        fun save() {
            val draft = mutable.value
            val owner = draft.owner
            val zone = TimeZone.currentSystemDefault()
            // A brand-new routine starts today unless the owner chose a later start date.
            // only an edit to an already-active routine defers to tomorrow (the same cutover
            // `SaveTaskWeekdaysUseCase` uses for a schedule change), so today's already-resolved
            // occurrences aren't silently rewritten. Creating today and never seeing it until
            // tomorrow was a confirmed bug (PROJECT_STATE.md), not the intended behavior.
            val today = clock.todayIn(zone)
            val firstEditableDay = if (isNewRoutine) today else today.plusDays(1)
            val firstDay = draft.dates.start?.takeIf { isNewRoutine || draft.dates.startEdited } ?: firstEditableDay
            val children = draft.ordered.map { id -> placement(id, draft, firstDay) }
            val invalidSeed = draft.initialSchedule.invalid && !draft.dates.startEdited
            if (invalidSeed || draft.dates.invalid(firstEditableDay) || children.any { it.invalidEndDate() }) {
                mutable.value = draft.copy(scheduleUnavailable = true)
                return
            }
            if (owner == null || !draft.canSave) return
            val command =
                SaveRoutineCommand(
                    owner,
                    routineId,
                    draft.title,
                    children,
                    zone,
                    draft.futureRevision,
                    goalId = initialGoalId,
                    projectId = initialProjectId,
                )
            val confirmation = confirmationFor(isNewRoutine, children, today)
            mutable.value = draft.copy(saving = true, failed = false)
            viewModelScope.launch {
                val result =
                    if (draft.newSteps.isEmpty()) {
                        saveRoutine.execute(command)
                    } else {
                        saveRoutine.executeWithNewSteps(command, draft.newSteps, createActivity, transaction)
                    }
                mutable.update { current ->
                    if (current.owner != owner) {
                        current
                    } else {
                        current.copy(
                            saving = false,
                            saved = result is AppResult.Success,
                            savedNextDueDate = confirmation.nextDueDate.takeIf { result is AppResult.Success },
                            savedOpensNextWeek = confirmation.opensNextWeek,
                            savedCanOpenCalendar = confirmation.canOpenCalendar,
                            failed = result is AppResult.Failure,
                        )
                    }
                }
            }
        }

        private fun placement(
            id: ActivityId,
            draft: RoutineEditorState,
            firstDay: LocalDate,
        ): CompositionPlacement {
            val previous = original[id]
            val selected = draft.schedules[id]
            val offset = draft.cycleDayOffsets[id]
            val preserveAnchor = keepsAnchor(previous, draft, id)
            val startsOn =
                if (preserveAnchor) previous?.startsOn else placementStart(draft, firstDay, offset)
            val pattern = if (preserveAnchor) previous?.pattern else selected ?: scheduleSeed.defaultPattern()
            val endsOn = draft.dates.endFor(pattern, previous)
            val ruleId = previous?.ruleId.takeIf { preserveAnchor && endsOn == previous?.endsOn }
            return CompositionPlacement(
                previous?.id ?: id.value,
                ExecutableKind.ACTIVITY,
                id.value,
                ruleId,
                pattern,
                startsOn,
                endsOn,
                previous?.time ?: scheduleSeed.time,
            ).withTimeTracking(draft.timeTracking[id] ?: RoutineStepTimeDraft())
        }

        private fun placementStart(
            draft: RoutineEditorState,
            firstDay: LocalDate,
            offset: Int?,
        ): LocalDate {
            val originalStart = draft.dates.start
            val base =
                when {
                    originalStart == null || draft.dates.startEdited -> firstDay
                    offset != null ->
                        originalCycleOffsets
                            .mapNotNull { (id, phase) -> original[id]?.startsOn?.plusDays(-phase) }
                            .minOrNull() ?: originalStart
                    else -> maxOf(firstDay, originalStart)
                }
            return base.plusDays(offset ?: 0)
        }

        private fun keepsAnchor(
            previous: CompositionPlacement?,
            draft: RoutineEditorState,
            id: ActivityId,
        ): Boolean =
            previous != null &&
                !draft.dates.startEdited &&
                (draft.schedules[id] == null || draft.schedules[id] == previous.pattern) &&
                draft.cycleDayOffsets[id] == originalCycleOffsets[id]
    }

private fun CompositionPlacement.invalidEndDate(): Boolean {
    val start = startsOn
    val end = endsOn
    return start != null && end != null && end < start
}
