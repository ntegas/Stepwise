package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.MetricId
import com.stepwise.core.model.OccurrenceIdentity
import com.stepwise.core.model.RecurrenceRuleId
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SessionIdentity
import com.stepwise.core.model.TodayItem
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.SessionRepository
import kotlinx.datetime.LocalDate

/**
 * What is being completed (`/ARCHITECTURE.md` §19.3's `CompleteOccurrenceUseCase`) — the one
 * split DEV-009 actually needs, between a target with a recurrence behind it (whose Session
 * identity derives from the occurrence, `/core/model/.../SessionIdentity.kt`) and one without
 * (whose identity derives from the source + date directly). Resolving WHICH dates a
 * [RecurrenceRule][com.stepwise.core.model.RecurrenceRule] implies is DEV-010's job (Recurrence
 * Engine) — by the time this reaches [CompleteOccurrenceUseCase], the caller has already decided
 * which occurrence/date it means.
 */
sealed class CompletionTarget {
    abstract val sourceType: ExecutableKind
    abstract val sourceId: String
    abstract val date: LocalDate

    data class OneOff(
        override val sourceType: ExecutableKind,
        override val sourceId: String,
        override val date: LocalDate,
    ) : CompletionTarget()

    data class Recurring(
        override val sourceType: ExecutableKind,
        override val sourceId: String,
        override val date: LocalDate,
        val recurrenceRuleId: RecurrenceRuleId,
    ) : CompletionTarget()

    companion object {
        /**
         * The one place the "a [recurrenceRuleId] means [Recurring], its absence means [OneOff]"
         * branch is decided — [TodayItem.toCompletionTarget] and the Widget's
         * `MarkDoneActionCallback` (`:feature:widget`, DEV-028) both resolve a [CompletionTarget]
         * from the same four raw fields (one from a [TodayItem] directly, the other from
         * Glance's own [androidx.glance.action.ActionParameters] after Hilt-EntryPoint
         * reconstruction), so this is the single function both route through rather than each
         * hand-duplicating the same `if (ruleId != null) ... else ...` check.
         */
        fun from(
            sourceType: ExecutableKind,
            sourceId: String,
            date: LocalDate,
            recurrenceRuleId: RecurrenceRuleId?,
        ): CompletionTarget =
            if (recurrenceRuleId != null) {
                Recurring(sourceType, sourceId, date, recurrenceRuleId)
            } else {
                OneOff(sourceType, sourceId, date)
            }
    }
}

internal fun CompletionTarget.sessionId(): SessionId =
    when (this) {
        is CompletionTarget.OneOff -> SessionIdentity.deterministicId(sourceType, sourceId, date)
        is CompletionTarget.Recurring -> {
            val occurrenceId = OccurrenceIdentity.deterministicId(recurrenceRuleId, date)
            SessionIdentity.deterministicId(occurrenceId)
        }
    }

/**
 * One metric reading to record against the Session being written. [actualValue] is nullable so
 * [CompleteOccurrenceUseCase] can apply the "Done defaults to planned, Partial requires an
 * explicit actual" rule itself rather than every call site re-implementing it
 * (`/docs/dev-plan-detailed.md`'s DEV-009 checklist: "Done=Planned default; Partial=Actual").
 */
data class MetricEntry(
    val metricId: MetricId,
    val plannedValue: Double?,
    val actualValue: Double?,
)

data class CompleteOccurrenceCommand(
    val userId: UserId,
    val target: CompletionTarget,
    val status: ExecutionStatus,
    val metricValues: List<MetricEntry> = emptyList(),
    val notes: String? = null,
    val rescheduledToDate: LocalDate? = null,
)

/**
 * Builds the [CompletionTarget] [CompleteOccurrenceUseCase] needs from a [TodayItem] row - the
 * one mapping shared between every screen that completes/reschedules an item from a resolved
 * agenda (`:feature:today`'s own Quick Done, DEV-015; `:feature:plan`'s reschedule action,
 * DEV-017), rather than each screen's ViewModel re-deriving it. A recurring item completes its
 * own occurrence ([TodayItem.occurrenceDate], falling back to [TodayItem.date] for the rare case
 * neither is set); a one-off item completes its [TodayItem.date] directly.
 */
fun TodayItem.toCompletionTarget(): CompletionTarget =
    CompletionTarget.from(sourceType, sourceId, occurrenceDate ?: date, recurrenceRuleId)

/**
 * The one stable identity for a [TodayItem] - shared between every screen that tracks an
 * in-flight completion/undo write per row (`:feature:today`'s own Quick Done/undo, DEV-015;
 * `:feature:plan`'s undo action, FIX-10-15 #7) and any `LazyColumn` keying it needs, rather than
 * each screen re-deriving or copying it. Includes [TodayItem.recurrenceRuleId]/
 * [TodayItem.occurrenceDate], not just `kind`+`sourceId`, since one owner can carry more than one
 * [com.stepwise.core.model.RecurrenceRule] (`/DATA_MODEL.md`'s "tasks/activities/habits 1─*
 * schedules"), which would otherwise collide (DEV-015 review, logic reviewer, MEDIUM - latent
 * today, since no shipped UI yet lets a user create a second rule for one owner, but a real
 * landmine once one does).
 */
fun TodayItem.stableKey(): String = "$kind-$sourceId-${recurrenceRuleId?.value ?: ""}-${occurrenceDate ?: date}"

/**
 * A quick one-tap status - as opposed to [ExecutionStatus.RESCHEDULED]/[ExecutionStatus.IN_PROGRESS]/
 * [ExecutionStatus.CANCELLED], which always originate from a dedicated flow (reschedule sheet,
 * Timer, cancel), never a bare tap. Shared between [MarkRoutineChildUseCase] and
 * [CycleAgendaMarkUseCase] rather than each declaring its own copy.
 */
internal val QUICK_COMPLETION_STATUSES = setOf(ExecutionStatus.DONE, ExecutionStatus.MISSED, ExecutionStatus.PARTIAL)

/** The one message both [MarkRoutineChildUseCase] and [CycleAgendaMarkUseCase] refuse a quick tap with. */
internal fun requiresDetailView(): AppResult.Failure =
    AppResult.Failure(AppError.Validation("This execution requires correction in its detail view", "status"))

/**
 * Whether [session] carries anything a blind tap (a quick mark or its reversal) could silently
 * discard - a recorded metric value or free-text notes. Shared, not copied, between
 * [MarkRoutineChildUseCase.markExisting] and [CycleAgendaMarkUseCase].
 */
internal suspend fun SessionRepository.hasRecordedDetails(session: Session): AppResult<Boolean> =
    getMetricValuesForSession(session.id).map { metrics ->
        metrics.any { !it.sync.isDeleted } ||
            !session.notes.isNullOrBlank() ||
            session.startedAt != null ||
            session.pausedAt != null
    }
