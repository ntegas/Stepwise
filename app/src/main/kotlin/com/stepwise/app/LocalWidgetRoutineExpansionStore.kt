package com.stepwise.app

import android.content.Context
import com.stepwise.core.model.UserId
import com.stepwise.feature.widget.WidgetRoutineExpansionStore
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.datetime.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [WidgetRoutineExpansionStore] backed by `SharedPreferences`, mirroring [LocalTodayOrderStore]'s
 * own key-scoping principle and [LocalListOrganizationStore]'s storage shape.
 */
@Singleton
internal class LocalWidgetRoutineExpansionStore
    @Inject
    constructor(
        @ApplicationContext context: Context,
    ) : WidgetRoutineExpansionStore {
        private val prefs = context.getSharedPreferences("stepwise_widget_routine_expansion", Context.MODE_PRIVATE)

        override fun isExpanded(
            owner: UserId,
            appWidgetId: Int,
            compositionId: String,
            date: LocalDate,
        ): Boolean = prefs.getBoolean(key(owner, appWidgetId, compositionId, date), false)

        @Synchronized
        override fun setExpanded(
            owner: UserId,
            appWidgetId: Int,
            compositionId: String,
            date: LocalDate,
            expanded: Boolean,
        ) {
            prefs.edit().putBoolean(key(owner, appWidgetId, compositionId, date), expanded).apply()
        }

        @Synchronized
        fun clearAll() {
            prefs.edit().clear().apply()
        }

        private fun key(
            owner: UserId,
            appWidgetId: Int,
            compositionId: String,
            date: LocalDate,
        ): String = "${owner.value}:$appWidgetId:$compositionId:$date"
    }
