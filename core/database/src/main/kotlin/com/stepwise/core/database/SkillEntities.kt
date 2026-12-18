package com.stepwise.core.database

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import com.stepwise.core.model.Skill
import com.stepwise.core.model.SkillId
import com.stepwise.core.model.SkillSource
import com.stepwise.core.model.SkillSourceId
import com.stepwise.core.model.SkillSourceKind
import com.stepwise.core.model.UserId
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "skills", indices = [Index("userId")])
data class SkillEntity(
    @PrimaryKey val id: String,
    val userId: String,
    val title: String,
    @Embedded val sync: SyncColumns,
)

fun SkillEntity.toDomain(): Skill =
    Skill(
        id = SkillId(id),
        userId = UserId(userId),
        title = title,
        sync = sync.toDomain(),
    )

fun Skill.toEntity(): SkillEntity =
    SkillEntity(
        id = id.value,
        userId = userId.value,
        title = title,
        sync = sync.toColumns(),
    )

@Dao
interface SkillDao {
    @Upsert
    suspend fun upsert(skill: SkillEntity)

    @Query("SELECT * FROM skills WHERE userId = :userId")
    fun observeAll(userId: String): Flow<List<SkillEntity>>

    @Query("SELECT * FROM skills WHERE id = :id")
    suspend fun getById(id: String): SkillEntity?
}

@Entity(tableName = "skill_sources", indices = [Index("skillId")])
data class SkillSourceEntity(
    @PrimaryKey val id: String,
    val skillId: String,
    val sourceKind: String,
    val sourceId: String,
    @Embedded val sync: SyncColumns,
)

fun SkillSourceEntity.toDomain(): SkillSource =
    SkillSource(
        id = SkillSourceId(id),
        skillId = SkillId(skillId),
        sourceKind = SkillSourceKind.valueOf(sourceKind),
        sourceId = sourceId,
        sync = sync.toDomain(),
    )

fun SkillSource.toEntity(): SkillSourceEntity =
    SkillSourceEntity(
        id = id.value,
        skillId = skillId.value,
        sourceKind = sourceKind.name,
        sourceId = sourceId,
        sync = sync.toColumns(),
    )

@Dao
interface SkillSourceDao {
    @Upsert
    suspend fun upsert(skillSource: SkillSourceEntity)

    @Query("SELECT * FROM skill_sources WHERE skillId = :skillId")
    fun observeForSkill(skillId: String): Flow<List<SkillSourceEntity>>

    @Query("SELECT * FROM skill_sources WHERE id = :id")
    suspend fun getById(id: String): SkillSourceEntity?
}
