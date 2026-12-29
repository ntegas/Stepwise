package com.stepwise.feature.today

import com.stepwise.core.model.UserId
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate

/**
 * A user's manual override for the display order of one day's standalone Today items, by
 * [com.stepwise.domain.usecase.stableKey] (ERR-007, `ERROR_REGISTER.md`). [date] guards against
 * applying a stale order saved on a previous day to a new day's different item set — the
 * consuming ViewModel only applies [itemKeys] when [date] matches the currently *viewed* day
 * (Block 1.1's date-navigation). [date] is always written as the real device "today" (this store
 * is single-slot-per-owner, not per-date), so in practice [itemKeys] only ever visibly applies
 * when the user is viewing that same real-today date, and silently no-ops while browsing any
 * other day — see `TodayAgenda.reordered`'s own KDoc in `TodayViewModel.kt`.
 */
data class TodayOrder(
    val date: LocalDate,
    val itemKeys: List<String>,
)

/**
 * How Today's standalone item list is displayed: [MANUAL] shows whatever [TodayOrder] the owner
 * last arranged by hand (drag or the Up/Down buttons); [BY_TIME] shows timed items first in
 * ascending order, then untimed items in their existing manual relative order — switching back to
 * [MANUAL] restores the exact arrangement [TodayOrder] still holds, since [BY_TIME] is a display
 * transform layered on top of it, never a destructive rewrite of the stored order itself.
 */
enum class TodayOrderMode {
    MANUAL,
    BY_TIME,
}

/**
 * Device-local presentation setting for Today's item order, scoped to its owner — the same
 * "device-local, not a synced domain entity" reasoning `:feature:tasks-inbox`'s own
 * `ListOrganizationStore` already applies to list grouping/pinning, and
 * [com.stepwise.domain.repository.WidgetConfigurationRepository]'s KDoc applies to widget
 * placement: a manual row order is per-device arrangement, not account data with cross-device
 * meaning. [TodayOrderMode] is stored the same way, for the same reason - and, critically, by the
 * same implementation keyed the same way (by owner, inside the identical on-device store): the
 * only path that wipes this is account deletion (`DeleteAccountUseCase` →
 * `LocalDataEraser.eraseAll()`), never a plain sign-out, so a mode saved under one owner must
 * never leak into a different owner signing in afterwards on the same device.
 */
interface TodayOrderStore {
    fun observe(owner: UserId): Flow<TodayOrder?>

    fun update(
        owner: UserId,
        order: TodayOrder,
    )

    fun observeMode(owner: UserId): Flow<TodayOrderMode>

    fun setMode(
        owner: UserId,
        mode: TodayOrderMode,
    )
}
