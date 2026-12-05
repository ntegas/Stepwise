package com.stepwise.data.repository

import androidx.room.withTransaction
import com.stepwise.core.common.AppResult
import com.stepwise.core.database.RecurrenceOccurrenceDao
import com.stepwise.core.database.RecurrenceRuleDao
import com.stepwise.core.database.StepwiseDatabase
import com.stepwise.core.database.toDomain
import com.stepwise.core.database.toEntity
import com.stepwise.core.model.ExecutableKind
import com.stepwise.core.model.RecurrenceOccurrence
import com.stepwise.core.model.RecurrenceOccurrenceId
import com.stepwise.core.model.RecurrenceRule
import com.stepwise.core.model.RecurrenceRuleId
import com.stepwise.core.model.UserId
import com.stepwise.data.runCatchingDatabaseCall
import com.stepwise.domain.repository.RecurrenceOccurrenceRepository
import com.stepwise.domain.repository.RecurrenceRuleRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RecurrenceRuleRepositoryImpl(
    private val dao: RecurrenceRuleDao,
) : RecurrenceRuleRepository {
    override fun observeAll(userId: UserId): Flow<List<RecurrenceRule>> =
        dao.observeAll(userId.value).map { entities -> entities.map { it.toDomain() } }

    override fun observeForOwner(
        ownerType: ExecutableKind,
        ownerId: String,
    ): Flow<List<RecurrenceRule>> =
        dao.observeForOwner(ownerType, ownerId).map { entities -> entities.map { it.toDomain() } }

    override suspend fun getById(id: RecurrenceRuleId): AppResult<RecurrenceRule?> =
        runCatchingDatabaseCall { dao.getById(id.value)?.toDomain() }

    override suspend fun upsert(rule: RecurrenceRule): AppResult<Unit> =
        runCatchingDatabaseCall { dao.upsert(rule.toEntity()) }
}

class RecurrenceOccurrenceRepositoryImpl(
    private val database: StepwiseDatabase,
) : RecurrenceOccurrenceRepository {
    private val dao: RecurrenceOccurrenceDao get() = database.recurrenceOccurrenceDao()

    override fun observeForRule(ruleId: RecurrenceRuleId): Flow<List<RecurrenceOccurrence>> =
        dao.observeForRule(ruleId.value).map { entities -> entities.map { it.toDomain() } }

    override suspend fun getById(id: RecurrenceOccurrenceId): AppResult<RecurrenceOccurrence?> =
        runCatchingDatabaseCall { dao.getById(id.value)?.toDomain() }

    override suspend fun getAllForRule(ruleId: RecurrenceRuleId): AppResult<List<RecurrenceOccurrence>> =
        runCatchingDatabaseCall { dao.getAllForRule(ruleId.value).map { it.toDomain() } }

    override suspend fun upsert(occurrence: RecurrenceOccurrence): AppResult<Unit> =
        runCatchingDatabaseCall { database.withTransaction { writeOccurrence(occurrence) } }

    override suspend fun upsertAtomically(
        id: RecurrenceOccurrenceId,
        mutate: (RecurrenceOccurrence?) -> AppResult<RecurrenceOccurrence>,
    ): AppResult<RecurrenceOccurrence> {
        val transactionResult =
            runCatchingDatabaseCall {
                database.withTransaction {
                    val existing = dao.getById(id.value)?.toDomain()
                    val outcome = mutate(existing)
                    if (outcome is AppResult.Success) {
                        writeOccurrence(outcome.value)
                    }
                    outcome
                }
            }
        return when (transactionResult) {
            is AppResult.Success -> transactionResult.value
            is AppResult.Failure -> transactionResult
        }
    }

    private suspend fun writeOccurrence(occurrence: RecurrenceOccurrence) {
        dao.upsert(occurrence.toEntity())
        database.compositionUndoDao().invalidateOccurrence(occurrence.id.value)
    }
}
