package com.stepwise.feature.tasksinbox

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.plus

/** A preview only. Nothing here writes an action, changes a reminder or starts a recurrence. */
internal data class ActionPhrase(
    val referenceDay: LocalDate,
    val title: String,
    val date: LocalDate,
    val time: String,
)

private val relativeDays =
    mapOf(
        "сегодня" to 0,
        "today" to 0,
        "завтра" to 1,
        "tomorrow" to 1,
        "послезавтра" to 2,
    )
private val token = Regex("""\S+""")
private val clockText = Regex("""(?:[01]?[0-9]|2[0-3]):[0-5][0-9]""")
private const val CLOCK_WIDTH = 5

internal fun TaskFormUiState.suggestPhrase(today: LocalDate): ActionPhrase? {
    val scheduled = date.isNotEmpty() || time.isNotEmpty() || repeatDays.isNotEmpty()
    val eligible = mode == TaskFormMode.Create && !scheduled && reminderMinutesBefore == null
    return if (eligible) parseActionPhrase(title, today) else null
}

private fun parseActionPhrase(
    title: String,
    today: LocalDate,
): ActionPhrase? {
    val words = token.findAll(title).toList()
    val day = words.singleOrNull { it.value.lowercase() in relativeDays } ?: return null
    val name = title.take(day.range.first).trim()
    val tail = words.dropWhile { it != day }.drop(1).map { it.value.lowercase() }
    val suffix = if (tail.firstOrNull() in setOf("в", "at")) tail.drop(1) else tail
    val clock = suffix.singleOrNull()?.takeIf(clockText::matches)?.padStart(CLOCK_WIDTH, '0')
    val ambiguous =
        clockText.containsMatchIn(name) ||
            words.takeWhile { it != day }.any {
                it.value.trim { char -> !char.isLetter() }.lowercase() in relativeDays
            }
    val valid = name.isNotEmpty() && !ambiguous && (tail.isEmpty() || clock != null)
    val date = today.plus(relativeDays.getValue(day.value.lowercase()), DateTimeUnit.DAY)
    return if (valid) ActionPhrase(today, name, date, clock.orEmpty()) else null
}
