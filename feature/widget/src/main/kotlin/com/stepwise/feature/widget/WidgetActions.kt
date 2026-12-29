package com.stepwise.feature.widget

import android.content.Context
import androidx.glance.GlanceId
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.updateAll
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.RecurrenceRuleId
import com.stepwise.core.model.TodayItem
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.CompleteOccurrenceCommand
import com.stepwise.domain.usecase.CompleteOccurrenceUseCase
import com.stepwise.domain.usecase.CompletionTarget
import com.stepwise.domain.usecase.StartTimerUseCase
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

private val KEY_SOURCE_TYPE = ActionParameters.Key<String>("sourceType")
private val KEY_SOURCE_ID = ActionParameters.Key<String>("sourceId")
private val KEY_DATE = ActionParameters.Key<String>("date")
private val KEY_RECURRENCE_RULE_ID = ActionParameters.Key<String>("recurrenceRuleId")
private val KEY_COMPOSITION_ID = ActionParameters.Key<String>("compositionId")

/**
 * Extras `:app`'s own `MainActivity` reads off its own launch Intent (plan §3) - the
 * writer/reader split documented on [WidgetActionEntryPoint] applies the same way here:
 * `:feature:widget` never references `:app`'s nav graph, it only agrees on these two plain
 * String keys.
 */
const val WIDGET_EXTRA_ROUTINE_ID = "stepwise.widget.routineId"
const val WIDGET_EXTRA_ROUTINE_DATE = "stepwise.widget.routineDate"

/**
 * The exact fields [MarkDoneActionCallback] needs to rebuild the same [CompletionTarget]
 * [com.stepwise.domain.usecase.toCompletionTarget] (`:domain`) would — [ActionParameters] only
 * carries simple types (String/Int/Boolean/...), not a whole [TodayItem], across Glance's own
 * click-to-callback boundary (DEV-028). [KEY_DATE] carries `occurrenceDate ?: date`, matching
 * that extension function's own identity rule exactly (`/ARCHITECTURE.md` §13: "identity/dedup
 * keys on occurrenceDate, never displayDate") — not duplicated here as a second formula, just the
 * same one value threaded through a narrower channel. [MarkDoneActionCallback.onAction] rebuilds
 * the [CompletionTarget] from these same fields via [CompletionTarget.Companion.from], the same
 * factory [toCompletionTarget] itself calls, so the `recurrenceRuleId != null` branch is decided
 * in exactly one place rather than mirrored by hand on both sides of this boundary.
 */
@Suppress("SpreadOperator") // actionParametersOf's own vararg signature needs one to accept a List.
internal fun TodayItem.toActionParameters(): ActionParameters {
    // ActionParameters.Key<T>'s own infix `to` (androidx.glance.action) builds an
    // ActionParameters.Pair<T>, not kotlin.Pair - an explicit kotlin.Pair element type here
    // would shadow that and break actionParametersOf's own vararg type, so this list's element
    // type is left to infer.
    val pairs =
        mutableListOf(
            KEY_SOURCE_TYPE to sourceType.name,
            KEY_SOURCE_ID to sourceId,
            KEY_DATE to (occurrenceDate ?: date).toString(),
        )
    recurrenceRuleId?.let { pairs.add(KEY_RECURRENCE_RULE_ID to it.value) }
    return actionParametersOf(*pairs.toTypedArray())
}

/**
 * Glance's own action-invocation mechanism constructs an [ActionCallback] via a public no-arg
 * constructor (reflection), so Hilt cannot field/constructor-inject one the way
 * [StepwiseWidgetReceiver] is injected — the standard workaround for exactly this Glance+Hilt
 * gap: resolve dependencies through a Hilt `EntryPoint` using the real `Context` [ActionCallback.onAction]
 * itself receives, rather than Hilt's usual injection paths.
 */
@EntryPoint
@InstallIn(SingletonComponent::class)
internal interface WidgetActionEntryPoint {
    fun completeOccurrenceUseCase(): CompleteOccurrenceUseCase

    fun startTimerUseCase(): StartTimerUseCase

    fun authRepository(): AuthRepository

    fun widgetRoutineExpansionStore(): WidgetRoutineExpansionStore

    fun widget(): StepwiseGlanceWidget
}

internal fun routineExpansionParameters(
    compositionId: String,
    date: LocalDate,
): ActionParameters = actionParametersOf(KEY_COMPOSITION_ID to compositionId, KEY_DATE to date.toString())

/**
 * Toggles one routine card's expand/collapse state for the one widget instance it was tapped on
 * (plan §3) - unlike [MarkDoneActionCallback]/[StartTimerActionCallback], this is purely local UI
 * state with no [com.stepwise.core.common.DomainEvent] of its own for [WidgetRefreshCoordinator]
 * to react to, so it calls [updateAll] itself (the same call [WidgetRefreshCoordinator] already
 * uses) rather than relying on the event-driven refresh path.
 */
class ToggleRoutineExpansionActionCallback : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val entryPoint = EntryPointAccessors.fromApplication(context, WidgetActionEntryPoint::class.java)
        val userId = entryPoint.authRepository().observeUserId().first() ?: return
        val compositionId = parameters[KEY_COMPOSITION_ID]
        val date = parameters[KEY_DATE]?.let { LocalDate.parse(it) }
        if (compositionId == null || date == null) return
        val appWidgetId = GlanceAppWidgetManager(context).getAppWidgetId(glanceId)
        val store = entryPoint.widgetRoutineExpansionStore()
        val expanded = store.isExpanded(userId, appWidgetId, compositionId, date)
        store.setExpanded(userId, appWidgetId, compositionId, date, !expanded)
        entryPoint.widget().updateAll(context)
    }
}

/**
 * The Widget's "Done" Quick Action — calls the exact same [CompleteOccurrenceUseCase] the App's
 * own Today tap-to-complete calls (`ARCHITECTURE.md` §19.3's own AC1), which already publishes
 * `DomainEvent.DataChanged` on success (DEV-028) — [WidgetRefreshCoordinator] picks that up and
 * calls `updateAll()`, so this callback does not also call `update()` itself: one event-driven
 * refresh path for every widget instance, not two different ones for "the tapped instance" vs.
 * "every other instance." `ADR-020`'s own "keep `onAction()` to one Use Case call" bound is
 * respected by construction, not just by convention.
 */
class MarkDoneActionCallback : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val entryPoint = EntryPointAccessors.fromApplication(context, WidgetActionEntryPoint::class.java)
        val userId = entryPoint.authRepository().observeUserId().first() ?: return
        // Combined into one null-check (detekt ReturnCount, DEV-028 CI) rather than three
        // separate `?: return` early returns, one per field - same outcome, one less return.
        val sourceType = parameters[KEY_SOURCE_TYPE]?.let { ExecutableKind.valueOf(it) }
        val sourceId = parameters[KEY_SOURCE_ID]
        val date = parameters[KEY_DATE]?.let { LocalDate.parse(it) }
        if (sourceType == null || sourceId == null || date == null) return
        val recurrenceRuleId = parameters[KEY_RECURRENCE_RULE_ID]?.let { RecurrenceRuleId(it) }
        val target = CompletionTarget.from(sourceType, sourceId, date, recurrenceRuleId)
        entryPoint.completeOccurrenceUseCase().execute(
            CompleteOccurrenceCommand(userId = userId, target = target, status = ExecutionStatus.DONE),
        )
    }
}

/**
 * The Widget's "Start" Quick Action (Timer is Activity-only, `ADR-012`/`ADR-018`) — calls the
 * exact same [StartTimerUseCase] the App's own Activity Detail screen calls, which already
 * publishes `DomainEvent.DataChanged` on success (DEV-028). See [MarkDoneActionCallback]'s own
 * KDoc for why this callback does not also call `update()` itself.
 */
class StartTimerActionCallback : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val entryPoint = EntryPointAccessors.fromApplication(context, WidgetActionEntryPoint::class.java)
        val userId = entryPoint.authRepository().observeUserId().first() ?: return
        val sourceId = parameters[KEY_SOURCE_ID] ?: return
        entryPoint.startTimerUseCase().execute(userId, ActivityId(sourceId), TimeZone.currentSystemDefault())
    }
}
