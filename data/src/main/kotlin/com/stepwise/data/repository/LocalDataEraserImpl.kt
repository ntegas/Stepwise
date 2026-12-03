package com.stepwise.data.repository

import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DispatcherProvider
import com.stepwise.core.database.StepwiseDatabase
import com.stepwise.data.runCatchingDatabaseCall
import com.stepwise.domain.repository.LocalDataEraser
import kotlinx.coroutines.withContext

/**
 * [StepwiseDatabase.clearAllTables] is a blocking `RoomDatabase` method, not a generated
 * coroutine-aware DAO call like every other repository in this module relies on - the one place
 * in `:data` that genuinely needs [DispatcherProvider] (`DispatcherProvider.kt`'s own KDoc
 * anticipates exactly this; scaffolded at DEV-001, its first real caller).
 */
class LocalDataEraserImpl(
    private val database: StepwiseDatabase,
    private val dispatchers: DispatcherProvider,
) : LocalDataEraser {
    override suspend fun eraseAll(): AppResult<Unit> =
        runCatchingDatabaseCall { withContext(dispatchers.io) { database.clearAllTables() } }
}
