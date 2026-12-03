package com.stepwise.domain.repository

import com.stepwise.core.common.AppResult

/**
 * Wipes every row this device caches locally (`ADR-021` point 4, DEV-030) — called only *after*
 * [AuthRepository.deleteAccount] has already confirmed the account is gone server-side, never
 * before and never as a way to "reset" the app locally while the account still exists. A single
 * whole-database erase (`:data`'s impl wraps Room's own `clearAllTables()`), not a per-table one:
 * once the owning account is deleted there is nothing left on this device worth preserving
 * selectively.
 */
interface LocalDataEraser {
    suspend fun eraseAll(): AppResult<Unit>
}
