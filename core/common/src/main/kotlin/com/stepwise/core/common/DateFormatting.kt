package com.stepwise.core.common

import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Locale-aware display formatting for a [LocalDate] — e.g. "31 December 2026" in English, the
 * same shape `/PRODUCT_CANON.md`'s own Goal-creation example uses, rather than the raw ISO
 * `toString()` (DEV-016 design review, HIGH) every Goals UI screen was otherwise showing a user
 * directly. The formatter is built fresh per call (not cached as a top-level val) so a runtime
 * locale change is picked up without requiring a process restart.
 */
fun LocalDate.toDisplayString(): String {
    val formatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.getDefault())
    return toJavaLocalDate().format(formatter)
}

/**
 * `/PRODUCT_CANON.md`'s own duration shape ("3h20m", "32h", "30m", "1h05m" - lines 54/120/274/283)
 * — raw minutes shown unformatted ("480 min this week") was a DEV-022 checkpoint review finding
 * (user-flow reviewer) on `LifePlanOverviewScreen`'s own Attention line, the first UI surface to
 * display a duration total; this centralizes the fix so a later screen reuses it rather than
 * re-deriving its own hour/minute math per screen.
 */
fun formatDurationMinutes(totalMinutes: Int): String {
    val hours = totalMinutes / MINUTES_PER_HOUR
    val minutes = totalMinutes % MINUTES_PER_HOUR
    return when {
        hours == 0 -> "${minutes}m"
        minutes == 0 -> "${hours}h"
        else -> "%dh%02dm".format(hours, minutes)
    }
}

private const val MINUTES_PER_HOUR = 60
