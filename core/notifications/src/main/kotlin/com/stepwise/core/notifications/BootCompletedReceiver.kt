package com.stepwise.core.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.stepwise.domain.repository.AuthRepository
import com.stepwise.domain.usecase.RescheduleAllRemindersUseCase
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import javax.inject.Inject

/**
 * `AlarmManager` alarms never survive a device reboot (`ADR-019` point 4) - this re-arms every
 * live [com.stepwise.core.model.Reminder] the signed-in user owns once the device comes back up.
 * A no-op when nobody is signed in (e.g. a fresh install, or a user who signed out before
 * rebooting) - there is nothing to re-arm.
 */
@AndroidEntryPoint
class BootCompletedReceiver : BroadcastReceiver() {
    @Inject
    lateinit var authRepository: AuthRepository

    @Inject
    lateinit var rescheduleAllRemindersUseCase: RescheduleAllRemindersUseCase

    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            val userId = authRepository.observeUserId().first() ?: return@launch
            rescheduleAllRemindersUseCase.execute(userId, TimeZone.currentSystemDefault())
        }
    }
}
