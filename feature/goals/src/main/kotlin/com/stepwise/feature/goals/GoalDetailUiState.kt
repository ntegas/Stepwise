package com.stepwise.feature.goals
import com.stepwise.core.calculation.GoalProgressResult
import com.stepwise.core.calculation.PaceForecastResult
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.Goal
import com.stepwise.core.model.Metric
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.Milestone
import com.stepwise.core.model.MilestoneId
import com.stepwise.core.model.ProgressSourceKind
import com.stepwise.core.model.Project
import com.stepwise.domain.usecase.GoalSources

/**
 * `:feature:goals`'s own Goal Detail state. [NotFound] and [Error] are both parameterless —
 * neither carries a raw [com.stepwise.core.common.AppError] message; `GoalDetailScreen` resolves
 * its own fixed, localized string for each instead (DEV-016 design review, HIGH — a
 * non-English-locale user otherwise sees untranslated developer-facing English text), the same
 * UI-agnostic-signal convention `:feature:onboarding-auth`'s `SignInUiState` already uses. A Goal
 * that genuinely doesn't exist and one that failed to load are kept as distinct states even
 * though they render identically today, in case a future task wants to tell them apart (e.g. a
 * retry action only makes sense for [Error]).
 *
 * [Content.actionFailed] covers a lifecycle-action/milestone-toggle/progress-update failure (or a
 * mid-session sign-out) that happens outside the Add Milestone dialog; [Content.milestoneHasError]
 * is scoped to that dialog's own save failure - kept separate so dismissing one never silently
 * clears a message that belongs to the other. [Content.milestonePendingDeleteId] drives a
 * confirm-before-deleting dialog (DEV-023) - the same "single tap on a destructive action needs a
 * confirmation step" rule DEV-018 already established for unlinking an Activity from a Goal.
 * [Content.project] surfaces the Goal's attached Project, if any (DEV-023 user-flow review, HIGH -
 * the first draft let a user attach a Goal to a Project from the Project's own edit form with no
 * way to see that link from the Goal's side at all, reading as "nothing happened" even though the
 * write succeeded). `null` covers both "no Project attached" and "failed to load" identically,
 * the same non-disclosure [NotFound]/[Error] already use elsewhere on this screen - a missing
 * Project link is never treated as a Goal-detail-level error.
 *
 * [Content.progress] wires `GetGoalProgressUseCase` (DEV-019's Calculation Engine) into this
 * screen for the first time (FB-D04 design-alignment review's single largest finding: the engine
 * had no UI consumer outside `:feature:progress`). `null` covers "`GoalProgressMode.MANUAL` has no
 * stored value," any load failure, and "not loaded yet" identically - the same non-disclosure
 * convention [project] already uses, not a new Goal-detail-level error state.
 *
 * [Content.linkExisting] drives the "link an existing Action/Activity/Habit" sheet
 * (NAVIGATION_FIX_PROMPTS.md Block 3, D16) - the existing `+Добавить дело` button
 * ([GoalSourceLinks.addTask]) always creates a brand-new Task, so this is a second, additive entry
 * point for attaching something that already exists, never shown at the same time as that button
 * is disabled (both require [GoalSourceLinks] to be non-null in [GoalDetailScreen]).
 */
sealed interface GoalDetailUiState {
    data object Loading : GoalDetailUiState

    data object NotFound : GoalDetailUiState

    data object Error : GoalDetailUiState

    data class Content(
        val goal: Goal,
        val milestones: List<Milestone>,
        val actionFailed: Boolean = false,
        val milestoneDialogVisible: Boolean = false,
        val milestoneTitle: String = "",
        val milestoneWeight: String = "",
        val milestoneIsBinary: Boolean = true,
        val milestoneTitleError: Boolean = false,
        val milestoneWeightError: Boolean = false,
        val milestoneSaving: Boolean = false,
        val milestoneHasError: Boolean = false,
        val milestonePendingDeleteId: MilestoneId? = null,
        val milestoneDeleteError: Boolean = false,
        val project: Project? = null,
        val progress: GoalProgressResult? = null,
        val forecast: PaceForecastResult? = null,
        val sources: GoalSources? = null,
        val linkExisting: LinkExistingState? = null,
    ) : GoalDetailUiState
}

/**
 * Candidates are snapshotted once when the sheet opens ([GoalDetailViewModel.onLinkExistingClicked])
 * rather than streamed continuously - this screen already subscribes to every Task/Activity/Habit
 * owned by the user just to populate an occasionally-used sheet would be a standing-subscription
 * cost this screen doesn't otherwise need; re-opening the sheet re-fetches, same as the Activity
 * Detail screen's own `LinkGoalDialog` snapshot pattern it mirrors from the other direction.
 */
data class LinkExistingState(
    val tasks: List<LinkExistingCandidate> = emptyList(),
    val activities: List<LinkExistingCandidate> = emptyList(),
    val habits: List<LinkExistingCandidate> = emptyList(),
    val isLoadingCandidates: Boolean = false,
    val isSubmitting: Boolean = false,
    val hasError: Boolean = false,
    val metricPicker: LinkExistingMetricPickerState? = null,
)

data class LinkExistingCandidate(
    val kind: ExecutableKind,
    val id: String,
    val title: String,
)

/** A Task links by [kind][ExecutableKind.TASK] field update, never reaching this picker. */
data class LinkExistingMetricPickerState(
    val sourceType: ProgressSourceKind,
    val sourceId: String,
    val sourceTitle: String,
    val metrics: List<Metric>,
    val selectedMetricId: MetricId? = null,
    val isSubmitting: Boolean = false,
    val hasError: Boolean = false,
)

/**
 * Bundled the same way [GoalSourceLinks] bundles its own callbacks - six individual lambda
 * params would otherwise thread separately through every layer between `GoalDetailScreen` and
 * `LinkExistingDialogs` (`LinkExistingSourceSheet.kt`).
 */
data class LinkExistingActions(
    val onClick: () -> Unit,
    val onDismiss: () -> Unit,
    val onCandidateSelected: (LinkExistingCandidate) -> Unit,
    val onMetricSelected: (MetricId) -> Unit,
    val onConfirmMetric: () -> Unit,
    val onMetricPickerDismiss: () -> Unit,
)
