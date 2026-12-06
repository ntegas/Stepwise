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

data class SaveRoutineCommand(
    val userId: UserId,
    val routineId: String?,
    val title: String,
    val children: List<CompositionPlacement>,
    val timeZone: TimeZone,
)

data class SavedRoutine(
    val id: String,
    val revision: CompositionRevision,
)

class SaveRoutineUseCase(
    private val compositions: CompositionRepository,
    private val ids: IdGenerator,
    private val events: DomainEventBus,
) {
    suspend fun execute(command: SaveRoutineCommand): AppResult<SavedRoutine> {
        val title = command.title.trim()
        val children = command.children
        val targets = children.map { it.executionKey() }
        val error =
            when {
                title.isEmpty() -> AppError.Validation("Routine title is required", "title")
                children.isEmpty() -> AppError.Validation("A routine needs at least one action", "children")
                children.distinctBy { it.id }.size != children.size ->
                    AppError.Validation("Routine actions must have unique placement IDs", "children")
                targets.toSet().size != targets.size ->
                    AppError.Validation("Two routine actions share an execution target", "children")
                else -> null
            }
        if (error != null) return AppResult.Failure(error)

        val id = command.routineId ?: ids.newId()
        val revision =
            SaveCompositionRevisionCommand(
                command.userId,
                id,
                CompositionKind.ROUTINE,
                title,
                children,
                command.timeZone,
            )
        return compositions
            .saveNextRevision(revision)
            .map { SavedRoutine(id, it) }
            .onSuccess { events.publish(DomainEvent.DataChanged(entityKind = "Composition")) }
    }

    // A routine's local schedule shares the source/day Session identity with standalone execution.
    private fun CompositionPlacement.executionKey(): Triple<ExecutableKind, String, RecurrenceRuleId?> =
        Triple(sourceType, sourceId, ruleId)
}
