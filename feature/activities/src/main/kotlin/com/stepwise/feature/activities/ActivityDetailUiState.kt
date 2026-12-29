package com.stepwise.feature.activities

import com.stepwise.core.model.ActiveTimer
import com.stepwise.core.model.Activity
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalActivityLink
import com.stepwise.core.model.GoalActivityLinkId
import com.stepwise.core.model.Metric
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId

/**
 * `:feature:activities`'s own Activity Detail state (`/ROADMAP.md` DEV-018) - metadata, linked
 * Goals (via [GoalActivityLink]), Session history, and the manual-entry/link-to-goal/unlink-
 * confirm/edit-session/delete-session-confirm dialogs. [NotFound]/[Error] carry no message -
 * `ActivityDetailScreen` resolves its own fixed, localized string for each, the same convention
 * `GoalDetailUiState` (DEV-016) already established.
 *
 * A failed action is reported through [ActivityDetailViewModel.events] (a one-shot
 * [DetailActionEvent], `:feature:today`/`:feature:plan`'s own established pattern), not a
 * persisted field here - DEV-018's first draft shipped the exact pre-fix shape DEV-017 review
 * already found and fixed once (a persisted `actionFailed: Boolean` that never reset on an
 * unrelated successful reactive re-emission, so a stale failure stayed visible indefinitely).
 */
sealed interface ActivityDetailUiState {
    data object Loading : ActivityDetailUiState

    data object NotFound : ActivityDetailUiState

    data object Error : ActivityDetailUiState

    data class Content(
        val activity: Activity,
        val goalLinks: List<GoalActivityLink>,
        val goals: List<Goal>,
        val metrics: List<Metric>,
        val sessions: List<Session>,
        val summary: PracticeSummary? = null,
        val linkGoalDialogVisible: Boolean = false,
        val linkGoalDialog: LinkGoalDialogState = LinkGoalDialogState(),
        val manualEntryDialogVisible: Boolean = false,
        val manualEntryDialog: ManualEntryDialogState? = null,
        val unlinkConfirmLinkId: GoalActivityLinkId? = null,
        val editSessionDialog: EditSessionDialogState? = null,
        val deleteConfirmSessionId: SessionId? = null,
        // Timer (DEV-026, ADR-012/ADR-018). Pause and Stop both freeze elapsed time via the
        // same domain mechanism (pausedAt != null) - whichever button got here, a paused Timer
        // always offers Resume/Save/Cancel (DEV-026 review, design + user-flow reviewers: an
        // earlier draft distinguished "paused" from "reviewing" with a separate UI-only flag,
        // which left a paused Timer reopened after a process death with no way to reach Save
        // without an unnecessary Resume-then-Stop detour - removed rather than patched, since
        // the two states were never actually distinguishable from the domain's own perspective).
        val activeTimer: ActiveTimer? = null,
        val timerSubmitting: Boolean = false,
        val timerError: Boolean = false,
        // Cancel discards real elapsed time irreversibly - confirmed before acting, the same
        // ConfirmActionDialog pattern Unlink/Delete-Session already use on this screen (DEV-018
        // review, HIGH; DEV-026 review, design + user-flow reviewers, HIGH: the first draft fired
        // Cancel immediately on tap, with no confirmation and no undo).
        val timerCancelConfirmVisible: Boolean = false,
        // Save silently discards elapsed time whenever no linked Goal metric is
        // `duration_minutes` - confirmed before acting rather than losing it unannounced
        // (DEV-026 review, user-flow reviewer CRITICAL + design reviewer HIGH).
        val timerSaveWarningVisible: Boolean = false,
        val trackRoutineTime: Boolean = false,
        val hasRoutineSessionToday: Boolean = false,
    ) : ActivityDetailUiState
}
