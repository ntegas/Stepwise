package com.stepwise.feature.today

import com.stepwise.core.model.UserId
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.LocalDate

/**
 * A user's manual override for the display order of one day's standalone Today items, by
 * [com.stepwise.domain.usecase.stableKey] (ERR-007, `ERROR_REGISTER.md`). [date] guards against
 * applying a stale order saved on a previous day to a new day's different item set — the
 * consuming ViewModel only applies [itemKeys] when [date] matches the agenda's own "today".
 */
data class TodayOrder(
    val date: LocalDate,
    val itemKeys: List<String>,
)

/**
 * Device-local presentation setting for Today's item order, scoped to its owner — the same
 * "device-local, not a synced domain entity" reasoning `:feature:tasks-inbox`'s own
 * `ListOrganizationStore` already applies to list grouping/pinning, and
 * [com.stepwise.domain.repository.WidgetConfigurationRepository]'s KDoc applies to widget
 * placement: a manual row order is per-device arrangement, not account data with cross-device
 * meaning.
 */
interface TodayOrderStore {
    fun observe(owner: UserId): Flow<TodayOrder?>

    fun update(
        owner: UserId,
        order: TodayOrder,
    )
}
