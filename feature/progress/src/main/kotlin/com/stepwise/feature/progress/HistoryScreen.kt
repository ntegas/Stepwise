@file:OptIn(ExperimentalMaterial3Api::class)

package com.stepwise.feature.progress
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.paging.LoadState
import androidx.paging.compose.LazyPagingItems
import androidx.paging.compose.collectAsLazyPagingItems
import androidx.paging.compose.itemKey
import com.stepwise.core.calculation.sessionsExcludedFromCount
import com.stepwise.core.common.startOfMonth
import com.stepwise.core.common.toDisplayString
import com.stepwise.core.designsystem.component.StepwiseEmptyState
import com.stepwise.core.designsystem.component.StepwiseErrorState
import com.stepwise.core.designsystem.component.StepwiseLoadingState
import com.stepwise.core.designsystem.component.StepwisePageHeader
import com.stepwise.core.designsystem.component.StepwisePanelRow
import com.stepwise.core.designsystem.component.StepwiseSectionLabel
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.designsystem.theme.StepwiseStatusColors
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.Session
import kotlinx.datetime.toJavaLocalDate
import java.time.format.DateTimeFormatter

@Composable
fun HistoryRoute(
    onBack: () -> Unit,
    viewModel: HistoryViewModel = hiltViewModel(),
    onEdit: ((Session) -> Unit)? = null,
) {
    val pagingItems = viewModel.sessions.collectAsLazyPagingItems()
    val title =
        viewModel.sourceTitle?.let { stringResource(R.string.history_title_for_source, it) }
            ?: stringResource(R.string.history_title)
    Scaffold(
        topBar = {
            StepwisePageHeader(
                title = title,
                leading =
                    StepwiseTopBarAction(
                        icon = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.history_back_content_description),
                        onClick = onBack,
                    ),
            )
        },
    ) { padding ->
        HistoryScreen(pagingItems = pagingItems, onEdit = onEdit, modifier = Modifier.padding(padding))
    }
}

@Composable
fun HistoryScreen(
    pagingItems: LazyPagingItems<Session>,
    modifier: Modifier = Modifier,
    onEdit: ((Session) -> Unit)? = null,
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
        else -> HistoryList(pagingItems = pagingItems, modifier = modifier, onEdit = onEdit)
    }
}

@Composable
private fun HistoryList(
    pagingItems: LazyPagingItems<Session>,
    modifier: Modifier = Modifier,
    onEdit: ((Session) -> Unit)? = null,
) {
    val locale = LocalConfiguration.current.locales[0]
    val monthLabel = remember(locale) { DateTimeFormatter.ofPattern("LLLL yyyy", locale) }
    LazyColumn(modifier = modifier.fillMaxSize().padding(horizontal = StepwiseSpacing.medium)) {
        items(count = pagingItems.itemCount, key = pagingItems.itemKey { it.id.value }) { index ->
            val session = pagingItems[index]
            if (session != null) {
                val month = session.date.startOfMonth()
                val first = index == 0 || pagingItems.peek(index - 1)?.date?.startOfMonth() != month
                val last =
                    index + 1 == pagingItems.itemCount || pagingItems.peek(index + 1)?.date?.startOfMonth() != month
                if (first) {
                    StepwiseSectionLabel(
                        monthLabel.format(month.toJavaLocalDate()),
                        Modifier.padding(top = StepwiseSpacing.medium, bottom = StepwiseSpacing.small),
                    )
                }
                StepwisePanelRow(first, last) { SessionHistoryRow(session, onEdit) }
            }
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
private fun SessionHistoryRow(
    session: Session,
    onEdit: ((Session) -> Unit)?,
) {
    val editable = session.sourceType != ExecutableKind.TASK && session.status !in sessionsExcludedFromCount
    val edit = if (editable && onEdit != null) Modifier.clickable { onEdit(session) } else Modifier
    Row(
        Modifier.fillMaxWidth().then(edit).padding(StepwiseSpacing.medium),
        horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HistoryMark(session.status)
        Column(modifier = Modifier.weight(1f)) {
            Text(session.date.toDisplayString(), style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(executionStatusLabelRes(session.status)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            session.notes?.takeIf { it.isNotBlank() }?.let { notes ->
                Text(text = notes, style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (editable && onEdit != null) {
            Text(
                stringResource(R.string.history_edit_session),
                modifier = Modifier.weight(1f, fill = false),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun HistoryMark(status: ExecutionStatus) {
    val tint =
        when (status) {
            ExecutionStatus.DONE -> StepwiseStatusColors.success
            ExecutionStatus.PARTIAL -> StepwiseStatusColors.partial
            ExecutionStatus.MISSED -> StepwiseStatusColors.danger
            else -> MaterialTheme.colorScheme.outlineVariant
        }
    Surface(
        modifier = Modifier.size(StepwiseSpacing.extraLarge),
        shape = CircleShape,
        color = tint,
    ) {
        Box(contentAlignment = Alignment.Center) {
            when (status) {
                ExecutionStatus.DONE -> Icon(Icons.Filled.Check, null, Modifier.size(StepwiseSpacing.medium))
                ExecutionStatus.MISSED -> Icon(Icons.Filled.Close, null, Modifier.size(StepwiseSpacing.medium))
                ExecutionStatus.PARTIAL ->
                    Surface(
                        modifier = Modifier.size(StepwiseSpacing.medium, StepwiseSpacing.extraSmall),
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.onTertiary,
                    ) {}
                else -> Unit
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
