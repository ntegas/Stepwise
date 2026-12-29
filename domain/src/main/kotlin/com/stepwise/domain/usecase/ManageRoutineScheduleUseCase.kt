package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.Clock
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.common.plusDays
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.RoutineDayMove
import com.stepwise.core.model.SessionIdentity
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.CompositionBatchTransaction
import com.stepwise.domain.repository.CompositionRepository
import com.stepwise.domain.repository.SessionRepository
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

data class RoutineDayRelocation(
    val routineId: String,
    val from: LocalDate,
    val to: LocalDate,
)

@Suppress("LongParameterList") // Reads and writes share the routine transaction.
class ManageRoutineScheduleUseCase(
    private val compositions: CompositionRepository,
    private val days: GetCompositionDayUseCase,
    private val sessions: SessionRepository,
    private val transaction: CompositionBatchTransaction,
    private val clock: Clock,
    private val events: DomainEventBus,
    private val shift: ShiftRoutineScheduleUseCase,
) {
    suspend fun archive(
        userId: UserId,
        routineId: String,
        archived: Boolean,
        zone: TimeZone,
    ): AppResult<Unit> = compositions.setRoutineArchived(userId, routineId, archived, clock.todayIn(zone)).publish()

    suspend fun move(
        userId: UserId,
        relocations: List<RoutineDayRelocation>,
        zone: TimeZone,
    ): AppResult<Unit> =
        transaction
            .run {
                val today = clock.todayIn(zone)
                val originals = relocations.map { it.routineId to it.from }.toSet()
                val destinations = relocations.map { it.routineId to it.to }.toSet()
                val valid =
                    relocations.size in 1..2 &&
                        originals.size == relocations.size &&
                        destinations.size == relocations.size &&
                        relocations.all { it.from >= today && it.to >= today && it.from != it.to }
                if (!valid) {
                    unavailable()
                } else {
                    moveActive(userId, relocations, originals)
                }
            }.publish()

    suspend fun shiftFromToday(
        userId: UserId,
        routineId: String,
        zone: TimeZone,
        preview: RoutineShiftPreview,
    ): AppResult<Unit> =
        transaction
            .run {
                val today = clock.todayIn(zone)
                val request = RoutineDayRelocation(routineId, today, today.plusDays(1))
                compositions.getRoutineIds(userId).andThen { active ->
                    if (routineId !in active) {
                        unavailable()
                    } else {
                        prepare(userId, request, replacing = true).andThen { move ->
                            shift.executeWithoutEvent(userId, routineId, zone, preview).andThen {
                                compositions.saveRoutineDayMoves(userId, listOf(move))
                            }
                        }
                    }
                }
            }.publish()

    private suspend fun moveActive(
        userId: UserId,
        relocations: List<RoutineDayRelocation>,
        originals: Set<Pair<String, LocalDate>>,
    ): AppResult<Unit> =
        compositions.getRoutineIds(userId).andThen { active ->
            if (relocations.any { it.routineId !in active }) {
                unavailable()
            } else {
                prepareMoves(userId, relocations, originals).andThen { moves ->
                    if (moves.hasDuplicateSteps()) {
                        unavailable()
                    } else {
                        saveMoves(userId, moves, compositions, days)
                    }
                }
            }
        }

    private suspend fun prepareMoves(
        userId: UserId,
        relocations: List<RoutineDayRelocation>,
        originals: Set<Pair<String, LocalDate>>,
    ): AppResult<List<RoutineDayMove>> {
        val moves = mutableListOf<RoutineDayMove>()
        for (request in relocations) {
            val replacing = (request.routineId to request.to) in originals
            val result = prepare(userId, request, replacing)
            when (result) {
                is AppResult.Failure -> return result
                is AppResult.Success -> moves += result.value
            }
        }
        return AppResult.Success(moves)
    }

    private suspend fun prepare(
        userId: UserId,
        request: RoutineDayRelocation,
        replacing: Boolean,
    ): AppResult<RoutineDayMove> =
        compositions.routineDayAdjustment(userId, request.routineId, request.from).andThen { adjustment ->
            val incoming = adjustment.incoming
            if (adjustment.outgoing != null && incoming == null) {
                unavailable()
            } else {
                readMove(userId, request, replacing, incoming)
            }
        }

    private suspend fun readMove(
        userId: UserId,
        request: RoutineDayRelocation,
        replacing: Boolean,
        incoming: RoutineDayMove?,
    ): AppResult<RoutineDayMove> =
        days.execute(userId, request.routineId, request.from).andThen { day ->
            val steps = day?.scheduledChildren.orEmpty().map { it.placement }
            val unsupported =
                steps.isEmpty() || steps.any { it.sourceType != ExecutableKind.ACTIVITY || it.ruleId != null }
            val arrivalOnly = incoming == null || day?.canMoveAgain == true
            if (day == null || unsupported || !arrivalOnly) {
                unavailable()
            } else {
                checkDestination(userId, request, replacing).andThen {
                    val move =
                        RoutineDayMove(
                            request.routineId,
                            incoming?.from ?: request.from,
                            request.to,
                            day.title,
                            steps.map { it.copy(pattern = null, startsOn = request.to, endsOn = null) },
                        )
                    checkUnmarked(userId, move, request.from).map { move }
                }
            }
        }

    private suspend fun checkDestination(
        userId: UserId,
        request: RoutineDayRelocation,
        replacing: Boolean,
    ): AppResult<Unit> =
        days.execute(userId, request.routineId, request.to).andThen { day ->
            if (replacing || day?.scheduledChildren.isNullOrEmpty()) AppResult.Success(Unit) else unavailable()
        }

    private suspend fun checkUnmarked(
        userId: UserId,
        move: RoutineDayMove,
        visibleDate: LocalDate,
    ): AppResult<Unit> {
        val ids =
            move.steps.flatMap { step ->
                setOf(visibleDate, move.to).map { SessionIdentity.deterministicId(step.sourceType, step.sourceId, it) }
            }
        for (id in ids) {
            val result =
                sessions.getById(id).andThen { session ->
                    if (session != null && (session.userId != userId || !session.sync.isDeleted)) {
                        unavailable()
                    } else {
                        AppResult.Success(Unit)
                    }
                }
            if (result is AppResult.Failure) return result
        }
        return AppResult.Success(Unit)
    }

    private suspend fun AppResult<Unit>.publish(): AppResult<Unit> =
        onSuccess { events.publish(DomainEvent.DataChanged(entityKind = "Composition")) }
}

private fun unavailable(): AppResult.Failure =
    AppResult.Failure(AppError.Validation("Routine day cannot be moved", "date"))

private fun List<RoutineDayMove>.hasDuplicateSteps(): Boolean {
    val targets = flatMap { move -> move.steps.map { step -> move.to to step.sourceId } }
    return targets.toSet().size != targets.size
}

private suspend fun saveMoves(
    owner: UserId,
    moves: List<RoutineDayMove>,
    compositions: CompositionRepository,
    days: GetCompositionDayUseCase,
): AppResult<Unit> {
    val restored = mutableSetOf<RoutineDayMove>()
    for (move in moves.filter { it.from == it.to }) {
        when (val result = days.originalDay(owner, move.routineId, move.to)) {
            is AppResult.Failure -> return result
            is AppResult.Success -> {
                val original = result.value
                val steps =
                    original?.scheduledChildren.orEmpty().map { child ->
                        child.placement.copy(pattern = null, startsOn = move.to, endsOn = null)
                    }
                if (original?.title == move.title && steps == move.steps) restored += move
            }
        }
    }
    return compositions.saveRoutineDayMoves(owner, moves, restored)
}
