package com.stepwise.app

import android.Manifest
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.stepwise.app.design.colors
import com.stepwise.app.phone.buzz
import com.stepwise.app.ui.Root
import com.stepwise.app.ui.scene
import com.stepwise.domain.model.Schedule
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val BEAT_MS = 1000L

class MainActivity : ComponentActivity() {
    private val model by lazy { (application as App).model }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                model.isOnScreen = true
                try {
                    while (true) {
                        model.beat()
                        delay(BEAT_MS)
                    }
                } finally {
                    model.isOnScreen = false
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
                AskPermission()
            }
        }
    }

    /** A countdown that ends while the app is open sounds here; otherwise the notification does it. */
    @androidx.compose.runtime.Composable
    private fun EndSignal() {
        val ended by model.ended.collectAsStateWithLifecycle()
        val haptic = LocalHapticFeedback.current
        LaunchedEffect(ended) {
            if (ended?.isPast != false) return@LaunchedEffect
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            if (model.data.value
                    ?.settings
                    ?.timerSound !=
                false
            ) {
                RingtoneManager.getRingtone(applicationContext, sound)?.play()
                buzz(applicationContext)
            }
        }
    }

    /** The phone asks once, when there is something to tell for the first time: a reminder, a slot or a timer. */
    @androidx.compose.runtime.Composable
    private fun AskPermission() {
        val data = scene.data
        val launcher =
            rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
                // The timer that was the reason to ask gets its line at once.
                lifecycleScope.launch { (application as App).phone.wake() }
            }
        val hasReason =
            data.runs.isNotEmpty() ||
                (data.settings.remind && data.items.values.any { it.isLive && it.schedule.speaks })
        LaunchedEffect(hasReason) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !hasReason) return@LaunchedEffect
            val kept = getSharedPreferences("phone", MODE_PRIVATE)
            val permission = Manifest.permission.POST_NOTIFICATIONS
            val isAllowed = checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED
            if (isAllowed || kept.getBoolean(ASKED, false)) return@LaunchedEffect
            kept.edit { putBoolean(ASKED, true) }
            launcher.launch(permission)
        }
    }

    private val Schedule.speaks: Boolean
        get() = remind != null || time?.let { it.end != null && (it.ask || it.autoMark) } == true

    private companion object {
        const val ASKED = "asked"
    }
}
