package com.example.platform.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.data.local.SettingsDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()
        val appContext = context.applicationContext
        val extraTitle = intent.getStringExtra(ReminderScheduler.EXTRA_TITLE)
        val extraMsg = intent.getStringExtra(ReminderScheduler.EXTRA_MESSAGE)

        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = SettingsDataStore(appContext).getSettingsOnce()
                val title = extraTitle ?: settings.notifTitle
                val msg = extraMsg ?: settings.notifMsg
                ReminderScheduler.postReminderNotification(appContext, title, msg)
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
