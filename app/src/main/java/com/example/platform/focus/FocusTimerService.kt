package com.example.platform.focus

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.firebase.FirestoreFolioRepository
import com.example.data.local.FolioDatabase
import com.example.data.model.FocusSessionEntity
import com.example.data.model.FocusStatus
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class FocusTimerRuntime(
    val status: FocusStatus = FocusStatus.READY,
    val goalActivity: String = "Sketch",
    val targetMinutes: Int = 15,
    val remainingSeconds: Int = 15 * 60
) {
    val formattedClock: String
        get() {
            val mins = remainingSeconds / 60
            val secs = remainingSeconds % 60
            return "%02d:%02d".format(Locale.US, mins, secs)
        }
}

class FocusTimerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var tickJob: Job? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ensureChannels()
        when (intent?.action) {
            ACTION_START -> {
                val mins = intent.getIntExtra(EXTRA_MINUTES, _runtime.value.targetMinutes).coerceIn(1, 60)
                val goal = intent.getStringExtra(EXTRA_GOAL) ?: _runtime.value.goalActivity
                startCountdown(goal, mins, mins * 60)
            }

            ACTION_PAUSE -> {
                tickJob?.cancel()
                _runtime.update { it.copy(status = FocusStatus.PAUSED) }
                updateOngoingNotification()
            }

            ACTION_RESUME -> {
                val cur = _runtime.value
                if (cur.remainingSeconds > 0) {
                    startCountdown(cur.goalActivity, cur.targetMinutes, cur.remainingSeconds)
                }
            }

            ACTION_RESET -> {
                tickJob?.cancel()
                val mins = intent.getIntExtra(EXTRA_MINUTES, _runtime.value.targetMinutes).coerceIn(1, 60)
                val goal = intent.getStringExtra(EXTRA_GOAL) ?: _runtime.value.goalActivity
                _runtime.value = FocusTimerRuntime(
                    status = FocusStatus.READY,
                    goalActivity = goal,
                    targetMinutes = mins,
                    remainingSeconds = mins * 60
                )
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startCountdown(goal: String, targetMinutes: Int, initialSeconds: Int) {
        tickJob?.cancel()
        _runtime.value = FocusTimerRuntime(
            status = FocusStatus.FOCUSING,
            goalActivity = goal,
            targetMinutes = targetMinutes,
            remainingSeconds = initialSeconds
        )

        val notification = buildOngoingNotification(_runtime.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                ONGOING_NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(ONGOING_NOTIF_ID, notification)
        }

        tickJob = serviceScope.launch {
            while (_runtime.value.remainingSeconds > 0 && _runtime.value.status == FocusStatus.FOCUSING) {
                delay(1000L)
                val next = (_runtime.value.remainingSeconds - 1).coerceAtLeast(0)
                _runtime.update { it.copy(remainingSeconds = next) }
                if (next == 0) {
                    onTimerFinished()
                } else {
                    updateOngoingNotification()
                }
            }
        }
    }

    private suspend fun onTimerFinished() {
        val finished = _runtime.value
        _runtime.update { it.copy(status = FocusStatus.DONE, remainingSeconds = 0) }

        // Persist completed session directly to offline Room database
        runCatching {
            FolioDatabase.getInstance(applicationContext).focusSessionDao().insert(
                FocusSessionEntity(
                    goalActivity = finished.goalActivity,
                    durationMinutes = finished.targetMinutes,
                    completedAt = System.currentTimeMillis()
                )
            )
        }

        // Sync completed session to Firestore when signed in with Google
        if (!Firebase.auth.currentUser?.uid.isNullOrBlank()) {
            runCatching {
                FirestoreFolioRepository(applicationContext).recordFocusSession(
                    goalActivity = finished.goalActivity,
                    durationMinutes = finished.targetMinutes
                )
            }
        }

        triggerCompletionHaptics()
        postCompletionNotification(finished.goalActivity, finished.targetMinutes)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun updateOngoingNotification() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = NotificationManagerCompat.from(this)
        manager.notify(ONGOING_NOTIF_ID, buildOngoingNotification(_runtime.value))
    }

    private fun buildOngoingNotification(state: FocusTimerRuntime): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            this, 501, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleAction = if (state.status == FocusStatus.FOCUSING) {
            val pi = PendingIntent.getService(
                this, 502,
                Intent(this, FocusTimerService::class.java).apply { action = ACTION_PAUSE },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            NotificationCompat.Action.Builder(0, "Pause", pi).build()
        } else {
            val pi = PendingIntent.getService(
                this, 503,
                Intent(this, FocusTimerService::class.java).apply { action = ACTION_RESUME },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            NotificationCompat.Action.Builder(0, "Resume", pi).build()
        }

        val resetPi = PendingIntent.getService(
            this, 504,
            Intent(this, FocusTimerService::class.java).apply { action = ACTION_RESET },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (state.status == FocusStatus.PAUSED) {
            "Paused · ${state.goalActivity}"
        } else {
            "Focusing · ${state.goalActivity}"
        }

        return NotificationCompat.Builder(this, CHANNEL_ONGOING)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText("${state.formattedClock} remaining")
            .setOngoing(state.status == FocusStatus.FOCUSING)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(contentPi)
            .addAction(toggleAction)
            .addAction(0, "Reset", resetPi)
            .build()
    }

    private fun postCompletionNotification(goal: String, minutes: Int) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) return

        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            this, 505, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_COMPLETE)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Focus Session Complete")
            .setContentText("You finished $minutes min of $goal in FOLIO.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        NotificationManagerCompat.from(this).notify(COMPLETE_NOTIF_ID, notification)
    }

    private fun triggerCompletionHaptics() {
        runCatching {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
                vm.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                vibrator.vibrate(
                    VibrationEffect.createWaveform(longArrayOf(0, 140, 90, 220), -1)
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(250L)
            }
        }
    }

    private fun ensureChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val ongoing = NotificationChannel(
                CHANNEL_ONGOING,
                getString(R.string.notif_focus_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_focus_channel_desc)
            }
            val complete = NotificationChannel(
                CHANNEL_COMPLETE,
                "Focus Completed",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                enableVibration(true)
            }
            manager.createNotificationChannel(ongoing)
            manager.createNotificationChannel(complete)
        }
    }

    override fun onDestroy() {
        tickJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ONGOING = "folio_focus_ongoing"
        private const val CHANNEL_COMPLETE = "folio_focus_complete"
        private const val ONGOING_NOTIF_ID = 5001
        private const val COMPLETE_NOTIF_ID = 5002

        const val ACTION_START = "com.example.folio.FOCUS_START"
        const val ACTION_PAUSE = "com.example.folio.FOCUS_PAUSE"
        const val ACTION_RESUME = "com.example.folio.FOCUS_RESUME"
        const val ACTION_RESET = "com.example.folio.FOCUS_RESET"

        const val EXTRA_MINUTES = "extra_minutes"
        const val EXTRA_GOAL = "extra_goal"

        private val _runtime = MutableStateFlow(FocusTimerRuntime())
        val runtimeFlow: StateFlow<FocusTimerRuntime> = _runtime.asStateFlow()

        fun syncIdleConfig(goalActivity: String, minutes: Int) {
            val cur = _runtime.value
            if (cur.status == FocusStatus.READY || cur.status == FocusStatus.DONE) {
                _runtime.value = FocusTimerRuntime(
                    status = FocusStatus.READY,
                    goalActivity = goalActivity,
                    targetMinutes = minutes.coerceIn(1, 60),
                    remainingSeconds = minutes.coerceIn(1, 60) * 60
                )
            }
        }

        fun start(context: Context, goalActivity: String, minutes: Int) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_GOAL, goalActivity)
                putExtra(EXTRA_MINUTES, minutes.coerceIn(1, 60))
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun pause(context: Context) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_PAUSE
            }
            context.startService(intent)
        }

        fun resume(context: Context) {
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_RESUME
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun reset(context: Context, goalActivity: String, minutes: Int) {
            _runtime.value = FocusTimerRuntime(
                status = FocusStatus.READY,
                goalActivity = goalActivity,
                targetMinutes = minutes.coerceIn(1, 60),
                remainingSeconds = minutes.coerceIn(1, 60) * 60
            )
            val intent = Intent(context, FocusTimerService::class.java).apply {
                action = ACTION_RESET
                putExtra(EXTRA_GOAL, goalActivity)
                putExtra(EXTRA_MINUTES, minutes.coerceIn(1, 60))
            }
            runCatching { context.startService(intent) }
        }
    }
}
