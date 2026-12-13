package com.example.platform.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.SettingsDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = SettingsDataStore(appContext).getSettingsOnce()
                if (settings.notifEnabled) {
                    ReminderScheduler.scheduleDaily(
                        context = appContext,
                        hour12 = settings.notifHour,
                        minute = settings.notifMin,
                        amPm = settings.notifAmPm,
                        title = settings.notifTitle,
                        message = settings.notifMsg
                    )
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
