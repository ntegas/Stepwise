package com.stepwise.core.model

import kotlin.time.Duration
import kotlin.time.Instant

/**
 * The read model [com.stepwise.domain.usecase.GetActiveTimerUseCase] emits (`ADR-012`,
 * `ARCHITECTURE.md` §19.8/§19.14) — a thin projection of the one [Session] row currently
 * [ExecutionStatus.IN_PROGRESS] for a given source, carrying only what a Timer UI needs to
 * render elapsed time without reaching into the full [Session] shape.
 *
 * [elapsedAt] is a pure function of [startedAt]/[pausedAt] and the instant passed in — never a
 * persisted running total (`/DATA_MODEL.md` §62/ADR-004) — matching `ADR-018`'s Pause/Resume
 * mechanism exactly: frozen at `pausedAt − startedAt` while paused, otherwise `now − startedAt`.
 */
data class ActiveTimer(
    val sessionId: SessionId,
    val sourceType: ExecutableKind,
    val sourceId: String,
    val startedAt: Instant,
    val pausedAt: Instant?,
) {
    val isPaused: Boolean get() = pausedAt != null

    fun elapsedAt(now: Instant): Duration = elapsedTimerDuration(startedAt, pausedAt ?: now)
}

/** A wall-clock correction can put the end instant before the recorded start. */
fun elapsedTimerDuration(
    startedAt: Instant,
    endedAt: Instant,
): Duration = (endedAt - startedAt).coerceAtLeast(Duration.ZERO)
