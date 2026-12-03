package com.stepwise.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.getValue
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.stepwise.app.navigation.StepwiseNavHost
import com.stepwise.core.designsystem.theme.StepwiseTheme
import com.stepwise.core.model.AppTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            // DEV-030 review fix: AppTheme.SYSTEM keeps following isSystemInDarkTheme() (the
            // StepwiseTheme default below); LIGHT/DARK are the only cases this needs to override.
            val appSettingsViewModel: AppSettingsViewModel = hiltViewModel()
            val theme by appSettingsViewModel.theme.collectAsStateWithLifecycle()

            when (theme) {
                AppTheme.SYSTEM -> StepwiseTheme { StepwiseNavHost() }
                AppTheme.LIGHT -> StepwiseTheme(darkTheme = false) { StepwiseNavHost() }
                AppTheme.DARK -> StepwiseTheme(darkTheme = true) { StepwiseNavHost() }
            }
        }
    }
}
