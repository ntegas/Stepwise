package com.stepwise.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.stepwise.core.designsystem.component.StepwiseFilterChip
import com.stepwise.core.designsystem.component.StepwiseGroupedList
import com.stepwise.core.designsystem.component.StepwiseListRow
import com.stepwise.core.designsystem.component.StepwiseOutlinedButton
import com.stepwise.core.designsystem.component.StepwiseSingleSelectChipRow
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.AppTheme
import com.stepwise.core.model.Settings
import com.stepwise.core.model.UnitSystem
import com.stepwise.core.model.WidgetDetailLevel

private val CURRENCIES = listOf("USD", "EUR", "RUB")

// Split out of SettingsScreen.kt (detekt TooManyFunctions) - one composable per §58 section,
// see SettingsContent's own wiring for how these are assembled.

@Composable
private fun SettingsGroup(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = StepwiseSpacing.medium)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(bottom = StepwiseSpacing.small),
        )
        StepwiseGroupedList(content = content)
    }
}

@Composable
internal fun MyLifeSection(
    onVisionClick: () -> Unit,
    onLifeAreasClick: () -> Unit,
    onArchiveClick: () -> Unit,
) {
    SettingsGroup(title = stringResource(R.string.settings_section_my_life)) {
        StepwiseListRow(label = stringResource(R.string.settings_my_vision), onClick = onVisionClick)
        StepwiseListRow(label = stringResource(R.string.settings_life_areas), onClick = onLifeAreasClick)
        StepwiseListRow(label = stringResource(R.string.settings_archive), onClick = onArchiveClick, isLast = true)
    }
}

private data class PreferenceLabels(
    val language: Map<String, String>,
    val units: Map<UnitSystem, String>,
    val theme: Map<AppTheme, String>,
    val widgetDetail: Map<WidgetDetailLevel, String>,
)

// Resolved up front, not inside the itemLabel lambdas below: StepwiseSingleSelectChipRow's
// `itemLabel: (T) -> String` is a plain function type, not `@Composable`, so stringResource
// cannot be called from within one of those lambdas directly. Extracted out of
// PreferencesSection once that function crossed detekt's LongMethod threshold.
@Composable
private fun rememberPreferenceLabels(): PreferenceLabels =
    PreferenceLabels(
        language =
            mapOf(
                "en" to stringResource(R.string.settings_language_en),
                "ru" to stringResource(R.string.settings_language_ru),
            ),
        units =
            mapOf(
                UnitSystem.METRIC to stringResource(R.string.settings_units_metric),
                UnitSystem.IMPERIAL to stringResource(R.string.settings_units_imperial),
            ),
        theme =
            mapOf(
                AppTheme.LIGHT to stringResource(R.string.settings_theme_light),
                AppTheme.DARK to stringResource(R.string.settings_theme_dark),
                AppTheme.SYSTEM to stringResource(R.string.settings_theme_system),
            ),
        widgetDetail =
            mapOf(
                WidgetDetailLevel.FULL to stringResource(R.string.settings_widget_detail_full),
                WidgetDetailLevel.HIDE_SENSITIVE_VALUES to stringResource(R.string.settings_widget_detail_hidden),
            ),
    )

@Suppress("LongParameterList") // One callback per §58 preference field - see SettingsContent's own wiring.
@Composable
internal fun PreferencesSection(
    settings: Settings,
    onLanguageChanged: (String) -> Unit,
    onUnitsChanged: (UnitSystem) -> Unit,
    onCurrencyChanged: (String) -> Unit,
    onThemeChanged: (AppTheme) -> Unit,
    onNotificationsEnabledChanged: (Boolean) -> Unit,
    onWidgetDetailLevelChanged: (WidgetDetailLevel) -> Unit,
) {
    val labels = rememberPreferenceLabels()

    SettingsGroup(title = stringResource(R.string.settings_section_preferences)) {
        LabeledRow(stringResource(R.string.settings_language)) {
            StepwiseSingleSelectChipRow(
                items = listOf("en", "ru"),
                selectedId = settings.language,
                itemId = { it },
                itemLabel = { requireNotNull(labels.language[it]) },
                onSelectedChange = { it?.let(onLanguageChanged) },
            )
        }
        LabeledRow(stringResource(R.string.settings_units)) {
            StepwiseSingleSelectChipRow(
                items = UnitSystem.entries,
                selectedId = settings.units.name,
                itemId = { it.name },
                itemLabel = { requireNotNull(labels.units[it]) },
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
                itemLabel = { requireNotNull(labels.theme[it]) },
                onSelectedChange = { id -> id?.let { onThemeChanged(AppTheme.valueOf(it)) } },
            )
        }
        LabeledRow(stringResource(R.string.settings_widget_detail_level)) {
            StepwiseSingleSelectChipRow(
                items = WidgetDetailLevel.entries,
                selectedId = settings.widgetDetailLevel.name,
                itemId = { it.name },
                itemLabel = { requireNotNull(labels.widgetDetail[it]) },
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
internal fun DataSection(
    isExporting: Boolean,
    onExportDataClick: () -> Unit,
) {
    val exportLabel =
        if (isExporting) stringResource(R.string.settings_exporting) else stringResource(R.string.settings_export_data)
    SettingsGroup(title = stringResource(R.string.settings_section_data)) {
        StepwiseOutlinedButton(
            text = exportLabel,
            onClick = onExportDataClick,
            enabled = !isExporting,
        )
    }
}

@Composable
internal fun CalendarSection(onPhoneCalendarClick: () -> Unit) {
    SettingsGroup(title = stringResource(R.string.settings_section_calendar)) {
        StepwiseListRow(
            label = stringResource(R.string.settings_phone_calendar),
            onClick = onPhoneCalendarClick,
            isLast = true,
        )
    }
}

@Composable
internal fun AccountSection(
    isDeletingAccount: Boolean,
    onSignOutClick: () -> Unit,
    onDeleteAccountClick: () -> Unit,
) {
    SettingsGroup(title = stringResource(R.string.settings_section_account)) {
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
internal fun PrivacySection() {
    SettingsGroup(title = stringResource(R.string.settings_section_privacy)) {
        Text(text = stringResource(R.string.settings_privacy_text), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
internal fun BackupSyncSection() {
    SettingsGroup(title = stringResource(R.string.settings_section_backup_sync)) {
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
