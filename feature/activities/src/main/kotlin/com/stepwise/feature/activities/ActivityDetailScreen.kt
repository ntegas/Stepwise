@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.activities

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwiseOutlinedButton
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.GoalActivityLinkId
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.SessionId

@Composable
fun ActivityDetailRoute(
    onBack: () -> Unit,
    onEditClicked: () -> Unit,
    onGoalClicked: (GoalId) -> Unit,
    viewModel: ActivityDetailViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val actionFailedMessage = stringResource(R.string.activity_detail_action_error)

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is DetailActionEvent.ActionFailed -> snackbarHostState.showSnackbar(actionFailedMessage)
            }
        }
    }

    Scaffold(
        topBar = { ActivityDetailTopBar(state = state, onBack = onBack) },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { padding ->
        ActivityDetailContent(
            modifier = Modifier.padding(padding),
            state = state,
            onEditClicked = onEditClicked,
            onToggleArchived = viewModel::toggleArchived,
            onGoalClicked = onGoalClicked,
            onLinkGoalClicked = viewModel::onLinkGoalClicked,
            onLinkGoalDialogDismissed = viewModel::onLinkGoalDialogDismissed,
            onLinkGoalSelected = viewModel::onLinkGoalSelected,
            onLinkMetricSelected = viewModel::onLinkMetricSelected,
            onConfirmLinkGoal = viewModel::onConfirmLinkGoal,
            onUnlinkClicked = viewModel::onUnlinkClicked,
            onUnlinkDialogDismissed = viewModel::onUnlinkDialogDismissed,
            onConfirmUnlink = viewModel::onConfirmUnlink,
            onLogSessionClicked = viewModel::onLogSessionClicked,
            onManualEntryDialogDismissed = viewModel::onManualEntryDialogDismissed,
            onManualEntryDateChanged = viewModel::onManualEntryDateChanged,
            onManualEntryStatusSelected = viewModel::onManualEntryStatusSelected,
            onManualEntryMetricValueChanged = viewModel::onManualEntryMetricValueChanged,
            onConfirmManualEntry = viewModel::onConfirmManualEntry,
            onEditSessionClicked = viewModel::onEditSessionClicked,
            onEditSessionDialogDismissed = viewModel::onEditSessionDialogDismissed,
            onEditSessionMetricValueChanged = viewModel::onEditSessionMetricValueChanged,
            onConfirmEditSession = viewModel::onConfirmEditSession,
            onDeleteSessionClicked = viewModel::onDeleteSessionClicked,
            onDeleteSessionDialogDismissed = viewModel::onDeleteSessionDialogDismissed,
            onConfirmDeleteSession = viewModel::onConfirmDeleteSession,
            onTimerAction = viewModel::onTimerAction,
            onCancelTimerDialogDismissed = viewModel::onCancelTimerDialogDismissed,
            onConfirmCancelTimer = viewModel::onConfirmCancelTimer,
            onSaveTimerWarningDismissed = viewModel::onSaveTimerWarningDismissed,
            onConfirmSaveTimerWarning = viewModel::onConfirmSaveTimerWarning,
        )
    }
}

// Split out of ActivityDetailRoute (DEV-033 detekt LongMethod - StepwiseTopBarAction's bundled
// icon/description/onClick took 3 more lines than the three flat parameters it replaced).
@Composable
private fun ActivityDetailTopBar(
    state: ActivityDetailUiState,
    onBack: () -> Unit,
) {
    StepwiseTopBar(
        title =
            (state as? ActivityDetailUiState.Content)?.activity?.title
                ?: stringResource(R.string.activities_title),
        navigationAction =
            StepwiseTopBarAction(
                icon = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.activity_form_back_content_description),
                onClick = onBack,
            ),
    )
}

@Suppress("LongParameterList") // One callback per lifecycle action/dialog field - this screen's genuine surface.
@Composable
private fun ActivityDetailContent(
    state: ActivityDetailUiState,
    onEditClicked: () -> Unit,
    onToggleArchived: () -> Unit,
    onGoalClicked: (GoalId) -> Unit,
    onLinkGoalClicked: () -> Unit,
    onLinkGoalDialogDismissed: () -> Unit,
    onLinkGoalSelected: (GoalId) -> Unit,
    onLinkMetricSelected: (MetricId) -> Unit,
    onConfirmLinkGoal: () -> Unit,
    onUnlinkClicked: (GoalActivityLinkId) -> Unit,
    onUnlinkDialogDismissed: () -> Unit,
    onConfirmUnlink: () -> Unit,
    onLogSessionClicked: () -> Unit,
    onManualEntryDialogDismissed: () -> Unit,
    onManualEntryDateChanged: (String) -> Unit,
    onManualEntryStatusSelected: (ExecutionStatus) -> Unit,
    onManualEntryMetricValueChanged: (MetricId, String) -> Unit,
    onConfirmManualEntry: () -> Unit,
    onEditSessionClicked: (SessionId) -> Unit,
    onEditSessionDialogDismissed: () -> Unit,
    onEditSessionMetricValueChanged: (MetricId, String) -> Unit,
    onConfirmEditSession: () -> Unit,
    onDeleteSessionClicked: (SessionId) -> Unit,
    onDeleteSessionDialogDismissed: () -> Unit,
    onConfirmDeleteSession: () -> Unit,
    onTimerAction: (TimerAction) -> Unit,
    onCancelTimerDialogDismissed: () -> Unit,
    onConfirmCancelTimer: () -> Unit,
    onSaveTimerWarningDismissed: () -> Unit,
    onConfirmSaveTimerWarning: () -> Unit,
    modifier: Modifier = Modifier,
) {
    when (state) {
        is ActivityDetailUiState.Loading -> StepwiseLoadingState(modifier = modifier.fillMaxSize())
        is ActivityDetailUiState.NotFound, is ActivityDetailUiState.Error -> {
            StepwiseErrorState(
                message = stringResource(R.string.activity_detail_error),
                modifier = modifier.fillMaxSize(),
            )
        }
        is ActivityDetailUiState.Content -> {
            ActivityDetailContentBody(
                state = state,
                modifier = modifier,
                onEditClicked = onEditClicked,
                onToggleArchived = onToggleArchived,
                onGoalClicked = onGoalClicked,
                onLinkGoalClicked = onLinkGoalClicked,
                onLinkGoalDialogDismissed = onLinkGoalDialogDismissed,
                onLinkGoalSelected = onLinkGoalSelected,
                onLinkMetricSelected = onLinkMetricSelected,
                onConfirmLinkGoal = onConfirmLinkGoal,
                onUnlinkClicked = onUnlinkClicked,
                onUnlinkDialogDismissed = onUnlinkDialogDismissed,
                onConfirmUnlink = onConfirmUnlink,
                onLogSessionClicked = onLogSessionClicked,
                onManualEntryDialogDismissed = onManualEntryDialogDismissed,
                onManualEntryDateChanged = onManualEntryDateChanged,
                onManualEntryStatusSelected = onManualEntryStatusSelected,
                onManualEntryMetricValueChanged = onManualEntryMetricValueChanged,
                onConfirmManualEntry = onConfirmManualEntry,
                onEditSessionClicked = onEditSessionClicked,
                onEditSessionDialogDismissed = onEditSessionDialogDismissed,
                onEditSessionMetricValueChanged = onEditSessionMetricValueChanged,
                onConfirmEditSession = onConfirmEditSession,
                onDeleteSessionClicked = onDeleteSessionClicked,
                onDeleteSessionDialogDismissed = onDeleteSessionDialogDismissed,
                onConfirmDeleteSession = onConfirmDeleteSession,
                onTimerAction = onTimerAction,
                onCancelTimerDialogDismissed = onCancelTimerDialogDismissed,
                onConfirmCancelTimer = onConfirmCancelTimer,
                onSaveTimerWarningDismissed = onSaveTimerWarningDismissed,
                onConfirmSaveTimerWarning = onConfirmSaveTimerWarning,
            )
        }
    }
}

// One callback per lifecycle action/dialog field - mirrors ActivityDetailContent's own surface.
@Suppress("LongParameterList")
@Composable
private fun ActivityDetailContentBody(
    state: ActivityDetailUiState.Content,
    modifier: Modifier,
    onEditClicked: () -> Unit,
    onToggleArchived: () -> Unit,
    onGoalClicked: (GoalId) -> Unit,
    onLinkGoalClicked: () -> Unit,
    onLinkGoalDialogDismissed: () -> Unit,
    onLinkGoalSelected: (GoalId) -> Unit,
    onLinkMetricSelected: (MetricId) -> Unit,
    onConfirmLinkGoal: () -> Unit,
    onUnlinkClicked: (GoalActivityLinkId) -> Unit,
    onUnlinkDialogDismissed: () -> Unit,
    onConfirmUnlink: () -> Unit,
    onLogSessionClicked: () -> Unit,
    onManualEntryDialogDismissed: () -> Unit,
    onManualEntryDateChanged: (String) -> Unit,
    onManualEntryStatusSelected: (ExecutionStatus) -> Unit,
    onManualEntryMetricValueChanged: (MetricId, String) -> Unit,
    onConfirmManualEntry: () -> Unit,
    onEditSessionClicked: (SessionId) -> Unit,
    onEditSessionDialogDismissed: () -> Unit,
    onEditSessionMetricValueChanged: (MetricId, String) -> Unit,
    onConfirmEditSession: () -> Unit,
    onDeleteSessionClicked: (SessionId) -> Unit,
    onDeleteSessionDialogDismissed: () -> Unit,
    onConfirmDeleteSession: () -> Unit,
    onTimerAction: (TimerAction) -> Unit,
    onCancelTimerDialogDismissed: () -> Unit,
    onConfirmCancelTimer: () -> Unit,
    onSaveTimerWarningDismissed: () -> Unit,
    onConfirmSaveTimerWarning: () -> Unit,
) {
    val contentModifier =
        modifier.fillMaxSize().padding(StepwiseSpacing.medium).verticalScroll(rememberScrollState())
    Column(modifier = contentModifier) {
        val archiveRes =
            if (state.activity.archived) R.string.activity_detail_unarchive else R.string.activity_detail_archive
        Row(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
            StepwiseOutlinedButton(text = stringResource(R.string.activity_detail_edit), onClick = onEditClicked)
            StepwiseOutlinedButton(text = stringResource(archiveRes), onClick = onToggleArchived)
        }
        TimerSection(
            activeTimer = state.activeTimer,
            isSubmitting = state.timerSubmitting,
            hasError = state.timerError,
            onAction = onTimerAction,
        )
        GoalLinksSection(
            links = state.goalLinks,
            goals = state.goals,
            metrics = state.metrics,
            onLinkGoalClicked = onLinkGoalClicked,
            onUnlinkClicked = onUnlinkClicked,
            onGoalClicked = onGoalClicked,
        )
        SessionHistorySection(
            sessions = state.sessions,
            onLogSessionClicked = onLogSessionClicked,
            onEditSessionClicked = onEditSessionClicked,
            onDeleteSessionClicked = onDeleteSessionClicked,
        )
    }
    ActivityDetailDialogs(
        state = state,
        onLinkGoalSelected = onLinkGoalSelected,
        onLinkMetricSelected = onLinkMetricSelected,
        onConfirmLinkGoal = onConfirmLinkGoal,
        onLinkGoalDialogDismissed = onLinkGoalDialogDismissed,
        onManualEntryDateChanged = onManualEntryDateChanged,
        onManualEntryStatusSelected = onManualEntryStatusSelected,
        onManualEntryMetricValueChanged = onManualEntryMetricValueChanged,
        onConfirmManualEntry = onConfirmManualEntry,
        onManualEntryDialogDismissed = onManualEntryDialogDismissed,
        onConfirmUnlink = onConfirmUnlink,
        onUnlinkDialogDismissed = onUnlinkDialogDismissed,
        onEditSessionMetricValueChanged = onEditSessionMetricValueChanged,
        onConfirmEditSession = onConfirmEditSession,
        onEditSessionDialogDismissed = onEditSessionDialogDismissed,
        onConfirmDeleteSession = onConfirmDeleteSession,
        onDeleteSessionDialogDismissed = onDeleteSessionDialogDismissed,
        onCancelTimerDialogDismissed = onCancelTimerDialogDismissed,
        onConfirmCancelTimer = onConfirmCancelTimer,
        onSaveTimerWarningDismissed = onSaveTimerWarningDismissed,
        onConfirmSaveTimerWarning = onConfirmSaveTimerWarning,
    )
}

@Suppress("LongParameterList") // One callback per dialog field/action - mirrors ActivityDetailContent's own surface.
@Composable
private fun ActivityDetailDialogs(
    state: ActivityDetailUiState.Content,
    onLinkGoalSelected: (GoalId) -> Unit,
    onLinkMetricSelected: (MetricId) -> Unit,
    onConfirmLinkGoal: () -> Unit,
    onLinkGoalDialogDismissed: () -> Unit,
    onManualEntryDateChanged: (String) -> Unit,
    onManualEntryStatusSelected: (ExecutionStatus) -> Unit,
    onManualEntryMetricValueChanged: (MetricId, String) -> Unit,
    onConfirmManualEntry: () -> Unit,
    onManualEntryDialogDismissed: () -> Unit,
    onConfirmUnlink: () -> Unit,
    onUnlinkDialogDismissed: () -> Unit,
    onEditSessionMetricValueChanged: (MetricId, String) -> Unit,
    onConfirmEditSession: () -> Unit,
    onEditSessionDialogDismissed: () -> Unit,
    onConfirmDeleteSession: () -> Unit,
    onDeleteSessionDialogDismissed: () -> Unit,
    onCancelTimerDialogDismissed: () -> Unit,
    onConfirmCancelTimer: () -> Unit,
    onSaveTimerWarningDismissed: () -> Unit,
    onConfirmSaveTimerWarning: () -> Unit,
) {
    if (state.linkGoalDialogVisible) {
        LinkGoalDialog(
            state = state.linkGoalDialog,
            goals = state.goals,
            metrics = state.metrics,
            onGoalSelected = onLinkGoalSelected,
            onMetricSelected = onLinkMetricSelected,
            onConfirm = onConfirmLinkGoal,
            onDismiss = onLinkGoalDialogDismissed,
        )
    }
    val manualEntry = state.manualEntryDialog
    if (state.manualEntryDialogVisible && manualEntry != null) {
        ManualEntryDialog(
            state = manualEntry,
            onDateChanged = onManualEntryDateChanged,
            onStatusSelected = onManualEntryStatusSelected,
            onMetricValueChanged = onManualEntryMetricValueChanged,
            onConfirm = onConfirmManualEntry,
            onDismiss = onManualEntryDialogDismissed,
        )
    }
    if (state.unlinkConfirmLinkId != null) {
        ConfirmActionDialog(
            title = stringResource(R.string.unlink_confirm_title),
            message = stringResource(R.string.unlink_confirm_message),
            confirmLabel = stringResource(R.string.detail_unlink_action),
            onConfirm = onConfirmUnlink,
            onDismiss = onUnlinkDialogDismissed,
        )
    }
    val editSession = state.editSessionDialog
    if (editSession != null) {
        EditSessionDialog(
            state = editSession,
            onMetricValueChanged = onEditSessionMetricValueChanged,
            onConfirm = onConfirmEditSession,
            onDismiss = onEditSessionDialogDismissed,
        )
    }
    if (state.deleteConfirmSessionId != null) {
        ConfirmActionDialog(
            title = stringResource(R.string.delete_session_confirm_title),
            message = stringResource(R.string.delete_session_confirm_message),
            confirmLabel = stringResource(R.string.session_delete_action),
            onConfirm = onConfirmDeleteSession,
            onDismiss = onDeleteSessionDialogDismissed,
        )
    }
    TimerConfirmDialogs(
        state = state,
        onCancelTimerDialogDismissed = onCancelTimerDialogDismissed,
        onConfirmCancelTimer = onConfirmCancelTimer,
        onSaveTimerWarningDismissed = onSaveTimerWarningDismissed,
        onConfirmSaveTimerWarning = onConfirmSaveTimerWarning,
    )
}

// Extracted out of ActivityDetailDialogs (detekt LongMethod, DEV-026 review-fix pass) once the
// Save-discards-time warning pushed it over the 60-line limit - the Timer screen's own two
// confirm dialogs (Cancel/Save) share no state with the other dialogs above.
@Composable
private fun TimerConfirmDialogs(
    state: ActivityDetailUiState.Content,
    onCancelTimerDialogDismissed: () -> Unit,
    onConfirmCancelTimer: () -> Unit,
    onSaveTimerWarningDismissed: () -> Unit,
    onConfirmSaveTimerWarning: () -> Unit,
) {
    if (state.timerCancelConfirmVisible) {
        ConfirmActionDialog(
            title = stringResource(R.string.timer_cancel_confirm_title),
            message = stringResource(R.string.timer_cancel_confirm_message),
            confirmLabel = stringResource(R.string.timer_cancel),
            onConfirm = onConfirmCancelTimer,
            onDismiss = onCancelTimerDialogDismissed,
        )
    }
    if (state.timerSaveWarningVisible) {
        ConfirmActionDialog(
            title = stringResource(R.string.timer_save_warning_title),
            message = stringResource(R.string.timer_save_warning_message),
            confirmLabel = stringResource(R.string.timer_save_warning_confirm),
            onConfirm = onConfirmSaveTimerWarning,
            onDismiss = onSaveTimerWarningDismissed,
        )
    }
}
