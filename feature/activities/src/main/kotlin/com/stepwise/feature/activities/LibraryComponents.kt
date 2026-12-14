@file:OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)

package com.stepwise.feature.activities

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseOutlinedButton
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.designsystem.theme.StepwiseStatusColors
import com.stepwise.core.model.ExecutionStatus

@Composable
internal fun LibraryBar(
    title: String,
    addLabel: String,
    onAdd: (() -> Unit)?,
    onBack: () -> Unit,
) {
    StepwiseTopBar(
        title = title,
        action = onAdd?.let { StepwiseTopBarAction(Icons.Filled.Add, addLabel, it) },
        navigationAction =
            StepwiseTopBarAction(
                Icons.AutoMirrored.Filled.ArrowBack,
                stringResource(R.string.activity_form_back_content_description),
                onBack,
            ),
    )
}

@Composable
internal fun LibraryActions(
    archived: Boolean,
    onEdit: () -> Unit,
    onToggleArchived: () -> Unit,
) {
    val archiveRes = if (archived) R.string.activity_detail_unarchive else R.string.activity_detail_archive
    FlowRow(
        modifier = Modifier.padding(vertical = StepwiseSpacing.medium),
        horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
    ) {
        StepwiseOutlinedButton(stringResource(R.string.activity_detail_edit), onEdit)
        StepwiseTextButton(stringResource(archiveRes), onToggleArchived)
    }
}

@Composable
internal fun LibraryRow(
    title: String,
    summary: PracticeSummary?,
    showDays: Boolean,
    onClick: () -> Unit,
) {
    StepwiseCard(
        modifier = Modifier.fillMaxWidth().padding(bottom = StepwiseSpacing.small).clickable(onClick = onClick),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        ) {
            Icon(
                imageVector = if (showDays) Icons.Filled.DateRange else Icons.Filled.PlayArrow,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier =
                    Modifier
                        .background(MaterialTheme.colorScheme.primaryContainer, MaterialTheme.shapes.small)
                        .padding(StepwiseSpacing.small),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall),
            ) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (summary != null) {
                    Text(
                        stringResource(R.string.library_total, summary.total),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (showDays) RecentDays(summary)
                }
            }
            Icon(
                Icons.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun RecentDays(summary: PracticeSummary) {
    Row(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
        summary.recent.forEach { (day, statuses) ->
            val tint =
                when {
                    ExecutionStatus.DONE in statuses -> StepwiseStatusColors.success
                    ExecutionStatus.PARTIAL in statuses -> StepwiseStatusColors.partial
                    ExecutionStatus.MISSED in statuses -> StepwiseStatusColors.danger
                    else -> MaterialTheme.colorScheme.outlineVariant
                }
            val names = statuses.map { stringResource(executionStatusLabelRes(it)) }
            val detail = names.joinToString().ifEmpty { stringResource(R.string.library_no_entry) }
            val description = stringResource(R.string.library_day, day.toDisplayString(), detail)
            Box(
                Modifier
                    .size(StepwiseSpacing.small)
                    .background(tint, CircleShape)
                    .semantics { contentDescription = description },
            )
        }
    }
}

@Composable
internal fun PracticeCounts(summary: PracticeSummary) {
    if (summary.total == 0) return
    StepwiseCard(modifier = Modifier.fillMaxWidth().padding(top = StepwiseSpacing.medium)) {
        Text(stringResource(R.string.library_sessions), style = MaterialTheme.typography.titleMedium)
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            PeriodCount(stringResource(R.string.library_week), summary.week)
            PeriodCount(stringResource(R.string.library_month), summary.month)
            PeriodCount(stringResource(R.string.library_all), summary.total)
        }
    }
}

@Composable
private fun PeriodCount(
    label: String,
    count: Int,
) {
    Column(modifier = Modifier.padding(top = StepwiseSpacing.small)) {
        Text(
            count.toString(),
            style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.primary,
        )
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
