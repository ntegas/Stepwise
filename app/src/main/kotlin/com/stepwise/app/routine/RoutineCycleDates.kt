package com.stepwise.app.routine

import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.RecurrencePattern
import kotlinx.datetime.LocalDate

internal data class RoutineCycleDates(
    val startText: String = "",
    val endText: String = "",
    val startEdited: Boolean = false,
    val endEdited: Boolean = false,
) {
    val start: LocalDate? get() = parse(startText)
    val end: LocalDate? get() = parse(endText)

    fun invalid(firstEditableDay: LocalDate): Boolean {
        val start = start
        val end = end
        val invalidText = (startText.isNotBlank() && start == null) || (endText.isNotBlank() && end == null)
        val invalidStart = startEdited && start != null && start < firstEditableDay
        val invalidEnd = endEdited && end != null && end < maxOf(firstEditableDay, start ?: firstEditableDay)
        return invalidText || invalidStart || invalidEnd
    }

    fun endFor(
        pattern: RecurrencePattern?,
        previous: CompositionPlacement?,
    ): LocalDate? =
        when {
            pattern == null -> null
            endEdited || previous == null -> end
            else -> previous.endsOn
        }

    companion object {
        fun from(placements: List<CompositionPlacement>): RoutineCycleDates =
            RoutineCycleDates(
                startText =
                    placements
                        .mapNotNull { it.startsOn }
                        .minOrNull()
                        ?.toString()
                        .orEmpty(),
                endText =
                    placements
                        .filter { it.pattern != null }
                        .map { it.endsOn }
                        .distinct()
                        .singleOrNull()
                        ?.toString()
                        .orEmpty(),
            )

        private fun parse(text: String): LocalDate? =
            text.trim().takeIf { it.isNotEmpty() }?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    }
}
