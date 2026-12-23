package com.stepwise.domain.repository

import com.stepwise.core.common.AppResult
import com.stepwise.core.model.Skill
import com.stepwise.core.model.SkillId
import com.stepwise.core.model.SkillSource
import com.stepwise.core.model.SkillSourceId
import com.stepwise.core.model.UserId
import kotlinx.coroutines.flow.Flow

interface SkillRepository {
    fun observeAll(userId: UserId): Flow<List<Skill>>

    suspend fun getById(id: SkillId): AppResult<Skill?>

    suspend fun upsert(skill: Skill): AppResult<Unit>
}

interface SkillSourceRepository {
    fun observeForSkill(skillId: SkillId): Flow<List<SkillSource>>

    suspend fun getById(id: SkillSourceId): AppResult<SkillSource?>

    suspend fun upsert(skillSource: SkillSource): AppResult<Unit>
}
