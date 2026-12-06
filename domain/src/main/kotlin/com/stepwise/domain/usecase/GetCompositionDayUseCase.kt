package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.SessionId
import com.stepwise.core.model.UserId
import com.stepwise.core.model.occurrenceDatesIn
import com.stepwise.domain.repository.CompositionRepository
import kotlinx.datetime.LocalDate

data class CompositionDay(
    val compositionId: String,
    val kind: CompositionKind,
    val title: String,
    val date: LocalDate,
    val scheduledChildren: List<ScheduledChild>,
    val onDemandChildren: List<OnDemandChild>,
)

data class ScheduledChild(
    val placement: CompositionPlacement,
    val target: CompletionTarget,
    val skipped: Boolean,
    val linkedSessionId: SessionId?,
)

data class OnDemandChild(
    val placement: CompositionPlacement,
    val target: CompletionTarget.OneOff,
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
        compositionRepository.getRevisionAtDate(userId, compositionId, date).andThen { composition ->
            if (composition == null) {
                AppResult.Success(null)
            } else {
                val revision = composition.revision
                resolveChildren(userId, revision.placements, date).map { children ->
                    CompositionDay(
                        composition.compositionId,
                        composition.kind,
                        revision.title,
                        date,
                        children,
                        onDemandChildren(revision.placements, date),
                    )
                }
            }
        }

    private fun onDemandChildren(
        placements: List<CompositionPlacement>,
        date: LocalDate,
    ): List<OnDemandChild> =
        placements
            .filter { it.ruleId == null && it.startsOn == null }
            .map { OnDemandChild(it, CompletionTarget.OneOff(it.sourceType, it.sourceId, date)) }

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
            return resolveLocalPlacement(placement, date)
        }
        return resolveOccurrences.executeSnapshot(userId, placement, date..date).map { occurrences ->
            occurrences
                .filter { it.displayDate == date }
                .map { placement.child(it.occurrenceDate, it.skipped, it.sessionId) }
        }
    }

    private fun resolveLocalPlacement(
        placement: CompositionPlacement,
        date: LocalDate,
    ): AppResult<List<ScheduledChild>> {
        val starts = placement.startsOn ?: return AppResult.Success(emptyList())
        val schedule = placement.pattern
        val occurs =
            try {
                schedule?.occurrenceDatesIn(starts, placement.endsOn, date..date)?.isNotEmpty() ?: (starts == date)
            } catch (_: IllegalArgumentException) {
                return AppResult.Failure(AppError.Validation("Invalid routine schedule", "placements"))
            }
        return AppResult.Success(if (occurs) listOf(placement.child(date, skipped = false)) else emptyList())
    }
}

private fun CompositionPlacement.child(
    originalDate: LocalDate,
    skipped: Boolean,
    linkedSessionId: SessionId? = null,
): ScheduledChild =
    ScheduledChild(this, CompletionTarget.from(sourceType, sourceId, originalDate, ruleId), skipped, linkedSessionId)
