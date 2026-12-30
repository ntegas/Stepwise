@file:OptIn(ExperimentalLayoutApi::class)

package com.stepwise.feature.today

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import com.stepwise.core.designsystem.component.StepwisePageHeader
import com.stepwise.core.designsystem.component.StepwiseSectionLabel
import com.stepwise.core.designsystem.component.StepwiseTextButton
import com.stepwise.core.designsystem.component.StepwiseTopBarAction
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.TodayAgenda
import com.stepwise.core.model.TodayItem
import kotlinx.datetime.LocalDate
import kotlinx.datetime.toJavaLocalDate
import java.time.format.DateTimeFormatter

@Composable
internal fun DayProgress(agenda: TodayAgenda) {
    val description = stringResource(R.string.today_progress, agenda.completedCount, agenda.totalCount)
    Column(
        horizontalAlignment = Alignment.End,
        modifier = Modifier.clearAndSetSemantics { contentDescription = description },
    ) {
        Text(
            stringResource(R.string.agenda_count, agenda.completedCount, agenda.totalCount),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            stringResource(R.string.agenda_completed),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
internal fun AgendaLabel(label: Int) {
    StepwiseSectionLabel(
        stringResource(label),
        Modifier.padding(top = StepwiseSpacing.medium, bottom = StepwiseSpacing.small),
    )
}

/**
 * [AgendaLabel]'s own header, plus a trailing "Edit order"/"Done" toggle (ERR-007,
 * `ERROR_REGISTER.md`) - kept as its own composable rather than a parameter on [AgendaLabel]
 * itself, since the Overdue header ([AgendaLabel] call site in `TodayScreen.kt`) never gets this
 * toggle: manual reorder is scoped to today's own standalone items only (this task's own scope,
 * per the owner's instruction), and Overdue already has its own Reschedule/"Сделал" actions
 * (`/PRODUCT_CANON.md` §18) rather than needing a second way to change its order.
 */
@Composable
internal fun AgendaTodayLabel(
    isToday: Boolean,
    canReorder: Boolean,
    isEditingOrder: Boolean,
    onToggleEditOrder: () -> Unit,
    orderMode: TodayOrderMode,
    onOrderModeSelected: (TodayOrderMode) -> Unit,
) {
    Row(
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(top = StepwiseSpacing.medium, bottom = StepwiseSpacing.small),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val label = if (isToday) R.string.agenda_today else R.string.agenda_other_day
        StepwiseSectionLabel(stringResource(label))
        if (canReorder) {
            Row(horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small)) {
                val isManual = orderMode == TodayOrderMode.MANUAL
                val modeLabel =
                    if (isManual) R.string.today_order_switch_to_by_time else R.string.today_order_switch_to_manual
                StepwiseTextButton(
                    text = stringResource(modeLabel),
                    onClick = { onOrderModeSelected(if (isManual) TodayOrderMode.BY_TIME else TodayOrderMode.MANUAL) },
                )
                if (isManual) {
                    val editLabel = if (isEditingOrder) R.string.today_reorder_done else R.string.today_reorder_start
                    StepwiseTextButton(text = stringResource(editLabel), onClick = onToggleEditOrder)
                }
            }
        }
    }
}

@Composable
internal fun InboxLink(
    count: Int,
    onInbox: (() -> Unit)?,
    onWeeklyReview: (() -> Unit)?,
) {
    FlowRow(
        modifier = Modifier.padding(top = StepwiseSpacing.small),
        horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
        verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall),
    ) {
        if (count > 0 && onInbox != null) {
            val label = stringResource(R.string.today_inbox, count)
            Surface(shape = CircleShape, color = MaterialTheme.colorScheme.surfaceContainerLow, onClick = onInbox) {
                Row(
                    modifier =
                        Modifier
                            .heightIn(min = StepwiseSpacing.extraExtraLarge)
                            .padding(horizontal = StepwiseSpacing.medium)
                            .clearAndSetSemantics { contentDescription = label },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(StepwiseSpacing.small),
                ) {
                    Icon(Icons.AutoMirrored.Filled.List, contentDescription = null)
                    Text(stringResource(R.string.agenda_inbox), style = MaterialTheme.typography.labelLarge)
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary) {
                        Text(
                            count.toString(),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = StepwiseSpacing.small),
                        )
                    }
                }
            }
        }
        if (onWeeklyReview != null) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                onClick = onWeeklyReview,
            ) {
                Box(
                    modifier =
                        Modifier
                            .heightIn(min = StepwiseSpacing.extraExtraLarge)
                            .padding(horizontal = StepwiseSpacing.medium),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.today_weekly_review), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
internal fun FocusCard(
    focus: TodayItem,
    goalId: String?,
    onOpenGoal: ((String) -> Unit)?,
) {
    val link = if (goalId != null && onOpenGoal != null) Modifier.clickable { onOpenGoal(goalId) } else Modifier
    val description = stringResource(R.string.today_focus, focus.title)
    Surface(
        modifier = Modifier.fillMaxWidth().then(link),
        color = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
        shape = MaterialTheme.shapes.large,
    ) {
        Column(
            modifier = Modifier.padding(StepwiseSpacing.medium),
            verticalArrangement = Arrangement.spacedBy(StepwiseSpacing.extraSmall),
        ) {
            Text(
                stringResource(R.string.agenda_focus).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.clearAndSetSemantics { },
            )
            Text(
                focus.title,
                modifier = Modifier.clearAndSetSemantics { contentDescription = description },
                style = MaterialTheme.typography.titleLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (goalId != null && onOpenGoal != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.today_linked_goal),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
                }
            }
        }
    }
}

@Composable
internal fun TodayHeader(
    state: TodayUiState,
    onSettingsClick: () -> Unit,
    onSearchClick: (() -> Unit)?,
) {
    val agenda = (state as? TodayUiState.Content)?.agenda
    StepwisePageHeader(
        title = stringResource(R.string.today_title),
        leading =
            StepwiseTopBarAction(
                Icons.Filled.Settings,
                stringResource(R.string.today_settings_content_description),
                onSettingsClick,
            ),
        actions =
            onSearchClick
                ?.let {
                    listOf(
                        StepwiseTopBarAction(
                            Icons.Filled.Search,
                            stringResource(R.string.today_search_content_description),
                            it,
                        ),
                    )
                }.orEmpty(),
        aside = { if (agenda != null && agenda.totalCount > 0) DayProgress(agenda) },
    )
}

/**
 * Plan §2's own "Сегодня" date navigation - arrows for ±1 day plus a tap on the date itself to
 * jump to any date, mirroring `:feature:plan`'s already-shipped `PlanPeriodHeader`/
 * `CalendarHeading` exactly (same icons, same filled-icon-button styling, same conditional
 * "jump to today" affordance) rather than inventing a second navigation pattern for the same
 * concept. [today] is the real device date (not [viewedDate]) purely to decide whether the "jump
 * to today" button is shown - it has no bearing on which day's agenda is fetched.
 */
@Composable
internal fun TodayDateNav(
    viewedDate: LocalDate,
    today: LocalDate,
    onPreviousDay: () -> Unit,
    onNextDay: () -> Unit,
    onDateClick: () -> Unit,
    onJumpToToday: () -> Unit,
) {
    val locale = LocalConfiguration.current.locales[0]
    val date = viewedDate.toJavaLocalDate()
    val label =
        date
            .format(DateTimeFormatter.ofPattern("EEE, d MMM", locale))
            .replaceFirstChar { it.titlecase(locale) }
    val fullLabel = date.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", locale))
    val colors =
        IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.primary,
        )
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = StepwiseSpacing.medium),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onPreviousDay, colors = colors) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                contentDescription = stringResource(R.string.today_previous_day),
            )
        }
        Box(
            modifier =
                Modifier
                    .weight(1f)
                    .heightIn(min = StepwiseSpacing.extraExtraLarge)
                    .clickable(onClick = onDateClick),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                modifier = Modifier.clearAndSetSemantics { contentDescription = fullLabel },
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (viewedDate != today) {
            IconButton(onClick = onJumpToToday, colors = colors) {
                Icon(Icons.Filled.DateRange, contentDescription = stringResource(R.string.today_jump_to_today))
            }
        }
        IconButton(onClick = onNextDay, colors = colors) {
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = stringResource(R.string.today_next_day),
            )
        }
    }
}

/** The fixed header: title/settings/search/progress plus Block 1.1's date-navigation row. */
@Composable
internal fun TodayTopBar(
    state: TodayUiState,
    viewedDate: LocalDate,
    today: LocalDate,
    onSettingsClick: () -> Unit,
    onSearchClick: (() -> Unit)?,
    viewModel: TodayViewModel,
    onDateClick: () -> Unit,
) {
    Column {
        TodayHeader(state, onSettingsClick, onSearchClick)
        TodayDateNav(
            viewedDate = viewedDate,
            today = today,
            onPreviousDay = viewModel::onPreviousDay,
            onNextDay = viewModel::onNextDay,
            onDateClick = onDateClick,
            onJumpToToday = viewModel::onJumpToToday,
        )
    }
}

/** The reschedule and jump-to-date dialogs, both one-off overlays `TodayRoute` can host. */
@Composable
internal fun TodayDialogs(
    viewModel: TodayViewModel,
    rescheduleItem: TodayItem?,
    viewedDate: LocalDate,
    today: LocalDate,
    showJumpToDate: Boolean,
    onDismissJumpToDate: () -> Unit,
) {
    rescheduleItem?.let {
        OverdueDateDialog(it, today, viewModel::onRescheduleDismissed, viewModel::onRescheduleDateSelected)
    }
    if (showJumpToDate) {
        TodayJumpToDateDialog(
            viewedDate = viewedDate,
            onDismiss = onDismissJumpToDate,
            onDateSelected = { date ->
                onDismissJumpToDate()
                viewModel.onDateSelected(date)
            },
        )
    }
}

/** Surfaces [TodayViewModel.events] (completion/reschedule failures) as a one-off Snackbar. */
@Composable
internal fun TodayEventSnackbar(
    viewModel: TodayViewModel,
    snackbarHostState: SnackbarHostState,
) {
    val completionFailedMessage = stringResource(R.string.today_completion_failed)
    val rescheduleFailedMessage = stringResource(R.string.today_reschedule_failed)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is TodayEvent.CompletionFailed -> snackbarHostState.showSnackbar(completionFailedMessage)
                is TodayEvent.RescheduleFailed -> snackbarHostState.showSnackbar(rescheduleFailedMessage)
            }
        }
    }
}
