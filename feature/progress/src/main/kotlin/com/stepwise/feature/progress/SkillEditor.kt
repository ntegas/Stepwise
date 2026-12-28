package com.stepwise.feature.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.stepwise.core.common.formatDurationMinutes
import com.stepwise.core.designsystem.component.StepwiseBottomSheet
import com.stepwise.core.designsystem.component.StepwiseDialog
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTextField
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.SkillSourceKind
import com.stepwise.domain.usecase.SkillLevel
import kotlin.math.roundToInt

@Composable
internal fun SkillEditor(
    row: SkillLevel,
    state: SkillUiState,
    model: SkillViewModel,
    close: () -> Unit,
) {
    var rename by rememberSaveable { mutableStateOf(false) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    val ready = !state.busy && !state.loading
    val choices = state.choices[row.skillId].orEmpty()
    StepwiseBottomSheet(onDismiss = close) {
        Column {
            LazyColumn(
                modifier = Modifier.weight(1f, fill = false),
                verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
            ) {
                item {
                    Text(row.title, style = MaterialTheme.typography.titleLarge)
                    Text(stringResource(R.string.skills_duration, formatDurationMinutes(row.totalMinutes.roundToInt())))
                    Text(stringResource(R.string.skills_sources), style = MaterialTheme.typography.bodyMedium)
                    if (state.error) SkillError()
                    if (choices.isEmpty() && ready && !state.error) Text(stringResource(R.string.skills_empty))
                }
                SkillSourceKind.entries.forEach { kind ->
                    val group = choices.filter { it.kind == kind }
                    if (group.isNotEmpty()) {
                        item { SourceHeading(kind) }
                        items(group, key = { "${it.kind}-${it.id}" }) { choice ->
                            SkillToggle(choice, ready) { model.toggle(row.skillId, choice) }
                        }
                    }
                }
                item {
                    StepwiseTextButton(stringResource(R.string.skills_rename), { rename = true }, enabled = ready)
                    StepwiseTextButton(stringResource(R.string.skills_delete), { deleting = true }, enabled = ready)
                }
            }
            StepwiseTextButton(stringResource(R.string.skills_close), close, enabled = ready)
        }
    }
    if (rename) SkillNameDialog(state, row, model) { rename = false }
    if (deleting) {
        StepwiseDialog(
            title = stringResource(R.string.skills_confirm, row.title),
            text = stringResource(if (state.error) R.string.skills_error else R.string.skills_keep),
            confirmLabel = stringResource(R.string.skills_delete),
            confirmEnabled = ready,
            onConfirm = { model.delete(row.skillId) },
            dismissLabel = stringResource(R.string.skills_cancel),
            onDismiss = {
                if (ready) {
                    deleting = false
                    model.clearError()
                }
            },
        )
    }
}

@Composable
private fun SourceHeading(kind: SkillSourceKind) {
    val label =
        when (kind) {
            SkillSourceKind.ACTIVITY -> R.string.skills_activities
            SkillSourceKind.GOAL -> R.string.skills_goals
        }
    Text(stringResource(label), style = MaterialTheme.typography.titleMedium)
}

@Composable
private fun SkillToggle(
    choice: SkillChoice,
    ready: Boolean,
    toggle: () -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .heightIn(min = StepwiseSpacing.extraExtraLarge)
                .toggleable(choice.linked, enabled = ready, role = Role.Checkbox) { toggle() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = choice.linked, onCheckedChange = null, enabled = ready)
        Text(choice.title, modifier = Modifier.padding(start = StepwiseSpacing.small))
    }
}

@Composable
internal fun SkillNameDialog(
    state: SkillUiState,
    row: SkillLevel?,
    model: SkillViewModel,
    close: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(row?.title.orEmpty()) }
    var pending by rememberSaveable { mutableStateOf<Int?>(null) }
    LaunchedEffect(state.revision, state.error) {
        if (state.error) pending = null
        if (pending != null && pending != state.revision) close()
    }
    val ready = !state.busy && !state.loading
    StepwiseDialog(
        title = stringResource(if (row == null) R.string.skills_add else R.string.skills_rename),
        confirmLabel = stringResource(R.string.skills_save),
        confirmEnabled = ready && name.isNotBlank() && name.trim() != row?.title,
        onConfirm = {
            pending = state.revision
            if (row == null) model.create(name.trim()) else model.rename(row.skillId, name.trim())
        },
        onDismiss = {
            if (ready) {
                model.clearError()
                close()
            }
        },
        dismissEnabled = ready,
        dismissLabel = stringResource(R.string.skills_cancel),
        content = {
            Column {
                StepwiseTextField(name, { name = it }, stringResource(R.string.skills_name))
                if (state.error) SkillError()
            }
        },
    )
}
