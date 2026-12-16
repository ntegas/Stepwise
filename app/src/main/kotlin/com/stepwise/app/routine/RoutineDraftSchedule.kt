package com.stepwise.app.routine

import androidx.lifecycle.SavedStateHandle
import com.stepwise.core.model.RecurrencePattern
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime

/** Initial values from the Action editor. Existing routines always use their persisted placements. */
internal data class RoutineDraftSchedule(
    val start: LocalDate? = null,
    val time: LocalTime? = null,
    val weekdays: Set<DayOfWeek> = emptySet(),
    val invalid: Boolean = false,
) {
    fun unavailable(today: LocalDate): Boolean = invalid || (start != null && start < today)

    fun defaultPattern(): RecurrencePattern =
        if (weekdays.isEmpty() || weekdays.size == DayOfWeek.values().size) {
            RecurrencePattern.Daily
        } else {
            RecurrencePattern.Weekly(weekdays)
        }

    companion object {
        fun read(handle: SavedStateHandle): RoutineDraftSchedule =
            try {
                val date = handle.get<String>("actionDate").orEmpty().trim()
                val time = handle.get<String>("actionTime").orEmpty().trim()
                val days = handle.get<String>("actionWeekdays").orEmpty()
                RoutineDraftSchedule(
                    start = date.takeIf { it.isNotEmpty() }?.let { LocalDate.parse(it) },
                    time = time.takeIf { it.isNotEmpty() }?.let { LocalTime.parse(it) },
                    weekdays =
                        days.split(',').filter { it.isNotBlank() }.mapTo(mutableSetOf()) { DayOfWeek.valueOf(it) },
                )
            } catch (_: IllegalArgumentException) {
                RoutineDraftSchedule(invalid = true)
            }
    }
}
