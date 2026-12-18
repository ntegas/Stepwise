package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.core.model.ActivityId
import com.stepwise.core.model.GoalId
import com.stepwise.core.model.ProgressSourceKind
import com.stepwise.core.model.Skill
import com.stepwise.core.model.SkillId
import com.stepwise.core.model.SkillSource
import com.stepwise.core.model.SkillSourceKind
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.ActivityRepository
import com.stepwise.domain.repository.GoalActivityLinkRepository
import com.stepwise.domain.repository.GoalRepository
import com.stepwise.domain.repository.SkillRepository
import com.stepwise.domain.repository.SkillSourceRepository
import kotlinx.coroutines.flow.first

/** One Skill's level - a plain sum of lifetime minutes, never stored (`ADR-029`). */
data class SkillLevel(
    val skillId: SkillId,
    val title: String,
    val totalMinutes: Double,
)

/**
 * Computes every one of a user's [Skill] levels (`ADR-029`) - a pure read-time sum over
 * [GetLifetimePracticeHoursUseCase]'s own existing per-Activity result, no new calculation
 * formula. A `GOAL`-kind [SkillSource] is expanded to that Goal's own linked Activities via
 * [GoalActivityLinkRepository.observeForGoal] (`sourceType = ACTIVITY` only, the same scope
 * `ADR-025` already uses - a Habit's metric isn't guaranteed to be `duration_minutes`). Batches
 * that expansion once per distinct Goal id across *all* Skills, not once per [SkillSource] row,
 * per `ADR-029`'s own N+1 warning, and calls [GetLifetimePracticeHoursUseCase] exactly once,
 * shared across every Skill, rather than once per Skill.
 *
 * **Re-verifies source liveness at read time, not only at attach time.** [AddSkillSourceUseCase]
 * already confirms an Activity/Goal is owned and live before a [SkillSource] can reference it, but
 * that is a point-in-time check - the Activity or Goal could be soft-deleted afterwards. Every
 * distinct Activity id (`ACTIVITY` sources) and Goal id (`GOAL` sources) is re-checked here, once
 * per id across all Skills (same batching discipline as the Goal-expansion step, not once per
 * [SkillSource] row), and excluded from the sum if the referenced entity is now missing or
 * tombstoned - mirrors [ActivityAccess]/[GoalAccess]'s own liveness check, just applied at the read
 * path instead of only the write path. A repository failure while checking liveness is treated the
 * same as "not live" (excluded) rather than silently included - this is a read-time aggregate, not
 * a place to propagate a transient I/O error as a hard failure of the whole Skill list.
 */
class GetSkillLevelsUseCase(
    private val skillRepository: SkillRepository,
    private val skillSourceRepository: SkillSourceRepository,
    private val activityRepository: ActivityRepository,
    private val goalRepository: GoalRepository,
    private val goalActivityLinkRepository: GoalActivityLinkRepository,
    private val getLifetimePracticeHoursUseCase: GetLifetimePracticeHoursUseCase,
) {
    suspend fun execute(userId: UserId): AppResult<List<SkillLevel>> {
        val skills = skillRepository.observeAll(userId).first().filter { it.userId == userId && !it.sync.isDeleted }
        if (skills.isEmpty()) return AppResult.Success(emptyList())
        val sourcesBySkill = skills.associateWith { skill -> loadSources(skill.id) }
        val allSources = sourcesBySkill.values.flatten()
        val goalActivityIds = expandGoalSources(userId, allSources)
        val direct = allSources.filter { it.sourceKind == SkillSourceKind.ACTIVITY }.map { it.sourceId }
        val candidates = (direct + goalActivityIds.values.flatten()).toSet()
        val liveActivityIds = candidates.filterTo(mutableSetOf()) { isActivityLive(userId, it) }
        return getLifetimePracticeHoursUseCase.execute(userId).map { entries ->
            val minutesByActivityId = entries.associate { it.sourceId to it.totalMinutes }
            skills.map { skill ->
                skillLevel(skill, sourcesBySkill.getValue(skill), liveActivityIds, goalActivityIds, minutesByActivityId)
            }
        }
    }

    private suspend fun loadSources(skillId: SkillId): List<SkillSource> =
        skillSourceRepository.observeForSkill(skillId).first().filter { !it.sync.isDeleted }

    private suspend fun isActivityLive(
        userId: UserId,
        activityId: String,
    ): Boolean {
        val result = activityRepository.getById(ActivityId(activityId))
        val activity = (result as? AppResult.Success)?.value
        return activity != null && activity.userId == userId && !activity.sync.isDeleted
    }

    private suspend fun expandGoalSources(
        userId: UserId,
        sources: List<SkillSource>,
    ): Map<String, Set<String>> {
        val goalIds = sources.filter { it.sourceKind == SkillSourceKind.GOAL }.map { it.sourceId }.toSet()
        return goalIds
            .filter { isGoalLive(userId, it) }
            .associateWith { goalId ->
                goalActivityLinkRepository
                    .observeForGoal(GoalId(goalId))
                    .first()
                    .filter { !it.sync.isDeleted && it.sourceType == ProgressSourceKind.ACTIVITY }
                    .map { it.sourceId }
                    .toSet()
            }
    }

    private suspend fun isGoalLive(
        userId: UserId,
        goalId: String,
    ): Boolean {
        val result = goalRepository.getById(GoalId(goalId))
        val goal = (result as? AppResult.Success)?.value
        return goal != null && goal.userId == userId && !goal.sync.isDeleted
    }

    private fun skillLevel(
        skill: Skill,
        sources: List<SkillSource>,
        liveActivityIds: Set<String>,
        goalActivityIds: Map<String, Set<String>>,
        minutesByActivityId: Map<String, Double>,
    ): SkillLevel {
        val activityIds =
            sources
                .flatMap { source ->
                    when (source.sourceKind) {
                        SkillSourceKind.ACTIVITY -> setOf(source.sourceId)
                        SkillSourceKind.GOAL -> goalActivityIds[source.sourceId].orEmpty()
                    }
                }.intersect(liveActivityIds)
        val total = activityIds.sumOf { minutesByActivityId[it] ?: 0.0 }
        return SkillLevel(skillId = skill.id, title = skill.title, totalMinutes = total)
    }
}
