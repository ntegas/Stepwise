package com.stepwise.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.model.AppTheme
import com.stepwise.core.model.Settings
import com.stepwise.core.model.UnitSystem
import com.stepwise.core.model.UserId
import com.stepwise.core.model.WidgetDetailLevel
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.DeleteAccountUseCase
import com.stepwise.domain.usecase.ExportUserDataUseCase
import com.stepwise.domain.usecase.GetSettingsUseCase
import com.stepwise.domain.usecase.UpdateSettingsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * `/PRODUCT_CANON.md` §58 / `ADR-021` (DEV-030) - Language/Units/Currency/Theme/Notifications/
 * widget detail level are read-modify-write fields on [Settings] ([onFieldChanged]'s one shared
 * path, below); Export/Sign Out/Delete Account are actions, not state (`ADR-021`'s own "Account"
 * and "Backup/Sync configuration" exclusions from the entity itself).
 */
@Suppress("TooManyFunctions") // One handler per §58 field, plus the Export/Sign-Out/Delete-Account actions.
@HiltViewModel
class SettingsViewModel
    @Inject
    constructor(
        private val authRepository: AuthRepository,
        private val getSettingsUseCase: GetSettingsUseCase,
        private val updateSettingsUseCase: UpdateSettingsUseCase,
        private val exportUserDataUseCase: ExportUserDataUseCase,
        private val deleteAccountUseCase: DeleteAccountUseCase,
    ) : ViewModel() {
        private val _state = MutableStateFlow<SettingsUiState>(SettingsUiState.Loading)
        val state: StateFlow<SettingsUiState> = _state.asStateFlow()

        private val _events = MutableSharedFlow<SettingsEvent>(extraBufferCapacity = 1)
        val events: SharedFlow<SettingsEvent> = _events.asSharedFlow()

        private var userId: UserId? = null

        init {
            viewModelScope.launch {
                val id = authRepository.observeUserId().first()
                if (id == null) {
                    _state.value = SettingsUiState.SignedOut
                    return@launch
                }
                userId = id
                _state.value =
                    when (val result = getSettingsUseCase.execute(id)) {
                        is AppResult.Success -> SettingsUiState.Content(settings = result.value)
                        is AppResult.Failure -> SettingsUiState.Error(result.error.message)
                    }
            }
        }

        fun onLanguageChanged(language: String) = onFieldChanged { it.copy(language = language) }

        fun onUnitsChanged(units: UnitSystem) = onFieldChanged { it.copy(units = units) }

        fun onCurrencyChanged(currency: String) = onFieldChanged { it.copy(currency = currency) }

        fun onThemeChanged(theme: AppTheme) = onFieldChanged { it.copy(theme = theme) }

        fun onNotificationsEnabledChanged(enabled: Boolean) = onFieldChanged { it.copy(notificationsEnabled = enabled) }

        fun onWidgetDetailLevelChanged(level: WidgetDetailLevel) = onFieldChanged { it.copy(widgetDetailLevel = level) }

        private fun onFieldChanged(transform: (Settings) -> Settings) {
            val current = _state.value as? SettingsUiState.Content ?: return
            val updated = transform(current.settings)
            _state.value = current.copy(settings = updated, isSaving = true)
            viewModelScope.launch {
                val result = updateSettingsUseCase.execute(updated)
                val latest = _state.value as? SettingsUiState.Content ?: return@launch
                _state.value =
                    when (result) {
                        is AppResult.Success -> latest.copy(isSaving = false, errorMessage = null)
                        is AppResult.Failure -> latest.copy(isSaving = false, errorMessage = result.error.message)
                    }
            }
        }

        fun onExportDataClick() {
            val id = userId ?: return
            // DEV-030 review fix (adversarial reviewer, MEDIUM): a double-tap/duplicate click
            // event can fire this before Compose recomposes the disabled button - both
            // invocations run synchronously up to this point, so the state check must happen
            // here, not just via the button's own enabled= wiring. Folded into this same guard
            // (rather than a separate early return) to stay under detekt's ReturnCount limit.
            val current = (_state.value as? SettingsUiState.Content)?.takeIf { !it.isExporting } ?: return
            _state.value = current.copy(isExporting = true)
            viewModelScope.launch {
                val result = exportUserDataUseCase.execute(id)
                val latest = _state.value as? SettingsUiState.Content ?: return@launch
                when (result) {
                    is AppResult.Success -> {
                        _state.value = latest.copy(isExporting = false)
                        _events.emit(SettingsEvent.ExportReady(result.value.toJson().toString()))
                    }
                    is AppResult.Failure -> {
                        _state.value = latest.copy(isExporting = false, errorMessage = result.error.message)
                    }
                }
            }
        }

        fun onSignOutClick() {
            // No local state update on success - observeUserId() flipping to null is what
            // drives every screen's own signed-out handling, StepwiseNavHost's redirect to Sign
            // In included (SettingsEvent's own KDoc). A failure is surfaced the same way a field
            // save failure is, since this screen stays mounted long enough to show it.
            val current = _state.value as? SettingsUiState.Content ?: return
            // DEV-030 review fix (user-flow reviewer, MEDIUM): Sign Out had no busy-state guard
            // at all - a double-tap fired two concurrent sign-out calls with no visible feedback
            // either way.
            if (current.isSigningOut) return
            _state.value = current.copy(isSigningOut = true)
            viewModelScope.launch {
                val result = authRepository.signOut()
                val latest = _state.value as? SettingsUiState.Content ?: return@launch
                if (result is AppResult.Failure) {
                    _state.value = latest.copy(isSigningOut = false, errorMessage = result.error.message)
                }
            }
        }

        fun onDeleteAccountClick() {
            val current = _state.value as? SettingsUiState.Content ?: return
            _state.value = current.copy(showDeleteAccountConfirmation = true)
        }

        fun onDeleteAccountDismissed() {
            val current = _state.value as? SettingsUiState.Content ?: return
            _state.value = current.copy(showDeleteAccountConfirmation = false)
        }

        fun onDeleteAccountConfirmed() {
            val current = _state.value as? SettingsUiState.Content ?: return
            // DEV-030 review fix (adversarial reviewer, MEDIUM): same double-tap guard as
            // onExportDataClick above - showDeleteAccountConfirmation/isDeletingAccount flipping
            // in _state only takes effect once Compose recomposes the dialog/button, which is
            // asynchronous relative to two click events delivered in the same frame.
            if (current.isDeletingAccount) return
            _state.value = current.copy(showDeleteAccountConfirmation = false, isDeletingAccount = true)
            viewModelScope.launch {
                val result = deleteAccountUseCase()
                val latest = _state.value as? SettingsUiState.Content ?: return@launch
                when (result) {
                    // No further action on success here either - see SettingsEvent's own KDoc.
                    is AppResult.Success -> _state.value = latest.copy(isDeletingAccount = false)
                    is AppResult.Failure ->
                        _state.value = latest.copy(isDeletingAccount = false, errorMessage = result.error.message)
                }
            }
        }
    }
