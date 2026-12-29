package com.stepwise.app

import android.content.Context
import com.stepwise.core.model.UserId
import com.stepwise.feature.today.TodayOrder
import com.stepwise.feature.today.TodayOrderMode
import com.stepwise.feature.today.TodayOrderStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.LocalDate
import org.json.JSONArray
import org.json.JSONException
import javax.inject.Inject
import javax.inject.Singleton

/** [TodayOrderStore] backed by `SharedPreferences`, mirroring [LocalListOrganizationStore] exactly. */
@Singleton
internal class LocalTodayOrderStore
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : TodayOrderStore {
        private val prefs = context.getSharedPreferences("stepwise_today_order", Context.MODE_PRIVATE)
        private val changes = MutableStateFlow(0)

        override fun observe(owner: UserId) = changes.map { read(owner) }

        @Synchronized
        override fun update(
            owner: UserId,
            order: TodayOrder,
        ) {
            val json = JSONArray(order.itemKeys)
            prefs.edit().putString(owner.value, "${order.date}|$json").apply()
            changes.value += 1
        }

        override fun observeMode(owner: UserId) = changes.map { readMode(owner) }

        @Synchronized
        override fun setMode(
            owner: UserId,
            mode: TodayOrderMode,
        ) {
            prefs.edit().putString(modeKey(owner), mode.name).apply()
            changes.value += 1
        }

        @Synchronized
        fun clearAll() {
            prefs.edit().clear().apply()
            changes.value += 1
        }

        private fun readMode(owner: UserId): TodayOrderMode {
            val raw = prefs.getString(modeKey(owner), null) ?: return TodayOrderMode.MANUAL
            return try {
                TodayOrderMode.valueOf(raw)
            } catch (_: IllegalArgumentException) {
                TodayOrderMode.MANUAL
            }
        }

        // A distinct key in the same SharedPreferences file as the order itself (not a second
        // store) - clearAll() and the account-deletion path that calls it already wipe this key
        // for free, with no separate registration anywhere else.
        private fun modeKey(owner: UserId) = "${owner.value}:mode"

        private fun read(owner: UserId): TodayOrder? {
            val raw = prefs.getString(owner.value, null)?.takeIf { '|' in it } ?: return null
            val separator = raw.indexOf('|')
            return try {
                val date = LocalDate.parse(raw.substring(0, separator))
                val array = JSONArray(raw.substring(separator + 1))
                TodayOrder(date, (0 until array.length()).map { array.getString(it) })
            } catch (_: JSONException) {
                null
            } catch (_: IllegalArgumentException) {
                // LocalDate.parse's own failure mode for malformed stored text (ANTI_ERROR_STANDARD
                // §3 - never let a corrupt local preference crash Today, same posture as the
                // JSONException branch above).
                null
            }
        }
    }
