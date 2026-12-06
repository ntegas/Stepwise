package com.stepwise.app.programme

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.plusDays
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.repository.CompositionRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import javax.inject.Inject

internal data class ProgrammeSummary(
    val id: String,
    val title: String,
)

internal data class ProgrammeListState(
    val loading: Boolean = true,
    val programmes: List<ProgrammeSummary> = emptyList(),
    val signedOut: Boolean = false,
    val failed: Boolean = false,
)

/**
 * FB-W07 user-flow review (CRITICAL): once created, a Programme had no screen anywhere that could
 * find it again - unlike Routine, whose every child is always scheduled so Today/Plan (FB-W06)
 * already surfaces it, Programme's own defining feature is on-demand access (§79), which by
 * design never puts it on a specific day. This list closes that loop: every Programme the owner
 * has, titled from its own latest revision, tap to edit.
 *
 * [CompositionRepository] has no reactive `observe*` (unlike [com.stepwise.domain.repository.ProjectRepository]'s
 * own list, which [com.stepwise.feature.goals.ProjectListViewModel] can just collect) - every read
 * here is a one-shot suspend call, so [refresh] exists to be called again each time this screen's
 * own Route re-enters composition (navigating back from Create/Edit), not only once at [init].
 */
@HiltViewModel
internal class ProgrammeListViewModel
    @Inject
    constructor(
        private val auth: AuthRepository,
        private val compositions: CompositionRepository,
        private val clock: Clock,
    ) : ViewModel() {
        private val mutable = MutableStateFlow(ProgrammeListState())
        val state = mutable.asStateFlow()

        init {
            refresh()
        }

        fun refresh() {
            viewModelScope.launch {
                val owner = auth.observeUserId().first()
                if (owner == null) {
                    mutable.value = ProgrammeListState(loading = false, signedOut = true)
                    return@launch
                }
                mutable.update { it.copy(loading = true, failed = false) }
                val date = clock.todayIn(TimeZone.currentSystemDefault()).plusDays(1)
                when (val ids = compositions.getProgrammeIds(owner)) {
                    is AppResult.Failure -> mutable.update { it.copy(loading = false, failed = true) }
                    is AppResult.Success -> {
                        val summaries =
                            ids.value.mapNotNull { id ->
                                val result = compositions.getRevisionAtDate(owner, id, date)
                                val title = (result as? AppResult.Success)?.value?.revision?.title
                                title?.let { ProgrammeSummary(id, it) }
                            }
                        mutable.value =
                            ProgrammeListState(loading = false, programmes = summaries.sortedBy { it.title })
                    }
                }
            }
        }
    }
