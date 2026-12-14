package com.stepwise.feature.progress

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.common.formatDurationMinutes
import com.stepwise.core.designsystem.component.StepwiseDivider
import com.stepwise.core.designsystem.component.StepwiseLinearProgressIndicator
import com.stepwise.core.designsystem.component.StepwisePanel
import com.stepwise.core.designsystem.component.StepwiseSectionLabel
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.theme.StepwiseLifeAreaColors
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import kotlin.math.roundToInt

@Composable
internal fun SkillSection(model: SkillViewModel) {
    val state by model.state.collectAsStateWithLifecycle()
    key(state.owner) {
        var selected by rememberSaveable { mutableStateOf<String?>(null) }
        var creating by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(state.createdId) {
            state.createdId?.let {
                selected = it.value
                creating = false
                model.consumeCreated()
            }
        }
        SkillSummary(state, model::refresh, { creating = true }) { selected = it }
        if (creating) {
            SkillNameDialog(state, null, model) { creating = false }
        } else {
            state.rows.firstOrNull { it.skillId.value == selected }?.let { row ->
                SkillEditor(row, state, model) { selected = null }
            }
        }
    }
}

@Composable
private fun SkillSummary(
    state: SkillUiState,
    retry: () -> Unit,
    add: () -> Unit,
    open: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
        StepwiseSectionLabel(
            stringResource(R.string.skills_heading),
            Modifier.padding(top = StepwiseSpacing.medium),
        )
        Text(
            stringResource(R.string.skills_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (state.rows.isNotEmpty()) {
            val peak = state.rows.maxOf { it.totalMinutes }
            StepwisePanel(Modifier.fillMaxWidth()) {
                state.rows.forEachIndexed { index, row ->
                    if (index > 0) StepwiseDivider()
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable(enabled = !state.busy) { open(row.skillId.value) }
                            .padding(StepwiseSpacing.medium),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(row.title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                            Text(
                                formatDurationMinutes(row.totalMinutes.roundToInt()),
                                style = MaterialTheme.typography.titleMedium,
                            )
                        }
                        if (peak > 0) {
                            StepwiseLinearProgressIndicator(
                                progress = (row.totalMinutes / peak).toFloat(),
                                modifier = Modifier.padding(top = StepwiseSpacing.small),
                                color = StepwiseLifeAreaColors[index % StepwiseLifeAreaColors.size],
                            )
                        }
                    }
                }
            }
        }
        if (state.error) {
            SkillError()
            StepwiseTextButton(stringResource(R.string.week_retry), retry, enabled = !state.busy)
        } else {
            StepwiseTextButton(
                stringResource(R.string.skills_add),
                add,
                enabled = state.owner != null && !state.loading && !state.busy,
            )
        }
    }
}

@Composable
internal fun SkillError() {
    Text(stringResource(R.string.skills_error), color = MaterialTheme.colorScheme.error)
}
