package com.stepwise.data.repository

import com.stepwise.core.common.AppResult
import com.stepwise.core.database.SkillDao
import com.stepwise.core.database.SkillSourceDao
import com.stepwise.core.database.toDomain
import com.stepwise.core.database.toEntity
import com.stepwise.core.model.Skill
import com.stepwise.core.model.SkillId
import com.stepwise.core.model.SkillSource
import com.stepwise.core.model.SkillSourceId
import com.stepwise.core.model.UserId
import com.stepwise.data.runCatchingDatabaseCall
import com.stepwise.domain.repository.SkillRepository
import com.stepwise.domain.repository.SkillSourceRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

// A thin Room wrapper, same shape as SettingsRepositoryImpl/VisionRepositoryImpl - no outbox
// enqueue, matching every other simple-metadata entity's own current wiring (`ADR-029` decision
// 4; ARCHITECTURE.md §9's simple tier).
class SkillRepositoryImpl(
    private val dao: SkillDao,
) : SkillRepository {
    override fun observeAll(userId: UserId): Flow<List<Skill>> =
        dao.observeAll(userId.value).map { entities -> entities.map { it.toDomain() } }

    override suspend fun getById(id: SkillId): AppResult<Skill?> =
        runCatchingDatabaseCall { dao.getById(id.value)?.toDomain() }

    override suspend fun upsert(skill: Skill): AppResult<Unit> =
        runCatchingDatabaseCall { dao.upsert(skill.toEntity()) }
}

class SkillSourceRepositoryImpl(
    private val dao: SkillSourceDao,
) : SkillSourceRepository {
    override fun observeForSkill(skillId: SkillId): Flow<List<SkillSource>> =
        dao.observeForSkill(skillId.value).map { entities -> entities.map { it.toDomain() } }

    override suspend fun getById(id: SkillSourceId): AppResult<SkillSource?> =
        runCatchingDatabaseCall { dao.getById(id.value)?.toDomain() }

    override suspend fun upsert(skillSource: SkillSource): AppResult<Unit> =
        runCatchingDatabaseCall { dao.upsert(skillSource.toEntity()) }
}
