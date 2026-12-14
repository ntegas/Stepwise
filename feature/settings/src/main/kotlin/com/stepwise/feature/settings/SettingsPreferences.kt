package com.stepwise.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.stepwise.core.designsystem.component.StepwiseDivider
import com.stepwise.core.designsystem.component.StepwiseSegmentedControl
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
        PreferenceRow(stringResource(R.string.settings_language)) {
            StepwiseSegmentedControl(
                options = labels.language.keys.toList(),
                selected = settings.language,
                optionLabel = { labels.language.getValue(it) },
                onSelectedChange = onLanguageChanged,
            )
        }
        PreferenceRow(stringResource(R.string.settings_units)) {
            StepwiseSegmentedControl(
                options = UnitSystem.entries,
                selected = settings.units,
                optionLabel = { labels.units.getValue(it) },
                onSelectedChange = onUnitsChanged,
            )
        }
        PreferenceRow(stringResource(R.string.settings_currency)) {
            StepwiseSegmentedControl(
                options = CURRENCIES,
                selected = settings.currency,
                optionLabel = { it },
                onSelectedChange = onCurrencyChanged,
            )
        }
        PreferenceRow(stringResource(R.string.settings_theme)) {
            StepwiseSegmentedControl(
                options = listOf(AppTheme.LIGHT, AppTheme.SYSTEM, AppTheme.DARK),
                selected = settings.theme,
                optionLabel = { labels.theme.getValue(it) },
                onSelectedChange = onThemeChanged,
            )
        }
        NotificationSwitch(settings.notificationsEnabled, onNotificationsEnabledChanged)
        StepwiseDivider()
        PreferenceRow(stringResource(R.string.settings_widget_detail_level), last = true) {
            StepwiseSegmentedControl(
                options = WidgetDetailLevel.entries,
                selected = settings.widgetDetailLevel,
                optionLabel = { labels.widgetDetail.getValue(it) },
                onSelectedChange = onWidgetDetailLevelChanged,
            )
        }
    }
    Text(
        text = stringResource(R.string.settings_widget_caption),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = StepwiseSpacing.extraSmall).padding(bottom = StepwiseSpacing.medium),
    )
}

@Composable
private fun NotificationSwitch(
    enabled: Boolean,
    change: (Boolean) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .toggleable(enabled, role = Role.Switch, onValueChange = change)
                .padding(horizontal = StepwiseSpacing.medium)
                .heightIn(min = StepwiseSpacing.extraExtraLarge + StepwiseSpacing.small),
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
private fun PreferenceRow(
    label: String,
    last: Boolean = false,
    content: @Composable () -> Unit,
) {
    BoxWithConstraints(
        Modifier.fillMaxWidth().padding(horizontal = StepwiseSpacing.medium, vertical = StepwiseSpacing.extraSmall),
    ) {
        val singleLineWidth = StepwiseSpacing.extraExtraLarge * PREFERENCE_WIDTH * LocalDensity.current.fontScale
        if (maxWidth < singleLineWidth) {
            Column {
                Text(label, style = MaterialTheme.typography.bodyLarge)
                content()
            }
        } else {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
            ) {
                Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                Box(Modifier.weight(OPTION_WEIGHT)) { content() }
            }
        }
    }
    if (!last) StepwiseDivider()
}

private const val PREFERENCE_WIDTH = 6
private const val OPTION_WEIGHT = 2f
