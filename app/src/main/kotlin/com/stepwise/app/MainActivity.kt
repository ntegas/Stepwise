package com.stepwise.app

import android.app.LocaleManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.LocaleList
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.stepwise.app.calendar.TaskCalendarSync
import com.stepwise.app.navigation.StepwiseNavHost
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

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch { taskCalendarSync.refreshLinked() }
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
        setContent {
            // DEV-030 review fix: AppTheme.SYSTEM keeps following isSystemInDarkTheme() (the
            // StepwiseTheme default below); LIGHT/DARK are the only cases this needs to override.
            val appSettingsViewModel: AppSettingsViewModel = hiltViewModel()
            val theme by appSettingsViewModel.theme.collectAsStateWithLifecycle()
            val language by appSettingsViewModel.language.collectAsStateWithLifecycle()
            val units by appSettingsViewModel.units.collectAsStateWithLifecycle()
            val calendarConflicts by taskCalendarSync.conflicts.collectAsStateWithLifecycle(initialValue = emptySet())
            val app: @Composable () -> Unit = {
                StepwiseNavHost(calendarConflicts = calendarConflicts)
            }
            LaunchedEffect(language) { language?.let(::applyLanguage) }

            CompositionLocalProvider(LocalMeasurementUnits provides units) {
                when (theme) {
                    AppTheme.SYSTEM -> StepwiseTheme(content = app)
                    AppTheme.LIGHT -> StepwiseTheme(darkTheme = false, content = app)
                    AppTheme.DARK -> StepwiseTheme(darkTheme = true, content = app)
                }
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
