package com.stepwise.app.calendar

import com.stepwise.app.LocalListOrganizationStore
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
 */
internal class CalendarAwareLocalDataEraser
    @Inject
    constructor(
        private val delegate: LocalDataEraser,
        private val calendarLinks: CalendarLinks,
        private val lists: LocalListOrganizationStore,
    ) : LocalDataEraser {
        override suspend fun eraseAll(): AppResult<Unit> {
            val result = delegate.eraseAll()
            if (result is AppResult.Success) {
                calendarLinks.clearAll()
                lists.clearAll()
            }
            return result
        }
    }
