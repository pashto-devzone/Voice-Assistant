package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.prefs.UserPreferencesRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class VoiceListeningService : Service() {

    @Inject
    lateinit var coordinator: VoiceListeningCoordinator

    @Inject
    lateinit var preferencesRepository: UserPreferencesRepository

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var stickyAlwaysOn = true

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stickyAlwaysOn = false
                serviceScope.launch {
                    coordinator.stopEngineSession()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
                return START_NOT_STICKY
            }

            else -> {
                serviceScope.launch {
                    val prefs = preferencesRepository.getSnapshot()
                    stickyAlwaysOn = intent?.getBooleanExtra(
                        EXTRA_ALWAYS_ON,
                        prefs.alwaysRunInBackground
                    ) ?: prefs.alwaysRunInBackground

                    val useWakeWord = intent?.getBooleanExtra(
                        EXTRA_WAKE_WORD,
                        prefs.wakeWordEnabled || stickyAlwaysOn
                    ) ?: (prefs.wakeWordEnabled || stickyAlwaysOn)

                    val agentName = prefs.wakeWordPhrase.ifBlank { "Agent" }
                    startForegroundCompat(buildNotification(useWakeWord, stickyAlwaysOn, agentName))

                    val result = coordinator.startEngineSession(useWakeWord)
                    if (result.isFailure) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                }
                return if (stickyAlwaysOn) START_STICKY else START_NOT_STICKY
            }
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun buildNotification(
        useWakeWord: Boolean,
        alwaysOn: Boolean,
        agentName: String
    ): Notification {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_listening_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notification_channel_listening_desc)
            }
            manager.createNotificationChannel(channel)
        }

        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, VoiceListeningService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = when {
            alwaysOn && useWakeWord -> "Say \"$agentName\" anytime (Always On)"
            useWakeWord -> "Waiting for \"$agentName\"…"
            else -> "Listening offline…"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_mic)
            .setContentTitle(agentName)
            .setContentText(contentText)
            .setOngoing(true)
            .setContentIntent(openAppIntent)
            .addAction(0, "Stop", stopIntent)
            .build()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.example.service.ACTION_START_LISTENING"
        const val ACTION_STOP = "com.example.service.ACTION_STOP_LISTENING"
        const val EXTRA_WAKE_WORD = "extra_wake_word"
        const val EXTRA_ALWAYS_ON = "extra_always_on"
        private const val CHANNEL_ID = "voice_agent_listening"
        private const val NOTIFICATION_ID = 5001
    }
}
