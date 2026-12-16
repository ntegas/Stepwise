package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.plusDays
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.ExecutionStatus
import com.stepwise.core.model.RecurrencePattern
import com.stepwise.core.model.RecurrenceRule
import com.stepwise.core.model.ResolvedOccurrence
import com.stepwise.core.model.Session
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.SessionIdentity
import com.stepwise.core.model.Task
import com.stepwise.core.model.TodayItem
import com.stepwise.core.model.TodayItemKind
import com.stepwise.core.model.UserId
import kotlinx.datetime.LocalDate

/**
 * Resolves every owner's [RecurrenceRule]-driven occurrences within [range] into [TodayItem]
 * rows - extracted out of [GetTodayAgendaUseCase]'s own private `resolveRecurringItems` once
 * DEV-017 (`/ROADMAP.md`) needed the identical logic over an arbitrary range rather than a
 * single day, per `/ARCHITECTURE.md` §13's "Today and Plan/Calendar call the same
 * occurrence-resolution function" - [GetTodayAgendaUseCase] now calls this with `today..today`
 * (behavior unchanged, verified against its own existing test suite) and
 * [GetPlanRangeUseCase] calls it with the queried range. This is specifically the part of either
 * Use Case's own logic DEV-010/DEV-014 review already found two real bugs in (a duplicate-row
 * collision on a rescheduled-into-an-ordinary-day occurrence; identity/dedup vs. display-date
 * confusion) - sharing it means a future fix to either bug class only has one place to apply.
 *
 * **Filters to [kotlinx.datetime.LocalDate] display dates inside [range], not occurrence
 * identity dates** - [ResolveOccurrencesUseCase.execute] itself includes a materialized
 * occurrence whenever *either* its `occurrenceDate` or its `displayDate` falls in the queried
 * range (its own KDoc explains why: a reschedule must not vanish from either boundary it
 * crosses), so this caller still has to filter down to "appears here," the same way
 * [GetTodayAgendaUseCase] always did.
 */
@Suppress("LongParameterList") // Shared by two callers precisely to avoid duplicating this logic - see KDoc.
internal suspend fun <T> resolveScheduledItems(
    userId: UserId,
    range: ClosedRange<LocalDate>,
    kind: TodayItemKind,
    sourceType: ExecutableKind,
    ownersById: Map<String, T>,
    rulesByOwner: Map<Pair<ExecutableKind, String>, List<RecurrenceRule>>,
    sessionsById: Map<SessionId, Session>,
    resolveOccurrencesUseCase: ResolveOccurrencesUseCase,
    describe: (T) -> Pair<String, Int?>,
): AppResult<List<TodayItem>> {
    val items = mutableListOf<TodayItem>()
    for ((ownerId, owner) in ownersById) {
        val rulesForOwner = rulesByOwner[sourceType to ownerId] ?: continue
        val resolved = resolveOwnedSchedule(userId, rulesForOwner, range, resolveOccurrencesUseCase)
        val occurrences =
            when (resolved) {
                is AppResult.Failure -> return resolved
                is AppResult.Success -> resolved.value
            }
        val isRevisionChain = sourceType == ExecutableKind.TASK && rulesForOwner.isWeeklyRevisionChain()
        val visibleOccurrences = if (isRevisionChain) withoutVirtualDuplicates(occurrences) else occurrences
        val (title, impactScore) = describe(owner)
        for ((rule, occurrence) in visibleOccurrences) {
            // Session and occurrence linkage can become visible in separate Room invalidations.
            val sessionId = occurrence.sessionId ?: occurrence.virtualSessionId()
            val session = sessionId?.let(sessionsById::get)
            val checklist = (owner as? Task)?.forChecklistDay(occurrence.occurrenceDate)
            items +=
                TodayItem(
                    kind = kind,
                    sourceType = sourceType,
                    sourceId = ownerId,
                    title = title,
                    date = occurrence.displayDate,
                    time = rule.time,
                    isCompleted = isScheduledItemCompleted(occurrence.skipped, session),
                    recordedStatus = session?.status,
                    recordedDate = session?.date,
                    goalImpactScore = impactScore,
                    recurrenceRuleId = rule.id,
                    occurrenceDate = occurrence.occurrenceDate,
                    // Exactly one component owns the Session->TaskStatus formula (DEVELOPMENT_PROTOCOL.md
                    // rule A9) - [Task.statusFrom], which also knows about checklist-derived PARTIAL. T is
                    // actually a Task whenever sourceType is TASK (every caller passes a Map<String, Task>
                    // for that call), so this cast is safe.
                    taskStatus = checklist?.statusFrom(session),
                    hasChecklist = !checklist?.steps.isNullOrEmpty(),
                    checklistSteps = checklist?.steps.orEmpty(),
                    checklistUsesWeeklyRule =
                        checklist != null &&
                            !occurrence.skipped &&
                            rule.isEditableChecklistDay(occurrence.occurrenceDate),
                )
        }
    }
    return AppResult.Success(items)
}

/**
 * A running Timer and an occurrence moved to another day still need action. Extracted
 * to a top-level function (rather than inline in
 * [resolveScheduledItems]'s own already-nested loop) so detekt's `NestedBlockDepth` doesn't flag
 * this file's deepest callback for a lambda that has nothing to do with the loop structure itself.
 */
private fun isScheduledItemCompleted(
    skipped: Boolean,
    session: Session?,
): Boolean = skipped || (isOneOffSessionCompleted(session) && session?.status != ExecutionStatus.RESCHEDULED)

private fun ResolvedOccurrence.virtualSessionId(): SessionId? =
    if (isMaterialized) null else SessionIdentity.deterministicId(id)

private suspend fun resolveOwnedSchedule(
    userId: UserId,
    rules: List<RecurrenceRule>,
    range: ClosedRange<LocalDate>,
    resolver: ResolveOccurrencesUseCase,
): AppResult<List<Pair<RecurrenceRule, ResolvedOccurrence>>> {
    val visible = mutableListOf<Pair<RecurrenceRule, ResolvedOccurrence>>()
    for (rule in rules) {
        when (val result = resolver.execute(userId, rule.id, range)) {
            is AppResult.Failure -> return result
            is AppResult.Success ->
                visible += result.value.filter { it.displayDate in range }.map { rule to it }
        }
    }
    return AppResult.Success(visible)
}

private fun List<RecurrenceRule>.isWeeklyRevisionChain(): Boolean =
    size > 1 &&
        all { it.pattern is RecurrencePattern.Weekly } &&
        sortedBy(RecurrenceRule::startsOn).zipWithNext().all { (previous, next) ->
            previous.endsOn?.plusDays(1) == next.startsOn
        }

private fun withoutVirtualDuplicates(
    occurrences: List<Pair<RecurrenceRule, ResolvedOccurrence>>,
): List<Pair<RecurrenceRule, ResolvedOccurrence>> {
    val recordedDates = occurrences.mapNotNull { (_, row) -> row.displayDate.takeIf { row.isMaterialized } }.toSet()
    return occurrences.filter { (_, row) -> row.isMaterialized || row.displayDate !in recordedDates }
}

internal fun List<Task>.withStandaloneDate(
    rulesByOwner: Map<Pair<ExecutableKind, String>, List<RecurrenceRule>>,
    sessionsById: Map<SessionId, Session>,
): List<Task> =
    filter { task ->
        val date = task.date ?: return@filter false
        val rules = rulesByOwner[ExecutableKind.TASK to task.id.value].orEmpty()
        val firstRule = rules.minByOrNull(RecurrenceRule::startsOn)
        firstRule == null ||
            (
                date < firstRule.startsOn &&
                    (firstRule.pattern is RecurrencePattern.Weekly || task.hasStandaloneExecution(date, sessionsById))
            )
    }

private fun Task.hasStandaloneExecution(
    date: LocalDate,
    sessionsById: Map<SessionId, Session>,
): Boolean {
    val sessionId = SessionIdentity.deterministicId(ExecutableKind.TASK, id.value, date)
    val execution = sessionsById[sessionId]
    return execution != null &&
        execution.userId == userId &&
        (execution.status == ExecutionStatus.DONE || execution.status == ExecutionStatus.PARTIAL)
}

/**
 * The one-off (non-recurring) counterpart to [isScheduledItemCompleted] above - shared between
 * [GetTodayAgendaUseCase.buildOneOffTaskItems] and [GetPlanRangeUseCase.buildOneOffTaskItems]
 * rather than duplicated, after DEV-026 review (logic reviewer, HIGH) found the IN_PROGRESS
 * exclusion fixed in the former but missed in the latter - the exact "one Calculation Engine,
 * no duplicated formula" violation `DEVELOPMENT_PROTOCOL.md` warns against. `session != null`
 * alone ("a Session was ever recorded") is not "nothing left to do" once a Session can be
 * IN_PROGRESS - a currently-running Timer must not read as completed.
 */
internal fun isOneOffSessionCompleted(session: Session?): Boolean =
    session != null && session.status != ExecutionStatus.IN_PROGRESS
