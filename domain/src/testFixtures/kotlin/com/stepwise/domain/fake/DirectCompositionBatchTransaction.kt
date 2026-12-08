package com.stepwise.domain.fake

import com.stepwise.core.common.AppResult
import com.stepwise.domain.repository.CompositionBatchTransaction

object DirectCompositionBatchTransaction : CompositionBatchTransaction {
    override suspend fun <T> run(block: suspend () -> AppResult<T>): AppResult<T> = block()
}
