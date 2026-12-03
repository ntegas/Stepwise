package com.stepwise.feature.widget

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.LocalSize
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.defaultWeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.stepwise.core.common.AppResult
import com.stepwise.core.designsystem.theme.WidgetColorTokens
import com.stepwise.core.model.ActiveTimer
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.TodayAgenda
import com.stepwise.core.model.TodayItem
import com.stepwise.core.model.WidgetConfiguration
import com.stepwise.core.model.WidgetQuickAction
import com.stepwise.core.model.WidgetScope
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.repository.WidgetConfigurationRepository
import com.stepwise.domain.usecase.GetActiveTimerUseCase
import com.stepwise.domain.usecase.GetTodayAgendaUseCase
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.datetime.TimeZone
import javax.inject.Inject

private val SMALL_SIZE = DpSize(110.dp, 40.dp)
private val MEDIUM_SIZE = DpSize(250.dp, 110.dp)
private val LARGE_SIZE = DpSize(250.dp, 200.dp)

// v1 renders only WidgetScope.Today regardless of a stored WidgetConfiguration's own scope
// (ADR-020, ARCHITECTURE.md §19.10's own "v1 ships a single implicit default") - FocusOnly/
// ForActivity/ForGoal are real, storable schema (WidgetConfiguration.kt) but have no render
// path yet; a future configuration screen adds one without a schema change.
private const val SMALL_ITEM_COUNT = 1
private const val MEDIUM_ITEM_COUNT = 3

/**
 * The Android Home Screen Widget (`ARCHITECTURE.md` §19, DEV-028) - a presentation layer over
 * [GetTodayAgendaUseCase]/[GetActiveTimerUseCase] with no execution logic or state of its own
 * (§19 class KDoc). Every render is produced fresh from these reads at update time (§19.6) -
 * there is no Glance `GlanceStateDefinition` persisted here to read back as authoritative.
 */
class StepwiseGlanceWidget
    @Inject
    constructor(
        private val getTodayAgendaUseCase: GetTodayAgendaUseCase,
        private val getActiveTimerUseCase: GetActiveTimerUseCase,
        private val widgetConfigurationRepository: WidgetConfigurationRepository,
        private val authRepository: AuthRepository,
    ) : GlanceAppWidget() {
        override val sizeMode: SizeMode = SizeMode.Responsive(setOf(SMALL_SIZE, MEDIUM_SIZE, LARGE_SIZE))

        override suspend fun provideGlance(
            context: Context,
            id: GlanceId,
        ) {
            val userId = authRepository.observeUserId().first()
            if (userId == null) {
                provideContent { SignedOutContent() }
                return
            }

            val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(id)
            val configuration = resolveConfiguration(appWidgetId)
            val agendaResult = getTodayAgendaUseCase.execute(userId, TimeZone.currentSystemDefault()).first()
            val activeTimer = getActiveTimerUseCase.execute(userId).first()

            provideContent {
                when (agendaResult) {
                    is AppResult.Success -> TodayContent(agendaResult.value, activeTimer, configuration)
                    is AppResult.Failure -> ErrorContent()
                }
            }
        }

        private suspend fun resolveConfiguration(appWidgetId: Int): WidgetConfiguration =
            when (val result = widgetConfigurationRepository.getOrDefault(appWidgetId)) {
                is AppResult.Success -> result.value
                is AppResult.Failure -> WidgetConfiguration.default(appWidgetId)
            }
    }

/** `@AndroidEntryPoint` on a `BroadcastReceiver` subtype - the same mechanism `core/notifications`'s own receivers already use (DEV-027). */
@AndroidEntryPoint
class StepwiseWidgetReceiver : GlanceAppWidgetReceiver() {
    @Inject
    lateinit var widget: StepwiseGlanceWidget

    override val glanceAppWidget: GlanceAppWidget
        get() = widget
}

@Composable
private fun SignedOutContent() {
    WidgetScaffold {
        Text(
            text = LocalContext.current.getString(R.string.widget_signed_out),
            style = TextStyle(color = widgetOnBackground()),
        )
    }
}

@Composable
private fun ErrorContent() {
    WidgetScaffold {
        Text(
            text = LocalContext.current.getString(R.string.widget_error),
            style = TextStyle(color = widgetOnBackground()),
        )
    }
}

@Composable
private fun TodayContent(
    agenda: TodayAgenda,
    activeTimer: ActiveTimer?,
    configuration: WidgetConfiguration,
) {
    // v1 only ever renders WidgetScope.Today - see this file's own top-of-file note.
    if (configuration.scope != WidgetScope.Today) return
    val itemCount = itemCountFor(LocalSize.current, configuration.itemCount)
    val items = agenda.items.filterNot { it.isCompleted }.take(itemCount)

    WidgetScaffold {
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            Text(
                text = LocalContext.current.getString(
                    R.string.widget_progress_format,
                    agenda.completedCount,
                    agenda.totalCount,
                ),
                style = TextStyle(color = widgetOnBackground(), fontWeight = FontWeight.Bold),
            )
        }
        if (items.isEmpty()) {
            Text(
                text = LocalContext.current.getString(R.string.widget_empty_today),
                style = TextStyle(color = widgetOnBackground()),
            )
        } else {
            for (item in items) {
                Spacer(modifier = GlanceModifier.width(4.dp))
                TodayItemRow(item, activeTimer, configuration.enabledQuickActions)
            }
        }
    }
}

@Composable
private fun TodayItemRow(
    item: TodayItem,
    activeTimer: ActiveTimer?,
    enabledQuickActions: Set<WidgetQuickAction>,
) {
    val isTimerRunningForThis = activeTimer != null && activeTimer.sourceId == item.sourceId && !activeTimer.isPaused
    Row(modifier = GlanceModifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(
            text = item.title,
            modifier = GlanceModifier.defaultWeight(),
            style = TextStyle(color = widgetOnBackground()),
        )
        if (WidgetQuickAction.MARK_DONE in enabledQuickActions) {
            Text(
                text = LocalContext.current.getString(R.string.widget_mark_done),
                modifier =
                    GlanceModifier
                        .clickable(actionRunCallback<MarkDoneActionCallback>(item.toActionParameters()))
                        .padding(horizontal = 4.dp),
                style = TextStyle(color = widgetPrimary(), fontWeight = FontWeight.Bold),
            )
        }
        if (item.sourceType == ExecutableKind.ACTIVITY &&
            !isTimerRunningForThis &&
            WidgetQuickAction.START_TIMER in enabledQuickActions
        ) {
            Text(
                text = LocalContext.current.getString(R.string.widget_start_timer),
                modifier =
                    GlanceModifier
                        .clickable(actionRunCallback<StartTimerActionCallback>(item.toActionParameters()))
                        .padding(horizontal = 4.dp),
                style = TextStyle(color = widgetPrimary(), fontWeight = FontWeight.Bold),
            )
        }
    }
}

@Composable
private fun WidgetScaffold(content: @Composable () -> Unit) {
    Column(
        modifier =
            GlanceModifier
                .fillMaxSize()
                .background(widgetBackground())
                .padding(8.dp),
        content = content,
    )
}

private fun itemCountFor(
    size: DpSize,
    configuredItemCount: Int,
): Int =
    when {
        size.height <= SMALL_SIZE.height -> SMALL_ITEM_COUNT
        size.height <= MEDIUM_SIZE.height -> MEDIUM_ITEM_COUNT
        else -> configuredItemCount
    }

// WidgetColorTokens.kt (:core:designsystem) is the one source of truth these read from - see
// that file's own KDoc for why a Glance consumer reads raw ARGB Ints, never a Compose ColorScheme
// directly. Color(Int) rebuilds the real androidx.compose.ui.graphics.Color ColorProvider's own
// day/night constructor needs - Glance already depends on that type transitively for its own
// background()/TextStyle APIs, so this adds no new dependency beyond what Glance itself requires.
@Composable
private fun widgetBackground(): ColorProvider =
    ColorProvider(Color(WidgetColorTokens.lightBackground), Color(WidgetColorTokens.darkBackground))

@Composable
private fun widgetOnBackground(): ColorProvider =
    ColorProvider(Color(WidgetColorTokens.lightOnBackground), Color(WidgetColorTokens.darkOnBackground))

@Composable
private fun widgetPrimary(): ColorProvider =
    ColorProvider(Color(WidgetColorTokens.lightPrimary), Color(WidgetColorTokens.darkPrimary))
