package com.stepwise.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.stepwise.core.designsystem.component.StepwiseDivider
import com.stepwise.core.designsystem.component.StepwiseListRow
import com.stepwise.core.designsystem.component.StepwiseOutlinedButton
import com.stepwise.core.designsystem.component.StepwisePanel
import com.stepwise.core.designsystem.component.StepwiseSectionLabel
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
        StepwiseSectionLabel(
            text = title,
            modifier = Modifier.padding(start = StepwiseSpacing.extraSmall, bottom = StepwiseSpacing.small),
        )
        StepwisePanel { content() }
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
            modifier = Modifier.fillMaxWidth().padding(StepwiseSpacing.small),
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
        StepwiseTextButton(text = stringResource(R.string.settings_sign_out), onClick = onSignOutClick)
        StepwiseDivider()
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
        SettingsNote(R.string.settings_privacy_text)
    }
}

@Composable
internal fun BackupSyncSection() {
    SettingsGroup(title = stringResource(R.string.settings_section_backup_sync)) {
        SettingsNote(R.string.settings_backup_sync_text)
    }
}

@Composable
private fun SettingsNote(text: Int) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.padding(StepwiseSpacing.medium),
    )
}

@Composable
internal fun SettingsIdentity(cloud: Boolean) {
    StepwisePanel(modifier = Modifier.fillMaxWidth().padding(bottom = StepwiseSpacing.large)) {
        Row(
            Modifier.fillMaxWidth().padding(StepwiseSpacing.medium),
            horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.medium),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val icon = if (cloud) Icons.Filled.Person else Icons.Filled.Home
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier =
                    Modifier
                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
                        .padding(StepwiseSpacing.medium)
                        .size(StepwiseSpacing.large),
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(if (cloud) R.string.settings_my_account else R.string.settings_local),
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    stringResource(if (cloud) R.string.settings_signed_in else R.string.settings_local_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
