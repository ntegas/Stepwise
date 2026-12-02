package com.stepwise.core.common

import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.time.Duration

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

/**
 * `/PRODUCT_CANON.md` §34's own Timer display shape ("01:17:32") — always zero-padded
 * HH:MM:SS, distinct from [formatDurationMinutes]'s "3h20m" shape used elsewhere for a static
 * duration total: a live running Timer (DEV-026) needs second-level precision, which a
 * minute-rounded total would visibly lose while ticking.
 */
fun formatElapsedTimer(elapsed: Duration): String {
    val totalSeconds = elapsed.inWholeSeconds.coerceAtLeast(0)
    val hours = totalSeconds / SECONDS_PER_HOUR
    val minutes = (totalSeconds % SECONDS_PER_HOUR) / SECONDS_PER_MINUTE
    val seconds = totalSeconds % SECONDS_PER_MINUTE
    return "%02d:%02d:%02d".format(hours, minutes, seconds)
}

private const val SECONDS_PER_HOUR = 3600L
private const val SECONDS_PER_MINUTE = 60L
