@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.settings

import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.designsystem.component.StepwiseDialog
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.AppTheme
import com.stepwise.core.model.UnitSystem
import com.stepwise.core.model.WidgetDetailLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    onVisionClick: () -> Unit,
    onLifeAreasClick: () -> Unit,
    onArchiveClick: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
    showCloudSettings: Boolean = true,
    onPhoneCalendarClick: (() -> Unit)? = null,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val exportShareTitle = stringResource(R.string.settings_export_share_title)
    // DEV-030 review fix (user-flow reviewer, HIGH): Delete Account's outcome becomes ambiguous
    // if the user navigates away mid-call - SettingsViewModel is scoped to this NavBackStackEntry
    // and would be cancelled by a back-navigation while the backend call is still in flight, with
    // every later retry failing too (the account is already gone). Block both back paths - system
    // back and the top bar's own arrow below - until the call resolves either way.
    val isDeletingAccount = (state as? SettingsUiState.Content)?.isDeletingAccount == true
    BackHandler(enabled = isDeletingAccount) {}

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is SettingsEvent.ExportReady -> shareExportJson(context, event.json, exportShareTitle)
            }
        }
    }

    Scaffold(
        topBar = {
            StepwiseTopBar(
                title = stringResource(R.string.settings_title),
                navigationAction =
                    StepwiseTopBarAction(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.settings_back_content_description),
                        onClick = { if (!isDeletingAccount) onBack() },
                    ),
            )
        },
    ) { padding ->
        SettingsScreen(
            state = state,
            modifier = Modifier.padding(padding),
            showCloudSettings = showCloudSettings,
            onLanguageChanged = viewModel::onLanguageChanged,
            onUnitsChanged = viewModel::onUnitsChanged,
            onCurrencyChanged = viewModel::onCurrencyChanged,
            onThemeChanged = viewModel::onThemeChanged,
            onNotificationsEnabledChanged = viewModel::onNotificationsEnabledChanged,
            onWidgetDetailLevelChanged = viewModel::onWidgetDetailLevelChanged,
            onExportDataClick = viewModel::onExportDataClick,
            onPhoneCalendarClick = onPhoneCalendarClick,
            onSignOutClick = viewModel::onSignOutClick,
            onDeleteAccountClick = viewModel::onDeleteAccountClick,
            onDeleteAccountConfirmed = viewModel::onDeleteAccountConfirmed,
            onDeleteAccountDismissed = viewModel::onDeleteAccountDismissed,
            onVisionClick = onVisionClick,
            onLifeAreasClick = onLifeAreasClick,
            onArchiveClick = onArchiveClick,
        )
    }
}

// One callback per user-triggered action this screen has - see SettingsRoute's own wiring.
@Suppress("LongParameterList")
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onLanguageChanged: (String) -> Unit,
    onUnitsChanged: (UnitSystem) -> Unit,
    onCurrencyChanged: (String) -> Unit,
    onThemeChanged: (AppTheme) -> Unit,
    onNotificationsEnabledChanged: (Boolean) -> Unit,
    onWidgetDetailLevelChanged: (WidgetDetailLevel) -> Unit,
    onExportDataClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onDeleteAccountClick: () -> Unit,
    onDeleteAccountConfirmed: () -> Unit,
    onDeleteAccountDismissed: () -> Unit,
    onVisionClick: () -> Unit,
    onLifeAreasClick: () -> Unit,
    onArchiveClick: () -> Unit,
    modifier: Modifier = Modifier,
    showCloudSettings: Boolean = true,
    onPhoneCalendarClick: (() -> Unit)? = null,
) {
    when (state) {
        is SettingsUiState.Loading ->
            StepwiseLoadingState(modifier = modifier, label = stringResource(R.string.settings_loading))
        is SettingsUiState.SignedOut -> Unit
        is SettingsUiState.Error -> StepwiseErrorState(modifier = modifier, message = state.message)
        is SettingsUiState.Content ->
            SettingsContent(
                state = state,
                modifier = modifier,
                showCloudSettings = showCloudSettings,
                onLanguageChanged = onLanguageChanged,
                onUnitsChanged = onUnitsChanged,
                onCurrencyChanged = onCurrencyChanged,
                onThemeChanged = onThemeChanged,
                onNotificationsEnabledChanged = onNotificationsEnabledChanged,
                onWidgetDetailLevelChanged = onWidgetDetailLevelChanged,
                onExportDataClick = onExportDataClick,
                onPhoneCalendarClick = onPhoneCalendarClick,
                onSignOutClick = onSignOutClick,
                onDeleteAccountClick = onDeleteAccountClick,
                onDeleteAccountConfirmed = onDeleteAccountConfirmed,
                onDeleteAccountDismissed = onDeleteAccountDismissed,
                onVisionClick = onVisionClick,
                onLifeAreasClick = onLifeAreasClick,
                onArchiveClick = onArchiveClick,
            )
    }
}

// Section-by-section render of every §58 item - see SettingsScreen's own wiring above.
@Suppress("LongParameterList", "LongMethod")
@Composable
private fun SettingsContent(
    state: SettingsUiState.Content,
    onLanguageChanged: (String) -> Unit,
    onUnitsChanged: (UnitSystem) -> Unit,
    onCurrencyChanged: (String) -> Unit,
    onThemeChanged: (AppTheme) -> Unit,
    onNotificationsEnabledChanged: (Boolean) -> Unit,
    onWidgetDetailLevelChanged: (WidgetDetailLevel) -> Unit,
    onExportDataClick: () -> Unit,
    onSignOutClick: () -> Unit,
    onDeleteAccountClick: () -> Unit,
    onDeleteAccountConfirmed: () -> Unit,
    onDeleteAccountDismissed: () -> Unit,
    onVisionClick: () -> Unit,
    onLifeAreasClick: () -> Unit,
    onArchiveClick: () -> Unit,
    modifier: Modifier = Modifier,
    showCloudSettings: Boolean = true,
    onPhoneCalendarClick: (() -> Unit)? = null,
) {
    // DEV-030 review fix (user-flow reviewer, MEDIUM): isDeletingAccount previously only
    // disabled AccountSection's own two buttons, leaving Preferences/Data fully interactive
    // during an in-flight, irreversible delete. Freezing the whole screen is simpler and safer
    // than threading an enabled flag through every other section.
    if (state.isDeletingAccount) {
        StepwiseLoadingState(modifier = modifier, label = stringResource(R.string.settings_deleting_account))
        return
    }

    val sections =
        listOf<@Composable () -> Unit>(
            {
                MyLifeSection(
                    onVisionClick = onVisionClick,
                    onLifeAreasClick = onLifeAreasClick,
                    onArchiveClick = onArchiveClick,
                )
            },
            {
                PreferencesSection(
                    settings = state.settings,
                    onLanguageChanged = onLanguageChanged,
                    onUnitsChanged = onUnitsChanged,
                    onCurrencyChanged = onCurrencyChanged,
                    onThemeChanged = onThemeChanged,
                    onNotificationsEnabledChanged = onNotificationsEnabledChanged,
                    onWidgetDetailLevelChanged = onWidgetDetailLevelChanged,
                )
            },
            { DataSection(isExporting = state.isExporting, onExportDataClick = onExportDataClick) },
            {
                if (onPhoneCalendarClick != null) {
                    CalendarSection(onPhoneCalendarClick = onPhoneCalendarClick)
                }
            },
            {
                if (showCloudSettings) {
                    AccountSection(
                        isDeletingAccount = state.isDeletingAccount,
                        onSignOutClick = onSignOutClick,
                        onDeleteAccountClick = onDeleteAccountClick,
                    )
                }
            },
            { PrivacySection() },
            { if (showCloudSettings) BackupSyncSection() },
        )

    LazyColumn(modifier = modifier.fillMaxWidth().padding(StepwiseSpacing.medium)) {
        if (state.errorMessage != null) {
            item {
                Text(
                    text = state.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(bottom = StepwiseSpacing.small),
                )
            }
        }
        items(sections) { section -> section() }
    }

    if (state.showDeleteAccountConfirmation) {
        StepwiseDialog(
            title = stringResource(R.string.settings_delete_account_confirm_title),
            text = stringResource(R.string.settings_delete_account_confirm_text),
            confirmLabel = stringResource(R.string.settings_delete_account_confirm_button),
            dismissLabel = stringResource(R.string.settings_delete_account_cancel_button),
            onConfirm = onDeleteAccountConfirmed,
            onDismiss = onDeleteAccountDismissed,
        )
    }
}

// ARCHITECTURE.md §21 "Secure export": app-private cache storage, shared only via a scoped
// FileProvider Uri with a one-shot read grant - never public external storage, never a bare
// file:// Uri (which a target app on API 24+ can't even open from another app's private storage).
// `suspend` + Dispatchers.IO: this file write is called from a LaunchedEffect coroutine (Main),
// same "Dispatchers.IO for Room/network" rule (ARCHITECTURE.md §3) this project applies
// everywhere else that touches disk.
private suspend fun shareExportJson(
    context: Context,
    json: String,
    chooserTitle: String,
) {
    val uri =
        withContext(Dispatchers.IO) {
            val exportsDir = File(context.cacheDir, "exports").apply { mkdirs() }
            val file = File(exportsDir, "stepwise-export-${System.currentTimeMillis()}.json")
            file.writeText(json)
            FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        }
    val intent =
        Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    context.startActivity(Intent.createChooser(intent, chooserTitle))
}
