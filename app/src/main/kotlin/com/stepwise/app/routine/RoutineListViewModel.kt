package com.stepwise.app.routine

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.plusDays
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.repository.CompositionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import javax.inject.Inject

internal data class RoutineSummary(
    val id: String,
    val title: String,
    val openDate: LocalDate,
    val hasUpcomingOccurrence: Boolean,
)

internal data class RoutineListState(
    val loading: Boolean = true,
    val routines: List<RoutineSummary> = emptyList(),
    val signedOut: Boolean = false,
    val failed: Boolean = false,
)

/**
 * NAVIGATION_FIX_PROMPTS.md Block 4: built literally on
 * [com.stepwise.app.programme.ProgrammeListViewModel]'s own pattern (its KDoc's claim that a
 * management list is something "Routine itself doesn't need" - because every Routine child used
 * to be always scheduled, so Today/Plan already surfaced it - was the actual gap this screen
 * closes: a Routine that is on-demand-only, or whose one occurrence has already passed, has no
 * other screen that can find it again). [CompositionRepository] has no reactive `observe*` for
 * either kind, so [refresh] exists to be called again on each re-entry, not only once at [init].
 *
 * [RoutineSummary.openDate] is the earliest date on or after today any of the routine's current
 * placements is actually scheduled ([nextScheduledDateOnOrAfter] - the same resolution Today/Plan
 * itself uses to decide what shows on a given day), falling back to today when none exists: an
 * on-demand-only or already-ended routine still opens rather than refusing to, it just lands on a
 * day with nothing scheduled on it ([RoutineSummary.hasUpcomingOccurrence] is false in that case,
 * so the screen can say so instead of silently opening an empty day).
 *
 * The title/placements come from `getRevisionAtDate(today.plusDays(1))`, not `today` - the same
 * choice [com.stepwise.app.programme.ProgrammeListViewModel] and
 * [com.stepwise.app.routine.RoutineEditorViewModel] already made for the identical ADR-023/
 * ADR-024 next-day cutover rule. Querying at `today` instead would show the stale pre-edit
 * revision for the rest of the day after any same-day edit, and - for a routine created today
 * whose only revision hasn't taken effect yet (`effectiveOn == today.plusDays(1)`) - would return
 * no revision at all, silently dropping a just-created routine from this list for its entire
 * first day.
 */
@HiltViewModel
internal class RoutineListViewModel
    @Inject
    constructor(
        private val auth: AuthRepository,
        private val compositions: CompositionRepository,
        private val clock: Clock,
    ) : ViewModel() {
        private val mutable = MutableStateFlow(RoutineListState())
        val state = mutable.asStateFlow()

        init {
            refresh()
        }

        fun refresh() {
            viewModelScope.launch {
                val owner = auth.observeUserId().first()
                if (owner == null) {
                    mutable.value = RoutineListState(loading = false, signedOut = true)
                    return@launch
                }
                mutable.update { it.copy(loading = true, failed = false) }
                val today = clock.todayIn(TimeZone.currentSystemDefault())
                val revisionDate = today.plusDays(1)
                when (val ids = compositions.getRoutineIds(owner)) {
                    is AppResult.Failure -> mutable.update { it.copy(loading = false, failed = true) }
                    is AppResult.Success -> {
                        val summaries = ids.value.mapNotNull { id -> routineSummary(owner, id, today, revisionDate) }
                        mutable.value = RoutineListState(loading = false, routines = summaries.sortedBy { it.title })
                    }
                }
            }
        }

        private suspend fun routineSummary(
            owner: UserId,
            id: String,
            today: LocalDate,
            revisionDate: LocalDate,
        ): RoutineSummary? {
            val result = compositions.getRevisionAtDate(owner, id, revisionDate)
            val revision = (result as? AppResult.Success)?.value?.revision ?: return null
            val nextOccurrence = revision.placements.nextScheduledDateOnOrAfter(today)
            return RoutineSummary(
                id = id,
                title = revision.title,
                openDate = nextOccurrence ?: today,
                hasUpcomingOccurrence = nextOccurrence != null,
            )
        }
    }
