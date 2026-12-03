package com.stepwise.feature.widget

import androidx.compose.runtime.Composable
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.clickable
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.TodayItem
import com.stepwise.core.model.WidgetDetailLevel
import kotlinx.datetime.LocalTime

// Split out of StepwiseGlanceWidget.kt (detekt TooManyFunctions, DEV-028 CI) - the file-split
// precedent GoalReadUseCaseModule/GoalWriteUseCaseModule already established for the same rule.

@Composable
internal fun MarkDoneAction(item: TodayItem) {
    Text(
        text = LocalContext.current.getString(R.string.widget_mark_done),
        modifier =
            GlanceModifier
                .clickable(actionRunCallback<MarkDoneActionCallback>(item.toActionParameters()))
                .padding(horizontal = StepwiseSpacing.extraSmall),
        style = TextStyle(color = widgetPrimary(), fontWeight = FontWeight.Bold),
    )
}

@Composable
internal fun StartTimerAction(item: TodayItem) {
    if (item.sourceType != ExecutableKind.ACTIVITY) return
    Text(
        text = LocalContext.current.getString(R.string.widget_start_timer),
        modifier =
            GlanceModifier
                .clickable(actionRunCallback<StartTimerActionCallback>(item.toActionParameters()))
                .padding(horizontal = StepwiseSpacing.extraSmall),
        style = TextStyle(color = widgetPrimary(), fontWeight = FontWeight.Bold),
    )
}

// DEV-030, ADR-021: Settings.widgetDetailLevel (an account-level privacy preference, not
// per-widget-instance config - see WidgetConfiguration.kt's own KDoc for why it isn't a field
// there) gates the one genuinely sensitive thing this widget renders on a home screen anyone
// looking at the phone can see - the item's actual title. The scheduled time is left visible
// either way; only [hiddenLabel] (a plain caller-supplied string, DEVELOPMENT_PROTOCOL.md rule 25
// - this is a non-`@Composable` function, so it cannot call `stringResource`/`LocalContext`
// itself) replaces the title when [detailLevel] is [WidgetDetailLevel.HIDE_SENSITIVE_VALUES].
internal fun TodayItem.titleWithTime(
    detailLevel: WidgetDetailLevel,
    hiddenLabel: String,
): String {
    val displayTitle = if (detailLevel == WidgetDetailLevel.HIDE_SENSITIVE_VALUES) hiddenLabel else title
    return time?.let { "${it.formatted()} — $displayTitle" } ?: displayTitle
}

private fun LocalTime.formatted(): String = "%02d:%02d".format(hour, minute)
