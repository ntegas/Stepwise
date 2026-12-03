@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.settings

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Column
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
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseDialog
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseFilterChip
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwiseOutlinedButton
import com.stepwise.core.designsystem.component.StepwiseSingleSelectChipRow
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.AppTheme
import com.stepwise.core.model.Settings
import com.stepwise.core.model.UnitSystem
import com.stepwise.core.model.WidgetDetailLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

private val CURRENCIES = listOf("USD", "EUR", "RUB")

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val exportShareTitle = stringResource(R.string.settings_export_share_title)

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
                navigationIcon = Icons.AutoMirrored.Filled.ArrowBack,
                navigationIconContentDescription = stringResource(R.string.settings_back_content_description),
                onNavigationClick = onBack,
            )
        },
    ) { padding ->
        SettingsScreen(
            state = state,
            modifier = Modifier.padding(padding),
            onLanguageChanged = viewModel::onLanguageChanged,
            onUnitsChanged = viewModel::onUnitsChanged,
            onCurrencyChanged = viewModel::onCurrencyChanged,
            onThemeChanged = viewModel::onThemeChanged,
            onNotificationsEnabledChanged = viewModel::onNotificationsEnabledChanged,
            onWidgetDetailLevelChanged = viewModel::onWidgetDetailLevelChanged,
            onExportDataClick = viewModel::onExportDataClick,
            onSignOutClick = viewModel::onSignOutClick,
            onDeleteAccountClick = viewModel::onDeleteAccountClick,
            onDeleteAccountConfirmed = viewModel::onDeleteAccountConfirmed,
            onDeleteAccountDismissed = viewModel::onDeleteAccountDismissed,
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
    modifier: Modifier = Modifier,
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
                onLanguageChanged = onLanguageChanged,
                onUnitsChanged = onUnitsChanged,
                onCurrencyChanged = onCurrencyChanged,
                onThemeChanged = onThemeChanged,
                onNotificationsEnabledChanged = onNotificationsEnabledChanged,
                onWidgetDetailLevelChanged = onWidgetDetailLevelChanged,
                onExportDataClick = onExportDataClick,
                onSignOutClick = onSignOutClick,
                onDeleteAccountClick = onDeleteAccountClick,
                onDeleteAccountConfirmed = onDeleteAccountConfirmed,
                onDeleteAccountDismissed = onDeleteAccountDismissed,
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
    modifier: Modifier = Modifier,
) {
    val sections =
        listOf<@Composable () -> Unit>(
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
                AccountSection(
                    isDeletingAccount = state.isDeletingAccount,
                    onSignOutClick = onSignOutClick,
                    onDeleteAccountClick = onDeleteAccountClick,
                )
            },
            { PrivacySection() },
            { BackupSyncSection() },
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

@Composable
private fun SectionCard(
    title: String,
    content: @Composable () -> Unit,
) {
    StepwiseCard(modifier = Modifier.fillMaxWidth().padding(bottom = StepwiseSpacing.small)) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        Column(modifier = Modifier.padding(top = StepwiseSpacing.small)) {
            content()
        }
    }
}

@Suppress("LongParameterList") // One callback per §58 preference field - see SettingsContent's own wiring above.
@Composable
private fun PreferencesSection(
    settings: Settings,
    onLanguageChanged: (String) -> Unit,
    onUnitsChanged: (UnitSystem) -> Unit,
    onCurrencyChanged: (String) -> Unit,
    onThemeChanged: (AppTheme) -> Unit,
    onNotificationsEnabledChanged: (Boolean) -> Unit,
    onWidgetDetailLevelChanged: (WidgetDetailLevel) -> Unit,
) {
    // Resolved up front, not inside the itemLabel lambdas below: StepwiseSingleSelectChipRow's
    // `itemLabel: (T) -> String` is a plain function type, not `@Composable`, so stringResource
    // cannot be called from within one of those lambdas directly.
    val languageLabels =
        mapOf(
            "en" to stringResource(R.string.settings_language_en),
            "ru" to stringResource(R.string.settings_language_ru),
        )
    val unitsLabels =
        mapOf(
            UnitSystem.METRIC to stringResource(R.string.settings_units_metric),
            UnitSystem.IMPERIAL to stringResource(R.string.settings_units_imperial),
        )
    val themeLabels =
        mapOf(
            AppTheme.LIGHT to stringResource(R.string.settings_theme_light),
            AppTheme.DARK to stringResource(R.string.settings_theme_dark),
            AppTheme.SYSTEM to stringResource(R.string.settings_theme_system),
        )
    val widgetDetailLabels =
        mapOf(
            WidgetDetailLevel.FULL to stringResource(R.string.settings_widget_detail_full),
            WidgetDetailLevel.HIDE_SENSITIVE_VALUES to stringResource(R.string.settings_widget_detail_hidden),
        )

    SectionCard(title = stringResource(R.string.settings_section_preferences)) {
        LabeledRow(stringResource(R.string.settings_language)) {
            StepwiseSingleSelectChipRow(
                items = listOf("en", "ru"),
                selectedId = settings.language,
                itemId = { it },
                itemLabel = { requireNotNull(languageLabels[it]) },
                onSelectedChange = { it?.let(onLanguageChanged) },
            )
        }
        LabeledRow(stringResource(R.string.settings_units)) {
            StepwiseSingleSelectChipRow(
                items = UnitSystem.entries,
                selectedId = settings.units.name,
                itemId = { it.name },
                itemLabel = { requireNotNull(unitsLabels[it]) },
                onSelectedChange = { id -> id?.let { onUnitsChanged(UnitSystem.valueOf(it)) } },
            )
        }
        LabeledRow(stringResource(R.string.settings_currency)) {
            StepwiseSingleSelectChipRow(
                items = CURRENCIES,
                selectedId = settings.currency,
                itemId = { it },
                itemLabel = { it },
                onSelectedChange = { it?.let(onCurrencyChanged) },
            )
        }
        LabeledRow(stringResource(R.string.settings_theme)) {
            StepwiseSingleSelectChipRow(
                items = AppTheme.entries,
                selectedId = settings.theme.name,
                itemId = { it.name },
                itemLabel = { requireNotNull(themeLabels[it]) },
                onSelectedChange = { id -> id?.let { onThemeChanged(AppTheme.valueOf(it)) } },
            )
        }
        LabeledRow(stringResource(R.string.settings_widget_detail_level)) {
            StepwiseSingleSelectChipRow(
                items = WidgetDetailLevel.entries,
                selectedId = settings.widgetDetailLevel.name,
                itemId = { it.name },
                itemLabel = { requireNotNull(widgetDetailLabels[it]) },
                onSelectedChange = { id -> id?.let { onWidgetDetailLevelChanged(WidgetDetailLevel.valueOf(it)) } },
            )
        }
        StepwiseFilterChip(
            label = stringResource(R.string.settings_notifications),
            selected = settings.notificationsEnabled,
            onSelectedChange = onNotificationsEnabledChanged,
        )
    }
}

@Composable
private fun DataSection(
    isExporting: Boolean,
    onExportDataClick: () -> Unit,
) {
    val exportLabel =
        if (isExporting) stringResource(R.string.settings_exporting) else stringResource(R.string.settings_export_data)
    SectionCard(title = stringResource(R.string.settings_section_data)) {
        StepwiseOutlinedButton(
            text = exportLabel,
            onClick = onExportDataClick,
            enabled = !isExporting,
        )
    }
}

@Composable
private fun AccountSection(
    isDeletingAccount: Boolean,
    onSignOutClick: () -> Unit,
    onDeleteAccountClick: () -> Unit,
) {
    SectionCard(title = stringResource(R.string.settings_section_account)) {
        StepwiseOutlinedButton(text = stringResource(R.string.settings_sign_out), onClick = onSignOutClick)
        StepwiseTextButton(
            text =
                if (isDeletingAccount) {
                    stringResource(R.string.settings_deleting_account)
                } else {
                    stringResource(R.string.settings_delete_account)
                },
            onClick = onDeleteAccountClick,
            enabled = !isDeletingAccount,
            modifier = Modifier.padding(top = StepwiseSpacing.small),
        )
    }
}

@Composable
private fun PrivacySection() {
    SectionCard(title = stringResource(R.string.settings_section_privacy)) {
        Text(text = stringResource(R.string.settings_privacy_text), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun BackupSyncSection() {
    SectionCard(title = stringResource(R.string.settings_section_backup_sync)) {
        Text(text = stringResource(R.string.settings_backup_sync_text), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun LabeledRow(
    label: String,
    content: @Composable () -> Unit,
) {
    Column(modifier = Modifier.padding(bottom = StepwiseSpacing.small)) {
        Text(text = label, style = MaterialTheme.typography.labelLarge)
        content()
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
