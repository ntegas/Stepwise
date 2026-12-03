package com.stepwise.domain.usecase

import com.stepwise.core.common.AppResult
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.repository.LocalDataEraser

/**
 * Orchestrates account deletion end to end (`ADR-021` point 4, DEV-030,
 * `/docs/dev-plan-detailed.md`'s own "never report deletion success before backend confirmation"
 * requirement):
 *
 * 1. Call [AuthRepository.deleteAccount] — the one authoritative step. Its result is this Use
 *    Case's result: nothing below ever upgrades a [AppResult.Failure] here into a reported
 *    success, and nothing above it (a UI layer) may report success before this call itself
 *    returns one.
 * 2. Once (and only once) that succeeds, erase every locally-cached row ([LocalDataEraser]) and
 *    sign out ([AuthRepository.signOut]) - best-effort local cleanup, not gated into the overall
 *    result: by this point the account is *already* genuinely gone server-side, so a failure
 *    erasing local Room data or revoking an already-defunct session (plausibly already invalid,
 *    since deleting the `auth.users` row can itself invalidate its own sessions) must not turn an
 *    otherwise-successful deletion into a reported failure. Both steps are still always attempted,
 *    never skipped.
 */
class DeleteAccountUseCase(
    private val authRepository: AuthRepository,
    private val localDataEraser: LocalDataEraser,
) {
    suspend operator fun invoke(): AppResult<Unit> {
        val deletionResult = authRepository.deleteAccount()
        if (deletionResult is AppResult.Failure) return deletionResult

        localDataEraser.eraseAll()
        authRepository.signOut()

        return deletionResult
    }
}
