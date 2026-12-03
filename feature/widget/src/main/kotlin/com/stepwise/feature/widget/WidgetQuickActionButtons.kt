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

internal fun TodayItem.titleWithTime(): String = time?.let { "${it.formatted()} — $title" } ?: title

private fun LocalTime.formatted(): String = "%02d:%02d".format(hour, minute)
