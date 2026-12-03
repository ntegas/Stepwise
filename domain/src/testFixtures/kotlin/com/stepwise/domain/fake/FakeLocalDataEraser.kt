package com.stepwise.domain.fake

import com.stepwise.core.common.AppResult
import com.stepwise.domain.repository.LocalDataEraser

class FakeLocalDataEraser : LocalDataEraser {
    var result: AppResult<Unit> = AppResult.Success(Unit)
    var eraseAllCallCount: Int = 0

    override suspend fun eraseAll(): AppResult<Unit> {
        eraseAllCallCount++
        return result
    }
}
