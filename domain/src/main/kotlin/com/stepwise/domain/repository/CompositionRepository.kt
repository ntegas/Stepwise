package com.stepwise.domain.repository

import com.stepwise.core.common.AppResult
import com.stepwise.core.model.Composition
import com.stepwise.core.model.CompositionKind
import com.stepwise.core.model.CompositionPlacement
import com.stepwise.core.model.CompositionRevision
import com.stepwise.core.model.CompositionRevisionAtDate
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.ProjectId
import com.stepwise.core.model.RoutineDayAdjustment
import com.stepwise.core.model.RoutineDayMove
import com.stepwise.core.model.UserId
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone

interface CompositionRepository {
    suspend fun getAll(userId: UserId): AppResult<List<Composition>>

    suspend fun getRoutineIds(userId: UserId): AppResult<List<String>>

    suspend fun getProgrammeIds(userId: UserId): AppResult<List<String>>

    suspend fun getRevisionAtDate(
        userId: UserId,
        compositionId: String,
        date: LocalDate,
    ): AppResult<CompositionRevisionAtDate?>

    suspend fun setRoutineArchived(
        userId: UserId,
        routineId: String,
        archived: Boolean,
        today: LocalDate,
    ): AppResult<Unit>

    suspend fun routineDayAdjustment(
        userId: UserId,
        routineId: String,
        date: LocalDate,
    ): AppResult<RoutineDayAdjustment>

    suspend fun routineDayMoves(userId: UserId): AppResult<List<RoutineDayMove>>

    suspend fun saveRoutineDayMoves(
        userId: UserId,
        moves: List<RoutineDayMove>,
        restored: Set<RoutineDayMove> = emptySet(),
    ): AppResult<Unit>

    suspend fun saveNextRevision(command: SaveCompositionRevisionCommand): AppResult<CompositionRevision>
}

data class SaveCompositionRevisionCommand(
    val userId: UserId,
    val compositionId: String,
    val kind: CompositionKind,
    val title: String,
    val placements: List<CompositionPlacement>,
    val timeZone: TimeZone,
    val expectedEffectiveOn: LocalDate? = null,
    val replaceFutureRevisionOn: LocalDate? = null,
    // NAVIGATION_FIX_PROMPTS.md Block 2: only takes effect when this composition doesn't exist
    // yet (see CompositionRepositoryImpl.saveNextRevision) - a display-only shortcut set once at
    // creation, never re-set on a later edit.
    val goalId: GoalId? = null,
    val projectId: ProjectId? = null,
)
