package com.stepwise.feature.tasksinbox

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseStatusPill
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.theme.StepwiseSpacing

@Composable
internal fun actionTitleHint(state: TaskFormUiState): String? =
    when {
        state.titleError -> stringResource(R.string.task_form_title_required)
        state.mode == TaskFormMode.Create && state.title.isBlank() -> stringResource(R.string.action_phrase_hint)
        else -> null
    }

@Composable
internal fun ActionPhrasePreview(
    preview: ActionPhrase,
    apply: () -> Unit,
) {
    StepwiseCard {
        Text(preview.title, style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
            StepwiseStatusPill(preview.date.toDisplayString(), color = MaterialTheme.colorScheme.primary)
            if (preview.time.isNotEmpty()) StepwiseStatusPill(preview.time, color = MaterialTheme.colorScheme.primary)
        }
        StepwiseTextButton(stringResource(R.string.action_phrase_apply), apply)
    }
}
