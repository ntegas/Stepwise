package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.common.IdGenerator
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.CompositionRevision
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.RecurrenceRuleId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.CompositionRepository
import com.stepwise.domain.repository.SaveCompositionRevisionCommand
import kotlinx.datetime.TimeZone

data class SaveProgrammeCommand(
    val userId: UserId,
    val programmeId: String?,
    val title: String,
    val children: List<CompositionPlacement>,
    val timeZone: TimeZone,
)

data class SavedProgramme(
    val id: String,
    val revision: CompositionRevision,
)

/**
 * [SaveRoutineUseCase]'s own sibling for [CompositionKind.PROGRAMME] (FB-W07) — same validation
 * and the same `CompositionRepository.saveNextRevision` write path, since both kinds share one
 * composition model (ADR-023) and neither owns an independent execution/recurrence engine.
 *
 * **v1 limitation, not silently worked around**: like Routine, a Programme revision still
 * rejects two placements that share the same `(sourceType, sourceId, ruleId)` target - ADR-023's
 * own Design note explicitly defers "two genuinely distinct placements of one reusable Activity"
 * (e.g. the same Activity staged in two different weeks) to FB-W08's stable-occurrence-identity
 * work, which hasn't shipped yet. Until then, staging the *same* Activity/Task/Habit at two
 * different date ranges in one Programme is rejected here rather than accepted and silently
 * producing one conflated occurrence identity for both.
 */
class SaveProgrammeUseCase(
    private val compositions: CompositionRepository,
    private val ids: IdGenerator,
    private val events: DomainEventBus,
) {
    suspend fun execute(command: SaveProgrammeCommand): AppResult<SavedProgramme> {
        val title = command.title.trim()
        val children = command.children
        val targets = children.map { it.executionKey() }
        val error =
            when {
                title.isEmpty() -> AppError.Validation("Programme title is required", "title")
                children.isEmpty() -> AppError.Validation("A programme needs at least one action", "children")
                children.distinctBy { it.id }.size != children.size ->
                    AppError.Validation("Programme actions must have unique placement IDs", "children")
                targets.toSet().size != targets.size ->
                    AppError.Validation("Two programme actions share an execution target", "children")
                else -> null
            }
        if (error != null) return AppResult.Failure(error)

        val id = command.programmeId ?: ids.newId()
        val revision =
            SaveCompositionRevisionCommand(
                command.userId,
                id,
                CompositionKind.PROGRAMME,
                title,
                children,
                command.timeZone,
            )
        return compositions
            .saveNextRevision(revision)
            .map { SavedProgramme(id, it) }
            .onSuccess { events.publish(DomainEvent.DataChanged(entityKind = "Composition")) }
    }

    // Shares the identical key shape SaveRoutineUseCase.executionKey() uses - one Session
    // identity per (source, recurrence rule) pair, same as standalone execution.
    private fun CompositionPlacement.executionKey(): Triple<ExecutableKind, String, RecurrenceRuleId?> =
        Triple(sourceType, sourceId, ruleId)
}
