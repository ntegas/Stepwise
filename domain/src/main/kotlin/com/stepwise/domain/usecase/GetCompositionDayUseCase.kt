package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.CompositionRepository
import kotlinx.datetime.LocalDate

data class CompositionDay(
    val compositionId: String,
    val kind: CompositionKind,
    val title: String,
    val date: LocalDate,
    val scheduledChildren: List<ScheduledChild>,
)

data class ScheduledChild(
    val placement: CompositionPlacement,
    val target: CompletionTarget,
    val skipped: Boolean,
    val linkedSessionId: SessionId?,
)

class GetCompositionDayUseCase(
    private val compositionRepository: CompositionRepository,
    private val resolveOccurrences: ResolveOccurrencesUseCase,
) {
    suspend fun execute(
        userId: UserId,
        compositionId: String,
        date: LocalDate,
    ): AppResult<CompositionDay?> =
        compositionRepository.getAll(userId).andThen { compositions ->
            val composition = compositions.firstOrNull { it.id == compositionId }
            val revision = composition?.revisions?.filter { it.effectiveOn <= date }?.maxByOrNull { it.effectiveOn }
            if (composition == null || revision == null) {
                AppResult.Success(null)
            } else {
                resolveChildren(userId, revision.placements, date).map { children ->
                    CompositionDay(composition.id, composition.kind, revision.title, date, children)
                }
            }
        }

    private suspend fun resolveChildren(
        userId: UserId,
        placements: List<CompositionPlacement>,
        date: LocalDate,
    ): AppResult<List<ScheduledChild>> {
        val children = mutableListOf<ScheduledChild>()
        for (placement in placements) {
            when (val result = resolvePlacement(userId, placement, date)) {
                is AppResult.Failure -> return result
                is AppResult.Success -> children += result.value
            }
        }
        val uniqueTargets = children.map { it.target }.toSet()
        return if (uniqueTargets.size == children.size) {
            AppResult.Success(children)
        } else {
            AppResult.Failure(AppError.Validation("Two placements share one execution target", "placements"))
        }
    }

    private suspend fun resolvePlacement(
        userId: UserId,
        placement: CompositionPlacement,
        date: LocalDate,
    ): AppResult<List<ScheduledChild>> {
        if (placement.ruleId == null) {
            val child = placement.takeIf { it.startsOn == date }?.let { it.child(date, skipped = false) }
            return AppResult.Success(listOfNotNull(child))
        }
        return resolveOccurrences.executeSnapshot(userId, placement, date..date).map { occurrences ->
            occurrences
                .filter { it.displayDate == date }
                .map { placement.child(it.occurrenceDate, it.skipped, it.sessionId) }
        }
    }
}

private fun CompositionPlacement.child(
    originalDate: LocalDate,
    skipped: Boolean,
    linkedSessionId: SessionId? = null,
): ScheduledChild =
    ScheduledChild(this, CompletionTarget.from(sourceType, sourceId, originalDate, ruleId), skipped, linkedSessionId)
