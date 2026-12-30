package com.stepwise.app.ui.parts

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.stepwise.app.R
import com.stepwise.app.design.Button
import com.stepwise.app.design.ButtonKind
import com.stepwise.app.design.Txt
import com.stepwise.app.design.colors
import com.stepwise.app.ui.scene

/**
 * Stands wherever a notification is promised that would not come: reminders are switched off in the app, or the
 * phone keeps the app silent.
 */
@Composable
fun TurnedOff(modifier: Modifier = Modifier) {
    val scene = scene
    val context = LocalContext.current
    var isSilent by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        val isNew = context.checkSelfPermission(PERMISSION) != android.content.pm.PackageManager.PERMISSION_GRANTED
        val wasAsked = context.getSharedPreferences("phone", 0).getBoolean("asked", false)
        // Before the phone has asked for the permission there is nothing to turn on yet.
        isSilent = !NotificationManagerCompat.from(context).areNotificationsEnabled() && (!isNew || wasAsked)
        onPauseOrDispose {}
    }
    val isOff = !scene.data.settings.remind
    if (!isOff && !isSilent) return
    Column(modifier) {
        val text = scene.text(if (isOff) R.string.remind_off else R.string.set_remind_off)
        Txt(text, Modifier.padding(bottom = 10.dp), 15, color = colors.warn)
        val button = scene.text(if (isOff) R.string.remind_turn_on else R.string.set_remind_on)
        Button(button, Modifier.fillMaxWidth(), ButtonKind.SOFT, height = 48.dp) {
            if (isOff) {
                scene.actions.settings { copy(remind = true) }
            } else {
                val page = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                context.startActivity(page.putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            }
        }
    }
}

private const val PERMISSION = "android.permission.POST_NOTIFICATIONS"
