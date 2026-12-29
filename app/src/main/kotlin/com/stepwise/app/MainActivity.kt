package com.stepwise.app

import android.app.LocaleManager
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.view.WindowCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.stepwise.app.calendar.TaskCalendarSync
import com.stepwise.app.navigation.RoutineDeepLink
import com.stepwise.app.navigation.StepwiseNavHost
import com.stepwise.app.navigation.toRoutineDeepLink
import com.stepwise.core.designsystem.theme.StepwiseTheme
import com.stepwise.core.model.AppTheme
import com.stepwise.feature.activities.LocalMeasurementUnits
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import java.util.Locale
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject
    internal lateinit var taskCalendarSync: TaskCalendarSync

    // Plan §3's own widget deep link: reference-identity on purpose ([RoutineDeepLink]'s own
    // KDoc) so a second tap of the exact same routine/date re-triggers StepwiseNavHost's effect
    // rather than being swallowed as "unchanged" by Compose's structural-equality skip.
    private var deepLinkRoutine by mutableStateOf<RoutineDeepLink?>(null)

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch { taskCalendarSync.refreshLinked() }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        intent.toRoutineDeepLink()?.let { deepLinkRoutine = it }
    }

    override fun attachBaseContext(newBase: Context) {
        val language =
            newBase
                .getSharedPreferences(
                    LOCALE_PREFERENCES,
                    Context.MODE_PRIVATE,
                ).getString(LOCALE_KEY, null)
        val context =
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && language != null) {
                val locale = Locale.forLanguageTag(language)
                val config = Configuration(newBase.resources.configuration).apply { setLocale(locale) }
                Locale.setDefault(locale)
                newBase.createConfigurationContext(config)
            } else {
                newBase
            }
        super.attachBaseContext(context)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        deepLinkRoutine = intent.toRoutineDeepLink()
        setContent {
            // Resolve once so system bar icons and the app follow the same theme preference.
            val appSettingsViewModel: AppSettingsViewModel = hiltViewModel()
            val theme by appSettingsViewModel.theme.collectAsStateWithLifecycle()
            val language by appSettingsViewModel.language.collectAsStateWithLifecycle()
            val units by appSettingsViewModel.units.collectAsStateWithLifecycle()
            val calendarConflicts by taskCalendarSync.conflicts.collectAsStateWithLifecycle(initialValue = emptySet())
            val app: @Composable () -> Unit = {
                StepwiseNavHost(calendarConflicts = calendarConflicts, deepLinkRoutine = deepLinkRoutine)
            }
            LaunchedEffect(language) { language?.let(::applyLanguage) }

            val dark =
                when (theme) {
                    AppTheme.SYSTEM -> isSystemInDarkTheme()
                    AppTheme.LIGHT -> false
                    AppTheme.DARK -> true
                }
            LaunchedEffect(dark) {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
            CompositionLocalProvider(LocalMeasurementUnits provides units) {
                StepwiseTheme(darkTheme = dark, content = app)
            }
        }
    }

    private fun applyLanguage(language: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val manager = getSystemService(LocaleManager::class.java) ?: return
            val locales = LocaleList.forLanguageTags(language)
            if (manager.applicationLocales != locales) manager.applicationLocales = locales
        } else {
            val preferences = getSharedPreferences(LOCALE_PREFERENCES, Context.MODE_PRIVATE)
            if (preferences.getString(LOCALE_KEY, null) != language) {
                preferences.edit().putString(LOCALE_KEY, language).apply()
                if (resources.configuration.locales[0].toLanguageTag() != language) recreate()
            }
        }
    }

    private companion object {
        const val LOCALE_PREFERENCES = "app_locale"
        const val LOCALE_KEY = "language"
    }
}
