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
import kotlinx.datetime.DatePeriod
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.minus
import kotlinx.datetime.plus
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
// Block 1.1's four small date-navigation actions (onPreviousDay/onNextDay/onJumpToToday/
// onDateSelected) each do one thing TodayScreen calls directly from a distinct control (two
// arrows, a shortcut button, a date picker) - splitting them into a separate class would only
// move the same public surface area elsewhere, not reduce it, and would separate them from the
// single _viewedDate state they all mutate.
@Suppress("TooManyFunctions")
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

        // The authoritative basis for the *next* moveItem call, kept in-memory so two Up/Down
        // taps fired before Compose recomposes (TodayScreen's visibleItems closure is otherwise
        // the same stale list for both) still apply in sequence rather than both computing the
        // same swap from the pre-first-tap snapshot. Reset whenever the signed-in user changes;
        // a stale date is already rejected per-call below, so no separate day-change reset. A
        // mutable holder, not a plain var, so the top-level moveItem (kept outside the class to
        // stay under detekt's TooManyFunctions threshold) can update it by reference.
        private val reorderState = ReorderState()
        private val _pendingItemKeys = MutableStateFlow<Set<String>>(emptySet())
        val pendingItemKeys: StateFlow<Set<String>> = _pendingItemKeys.asStateFlow()

        private val _rescheduleItem = MutableStateFlow<TodayItem?>(null)
        val rescheduleItem: StateFlow<TodayItem?> = _rescheduleItem.asStateFlow()

        private val _isEditingOrder = MutableStateFlow(false)
        val isEditingOrder: StateFlow<Boolean> = _isEditingOrder.asStateFlow()

        private val _orderMode = MutableStateFlow(TodayOrderMode.MANUAL)
        val orderMode: StateFlow<TodayOrderMode> = _orderMode.asStateFlow()

        // Block 1.1 date navigation - the day whose agenda is on screen, defaulting to [today].
        // Kept distinct from [today] everywhere: [today] always means the real device date (used
        // for canCheckInline/overdue-formatting/manual-order persistence), [viewedDate] means
        // whichever day the user is currently browsing. See GetTodayAgendaUseCase's KDoc for why
        // Overdue only ever populates when the two are equal, and [reordered]'s own KDoc for why
        // manual reorder is scoped to [today] only (TodayOrderStore is single-slot-per-owner, not
        // per-date - applying a browsed day's drag would silently clobber today's own saved order).
        private val _viewedDate = MutableStateFlow(today)
        val viewedDate: StateFlow<LocalDate> = _viewedDate.asStateFlow()

        // Whether [_viewedDate] is still following the live device date rather than pinned to an
        // explicit past/future browse. Without this, a screen left alive across midnight (an
        // ordinary ViewModel-retention scenario, no process death needed) would keep showing
        // yesterday's agenda under an empty Overdue bucket until the user noticed and tapped
        // "jump to today" - [onResumed] uses this flag to self-heal on every resume, but only
        // when the user wasn't deliberately looking at a different day.
        private var trackingToday = true

        init {
            viewModelScope.launch {
                authRepository
                    .observeUserId()
                    .combine(_viewedDate) { userId, viewedDate -> userId to viewedDate }
                    .flatMapLatest { (userId, viewedDate) ->
                        if (currentUserId != userId) {
                            onRescheduleDismissed()
                            _isEditingOrder.value = false
                            reorderState.lastApplied = null
                        }
                        currentUserId = userId
                        if (userId == null) {
                            _orderMode.value = TodayOrderMode.MANUAL
                            flowOf<AppResult<TodayAgenda>?>(null)
                        } else {
                            combine(
                                getTodayAgendaUseCase.execute(userId, TimeZone.currentSystemDefault(), viewedDate),
                                todayOrderStore.observe(userId),
                                todayOrderStore.observeMode(userId),
                            ) { result, order, mode ->
                                _orderMode.value = mode
                                result.withManualOrder(order, mode, viewedDate)
                            }
                        }
                    }.collect { result -> _state.value = result.toUiState() }
            }
        }

        fun onPreviousDay() = onViewedDateChanged(_viewedDate.value.minus(DatePeriod(days = 1)))

        fun onNextDay() = onViewedDateChanged(_viewedDate.value.plus(DatePeriod(days = 1)))

        fun onJumpToToday() = onViewedDateChanged(today)

        fun onDateSelected(date: LocalDate) = onViewedDateChanged(date)

        private fun onViewedDateChanged(date: LocalDate) {
            trackingToday = date == today
            if (date == _viewedDate.value) return
            if (date != today) _isEditingOrder.value = false
            _viewedDate.value = date
        }

        /**
         * Called from the screen's `ON_RESUME` lifecycle event. Self-heals [viewedDate] across a
         * midnight rollover that happened while this ViewModel stayed alive in the background -
         * see [trackingToday]'s KDoc. A no-op whenever the user had explicitly browsed to a
         * specific past/future date (that browse must never be silently overridden just because
         * the clock ticked over).
         */
        fun onResumed() {
            if (trackingToday && _viewedDate.value != today) _viewedDate.value = today
        }

        /**
         * Toggles the "Edit order" affordance `TodayScreen` renders for the standalone item list.
         * A no-op while browsing a non-today [viewedDate] - see [_viewedDate]'s own KDoc for why
         * manual reorder stays scoped to the real [today] until [TodayOrderStore] becomes per-date.
         */
        fun onToggleEditOrder() {
            if (_viewedDate.value != today) return
            _isEditingOrder.value = !_isEditingOrder.value
        }

        fun onOrderModeSelected(mode: TodayOrderMode) {
            currentUserId?.let { todayOrderStore.setMode(it, mode) }
        }

        /** See [moveItem] for why [visibleItems] must be the on-screen list, not [TodayAgenda.items]. */
        fun onMoveItem(
            item: TodayItem,
            visibleItems: List<TodayItem>,
            direction: MoveDirection,
        ) {
            currentUserId?.let {
                val context = ReorderContext(it, today, todayOrderStore, reorderState)
                moveItem(item, visibleItems, direction.delta, context)
            }
        }

        /**
         * Commits the drag gesture's final arrangement in one write, unlike [onMoveItem]'s
         * incremental ±1 swap - a drag can cross several positions in one continuous gesture, so
         * there is no single neighbor to swap with, only the finished list to persist. Shares
         * [reorderState] with [onMoveItem] so an Up/Down tap right after a drag builds on the
         * drag's own result rather than a stale pre-drag snapshot (the same race [moveItem] itself
         * guards against).
         */
        fun onDragReordered(items: List<TodayItem>) {
            currentUserId?.let {
                val order = TodayOrder(today, items.map { item -> item.stableKey() })
                reorderState.lastApplied = order
                todayOrderStore.update(it, order)
            }
        }

        fun onChecklistMark(
            item: TodayItem,
            stepId: String,
            checked: Boolean,
        ) {
            if (!item.canCheckInline(today)) return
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

        internal val today: LocalDate
            get() = clock.todayIn(TimeZone.currentSystemDefault())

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
 * [order] is ignored outright when its own [TodayOrder.date] isn't [viewedDate] - a stale order
 * saved on a previous day must never silently reorder a different day's different item set.
 * [order] is always written against the real device "today" ([TodayOrder] is single-slot-per-
 * owner, not per-date - see [TodayViewModel._viewedDate]'s own KDoc), so this comparison against
 * [viewedDate] rather than the real device date is intentional: it's what makes the single saved
 * order visibly apply only when [viewedDate] happens to equal that real device date, and silently
 * no-op on any other day the user browses to, without a separate explicit "is this the real
 * today" check duplicated here. Any current item whose key isn't in [TodayOrder.itemKeys] (new
 * since the order was last saved, or never part of the standalone list the order was built from -
 * `TodayScreen`'s own `routineTargets` filter excludes some [TodayAgenda.items] rows from that
 * list) is appended at the end in its existing (automatic-ranking) relative order, rather than
 * dropped.
 */
private fun TodayAgenda.reordered(
    order: TodayOrder?,
    viewedDate: LocalDate,
): TodayAgenda {
    if (order == null || order.date != viewedDate || order.itemKeys.isEmpty()) return this
    val byKey = items.associateBy { it.stableKey() }
    val reorderedItems = order.itemKeys.mapNotNull { byKey[it] } + items.filterNot { it.stableKey() in order.itemKeys }
    return copy(items = reorderedItems)
}

/**
 * A display transform layered on top of [reordered], never a replacement for it - [TodayOrder]
 * still holds the owner's manual arrangement underneath, untouched, so switching back to
 * [TodayOrderMode.MANUAL] restores it exactly. Timed items sort ascending by
 * [TodayItem.time]; untimed items keep whatever relative order [reordered] already gave them
 * (`sortedWith` is a stable sort, so two null-time items never swap places relative to each
 * other), matching the plan's "дела без времени - в их текущем ручном порядке." [TodayAgenda.focus]
 * is a separate field, never part of [TodayAgenda.items], so it is already untouched here exactly
 * as [reordered]'s own KDoc establishes for the manual-order case.
 */
private fun TodayAgenda.byTimeOrdered(mode: TodayOrderMode): TodayAgenda {
    if (mode != TodayOrderMode.BY_TIME) return this
    return copy(items = items.sortedWith(compareBy(nullsLast()) { it.time }))
}

private fun AppResult<TodayAgenda>.withManualOrder(
    order: TodayOrder?,
    mode: TodayOrderMode,
    viewedDate: LocalDate,
): AppResult<TodayAgenda> =
    when (this) {
        is AppResult.Failure -> this
        is AppResult.Success -> AppResult.Success(value.reordered(order, viewedDate).byTimeOrdered(mode))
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

/**
 * The one in-memory record of the order [moveItem] last wrote, surviving across calls within the
 * same `TodayViewModel` instance - a mutable reference type so [moveItem] (kept top-level, not a
 * class member, to stay under detekt's `TooManyFunctions` threshold) can update it by reference
 * from outside the class rather than returning a value the two call sites would have to thread
 * back in themselves.
 */
private class ReorderState {
    var lastApplied: TodayOrder? = null
}

/** Everything [moveItem] needs about the signed-in user besides the move itself. */
private class ReorderContext(
    val userId: UserId,
    val today: LocalDate,
    val store: TodayOrderStore,
    val state: ReorderState,
)

/**
 * [visibleItems] is the exact currently-rendered standalone list (never the full
 * [TodayAgenda.items]) - the only list whose on-screen neighbor an Up/Down tap can mean, since
 * `TodayScreen`'s own `routineTargets` filter excludes some [TodayAgenda.items] rows from view
 * without [TodayViewModel] knowing which. It is used only as a *fallback* seed, though: the first
 * move of a reorder session takes it from here (at that point it already reflects whatever order
 * was last persisted, since `TodayAgenda.reordered` applied it before this screen ever rendered),
 * but every move after that reads [ReorderContext.state] instead - the exact order this same
 * function wrote synchronously on the previous call. Two rapid taps fired before Compose
 * recomposes would otherwise both close over the identical pre-first-tap [visibleItems] list (the
 * agenda only reflects the first move once [TodayOrderStore]'s own flow round-trips back through
 * `combine`), so the second tap would repeat the first tap's exact swap instead of building on it.
 * A stale [ReorderState.lastApplied] from a previous day is rejected by its own date check, so
 * [visibleItems] is also what a fresh day's first move falls back to.
 */
private fun moveItem(
    item: TodayItem,
    visibleItems: List<TodayItem>,
    delta: Int,
    context: ReorderContext,
) {
    val keys =
        context.state.lastApplied
            ?.takeIf { it.date == context.today }
            ?.itemKeys
            ?: visibleItems.map { it.stableKey() }
    val index = keys.indexOf(item.stableKey())
    val target = index + delta
    if (index < 0 || target !in keys.indices) return
    val reorderedKeys = keys.toMutableList()
    reorderedKeys[index] = reorderedKeys[target].also { reorderedKeys[target] = reorderedKeys[index] }
    val order = TodayOrder(context.today, reorderedKeys)
    context.state.lastApplied = order
    context.store.update(context.userId, order)
}

/** Which neighbor [TodayViewModel.onMoveItem] swaps the tapped item with. */
enum class MoveDirection(
    internal val delta: Int,
) {
    UP(-1),
    DOWN(1),
}

/** A one-off, non-persisted signal for `TodayScreen` to show (a Snackbar) and then forget. */
sealed interface TodayEvent {
    data object CompletionFailed : TodayEvent

    data object RescheduleFailed : TodayEvent
}
