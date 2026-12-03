package com.stepwise.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.stepwise.core.common.AppResult
import com.stepwise.core.common.DomainEvent
import com.stepwise.core.common.DomainEventBus
import com.stepwise.core.model.AppTheme
import com.stepwise.core.model.UserId
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.GetSettingsUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * DEV-030 review fix (design/user-flow reviewers, CRITICAL): [AppTheme] was persisted by
 * `:feature:settings` but nothing read it back - [MainActivity] reads [theme] from here instead
 * of relying on [androidx.compose.foundation.isSystemInDarkTheme] alone. Re-reads Settings on
 * every sign-in and on every `DomainEvent.DataChanged("Settings")` (the same push signal
 * [com.stepwise.feature.widget.WidgetRefreshCoordinator] already reacts to for the widget's own
 * privacy toggle), so a theme change made in Settings takes effect immediately in the same
 * process, not only after a cold start.
 *
 * `Settings.language`/`units`/`currency` remain write-only as of this fix - see `PROJECT_STATE.md`'s
 * DEV-030 entry for why those are disclosed as carried-forward VERIFICATION DEBT rather than
 * wired here too (locale-switching needs Activity-recreation handling this sandbox cannot verify
 * on a real device; unit/currency conversion is a cross-cutting display change, not a
 * composition-root one).
 */
@HiltViewModel
class AppSettingsViewModel
    @Inject
    constructor(
        authRepository: AuthRepository,
        private val getSettingsUseCase: GetSettingsUseCase,
        domainEventBus: DomainEventBus,
    ) : ViewModel() {
        private val _theme = MutableStateFlow(AppTheme.SYSTEM)
        val theme: StateFlow<AppTheme> = _theme.asStateFlow()

        init {
            viewModelScope.launch {
                authRepository.observeUserId().filterNotNull().collectLatest { userId ->
                    refreshTheme(userId)
                    domainEventBus.events
                        .filter { it is DomainEvent.DataChanged && it.entityKind == "Settings" }
                        .collectLatest { refreshTheme(userId) }
                }
            }
        }

        private suspend fun refreshTheme(userId: UserId) {
            val result = getSettingsUseCase.execute(userId)
            if (result is AppResult.Success) {
                _theme.value = result.value.theme
            }
        }
    }
