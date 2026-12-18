package com.stepwise.domain.usecase

import com.stepwise.core.calculation.PeriodRange
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.HabitId
import com.stepwise.core.model.Session
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.ActivityRepository
import com.stepwise.domain.repository.GoalActivityLinkRepository
import com.stepwise.domain.repository.GoalRepository
import com.stepwise.domain.repository.HabitRepository
import com.stepwise.domain.repository.SessionRepository
import com.stepwise.domain.repository.TaskRepository
import kotlinx.coroutines.flow.first
import kotlinx.datetime.LocalDate

data class GoalSource(
    val kind: ExecutableKind,
    val id: String,
    val title: String,
)

data class GoalSources(
    val rows: List<GoalSource>,
    val weeks: List<Pair<LocalDate, Int>>,
)

private const val WEEK_COUNT = 5

/** One row per source, even when several metrics link it to the same goal. */
class GetGoalSourcesUseCase(
    private val goals: GoalRepository,
    private val links: GoalActivityLinkRepository,
    private val titles: GoalSourceReader,
    private val tasks: TaskRepository,
    private val sessions: SessionRepository,
) {
    suspend fun execute(
        userId: UserId,
        goalId: GoalId,
        today: LocalDate,
    ): AppResult<GoalSources> {
        val owned = GoalAccess.verifyOwnedGoal(goals, userId, goalId)
        if (owned is AppResult.Failure) return owned
        val linked =
            links
                .observeForGoal(goalId)
                .first()
                .filter { it.goalId == goalId && !it.sync.isDeleted }
                .distinctBy { it.sourceType to it.sourceId }
                .mapNotNull { link -> titles.source(userId, link.sourceType.toExecutableKind(), link.sourceId) }
        val actions =
            tasks
                .observeAll(userId)
                .first()
                .filter { it.goalId == goalId && it.userId == userId && !it.archived && !it.sync.isDeleted }
                .map { GoalSource(ExecutableKind.TASK, it.id.value, it.title) }
        val rows = (linked + actions).sortedBy { it.title }
        val weeks = if (linked.isEmpty()) emptyList() else history(userId, linked, today)
        return AppResult.Success(GoalSources(rows, weeks))
    }

    private suspend fun history(
        userId: UserId,
        linked: List<GoalSource>,
        today: LocalDate,
    ): List<Pair<LocalDate, Int>> {
        val weeks = generateSequence(PeriodRange.week(today)) { it.previous() }.take(WEEK_COUNT).toList().asReversed()
        val sources = linked.map { it.kind to it.id }.toSet()
        val range = checkNotNull(weeks.first().start)..today
        val records =
            sessions
                .observeInRange(userId, range)
                .first()
                .filter { (it.sourceType to it.sourceId) in sources }
                .distinctBy(Session::id)
        return weeks.map { period ->
            checkNotNull(period.start) to records.count { it.qualifiesForGoalFrequency(period) }
        }
    }
}

class GoalSourceReader(
    private val activities: ActivityRepository,
    private val habits: HabitRepository,
) {
    internal suspend fun source(
        userId: UserId,
        kind: ExecutableKind,
        id: String,
    ): GoalSource? {
        val title =
            when (kind) {
                ExecutableKind.ACTIVITY ->
                    activities
                        .observeById(ActivityId(id))
                        .first()
                        ?.takeIf { it.userId == userId && !it.sync.isDeleted }
                        ?.title
                ExecutableKind.HABIT ->
                    habits
                        .observeById(HabitId(id))
                        .first()
                        ?.takeIf { it.userId == userId && !it.sync.isDeleted }
                        ?.title
                ExecutableKind.TASK -> null
            }
        return title?.let { GoalSource(kind, id, it) }
    }
}
