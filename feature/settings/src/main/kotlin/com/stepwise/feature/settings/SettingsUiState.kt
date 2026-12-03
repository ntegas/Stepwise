package com.stepwise.feature.settings

import com.stepwise.core.model.Settings

/** Mirrors every other feature's `*UiState` shape (e.g. `ProgressUiState`) - Loading/SignedOut/Content. */
sealed interface SettingsUiState {
    data object Loading : SettingsUiState

    data object SignedOut : SettingsUiState

    data class Error(
        val message: String,
    ) : SettingsUiState

    data class Content(
        val settings: Settings,
        val isSaving: Boolean = false,
        val isExporting: Boolean = false,
        val isSigningOut: Boolean = false,
        val isDeletingAccount: Boolean = false,
        val showDeleteAccountConfirmation: Boolean = false,
        val errorMessage: String? = null,
    ) : SettingsUiState
}

/**
 * One-shot effects a Compose `Route` acts on exactly once (same pattern as `TodayEvent`).
 * [ExportReady] is the only one - a Sign Out/Delete Account success needs no event of its own:
 * both already call [com.stepwise.domain.repository.AuthRepository.signOut] (directly, or as
 * [com.stepwise.domain.usecase.DeleteAccountUseCase]'s own last step), which is exactly what
 * flips [com.stepwise.domain.repository.AuthRepository.observeUserId] to `null` -
 * `StepwiseNavHost`'s existing `LaunchedEffect(userId)` already redirects to Sign In for every
 * other sign-out path in this app, so a second, Settings-specific navigation event here would be
 * a second way to do the same thing, not a new capability.
 */
sealed interface SettingsEvent {
    data class ExportReady(
        val json: String,
    ) : SettingsEvent
}
