package com.stepwise.domain.repository

import com.stepwise.core.common.AppResult

interface CompositionBatchTransaction {
    /** A failure result aborts all writes performed by [block]. */
    suspend fun <T> run(block: suspend () -> AppResult<T>): AppResult<T>
}
