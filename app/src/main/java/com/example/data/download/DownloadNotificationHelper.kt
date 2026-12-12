package com.example.data.download

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.ForegroundInfo
import com.example.MainActivity
import com.example.R
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DownloadNotificationHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun ensureChannelCreated() {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val existing = manager.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                context.getString(R.string.notification_channel_downloads_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = context.getString(R.string.notification_channel_downloads_desc)
                setShowBadge(false)
            }
            manager.createNotificationChannel(channel)
        }
    }

    fun createForegroundInfo(
        modelId: String,
        modelName: String,
        bytesDownloaded: Long,
        totalBytes: Long,
        indeterminate: Boolean = false,
        verifying: Boolean = false
    ): ForegroundInfo {
        ensureChannelCreated()
        val notification = buildProgressNotification(
            modelId = modelId,
            modelName = modelName,
            bytesDownloaded = bytesDownloaded,
            totalBytes = totalBytes,
            indeterminate = indeterminate,
            verifying = verifying
        )
        val notificationId = notificationIdFor(modelId)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ForegroundInfo(
                notificationId,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            ForegroundInfo(notificationId, notification)
        }
    }

    fun updateProgress(
        modelId: String,
        modelName: String,
        bytesDownloaded: Long,
        totalBytes: Long,
        verifying: Boolean = false
    ) {
        if (!canPostNotifications()) return
        ensureChannelCreated()
        val notification = buildProgressNotification(
            modelId = modelId,
            modelName = modelName,
            bytesDownloaded = bytesDownloaded,
            totalBytes = totalBytes,
            indeterminate = totalBytes <= 0L || verifying,
            verifying = verifying
        )
        NotificationManagerCompat.from(context).notify(notificationIdFor(modelId), notification)
    }

    fun showCompleted(modelId: String, modelName: String) {
        if (!canPostNotifications()) return
        ensureChannelCreated()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(context.getString(R.string.notification_complete_title, modelName))
            .setContentText(context.getString(R.string.notification_complete_text))
            .setAutoCancel(true)
            .setContentIntent(launchAppPendingIntent())
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        NotificationManagerCompat.from(context).notify(notificationIdFor(modelId), notification)
    }

    fun showFailed(modelId: String, modelName: String, reason: String) {
        if (!canPostNotifications()) return
        ensureChannelCreated()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(context.getString(R.string.notification_failed_title, modelName))
            .setContentText(reason)
            .setStyle(NotificationCompat.BigTextStyle().bigText(reason))
            .setAutoCancel(true)
            .setContentIntent(launchAppPendingIntent())
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        NotificationManagerCompat.from(context).notify(notificationIdFor(modelId), notification)
    }

    fun cancelNotification(modelId: String) {
        NotificationManagerCompat.from(context).cancel(notificationIdFor(modelId))
    }

    private fun buildProgressNotification(
        modelId: String,
        modelName: String,
        bytesDownloaded: Long,
        totalBytes: Long,
        indeterminate: Boolean,
        verifying: Boolean
    ): Notification {
        val percent = if (totalBytes > 0L) {
            ((bytesDownloaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
        } else {
            0
        }

        val title = if (verifying) {
            context.getString(R.string.notification_verifying_title, modelName)
        } else {
            context.getString(R.string.notification_downloading_title, modelName)
        }

        val contentText = if (verifying) {
            context.getString(R.string.notification_verifying_text)
        } else if (totalBytes > 0L) {
            "$percent% • ${com.example.domain.util.ByteFormatter.formatBytes(bytesDownloaded)} / ${
                com.example.domain.util.ByteFormatter.formatBytes(totalBytes)
            }"
        } else {
            com.example.domain.util.ByteFormatter.formatBytes(bytesDownloaded)
        }

        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(contentText)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(launchAppPendingIntent())
            .setProgress(100, percent, indeterminate)

        if (!verifying) {
            builder.addAction(
                0,
                context.getString(R.string.notification_action_pause),
                actionPendingIntent(modelId, ACTION_PAUSE)
            )
            builder.addAction(
                0,
                context.getString(R.string.notification_action_cancel),
                actionPendingIntent(modelId, ACTION_CANCEL)
            )
        }

        return builder.build()
    }

    private fun launchAppPendingIntent(): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun actionPendingIntent(modelId: String, action: String): PendingIntent {
        val intent = Intent(context, DownloadActionReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_MODEL_ID, modelId)
        }
        val requestCode = (modelId + action).hashCode()
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun canPostNotifications(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun notificationIdFor(modelId: String): Int = 4000 + (modelId.hashCode() and 0x0FFF)

    companion object {
        const val CHANNEL_ID = "voice_agent_model_downloads"
        const val ACTION_PAUSE = "com.example.action.PAUSE_MODEL_DOWNLOAD"
        const val ACTION_CANCEL = "com.example.action.CANCEL_MODEL_DOWNLOAD"
        const val EXTRA_MODEL_ID = "extra_model_id"
    }
}
