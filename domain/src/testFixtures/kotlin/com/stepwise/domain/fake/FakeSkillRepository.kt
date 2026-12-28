package com.stepwise.domain.fake

import com.stepwise.core.common.AppResult
import com.stepwise.core.model.Skill
import com.stepwise.core.model.SkillId
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.SkillRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeSkillRepository : SkillRepository {
    private val skills = MutableStateFlow<Map<String, Skill>>(emptyMap())

    fun seed(skill: Skill) {
        skills.value = skills.value + (skill.id.value to skill)
    }

    fun get(id: SkillId): Skill? = skills.value[id.value]

    override fun observeAll(userId: UserId): Flow<List<Skill>> =
        skills.map { all -> all.values.filter { it.userId == userId } }

    override suspend fun getById(id: SkillId): AppResult<Skill?> = AppResult.Success(skills.value[id.value])

    override suspend fun upsert(skill: Skill): AppResult<Unit> {
        skills.value = skills.value + (skill.id.value to skill)
        return AppResult.Success(Unit)
    }
}
