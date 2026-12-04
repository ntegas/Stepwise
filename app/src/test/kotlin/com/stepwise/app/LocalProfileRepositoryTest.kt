package com.stepwise.app

import com.stepwise.core.common.AppResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class LocalProfileRepositoryTest {
    @Test
    fun `local sessions keep the same owner without remote account operations`() =
        runTest {
            val repository = LocalProfileRepository
            val owner = repository.observeUserId().first()
            assertTrue(repository.refreshSessionIfNeeded() is AppResult.Success)
            assertTrue(repository.deleteAccount() is AppResult.Failure)
            assertEquals(owner, repository.observeUserId().first())
        }
}
