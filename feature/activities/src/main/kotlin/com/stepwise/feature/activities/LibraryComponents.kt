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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseMetric
import com.stepwise.core.designsystem.component.StepwiseOutlinedButton
import com.stepwise.core.designsystem.component.StepwisePageHeader
import com.stepwise.core.designsystem.component.StepwiseSectionLabel
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTile
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseLifeAreaColors
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.designsystem.theme.StepwiseStatusColors
import com.stepwise.core.model.ExecutionStatus

@Composable
internal fun LibraryBar(
    title: String,
    addLabel: String,
    onAdd: (() -> Unit)?,
    onBack: () -> Unit,
    searchLabel: String? = null,
    onSearch: (() -> Unit)? = null,
) {
    val searchAction =
        if (searchLabel != null && onSearch != null) {
            StepwiseTopBarAction(Icons.Filled.Search, searchLabel, onSearch)
        } else {
            null
        }
    StepwisePageHeader(
        title = title,
        actions = listOfNotNull(searchAction, onAdd?.let { StepwiseTopBarAction(Icons.Filled.Add, addLabel, it) }),
        leading =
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
    val palette = StepwiseLifeAreaColors
    val accent = palette[title.hashCode().ushr(1) % palette.size]
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = StepwiseSpacing.medium, vertical = StepwiseSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
    ) {
        if (showDays) {
            HabitIndicator(
                summary
                    ?.recent
                    ?.values
                    ?.lastOrNull()
                    .orEmpty(),
                accent,
            )
        } else {
            StepwiseTile(Icons.Filled.PlayArrow, accent)
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (summary != null) {
                Text(
                    stringResource(R.string.library_total, summary.total),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (showDays) RecentDays(summary)
        }
        Icon(
            Icons.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HabitIndicator(
    statuses: Set<ExecutionStatus>,
    accent: Color,
) {
    val mark =
        when {
            ExecutionStatus.DONE in statuses -> accent
            ExecutionStatus.PARTIAL in statuses -> StepwiseStatusColors.partial
            else -> MaterialTheme.colorScheme.outlineVariant
        }
    Box(
        Modifier.size(StepwiseSpacing.extraLarge).background(mark, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        when {
            ExecutionStatus.DONE in statuses ->
                Icon(
                    Icons.Filled.Check,
                    null,
                    Modifier.size(StepwiseSpacing.medium),
                    tint = MaterialTheme.colorScheme.onPrimary,
                )
            ExecutionStatus.PARTIAL in statuses ->
                Box(Modifier.size(StepwiseSpacing.small).background(MaterialTheme.colorScheme.surface, CircleShape))
            else ->
                Box(Modifier.size(StepwiseSpacing.large).background(MaterialTheme.colorScheme.surface, CircleShape))
        }
    }
}

@Composable
private fun RecentDays(summary: PracticeSummary?) {
    Row(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
        if (summary == null) {
            repeat(
                java.time.DayOfWeek
                    .values()
                    .size,
            ) {
                val tint = MaterialTheme.colorScheme.outlineVariant
                Box(Modifier.size(StepwiseSpacing.small).background(tint, CircleShape))
            }
        }
        summary?.recent?.forEach { (day, statuses) ->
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
    StepwiseSectionLabel(
        stringResource(R.string.library_sessions),
        Modifier.padding(top = StepwiseSpacing.large, bottom = StepwiseSpacing.small),
    )
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
        StepwiseMetric(stringResource(R.string.library_week), summary.week.toString(), Modifier.weight(1f))
        StepwiseMetric(stringResource(R.string.library_month), summary.month.toString(), Modifier.weight(1f))
    }
    Row(
        Modifier.fillMaxWidth().padding(top = StepwiseSpacing.small),
        horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
    ) {
        StepwiseMetric(stringResource(R.string.library_year), summary.year.toString(), Modifier.weight(1f))
        StepwiseMetric(stringResource(R.string.library_all), summary.total.toString(), Modifier.weight(1f))
    }
}
