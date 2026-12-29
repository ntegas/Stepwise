package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.common.IdGenerator
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.CompositionRevision
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.RecurrenceRuleId
import com.stepwise.core.model.RoutineTimeTracking
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.CompositionBatchTransaction
import com.stepwise.domain.repository.CompositionRepository
import com.stepwise.domain.repository.SaveCompositionRevisionCommand
import kotlinx.datetime.TimeZone

data class SaveRoutineCommand(
    val userId: UserId,
    val routineId: String?,
    val title: String,
    val children: List<CompositionPlacement>,
    val timeZone: TimeZone,
    val replaceFutureRevisionOn: kotlinx.datetime.LocalDate? = null,
    // NAVIGATION_FIX_PROMPTS.md Block 2: only takes effect on a brand-new routine - see
    // SaveCompositionRevisionCommand's own KDoc.
    val goalId: GoalId? = null,
    val projectId: ProjectId? = null,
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
    suspend fun execute(command: SaveRoutineCommand): AppResult<SavedRoutine> = save(command).publishChange()

    suspend fun executeWithNewSteps(
        command: SaveRoutineCommand,
        newSteps: Map<ActivityId, String>,
        createActivity: CreateActivityUseCase,
        transaction: CompositionBatchTransaction,
    ): AppResult<SavedRoutine> =
        transaction
            .run {
                resolveSteps(command, newSteps, createActivity).andThen { save(command.copy(children = it)) }
            }.publishChange()

    private suspend fun resolveSteps(
        command: SaveRoutineCommand,
        newSteps: Map<ActivityId, String>,
        createActivity: CreateActivityUseCase,
    ): AppResult<List<CompositionPlacement>> {
        val children = mutableListOf<CompositionPlacement>()
        for (child in command.children) {
            val newTitle = newSteps[ActivityId(child.sourceId)]
            if (newTitle == null) {
                children += child
                continue
            }
            val result = createActivity.execute(CreateActivityCommand(userId = command.userId, title = newTitle))
            when (result) {
                is AppResult.Failure -> return result
                is AppResult.Success -> {
                    val id = result.value.id.value
                    children += child.copy(id = id, sourceId = id)
                }
            }
        }
        return AppResult.Success(children)
    }

    private suspend fun AppResult<SavedRoutine>.publishChange(): AppResult<SavedRoutine> =
        onSuccess { events.publish(DomainEvent.DataChanged(entityKind = "Composition")) }

    private suspend fun save(command: SaveRoutineCommand): AppResult<SavedRoutine> {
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
                children.any { !it.validTimeTracking() } ->
                    AppError.Validation("Invalid routine step time tracking", "plannedMinutes")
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
                replaceFutureRevisionOn = command.replaceFutureRevisionOn,
                goalId = command.goalId,
                projectId = command.projectId,
            )
        return compositions
            .saveNextRevision(revision)
            .map { SavedRoutine(id, it) }
    }

    private fun CompositionPlacement.validTimeTracking(): Boolean =
        when (timeTracking) {
            RoutineTimeTracking.NONE -> plannedMinutes == null
            RoutineTimeTracking.ACTUAL ->
                sourceType == ExecutableKind.ACTIVITY &&
                    ruleId == null &&
                    plannedMinutes == null
            RoutineTimeTracking.PLANNED ->
                sourceType == ExecutableKind.ACTIVITY && (plannedMinutes ?: 0) > 0
        }

    // A routine's local schedule shares the source/day Session identity with standalone execution.
    private fun CompositionPlacement.executionKey(): Triple<ExecutableKind, String, RecurrenceRuleId?> =
        Triple(sourceType, sourceId, ruleId)
}
