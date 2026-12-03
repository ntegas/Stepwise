package com.stepwise.domain.usecase

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.domain.fake.FakeAuthRepository
import com.stepwise.domain.fake.FakeLocalDataEraser
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class DeleteAccountUseCaseTest {
    private val authRepository = FakeAuthRepository()
    private val localDataEraser = FakeLocalDataEraser()
    private val deleteAccount = DeleteAccountUseCase(authRepository, localDataEraser)

    @Test
    fun `a successful backend deletion erases local data and signs out`() =
        runTest {
            val result = deleteAccount()

            check(result is AppResult.Success)
            assertEquals(1, authRepository.deleteAccountCallCount)
            assertEquals(1, localDataEraser.eraseAllCallCount)
        }

    @Test
    fun `a failed backend deletion is reported as a failure and never touches local state`() =
        runTest {
            val error = AppError.Network(message = "unreachable")
            authRepository.deleteAccountResult = AppResult.Failure(error)

            val result = deleteAccount()

            check(result is AppResult.Failure)
            assertEquals(error, result.error)
            assertEquals(0, localDataEraser.eraseAllCallCount)
        }

    @Test
    fun `local erase failing after a confirmed backend deletion still reports overall success`() =
        runTest {
            localDataEraser.result = AppResult.Failure(AppError.Database(message = "disk full"))

            val result = deleteAccount()

            check(result is AppResult.Success)
            assertEquals(1, localDataEraser.eraseAllCallCount)
        }
}
