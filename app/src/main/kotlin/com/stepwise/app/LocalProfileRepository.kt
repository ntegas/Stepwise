package com.stepwise.app

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.AuthRepository
import kotlinx.coroutines.flow.flowOf

/** One persistent local owner in the separately packaged dev app. */
internal object LocalProfileRepository : AuthRepository {
    private val owner = UserId("00000000-0000-4000-8000-000000000001")
    private val unavailable = AppResult.Failure(AppError.Auth("Cloud accounts are unavailable in local mode"))

    override fun observeUserId() = flowOf(owner)

    override suspend fun refreshSessionIfNeeded() = AppResult.Success(Unit)

    override suspend fun signInWithEmail(
        email: String,
        password: String,
    ) = unavailable

    override suspend fun signUpWithEmail(
        email: String,
        password: String,
    ) = unavailable

    override suspend fun signInWithGoogleIdToken(idToken: String) = unavailable

    override suspend fun signOut() = unavailable

    override suspend fun deleteAccount() = unavailable
}
