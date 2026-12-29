package com.stepwise.app.composition

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.calculation.PeriodKind
import com.stepwise.core.calculation.PeriodRange
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.common.plusDays
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.CompositionPeriodHistory
import com.stepwise.domain.usecase.ExecutableTitles
import com.stepwise.domain.usecase.GetCompositionPeriodHistoryUseCase
import com.stepwise.domain.usecase.ManageRoutineScheduleUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import javax.inject.Inject

internal sealed interface CompositionHistoryState {
    data object Loading : CompositionHistoryState

    data object Unavailable : CompositionHistoryState

    data class Content(
        val range: PeriodRange,
        val history: CompositionPeriodHistory,
        val titles: Map<Pair<ExecutableKind, String>, String>,
        val canGoForward: Boolean,
    ) : CompositionHistoryState
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
internal class CompositionHistoryViewModel
    @Inject
    @Suppress("LongParameterList") // Reads history and restores archived routines through canonical commands.
    constructor(
        handle: SavedStateHandle,
        private val auth: AuthRepository,
        events: DomainEventBus,
        private val history: GetCompositionPeriodHistoryUseCase,
        private val clock: Clock,
        private val titles: ExecutableTitles,
        private val schedule: ManageRoutineScheduleUseCase,
    ) : ViewModel() {
        private val zone = TimeZone.currentSystemDefault()
        private val id = handle.get<String>("compositionId")
        private val selection = MutableStateFlow(PeriodRange.week(today()))
        private val changes = events.events.onStart { emit(DomainEvent.DataChanged("Composition")) }

        val state =
            combine(auth.observeUserId(), selection, changes) { owner, range, _ -> owner to range }
                .transformLatest { (owner, range) ->
                    emit(CompositionHistoryState.Loading)
                    emit(load(owner, range))
                }.stateIn(
                    viewModelScope,
                    SharingStarted.WhileSubscribed(replayExpirationMillis = 0),
                    CompositionHistoryState.Loading,
                )

        fun select(kind: PeriodKind) {
            val current = selection.value
            val today = today()
            val anchor = if (today in current) today else checkNotNull(current.start)
            selection.value = period(kind, anchor)
        }

        fun previous() {
            selection.value.previous()?.let { selection.value = it }
        }

        fun next() {
            val current = selection.value
            if (current.end < today()) selection.value = period(current.kind, current.end.plusDays(1))
        }

        suspend fun restoreRoutine(): Boolean {
            val owner = auth.observeUserId().first()
            val routine = id
            return owner != null &&
                routine != null &&
                schedule.archive(owner, routine, false, zone) is AppResult.Success
        }

        private fun today(): LocalDate = clock.todayIn(zone)

        private suspend fun load(
            owner: UserId?,
            range: PeriodRange,
        ): CompositionHistoryState {
            val compositionId = id
            if (owner == null || compositionId == null) return CompositionHistoryState.Unavailable
            val from = checkNotNull(range.start)
            return when (val result = history.execute(owner, compositionId, from..range.end, zone)) {
                is AppResult.Failure -> CompositionHistoryState.Unavailable
                is AppResult.Success ->
                    CompositionHistoryState.Content(
                        range,
                        result.value,
                        readTitles(owner, result.value),
                        range.end < today(),
                    )
            }
        }

        private suspend fun readTitles(
            owner: UserId,
            period: CompositionPeriodHistory,
        ): Map<Pair<ExecutableKind, String>, String> {
            val sources =
                period.days
                    .flatMap { day ->
                        day.children.map { it.child.target } + day.onDemand.map { it.target }
                    }.map { it.sourceType to it.sourceId }
                    .toSet()
            return buildMap {
                for ((kind, id) in sources) {
                    titles.title(owner, kind, id)?.let { put(kind to id, it) }
                }
            }
        }
    }

private fun period(
    kind: PeriodKind,
    anchor: LocalDate,
): PeriodRange =
    when (kind) {
        PeriodKind.WEEK -> PeriodRange.week(anchor)
        PeriodKind.MONTH -> PeriodRange.month(anchor)
        PeriodKind.YEAR -> PeriodRange.year(anchor)
        PeriodKind.ALL_TIME -> error("Composition history requires a bounded period")
    }
