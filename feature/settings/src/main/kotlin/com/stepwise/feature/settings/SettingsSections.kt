package com.stepwise.feature.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.stepwise.core.designsystem.component.StepwiseGroupedList
import com.stepwise.core.designsystem.component.StepwiseListRow
import com.stepwise.core.designsystem.component.StepwiseOutlinedButton
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.theme.StepwiseSpacing

// Split out of SettingsScreen.kt (detekt TooManyFunctions) - one composable per §58 section,
// see SettingsContent's own wiring for how these are assembled.

@Composable
internal fun SettingsGroup(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = StepwiseSpacing.medium)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = StepwiseSpacing.extraSmall, bottom = StepwiseSpacing.small),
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
