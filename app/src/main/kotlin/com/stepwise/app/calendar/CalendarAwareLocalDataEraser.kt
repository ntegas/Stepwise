package com.stepwise.app.calendar

import com.stepwise.app.LocalListOrganizationStore
import com.stepwise.app.LocalTodayOrderStore
import com.stepwise.app.LocalWidgetRoutineExpansionStore
import com.stepwise.core.common.AppResult
import com.stepwise.domain.repository.LocalDataEraser
import javax.inject.Inject

/**
 * Wraps the `:data`-level eraser with this app's own device-local Calendar-link bookkeeping
 * (`CalendarLinks`, a `SharedPreferences` store intentionally kept in `:app`, never `:data`,
 * since it mirrors Android's own Calendar Provider rows rather than a synced domain entity - see
 * `ADR-028`). `LocalDataEraserImpl.eraseAll()` wipes the whole local Room database unconditionally
 * (no per-owner scoping at that layer either, matching this app's single-account-per-device
 * model), so this wrapper clears every stored Calendar link/selection the same way, rather than
 * leaving `USER_PRIVATE`-classified task/calendar identifiers behind after Delete Account - a gap
 * found by this project's own security review of the FB-W13 calendar batch. `:data` cannot see
 * `CalendarLinks` (an `:app`-only class per the module dependency graph), so this decorator is
 * bound in place of `LocalDataEraserImpl` directly in `:app`'s own DI module instead.
 *
 * [todayOrder] (ERR-007, `ERROR_REGISTER.md`) joins the same cleanup for the same reason —
 * another `:app`-only `SharedPreferences` store the FB-W13 review's own gap-closing rule applies
 * to just as much as [lists]: a manual Today row order is `USER_PRIVATE` enough to leave behind
 * otherwise.
 *
 * [widgetRoutineExpansion] (plan §3) joins the same cleanup for the same reason - a Home Screen
 * Widget's per-routine expand/collapse choice is scoped by owner the same way [todayOrder] is, so
 * it is just as `USER_PRIVATE` once the account is deleted.
 */
internal class CalendarAwareLocalDataEraser
    @Inject
    constructor(
        private val delegate: LocalDataEraser,
        private val calendarLinks: CalendarLinks,
        private val lists: LocalListOrganizationStore,
        private val todayOrder: LocalTodayOrderStore,
        private val widgetRoutineExpansion: LocalWidgetRoutineExpansionStore,
    ) : LocalDataEraser {
        override suspend fun eraseAll(): AppResult<Unit> {
            val clearers =
                listOf(calendarLinks::clearAll, lists::clearAll, todayOrder::clearAll, widgetRoutineExpansion::clearAll)
            return eraseAndClearLocalStores(delegate::eraseAll, clearers)
        }
    }

/**
 * [clearers] run only when [eraseDelegate] reports [AppResult.Success] - never on [AppResult.Failure],
 * so a failed Room wipe never leaves the local-only stores cleared while the canonical data
 * survives (and vice versa). Extracted as a plain function, independent of Android `Context`, so
 * this exact gating can be unit-tested with simple counting lambdas instead of requiring
 * Robolectric/real `SharedPreferences` for [CalendarLinks]/[LocalListOrganizationStore]/
 * [LocalTodayOrderStore]/[LocalWidgetRoutineExpansionStore] (ERR-007, `ERROR_REGISTER.md` - this
 * class had zero test coverage before).
 */
internal suspend fun eraseAndClearLocalStores(
    eraseDelegate: suspend () -> AppResult<Unit>,
    clearers: List<() -> Unit>,
): AppResult<Unit> {
    val result = eraseDelegate()
    if (result is AppResult.Success) {
        clearers.forEach { it() }
    }
    return result
}
