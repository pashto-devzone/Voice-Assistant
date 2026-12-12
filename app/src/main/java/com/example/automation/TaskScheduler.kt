package com.example.automation

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.Constraints
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.data.local.db.AgentDao
import com.example.data.local.db.ScheduledTaskEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.Calendar
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class TaskScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val alarmManager: AlarmManager,
    private val workManager: WorkManager,
    private val agentDao: AgentDao
) {
    suspend fun scheduleTask(task: ScheduledTaskEntity): Long {
        val id = agentDao.upsertScheduledTask(task)
        val saved = task.copy(id = id)
        if (saved.isEnabled) {
            registerTrigger(saved)
        } else {
            cancelTrigger(id)
        }
        return id
    }

    suspend fun setTaskEnabled(task: ScheduledTaskEntity, enabled: Boolean) {
        agentDao.setTaskEnabled(task.id, enabled)
        if (enabled) {
            registerTrigger(task.copy(isEnabled = true))
        } else {
            cancelTrigger(task.id)
        }
    }

    suspend fun deleteTask(taskId: Long) {
        cancelTrigger(taskId)
        agentDao.deleteScheduledTask(taskId)
    }

    suspend fun rescheduleAllEnabled() {
        agentDao.getEnabledScheduledTasks().forEach { registerTrigger(it) }
    }

    fun registerTrigger(task: ScheduledTaskEntity) {
        when (task.triggerType) {
            "TIME" -> scheduleExactOrInexactAlarm(task)
            "CHARGING" -> scheduleConstraintWork(task, requiresCharging = true, requiresWifi = false)
            "WIFI_CONNECTED" -> scheduleConstraintWork(task, requiresCharging = false, requiresWifi = true)
            // APP_OPENED is handled live via AccessibilityBridge.appOpenedEvents
        }
    }

    private fun scheduleExactOrInexactAlarm(task: ScheduledTaskEntity) {
        val triggerMs = nextTriggerTimeMillis(task.hour24, task.minute)
        val pendingIntent = alarmPendingIntent(task.id)
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            alarmManager.canScheduleExactAlarms()
        } else {
            true
        }
        if (canExact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pendingIntent)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pendingIntent)
        }
    }

    private fun scheduleConstraintWork(
        task: ScheduledTaskEntity,
        requiresCharging: Boolean,
        requiresWifi: Boolean
    ) {
        val constraints = Constraints.Builder()
            .setRequiresCharging(requiresCharging)
            .setRequiredNetworkType(if (requiresWifi) NetworkType.UNMETERED else NetworkType.NOT_REQUIRED)
            .build()

        val request = OneTimeWorkRequestBuilder<ScheduledTaskWorker>()
            .setConstraints(constraints)
            .setInputData(Data.Builder().putLong(ScheduledTaskWorker.KEY_TASK_ID, task.id).build())
            .build()

        workManager.enqueueUniqueWork(
            "scheduled_trigger_${task.id}",
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    fun cancelTrigger(taskId: Long) {
        alarmManager.cancel(alarmPendingIntent(taskId))
        workManager.cancelUniqueWork("scheduled_trigger_$taskId")
    }

    private fun alarmPendingIntent(taskId: Long): PendingIntent {
        val intent = Intent(context, ScheduleAlarmReceiver::class.java).apply {
            action = ACTION_RUN_SCHEDULED_TASK
            putExtra(EXTRA_TASK_ID, taskId)
        }
        return PendingIntent.getBroadcast(
            context,
            taskId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun nextTriggerTimeMillis(hour24: Int, minute: Int): Long {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour24)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
            if (before(now)) {
                add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        return target.timeInMillis
    }

    companion object {
        const val ACTION_RUN_SCHEDULED_TASK = "com.example.action.RUN_SCHEDULED_TASK"
        const val EXTRA_TASK_ID = "extra_task_id"
    }
}
