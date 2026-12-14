package com.stepwise.feature.progress

import com.stepwise.core.common.AppResult
import com.stepwise.core.model.LifecycleStatus
import com.stepwise.core.model.SkillId
import com.stepwise.core.model.SkillSourceId
import com.stepwise.core.model.SkillSourceKind
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.SkillSourceRepository
import com.stepwise.domain.usecase.GetActivitiesUseCase
import com.stepwise.domain.usecase.GetGoalsUseCase
import com.stepwise.domain.usecase.GetSkillLevelsUseCase
import com.stepwise.domain.usecase.SkillLevel
import kotlinx.coroutines.flow.first
import javax.inject.Inject

internal data class SkillUiState(
    val loading: Boolean = true,
    val busy: Boolean = false,
    val error: Boolean = false,
    val rows: List<SkillLevel> = emptyList(),
    val choices: Map<SkillId, List<SkillChoice>> = emptyMap(),
    val createdId: SkillId? = null,
    val owner: UserId? = null,
    val revision: Int = 0,
)

internal data class SkillChoice(
    val kind: SkillSourceKind,
    val id: String,
    val title: String,
    val link: SkillSourceId? = null,
) {
    val linked: Boolean get() = link != null
}

private data class Candidate(
    val source: SkillChoice,
    val archived: Boolean,
)

class SkillReader
    @Inject
    constructor(
        private val levels: GetSkillLevelsUseCase,
        private val activities: GetActivitiesUseCase,
        private val goals: GetGoalsUseCase,
        private val sources: SkillSourceRepository,
    ) {
        internal suspend fun read(owner: UserId): AppResult<SkillUiState> =
            levels.execute(owner).andThen { rows ->
                val options = if (rows.isEmpty()) AppResult.Success(emptyList<Candidate>()) else candidates(owner)
                options.map { candidates ->
                    val choices = rows.associate { it.skillId to choices(it.skillId, candidates) }
                    SkillUiState(loading = false, owner = owner, rows = rows, choices = choices)
                }
            }

        private suspend fun candidates(owner: UserId): AppResult<List<Candidate>> =
            activities.execute(owner).first().andThen { allActivities ->
                goals.execute(owner).first().map { allGoals ->
                    val activityRows =
                        allActivities
                            .filter { it.userId == owner && !it.sync.isDeleted }
                            .map {
                                val source = SkillChoice(SkillSourceKind.ACTIVITY, it.id.value, it.title)
                                Candidate(source, it.archived)
                            }
                    val goalRows =
                        allGoals
                            .filter { it.userId == owner && !it.sync.isDeleted }
                            .map {
                                val source = SkillChoice(SkillSourceKind.GOAL, it.id.value, it.title)
                                Candidate(source, it.status == LifecycleStatus.ARCHIVED)
                            }
                    activityRows + goalRows
                }
            }

        private suspend fun choices(
            id: SkillId,
            candidates: List<Candidate>,
        ): List<SkillChoice> {
            val linked =
                sources
                    .observeForSkill(id)
                    .first()
                    .filter { it.skillId == id && !it.sync.isDeleted }
                    .associateBy { it.sourceKind to it.sourceId }
            return candidates.mapNotNull { (source, archived) ->
                val link = linked[source.kind to source.id]
                if (archived && link == null) null else source.copy(link = link?.id)
            }
        }
    }
