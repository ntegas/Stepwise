@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.progress

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseCard
import com.stepwise.core.designsystem.component.StepwiseEmptyState
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwiseTopBar
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Session

@Composable
fun HistoryRoute(
    onBack: () -> Unit,
    viewModel: HistoryViewModel = hiltViewModel(),
) {
    val pagingItems = viewModel.sessions.collectAsLazyPagingItems()
    val title =
        viewModel.sourceTitle?.let { stringResource(R.string.history_title_for_source, it) }
            ?: stringResource(R.string.history_title)
    Scaffold(
        topBar = {
            StepwiseTopBar(
                title = title,
                navigationAction =
                    StepwiseTopBarAction(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.history_back_content_description),
                        onClick = onBack,
                    ),
            )
        },
    ) { padding ->
        HistoryScreen(pagingItems = pagingItems, modifier = Modifier.padding(padding))
    }
}

@Composable
fun HistoryScreen(
    pagingItems: LazyPagingItems<Session>,
    modifier: Modifier = Modifier,
) {
    val refreshState = pagingItems.loadState.refresh
    when {
        refreshState is LoadState.Loading && pagingItems.itemCount == 0 -> {
            StepwiseLoadingState(modifier = modifier, label = stringResource(R.string.history_loading))
        }
        refreshState is LoadState.Error && pagingItems.itemCount == 0 -> {
            StepwiseErrorState(modifier = modifier, message = stringResource(R.string.history_error_generic))
        }
        pagingItems.itemCount == 0 -> {
            StepwiseEmptyState(modifier = modifier, message = stringResource(R.string.history_empty))
        }
        else -> HistoryList(pagingItems = pagingItems, modifier = modifier)
    }
}

@Composable
private fun HistoryList(
    pagingItems: LazyPagingItems<Session>,
    modifier: Modifier = Modifier,
) {
    LazyColumn(modifier = modifier.fillMaxSize().padding(StepwiseSpacing.medium)) {
        items(count = pagingItems.itemCount, key = pagingItems.itemKey { it.id.value }) { index ->
            val session = pagingItems[index]
            if (session != null) SessionHistoryRow(session)
        }
        if (pagingItems.loadState.append is LoadState.Loading) {
            item {
                Box(
                    modifier = Modifier.fillMaxWidth().padding(StepwiseSpacing.medium),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator()
                }
            }
        }
        if (pagingItems.loadState.append is LoadState.Error) {
            item {
                Text(
                    text = stringResource(R.string.history_load_more_error),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun SessionHistoryRow(session: Session) {
    StepwiseCard(modifier = Modifier.fillMaxWidth().padding(bottom = StepwiseSpacing.small)) {
        Column {
            Text(text = session.date.toDisplayString(), style = MaterialTheme.typography.bodyMedium)
            Text(
                text = stringResource(executionStatusLabelRes(session.status)),
                style = MaterialTheme.typography.bodySmall,
            )
            session.notes?.takeIf { it.isNotBlank() }?.let { notes ->
                Text(text = notes, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

// Duplicated from feature/activities' own internal executionStatusLabelRes (DetailSharedComponents.kt)
// rather than shared across the module boundary - the same situation as that module's own
// internal ConfirmActionDialog (DEV-023's own KDoc on this exact gap): no shared "feature-common"
// module exists yet for six string lookups, and :core:designsystem can't hold them (no :core:model
// dependency, ARCHITECTURE.md §5).
internal fun executionStatusLabelRes(status: ExecutionStatus): Int =
    when (status) {
        ExecutionStatus.DONE -> R.string.execution_status_done
        ExecutionStatus.PARTIAL -> R.string.execution_status_partial
        ExecutionStatus.MISSED -> R.string.execution_status_missed
        ExecutionStatus.RESCHEDULED -> R.string.execution_status_rescheduled
        ExecutionStatus.IN_PROGRESS -> R.string.execution_status_in_progress
        ExecutionStatus.CANCELLED -> R.string.execution_status_cancelled
    }
