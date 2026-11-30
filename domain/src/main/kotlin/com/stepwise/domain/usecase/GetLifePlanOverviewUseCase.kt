package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.model.Goal
import com.stepwise.core.model.LifeArea
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.UserId
import com.stepwise.core.model.Vision
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/**
 * The read-only aggregate behind the Life Plan overview screen (`/ROADMAP.md` DEV-021,
 * `/PRODUCT_CANON.md` line 100: My Vision, Life Areas, Goals within each area, goal state,
 * per-area activity). Deliberately **not** the four-metric Life Balance analytics — that is
 * DEV-022's own job (`/PRODUCT_CANON.md` line 114/371) — this Use Case only groups what
 * [GetVisionsUseCase]/[GetLifeAreasUseCase]/[GetGoalsUseCase] already read, it derives nothing
 * numeric about balance between areas.
 *
 * Archived Life Areas are left out of [LifePlanOverview.areas] — the overview is the "what am I
 * actively working toward" view; an archived area's own history stays reachable through the
 * Archive view instead (`/DATA_MODEL.md`), never through this screen.
 */
class GetLifePlanOverviewUseCase(
    private val getVisionsUseCase: GetVisionsUseCase,
    private val getLifeAreasUseCase: GetLifeAreasUseCase,
    private val getGoalsUseCase: GetGoalsUseCase,
) {
    fun execute(userId: UserId): Flow<AppResult<LifePlanOverview>> =
        combine(
            getVisionsUseCase.execute(userId),
            getLifeAreasUseCase.execute(userId),
            getGoalsUseCase.execute(userId),
        ) { visionsResult, areasResult, goalsResult ->
            combineResults(visionsResult, areasResult, goalsResult)
        }

    private fun combineResults(
        visionsResult: AppResult<List<Vision>>,
        areasResult: AppResult<List<LifeArea>>,
        goalsResult: AppResult<List<Goal>>,
    ): AppResult<LifePlanOverview> =
        visionsResult.andThen { visions ->
            areasResult.andThen { areas ->
                goalsResult.map { goals -> buildOverview(visions, areas, goals) }
            }
        }

    private fun buildOverview(
        visions: List<Vision>,
        areas: List<LifeArea>,
        goals: List<Goal>,
    ): LifePlanOverview =
        LifePlanOverview(
            wholeLifeVision = visions.firstOrNull { it.lifeAreaId == null },
            areas =
                areas
                    .filterNot { it.archived }
                    .sortedBy { it.sortOrder }
                    .map { area -> buildAreaOverview(area, visions, goals) },
        )

    private fun buildAreaOverview(
        area: LifeArea,
        visions: List<Vision>,
        goals: List<Goal>,
    ): LifeAreaOverview {
        val areaGoals = goals.filter { it.lifeAreaId == area.id }
        return LifeAreaOverview(
            lifeArea = area,
            vision = visions.firstOrNull { it.lifeAreaId == area.id },
            goalCounts =
                GoalCountsByStatus(
                    active = areaGoals.count { it.status == LifecycleStatus.ACTIVE },
                    paused = areaGoals.count { it.status == LifecycleStatus.PAUSED },
                    completed = areaGoals.count { it.status == LifecycleStatus.COMPLETED },
                    archived = areaGoals.count { it.status == LifecycleStatus.ARCHIVED },
                ),
        )
    }
}

data class LifePlanOverview(
    val wholeLifeVision: Vision?,
    val areas: List<LifeAreaOverview>,
)

data class LifeAreaOverview(
    val lifeArea: LifeArea,
    val vision: Vision?,
    val goalCounts: GoalCountsByStatus,
)

data class GoalCountsByStatus(
    val active: Int,
    val paused: Int,
    val completed: Int,
    val archived: Int,
)
