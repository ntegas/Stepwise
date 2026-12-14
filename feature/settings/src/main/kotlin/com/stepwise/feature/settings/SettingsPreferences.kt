package com.stepwise.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.stepwise.core.designsystem.component.StepwiseSegmentedControl
import com.stepwise.core.designsystem.component.StepwiseSingleSelectChipRow
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.AppTheme
import com.stepwise.core.model.Settings
import com.stepwise.core.model.UnitSystem
import com.stepwise.core.model.WidgetDetailLevel

private val CURRENCIES = listOf("USD", "EUR", "RUB")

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
            StepwiseSegmentedControl(
                options = AppTheme.entries,
                selected = settings.theme,
                optionLabel = { labels.theme.getValue(it) },
                onSelectedChange = onThemeChanged,
                modifier = Modifier.padding(vertical = StepwiseSpacing.small),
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
            Text(
                text = stringResource(R.string.settings_widget_caption),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = StepwiseSpacing.small),
            )
        }
        NotificationSwitch(settings.notificationsEnabled, onNotificationsEnabledChanged)
    }
}

@Composable
private fun NotificationSwitch(
    enabled: Boolean,
    change: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().toggleable(enabled, role = Role.Switch, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.settings_notifications),
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f).padding(end = StepwiseSpacing.small),
        )
        Switch(checked = enabled, onCheckedChange = null)
    }
}

@Composable
private fun LabeledRow(
    label: String,
    content: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = StepwiseSpacing.small)) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
        content()
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
