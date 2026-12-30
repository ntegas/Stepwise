package com.stepwise.app

import android.media.RingtoneManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.stepwise.app.design.colors
import com.stepwise.app.ui.Root
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val BEAT_MS = 1000L

class MainActivity : ComponentActivity() {
    private val model by lazy { (application as App).model }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                while (true) {
                    model.beat()
                    delay(BEAT_MS)
                }
            }
        }
        setContent {
            Root(model) {
                val dark = colors.isDark
                val clear = android.graphics.Color.TRANSPARENT
                val bottom = colors.card.toArgb()
                LaunchedEffect(dark) {
                    enableEdgeToEdge(
                        if (dark) SystemBarStyle.dark(clear) else SystemBarStyle.light(clear, clear),
                        if (dark) SystemBarStyle.dark(bottom) else SystemBarStyle.light(bottom, bottom),
                    )
                }
                EndSignal()
            }
        }
    }

    /** A countdown that ends while the app is open sounds here; otherwise the notification does it. */
    @androidx.compose.runtime.Composable
    private fun EndSignal() {
        val ended by model.ended.collectAsStateWithLifecycle()
        val haptic = LocalHapticFeedback.current
        LaunchedEffect(ended) {
            if (ended == null) return@LaunchedEffect
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            if (model.data.value
                    ?.settings
                    ?.timerSound !=
                false
            ) {
                RingtoneManager.getRingtone(applicationContext, sound)?.play()
            }
        }
    }
}
