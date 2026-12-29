package com.stepwise.feature.widget

import android.content.Context
import android.net.Uri
import androidx.compose.runtime.Composable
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
import androidx.glance.semantics.contentDescription
import androidx.glance.semantics.semantics
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.designsystem.theme.StepwiseSpacing
import com.stepwise.core.model.ActiveTimer
import com.stepwise.core.model.TodayAgenda
import com.stepwise.core.model.TodayItem
import com.stepwise.core.model.UserId
import com.stepwise.core.model.WidgetConfiguration
import com.stepwise.core.model.WidgetDetailLevel
import com.stepwise.core.model.WidgetQuickAction
import com.stepwise.core.model.WidgetScope
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.repository.WidgetConfigurationRepository
import com.stepwise.domain.usecase.CompletionTarget
import com.stepwise.domain.usecase.ExecutableTitles
import com.stepwise.domain.usecase.GetActiveTimerUseCase
import com.stepwise.domain.usecase.GetRoutineDaysUseCase
import com.stepwise.domain.usecase.GetSettingsUseCase
import com.stepwise.domain.usecase.GetTodayAgendaUseCase
import com.stepwise.domain.usecase.RoutineDay
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDate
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

// Plan §3 (`docs/design/TODAY_COPY_WIDGET_PLAN.md`): a routine card shows at most this many of
// its own steps before falling back to the "All steps" button rather than growing the widget
// without bound.
private const val ROUTINE_STEP_PREVIEW_COUNT = 4

/**
 * The Android Home Screen Widget (`ARCHITECTURE.md` §19, DEV-028) - a presentation layer over
 * [GetTodayAgendaUseCase]/[GetActiveTimerUseCase] with no execution logic or state of its own
 * (§19 class KDoc). Every render is produced fresh from these reads at update time (§19.6) -
 * there is no Glance `GlanceStateDefinition` persisted here to read back as authoritative.
 */
class StepwiseGlanceWidget
    @Inject
    // One Use Case/repository per thing a widget render needs to read (DEV-028 precedent).
    @Suppress("LongParameterList")
    constructor(
        private val getTodayAgendaUseCase: GetTodayAgendaUseCase,
        private val getActiveTimerUseCase: GetActiveTimerUseCase,
        private val widgetConfigurationRepository: WidgetConfigurationRepository,
        private val authRepository: AuthRepository,
        private val getSettingsUseCase: GetSettingsUseCase,
        private val getRoutineDaysUseCase: GetRoutineDaysUseCase,
        private val executableTitles: ExecutableTitles,
        private val routineExpansionStore: WidgetRoutineExpansionStore,
        private val clock: Clock,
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
            // DEV-030, ADR-021: Settings.widgetDetailLevel - deferred from DEV-028's own v1 scope
            // (ARCHITECTURE.md §19.11/ADR-020) until Settings itself existed to store it.
            val detailLevel = resolveDetailLevel(userId)
            val today = clock.todayIn(TimeZone.currentSystemDefault())
            val routineDays = loadTodayRoutines(userId, today)
            val routineTargets = routineCoveredTargets(routineDays)
            val routineTitles = loadRoutineTitles(userId, routineDays)
            val routineRows = todayRoutineRows(routineDays, routineTitles)
            val expandedRoutineIds =
                routineRows
                    .map { it.compositionId }
                    .filterTo(mutableSetOf()) { routineExpansionStore.isExpanded(userId, appWidgetId, it, today) }

            provideContent {
                when (agendaResult) {
                    is AppResult.Success ->
                        TodayContent(
                            agendaResult.value,
                            activeTimer,
                            configuration,
                            detailLevel,
                            routineTargets,
                            routineRows,
                            expandedRoutineIds,
                            today,
                        )
                    is AppResult.Failure -> ErrorContent()
                }
            }
        }

        private suspend fun loadTodayRoutines(
            userId: UserId,
            today: LocalDate,
        ): List<RoutineDay> =
            when (val result = getRoutineDaysUseCase.execute(userId, today, TimeZone.currentSystemDefault())) {
                is AppResult.Success -> result.value
                is AppResult.Failure -> emptyList()
            }

        private suspend fun loadRoutineTitles(
            userId: UserId,
            days: List<RoutineDay>,
        ): Map<CompletionTarget, String> {
            val targets = days.flatMap { day -> day.children.map { it.child.target } }.distinct()
            val titles = mutableMapOf<CompletionTarget, String>()
            for (target in targets) {
                executableTitles.title(userId, target.sourceType, target.sourceId)?.let { titles[target] = it }
            }
            return titles
        }

        // DEV-030 review fix (adversarial reviewer, MEDIUM): a privacy control must fail CLOSED,
        // not open - a transient Settings-read failure (Room I/O error, storage pressure during
        // a background widget update) must never fall back to showing unmasked titles. This is
        // distinct from GetSettingsUseCase's own "no row written yet" default of FULL, which is
        // a real "no explicit choice made" product default, not a failure path.
        private suspend fun resolveDetailLevel(userId: UserId): WidgetDetailLevel =
            when (val result = getSettingsUseCase.execute(userId)) {
                is AppResult.Success -> result.value.widgetDetailLevel
                is AppResult.Failure -> WidgetDetailLevel.HIDE_SENSITIVE_VALUES
            }

        private suspend fun resolveConfiguration(appWidgetId: Int): WidgetConfiguration =
            when (val result = widgetConfigurationRepository.getOrDefault(appWidgetId)) {
                is AppResult.Success -> result.value
                is AppResult.Failure -> WidgetConfiguration.default(appWidgetId)
            }
    }

/**
 * `@AndroidEntryPoint` on a `BroadcastReceiver` subtype - the same mechanism
 * `core/notifications`'s own receivers already use (DEV-027).
 */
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
private fun openAppClickableModifier(
    routineId: String? = null,
    routineDate: LocalDate? = null,
    uniqueBy: String? = null,
): GlanceModifier {
    val context = LocalContext.current
    val launchIntent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return GlanceModifier
    // Distinguishes one (routineId, date) pair's PendingIntent from another's (plan §3's own
    // PendingIntent-collision risk) - extras alone do not do this (PendingIntent identity
    // generally ignores them), but this Intent is already explicit (resolved by
    // getLaunchIntentForPackage, not by <intent-filter> matching), so giving it its own `data`
    // Uri is safe and does not change which Activity it resolves to.
    uniqueBy?.let { launchIntent.data = Uri.parse("stepwise://widget/$it") }
    if (routineId != null && routineDate != null) {
        launchIntent.putExtra(WIDGET_EXTRA_ROUTINE_ID, routineId)
        launchIntent.putExtra(WIDGET_EXTRA_ROUTINE_DATE, routineDate.toString())
    }
    return GlanceModifier.clickable(actionStartActivity(launchIntent))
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
    detailLevel: WidgetDetailLevel,
    routineTargets: Set<CompletionTarget>,
    routineRows: List<WidgetRoutineRow>,
    expandedRoutineIds: Set<String>,
    today: LocalDate,
) {
    // v1 only ever renders WidgetScope.Today - see this file's own top-of-file note.
    if (configuration.scope != WidgetScope.Today) return
    // Dedup (plan §3): a routine's own step must never also show here as a standalone item.
    val items = standaloneTodayItems(agenda.items, routineTargets)

    // DEV-028 review (design, HIGH): Small (110x40dp) cannot fit a progress line AND an item
    // row (title + Done/Start) without clipping - this bucket gets its own, deliberately
    // one-line-only render instead of reusing the Medium/Large layout at a smaller item count.
    // Routines are not shown at this size either, for the same space reason.
    if (LocalSize.current.height <= SMALL_SIZE.height) {
        SmallTodayContent(items.firstOrNull(), detailLevel)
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
        if (items.isEmpty() && routineRows.isEmpty()) {
            Text(
                text = LocalContext.current.getString(R.string.widget_empty_today),
                style = TextStyle(color = widgetOnBackground()),
            )
        } else {
            for (item in items.take(itemCount)) {
                Spacer(modifier = GlanceModifier.height(StepwiseSpacing.extraSmall))
                TodayItemRow(item, activeTimer, configuration.enabledQuickActions, detailLevel)
            }
            for (row in routineRows) {
                Spacer(modifier = GlanceModifier.height(StepwiseSpacing.extraSmall))
                RoutineWidgetRow(row, expanded = row.compositionId in expandedRoutineIds, date = today)
            }
        }
    }
}

@Composable
private fun RoutineWidgetRow(
    row: WidgetRoutineRow,
    expanded: Boolean,
    date: LocalDate,
) {
    val expandLabel = LocalContext.current.getString(R.string.widget_routine_expand)
    val collapseLabel = LocalContext.current.getString(R.string.widget_routine_collapse)
    val stepsLabel = LocalContext.current.getString(R.string.widget_routine_steps_format, row.doneCount, row.totalCount)
    val rowClickable = openAppClickableModifier(row.compositionId, date, uniqueBy = "${row.compositionId}:$date:row")
    val toggleParams = routineExpansionParameters(row.compositionId, date)
    val toggleClickable =
        GlanceModifier
            .clickable(actionRunCallback<ToggleRoutineExpansionActionCallback>(toggleParams))
            .semantics { contentDescription = if (expanded) collapseLabel else expandLabel }
    Column(modifier = GlanceModifier.fillMaxWidth()) {
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            Text(
                text = "${row.title}  $stepsLabel",
                modifier = GlanceModifier.defaultWeight().then(rowClickable),
                maxLines = 1,
                style = TextStyle(color = widgetOnBackground()),
            )
            Text(
                text = if (expanded) "▾" else "▸",
                modifier = toggleClickable,
                style = TextStyle(color = widgetOnBackground(), fontWeight = FontWeight.Bold),
            )
        }
        if (expanded) {
            RoutineStepPreview(row, date)
        }
    }
}

@Composable
private fun RoutineStepPreview(
    row: WidgetRoutineRow,
    date: LocalDate,
) {
    val preview = row.stepTitles.take(ROUTINE_STEP_PREVIEW_COUNT)
    for (stepTitle in preview) {
        Text(text = "• $stepTitle", maxLines = 1, style = TextStyle(color = widgetOnBackground()))
    }
    if (row.stepTitles.size > preview.size) {
        val uniqueBy = "${row.compositionId}:$date:allSteps"
        val allStepsClickable = openAppClickableModifier(row.compositionId, date, uniqueBy = uniqueBy)
        Text(
            text = LocalContext.current.getString(R.string.widget_routine_all_steps),
            modifier = allStepsClickable,
            style = TextStyle(color = widgetOnBackground(), fontWeight = FontWeight.Bold),
        )
    }
}

@Composable
private fun SmallTodayContent(
    focus: TodayItem?,
    detailLevel: WidgetDetailLevel,
) {
    val hiddenLabel = LocalContext.current.getString(R.string.widget_item_hidden)
    val emptyLabel = LocalContext.current.getString(R.string.widget_empty_today)
    WidgetScaffold(modifier = openAppClickableModifier()) {
        Text(
            text = focus?.titleWithTime(detailLevel, hiddenLabel) ?: emptyLabel,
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
    detailLevel: WidgetDetailLevel,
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
    val hiddenLabel = LocalContext.current.getString(R.string.widget_item_hidden)
    Row(modifier = GlanceModifier.fillMaxWidth()) {
        Text(
            text = item.titleWithTime(detailLevel, hiddenLabel),
            modifier = GlanceModifier.defaultWeight().then(openAppClickableModifier()),
            maxLines = 1,
            style = TextStyle(color = widgetOnBackground()),
        )
        if (!hasActiveTimerForThis) {
            if (WidgetQuickAction.MARK_DONE in enabledQuickActions && !item.hasChecklist) MarkDoneAction(item)
            if (WidgetQuickAction.START_TIMER in enabledQuickActions) StartTimerAction(item)
        }
    }
}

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
