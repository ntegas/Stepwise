package com.stepwise.domain.fake

import com.stepwise.core.common.AppResult
import com.stepwise.core.model.SkillId
import com.stepwise.core.model.SkillSource
import com.stepwise.core.model.SkillSourceId
import com.stepwise.domain.repository.SkillSourceRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

class FakeSkillSourceRepository : SkillSourceRepository {
    private val sources = MutableStateFlow<Map<String, SkillSource>>(emptyMap())

    fun seed(source: SkillSource) {
        sources.value = sources.value + (source.id.value to source)
    }

    fun get(id: SkillSourceId): SkillSource? = sources.value[id.value]

    override fun observeForSkill(skillId: SkillId): Flow<List<SkillSource>> =
        sources.map { all -> all.values.filter { it.skillId == skillId } }

    override suspend fun getById(id: SkillSourceId): AppResult<SkillSource?> =
        AppResult.Success(sources.value[id.value])

    override suspend fun upsert(skillSource: SkillSource): AppResult<Unit> {
        sources.value = sources.value + (skillSource.id.value to skillSource)
        return AppResult.Success(Unit)
    }
}
