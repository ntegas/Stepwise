package com.stepwise.data.repository

import androidx.room.withTransaction
import com.stepwise.core.common.AppResult
import com.stepwise.core.database.StepwiseDatabase
import com.stepwise.data.runCatchingDatabaseCall
import com.stepwise.domain.repository.CompositionBatchTransaction

class RoomCompositionBatchTransaction(
    private val database: StepwiseDatabase,
) : CompositionBatchTransaction {
    override suspend fun <T> run(block: suspend () -> AppResult<T>): AppResult<T> =
        runCatchingDatabaseCall {
            try {
                database.withTransaction {
                    when (val result = block()) {
                        is AppResult.Failure -> throw BatchAborted(result)
                        is AppResult.Success -> result
                    }
                }
            } catch (aborted: BatchAborted) {
                aborted.failure
            }
        }.andThen { it }

    private class BatchAborted(
        val failure: AppResult.Failure,
    ) : IllegalStateException(failure.error.message)
}
