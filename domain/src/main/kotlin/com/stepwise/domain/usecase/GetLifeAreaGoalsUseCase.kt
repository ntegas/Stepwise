package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.Goal
import com.stepwise.core.model.GoalActivityLink
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifeAreaId
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.ProgressSourceKind
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.ActivityRepository
import com.stepwise.domain.repository.GoalActivityLinkRepository
import com.stepwise.domain.repository.GoalRepository
import com.stepwise.domain.repository.HabitRepository
import com.stepwise.domain.repository.LifeAreaRepository
import com.stepwise.domain.repository.TaskRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf

@OptIn(ExperimentalCoroutinesApi::class)
class GetLifeAreaGoalsUseCase(
    private val areas: LifeAreaRepository,
    private val goals: GoalRepository,
    private val tasks: TaskRepository,
    private val activities: ActivityRepository,
    private val habits: HabitRepository,
    private val links: GoalActivityLinkRepository,
) {
    fun execute(
        userId: UserId,
        areaId: LifeAreaId,
    ): Flow<AppResult<LifeAreaGoals?>> =
        combine(areas.observeAll(userId), goals.observeAll(userId)) { areas, goals ->
            val area =
                areas.firstOrNull {
                    it.id == areaId && it.userId == userId && !it.archived && !it.sync.isDeleted
                }
            val areaGoals =
                goals
                    .filter {
                        it.userId == userId &&
                            it.lifeAreaId == areaId &&
                            it.status != LifecycleStatus.ARCHIVED &&
                            !it.sync.isDeleted
                    }.sortedBy(Goal::title)
            area?.let { it to areaGoals }
        }.flatMapLatest { group ->
            if (group == null) {
                flowOf<AppResult<LifeAreaGoals?>>(AppResult.Success(null))
            } else {
                observeActions(userId, group.first, group.second)
            }
        }.catch { cause ->
            emit(AppResult.Failure(AppError.Unexpected("Failed to load goals in this life area", cause)))
        }

    private fun observeActions(
        userId: UserId,
        area: LifeArea,
        goals: List<Goal>,
    ): Flow<AppResult<LifeAreaGoals?>> {
        if (goals.isEmpty()) return flowOf(AppResult.Success(LifeAreaGoals(area, emptyList())))
        val goalLinks = goals.map { links.observeForGoal(it.id) }
        val linksByGoal = combine(goalLinks) { batches -> batches.asList().flatten().groupBy(GoalActivityLink::goalId) }
        return combine(
            tasks.observeAll(userId),
            activities.observeAll(userId),
            habits.observeAll(userId),
            linksByGoal,
        ) { tasks, activities, habits, links ->
            val direct =
                tasks
                    .filter {
                        it.userId == userId && !it.archived && !it.sync.isDeleted
                    }.groupBy { it.goalId }
            val library =
                buildMap {
                    activities.filter { it.userId == userId && !it.archived && !it.sync.isDeleted }.forEach {
                        put(
                            ProgressSourceKind.ACTIVITY to it.id.value,
                            AreaGoalAction(ExecutableKind.ACTIVITY, it.id.value, it.title),
                        )
                    }
                    habits.filter { it.userId == userId && !it.archived && !it.sync.isDeleted }.forEach {
                        put(
                            ProgressSourceKind.HABIT to it.id.value,
                            AreaGoalAction(ExecutableKind.HABIT, it.id.value, it.title),
                        )
                    }
                }
            val rows =
                goals.map { goal ->
                    val taskRows =
                        direct[goal.id].orEmpty().map {
                            AreaGoalAction(
                                ExecutableKind.TASK,
                                it.id.value,
                                it.title,
                            )
                        }
                    val libraryRows =
                        links[goal.id]
                            .orEmpty()
                            .filterNot { it.sync.isDeleted }
                            .mapNotNull {
                                library[it.sourceType to it.sourceId]
                            }.distinct()
                    AreaGoal(goal, (taskRows + libraryRows).sortedBy(AreaGoalAction::title))
                }
            AppResult.Success(LifeAreaGoals(area, rows))
        }
    }
}

data class LifeAreaGoals(
    val area: LifeArea,
    val goals: List<AreaGoal>,
)

data class AreaGoal(
    val goal: Goal,
    val actions: List<AreaGoalAction>,
)

data class AreaGoalAction(
    val kind: ExecutableKind,
    val id: String,
    val title: String,
)
