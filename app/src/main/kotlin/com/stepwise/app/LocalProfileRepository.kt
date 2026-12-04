package com.stepwise.app

import com.stepwise.core.common.AppError
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.AuthRepository
import kotlinx.coroutines.flow.flowOf

/**
 * One persistent local owner in the separately packaged (`dev`-flavor, `.local` applicationId)
 * offline testing app — selected only by [RepositoryModule.provideAuthRepository]'s
 * [isLocalOnlyBuild] check (`com.stepwise.app.di`).
 *
 * **Deliberately in `main`, not `app/src/dev/kotlin/...`** (DEV-031/DEV-032 review, security
 * reviewer MEDIUM / architecture reviewer HIGH-adjacent): AGP/Kotlin compiles a variant's Kotlin
 * source sets *additively* (`main` + the active flavor's own), not with manifest/resource-style
 * override-by-filename — so a dev-only source set cannot provide a symbol a shared `main` file
 * references, and [RepositoryModule] (the one composition root binding [AuthRepository] for
 * every flavor) must stay in `main`. The only way to also move this class out of `main` would be
 * a separate `@Provides AuthRepository` module duplicated into `staging`'s and `prod`'s own
 * source sets (so each flavor's variant carries exactly one binding, never this one) — a real
 * follow-up restructure, not applied here without the ability to compile-verify it in this
 * sandbox (`/ANTI_ERROR_STANDARD.md` §11/§12's standing local-verification limitation). What
 * *is* true today, and independently confirmed by two reviewers: [isLocalOnlyBuild] reads
 * `BuildConfig.FLAVOR`, a compile-time constant AGP bakes per variant, so this branch is
 * provably unreachable in `staging`/`prod` (R8 constant-folds and strips it in release builds) —
 * present in the compiled staging/prod artifact as dead code, never executable there.
 */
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
