package com.stepwise.feature.goals

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.core.designsystem.component.StepwiseEmptyState
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseListRow
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwisePageHeader
import com.stepwise.core.designsystem.component.StepwisePanelRow
import com.stepwise.core.designsystem.component.StepwiseSectionLabel
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseDesign
import com.stepwise.core.designsystem.theme.StepwiseSpacing

@Composable
fun ArchiveRoute(
    onBack: () -> Unit,
    onOpen: (ArchiveKind, String) -> Unit,
    focusKind: ArchiveKind? = null,
    viewModel: ArchiveViewModel = hiltViewModel(),
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    Scaffold(
        topBar = {
            StepwisePageHeader(
                title = stringResource(R.string.archive_title),
                leading =
                    StepwiseTopBarAction(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        stringResource(R.string.goals_area_back),
                        onBack,
                    ),
            )
        },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when (val current = state) {
            ArchiveState.Loading -> StepwiseLoadingState(modifier)
            ArchiveState.Error -> StepwiseErrorState(stringResource(R.string.archive_error), modifier)
            is ArchiveState.Content -> {
                if (current.rows.isEmpty()) {
                    StepwiseEmptyState(stringResource(R.string.archive_empty), modifier)
                } else {
                    ArchiveList(current.rows, onOpen, focusKind, modifier)
                }
            }
        }
    }
}

@Composable
private fun ArchiveList(
    rows: List<ArchiveEntry>,
    onOpen: (ArchiveKind, String) -> Unit,
    focusKind: ArchiveKind?,
    modifier: Modifier,
) {
    LazyColumn(
        modifier = modifier.padding(horizontal = StepwiseDesign.current.gutter),
        contentPadding = PaddingValues(bottom = StepwiseSpacing.large),
    ) {
        // When this screen was opened scoped to one kind (e.g. from the Activities library's
        // "Open archive" button) and that kind has nothing archived, say so explicitly - without
        // this, a non-empty overall archive dominated by other kinds would otherwise render with
        // no sign of the kind the user actually came here for, reading as broken rather than empty.
        if (focusKind != null && rows.none { it.kind == focusKind }) {
            item {
                StepwiseSectionLabel(
                    stringResource(focusKind.label()),
                    Modifier.padding(vertical = StepwiseSpacing.small),
                )
            }
            item {
                StepwisePanelRow(first = true, last = true) {
                    StepwiseListRow(label = stringResource(R.string.archive_kind_empty), onClick = null, isLast = true)
                }
            }
        }
        rows.groupBy(ArchiveEntry::kind).forEach { (kind, entries) ->
            item {
                StepwiseSectionLabel(
                    stringResource(R.string.goals_group_count, stringResource(kind.label()), entries.size),
                    Modifier.padding(vertical = StepwiseSpacing.small),
                )
            }
            itemsIndexed(entries, key = { _, row -> "${row.kind}:${row.id}" }) { index, row ->
                StepwisePanelRow(first = index == 0, last = index == entries.lastIndex) {
                    StepwiseListRow(
                        label = row.title,
                        onClick = { onOpen(kind, row.id) },
                        isLast = true,
                    )
                }
            }
        }
    }
}

private fun ArchiveKind.label(): Int =
    when (this) {
        ArchiveKind.GOAL -> R.string.goals_title
        ArchiveKind.TASK -> R.string.archive_tasks
        ArchiveKind.ACTIVITY -> R.string.goals_manage_activities
        ArchiveKind.HABIT -> R.string.goals_manage_habits
        ArchiveKind.PROJECT -> R.string.archive_projects
        ArchiveKind.AREA -> R.string.goals_life_areas
        ArchiveKind.ROUTINE -> R.string.archive_routines
    }
