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
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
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
        StepwiseSectionLabel(stringResource(R.string.agenda_today))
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
    dateValue: LocalDate,
    onSettingsClick: () -> Unit,
    onSearchClick: (() -> Unit)?,
) {
    val today = dateValue.toJavaLocalDate()
    val locale = LocalConfiguration.current.locales[0]
    val date = today.format(DateTimeFormatter.ofPattern("EEEE, d MMMM", locale))
    val agenda = (state as? TodayUiState.Content)?.agenda
    StepwisePageHeader(
        title = stringResource(R.string.today_title),
        subtitle = date.replaceFirstChar { it.titlecase(locale) },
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
