package com.stepwise.feature.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.model.TaskId
import com.stepwise.core.model.TodayAgenda
import com.stepwise.core.model.TodayItem
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.CompleteOccurrenceUseCase
import com.stepwise.domain.usecase.CycleAgendaMarkUseCase
import com.stepwise.domain.usecase.EditTaskUseCase
import com.stepwise.domain.usecase.GetTodayAgendaUseCase
import com.stepwise.domain.usecase.SetTaskStepCheckedUseCase
import com.stepwise.domain.usecase.canCheckInline
import com.stepwise.domain.usecase.rescheduleAgendaItem
import com.stepwise.domain.usecase.stableKey
import com.stepwise.domain.usecase.toCompletionTarget
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import javax.inject.Inject

/**
 * The exact "Today → item → execute → canonical Session" flow `/ROADMAP.md` DEV-015 names —
 * [GetTodayAgendaUseCase] (DEV-014) reactively drives [state], a tap routes through
 * [CompleteOccurrenceUseCase] (DEV-009) and never writes anything itself. No manual re-fetch
 * after a completion: [GetTodayAgendaUseCase]'s own `combine` over every underlying repository's
 * `observeAll` recomputes automatically once the written `Session` row reaches the same Room
 * database, the same reactivity Room's own invalidation tracking already gives every other screen
 * in this app for free.
 *
 * **`"Goal progress update → Progress representation"` stops short of DEV-015's own ROADMAP.md
 * one-liner** — `TodayAgenda.completedCount`/`totalCount` (Today-local) is all `events`/`state`
 * ever surface; no Goal-level progress number exists anywhere yet, since DEV-019's Calculation
 * Engine hasn't been built. Disclosed, not silently narrowed — tracked in `PROJECT_STATE.md`.
 *
 * **[onCycleMark] guards against a double-tap firing two concurrent completions** for the same
 * item (DEV-015 review, adversarial reviewer, MEDIUM) — [pendingItemKeys] tracks which items
 * already have a completion in flight and ignores a repeat tap until it resolves, closing the
 * realistic UI-driven race even though `item.isCompleted` alone doesn't update until the agenda's
 * own reactive round trip completes; `TodayScreen` also reads [pendingItemKeys] to show a pending
 * indicator instead of the plain icon while a tap is in flight (DEV-015 review, user-flow
 * reviewer, MEDIUM — a tap previously gave no feedback until the full round trip completed). A
 * failed completion is surfaced via [events] (DEV-015 review, user-flow reviewer, HIGH — the
 * earlier draft discarded the `AppResult` entirely, so a failed tap looked identical to a
 * successful one).
 *
 * `TimeZone.currentSystemDefault()` is the one place this app reads the device's own timezone —
 * everywhere else timezone-dependent (DEV-014's Use Case itself) takes it as a parameter rather
 * than reading platform state directly (DEVELOPMENT_PROTOCOL.md rule 11's "no raw system time API
 * outside Clock" extends the same way to timezone: a UI layer reading it once at this one
 * boundary, not a second place quietly re-deriving it).
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class TodayViewModel
    @Inject
    // The agenda, its manual order override, and the three write paths use distinct contracts.
    @Suppress("LongParameterList")
    constructor(
        private val authRepository: AuthRepository,
        private val getTodayAgendaUseCase: GetTodayAgendaUseCase,
        private val todayOrderStore: TodayOrderStore,
        private val completeOccurrenceUseCase: CompleteOccurrenceUseCase,
        private val cycleAgendaMarkUseCase: CycleAgendaMarkUseCase,
        private val setTaskStepCheckedUseCase: SetTaskStepCheckedUseCase,
        private val editTaskUseCase: EditTaskUseCase,
        private val clock: Clock,
    ) : ViewModel() {
        private val _state = MutableStateFlow<TodayUiState>(TodayUiState.Loading)
        val state: StateFlow<TodayUiState> = _state.asStateFlow()

        private val _events = MutableSharedFlow<TodayEvent>(extraBufferCapacity = 1)
        val events: SharedFlow<TodayEvent> = _events.asSharedFlow()

        private var currentUserId: UserId? = null
        private val _pendingItemKeys = MutableStateFlow<Set<String>>(emptySet())
        val pendingItemKeys: StateFlow<Set<String>> = _pendingItemKeys.asStateFlow()

        private val _rescheduleItem = MutableStateFlow<TodayItem?>(null)
        val rescheduleItem: StateFlow<TodayItem?> = _rescheduleItem.asStateFlow()

        private val _isEditingOrder = MutableStateFlow(false)
        val isEditingOrder: StateFlow<Boolean> = _isEditingOrder.asStateFlow()

        init {
            viewModelScope.launch {
                authRepository
                    .observeUserId()
                    .flatMapLatest { userId ->
                        if (currentUserId != userId) {
                            onRescheduleDismissed()
                            _isEditingOrder.value = false
                        }
                        currentUserId = userId
                        if (userId == null) {
                            flowOf<AppResult<TodayAgenda>?>(null)
                        } else {
                            combine(
                                getTodayAgendaUseCase.execute(userId, TimeZone.currentSystemDefault()),
                                todayOrderStore.observe(userId),
                            ) { result, order -> result.withManualOrder(order, today()) }
                        }
                    }.collect { result -> _state.value = result.toUiState() }
            }
        }

        /** Toggles the "Edit order" affordance `TodayScreen` renders for the standalone item list. */
        fun onToggleEditOrder() {
            _isEditingOrder.value = !_isEditingOrder.value
        }

        /** See [moveItem] for why [visibleItems] must be the on-screen list, not [TodayAgenda.items]. */
        fun onMoveItemUp(
            item: TodayItem,
            visibleItems: List<TodayItem>,
        ) {
            currentUserId?.let { moveItem(item, visibleItems, MOVE_UP, ReorderContext(it, today(), todayOrderStore)) }
        }

        fun onMoveItemDown(
            item: TodayItem,
            visibleItems: List<TodayItem>,
        ) {
            currentUserId?.let { moveItem(item, visibleItems, MOVE_DOWN, ReorderContext(it, today(), todayOrderStore)) }
        }

        fun onChecklistMark(
            item: TodayItem,
            stepId: String,
            checked: Boolean,
        ) {
            if (!item.canCheckInline(today())) return
            submit(item, TodayEvent.CompletionFailed) { userId ->
                setTaskStepCheckedUseCase.execute(
                    userId,
                    TaskId(item.sourceId),
                    stepId,
                    checked,
                    TimeZone.currentSystemDefault(),
                    item.occurrenceDate,
                )
            }
        }

        fun onCycleMark(item: TodayItem) {
            submit(item, TodayEvent.CompletionFailed) { userId ->
                cycleAgendaMarkUseCase.execute(userId, item)
            }
        }

        internal fun today(): LocalDate = clock.todayIn(TimeZone.currentSystemDefault())

        fun onRescheduleClicked(item: TodayItem) {
            _rescheduleItem.value = overdueItem(_state.value, item)
        }

        fun onRescheduleDismissed() {
            _rescheduleItem.value = null
        }

        fun onRescheduleDateSelected(date: LocalDate) {
            val selected = _rescheduleItem.value ?: return
            onRescheduleDismissed()
            val item = overdueItem(_state.value, selected)
            if (item == null) {
                _events.tryEmit(TodayEvent.RescheduleFailed)
                return
            }
            submit(item, TodayEvent.RescheduleFailed) { userId ->
                completeOccurrenceUseCase.rescheduleAgendaItem(
                    editTaskUseCase,
                    userId,
                    item.toCompletionTarget(),
                    if (item.hasChecklist) TaskId(item.sourceId) else null,
                    date,
                )
            }
        }

        private fun submit(
            item: TodayItem,
            failure: TodayEvent,
            run: suspend (UserId) -> AppResult<*>,
        ) {
            val userId = currentUserId ?: return
            val key = item.stableKey()
            if (key in _pendingItemKeys.value) return
            _pendingItemKeys.value = _pendingItemKeys.value + key
            viewModelScope.launch {
                try {
                    if (run(userId) is AppResult.Failure) {
                        _events.emit(failure)
                    }
                } finally {
                    _pendingItemKeys.value = _pendingItemKeys.value - key
                }
            }
        }
    }

/**
 * Applies a manual [TodayOrder] to [TodayAgenda.items]' own display order — [TodayAgenda.focus]
 * is deliberately left untouched (still the highest-[TodayItem.goalImpactScore] item,
 * `GetTodayAgendaUseCase`'s own automatic ranking), and so are [TodayAgenda.completedCount]/
 * [TodayAgenda.totalCount]/[TodayAgenda.inboxCount] (all order-independent already) - a manual
 * reorder changes how the list reads, not which item is "Focus" or any of today's own counts
 * (ERR-007, `ERROR_REGISTER.md`, a disclosed product choice, not an oversight).
 *
 * [order] is ignored outright when its own [TodayOrder.date] isn't [today] - a stale order saved
 * on a previous day must never silently reorder a different day's different item set. Any
 * current item whose key isn't in [TodayOrder.itemKeys] (new since the order was last saved, or
 * never part of the standalone list the order was built from - `TodayScreen`'s own
 * `routineTargets` filter excludes some [TodayAgenda.items] rows from that list) is appended at
 * the end in its existing (automatic-ranking) relative order, rather than dropped.
 */
private fun TodayAgenda.reordered(
    order: TodayOrder?,
    today: LocalDate,
): TodayAgenda {
    if (order == null || order.date != today || order.itemKeys.isEmpty()) return this
    val byKey = items.associateBy { it.stableKey() }
    val reorderedItems = order.itemKeys.mapNotNull { byKey[it] } + items.filterNot { it.stableKey() in order.itemKeys }
    return copy(items = reorderedItems)
}

private fun AppResult<TodayAgenda>.withManualOrder(
    order: TodayOrder?,
    today: LocalDate,
): AppResult<TodayAgenda> =
    when (this) {
        is AppResult.Failure -> this
        is AppResult.Success -> AppResult.Success(value.reordered(order, today))
    }

private fun AppResult<TodayAgenda>?.toUiState(): TodayUiState =
    when (this) {
        null -> TodayUiState.SignedOut
        is AppResult.Success -> TodayUiState.Content(value)
        is AppResult.Failure -> TodayUiState.Error(error.message)
    }

private fun overdueItem(
    state: TodayUiState,
    item: TodayItem,
): TodayItem? =
    (state as? TodayUiState.Content)
        ?.agenda
        ?.overdue
        ?.firstOrNull { it.stableKey() == item.stableKey() && it.recurrenceRuleId == null }

/** Everything [moveItem] needs about the signed-in user besides the move itself. */
private class ReorderContext(
    val userId: UserId,
    val today: LocalDate,
    val store: TodayOrderStore,
)

/**
 * [visibleItems] is the exact currently-rendered standalone list (never the full
 * [TodayAgenda.items]) - the only list whose on-screen neighbor an Up/Down tap can mean, since
 * `TodayScreen`'s own `routineTargets` filter excludes some [TodayAgenda.items] rows from view
 * without [TodayViewModel] knowing which.
 */
private fun moveItem(
    item: TodayItem,
    visibleItems: List<TodayItem>,
    delta: Int,
    context: ReorderContext,
) {
    val keys = visibleItems.map { it.stableKey() }
    val index = keys.indexOf(item.stableKey())
    val target = index + delta
    if (index < 0 || target !in keys.indices) return
    val reorderedKeys = keys.toMutableList()
    reorderedKeys[index] = reorderedKeys[target].also { reorderedKeys[target] = reorderedKeys[index] }
    context.store.update(context.userId, TodayOrder(context.today, reorderedKeys))
}

private const val MOVE_UP = -1
private const val MOVE_DOWN = 1

/** A one-off, non-persisted signal for `TodayScreen` to show (a Snackbar) and then forget. */
sealed interface TodayEvent {
    data object CompletionFailed : TodayEvent

    data object RescheduleFailed : TodayEvent
}
