package com.stepwise.feature.widget

import android.content.Context
import android.content.res.Configuration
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
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Column
import androidx.glance.layout.ColumnScope
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import com.stepwise.core.common.AppResult
import com.stepwise.core.designsystem.theme.StepwiseSpacing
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
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import javax.inject.Inject

private val SMALL_SIZE = DpSize(110.dp, 40.dp)
private val MEDIUM_SIZE = DpSize(250.dp, 110.dp)
private val LARGE_SIZE = DpSize(250.dp, 200.dp)

// v1 renders only WidgetScope.Today regardless of a stored WidgetConfiguration's own scope
// (ADR-020, ARCHITECTURE.md §19.10's own "v1 ships a single implicit default") - FocusOnly/
// ForActivity/ForGoal are real, storable schema (WidgetConfiguration.kt) but have no render
// path yet; a future configuration screen adds one without a schema change.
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

// DEV-028 review (user-flow, CRITICAL): every state this widget can render used to have zero
// way to act on it beyond the two per-item Quick Actions - a signed-out placement, an error, and
// even a populated Small-size view were all dead ends with no tap-to-open-app affordance, the
// exact "no path forward" defect class this project already treated as severe once (DEV-015,
// closed by DEV-025's Quick Add). Every composable below that isn't itself a Quick Action now
// opens the app on tap. Falls back to no action (not a crash) if the OS ever has no launch
// Intent for this package, which should not happen in practice since the app is the one running
// this code, but failing closed rather than throwing is cheap insurance.
@Composable
private fun openAppClickableModifier(): GlanceModifier {
    val context = LocalContext.current
    val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName)
    return if (launchIntent != null) GlanceModifier.clickable(actionStartActivity(launchIntent)) else GlanceModifier
}

@Composable
private fun SignedOutContent() {
    WidgetScaffold(modifier = openAppClickableModifier()) {
        Text(
            text = LocalContext.current.getString(R.string.widget_signed_out),
            style = TextStyle(color = widgetOnBackground()),
        )
    }
}

@Composable
private fun ErrorContent() {
    // Bold, unlike every other state's plain text (DEV-028 review, design, LOW) - a small,
    // cheap visual distinction from widget_empty_today's near-identical-looking plain line,
    // so a genuine load failure doesn't read as just another day with nothing scheduled.
    WidgetScaffold(modifier = openAppClickableModifier()) {
        Text(
            text = LocalContext.current.getString(R.string.widget_error),
            style = TextStyle(color = widgetOnBackground(), fontWeight = FontWeight.Bold),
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
    val items = agenda.items.filterNot { it.isCompleted }

    // DEV-028 review (design, HIGH): Small (110x40dp) cannot fit a progress line AND an item
    // row (title + Done/Start) without clipping - this bucket gets its own, deliberately
    // one-line-only render instead of reusing the Medium/Large layout at a smaller item count.
    if (LocalSize.current.height <= SMALL_SIZE.height) {
        SmallTodayContent(items.firstOrNull())
        return
    }

    val itemCount = if (LocalSize.current.height <= MEDIUM_SIZE.height) MEDIUM_ITEM_COUNT else configuration.itemCount
    WidgetScaffold {
        Text(
            text =
                LocalContext.current.getString(
                    R.string.widget_progress_format,
                    agenda.completedCount,
                    agenda.totalCount,
                ),
            style = TextStyle(color = widgetOnBackground(), fontWeight = FontWeight.Bold),
        )
        if (items.isEmpty()) {
            Text(
                text = LocalContext.current.getString(R.string.widget_empty_today),
                style = TextStyle(color = widgetOnBackground()),
            )
        } else {
            for (item in items.take(itemCount)) {
                Spacer(modifier = GlanceModifier.height(StepwiseSpacing.extraSmall))
                TodayItemRow(item, activeTimer, configuration.enabledQuickActions)
            }
        }
    }
}

@Composable
private fun SmallTodayContent(focus: TodayItem?) {
    WidgetScaffold(modifier = openAppClickableModifier()) {
        Text(
            text = focus?.titleWithTime() ?: LocalContext.current.getString(R.string.widget_empty_today),
            maxLines = 1,
            style = TextStyle(color = widgetOnBackground(), fontWeight = FontWeight.Bold),
        )
    }
}

@Composable
private fun TodayItemRow(
    item: TodayItem,
    activeTimer: ActiveTimer?,
    enabledQuickActions: Set<WidgetQuickAction>,
) {
    // DEV-028 review (logic, HIGH), two findings closed by one guard: gates on ANY active
    // Timer for this item, paused or running, not just "running" - a PAUSED Timer's Session is
    // still ExecutionStatus.IN_PROGRESS, so StartTimerUseCase's own idempotency treats it as
    // already-started and silently no-ops; the old `!isPaused`-only check let "Start" render
    // (and do nothing when tapped) for exactly that case. Also hides "Done": completing a
    // source with a live Timer discards its real elapsed time (CompleteOccurrenceUseCase never
    // carries startedAt/pausedAt forward into the Session it writes) - a pre-existing,
    // cross-cutting gap that also reaches the App's own Today screen, not something this one
    // surface can fix alone (disclosed in PROJECT_STATE.md VERIFICATION DEBT, not patched here)
    // - but the Widget must not be a second, undisclosed way to trigger it.
    val hasActiveTimerForThis = activeTimer != null && activeTimer.sourceId == item.sourceId
    Row(modifier = GlanceModifier.fillMaxWidth()) {
        Text(
            text = item.titleWithTime(),
            modifier = GlanceModifier.defaultWeight().then(openAppClickableModifier()),
            maxLines = 1,
            style = TextStyle(color = widgetOnBackground()),
        )
        if (!hasActiveTimerForThis) {
            if (WidgetQuickAction.MARK_DONE in enabledQuickActions) MarkDoneAction(item)
            if (WidgetQuickAction.START_TIMER in enabledQuickActions) StartTimerAction(item)
        }
    }
}

@Composable
private fun MarkDoneAction(item: TodayItem) {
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
private fun StartTimerAction(item: TodayItem) {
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

private fun TodayItem.titleWithTime(): String = time?.let { "${it.formatted()} — $title" } ?: title

private fun LocalTime.formatted(): String = "%02d:%02d".format(hour, minute)

@Composable
private fun WidgetScaffold(
    modifier: GlanceModifier = GlanceModifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier =
            GlanceModifier
                .fillMaxSize()
                .background(widgetBackground())
                .padding(StepwiseSpacing.small)
                .then(modifier),
        content = content,
    )
}

// WidgetColorTokens.kt (:core:designsystem) is the one source of truth these read from - see
// that file's own KDoc for why a Glance consumer reads raw ARGB Ints, never a Compose ColorScheme
// directly. Glance 1.2.0's androidx.glance.unit.ColorProvider factory only takes a single Color
// (no day/night overload exists at this version, confirmed live against developer.android.com) -
// so day/night switching is done by hand via Configuration.UI_MODE_NIGHT_MASK, the same signal
// Compose's own isSystemInDarkTheme() reads from, rather than a Glance-provided shortcut.
@Composable
private fun dayNightColor(
    day: Color,
    night: Color,
): ColorProvider {
    val nightModeFlags = LocalContext.current.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    val isDark = nightModeFlags == Configuration.UI_MODE_NIGHT_YES
    return ColorProvider(if (isDark) night else day)
}

@Composable
private fun widgetBackground(): ColorProvider =
    dayNightColor(Color(WidgetColorTokens.lightBackground), Color(WidgetColorTokens.darkBackground))

@Composable
private fun widgetOnBackground(): ColorProvider =
    dayNightColor(Color(WidgetColorTokens.lightOnBackground), Color(WidgetColorTokens.darkOnBackground))

@Composable
private fun widgetPrimary(): ColorProvider =
    dayNightColor(Color(WidgetColorTokens.lightPrimary), Color(WidgetColorTokens.darkPrimary))
