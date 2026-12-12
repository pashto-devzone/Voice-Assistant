package com.example.automation

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.service.VoiceListeningCoordinator
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class ScheduleAlarmReceiver : BroadcastReceiver() {

    @Inject
    lateinit var workManager: WorkManager

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(TaskScheduler.EXTRA_TASK_ID, -1L)
        if (taskId <= 0L) return

        val request = OneTimeWorkRequestBuilder<ScheduledTaskWorker>()
            .setInputData(Data.Builder().putLong(ScheduledTaskWorker.KEY_TASK_ID, taskId).build())
            .build()
        workManager.enqueue(request)
    }
}

@AndroidEntryPoint
class SystemTriggerReceiver : BroadcastReceiver() {

    @Inject
    lateinit var taskScheduler: TaskScheduler

    @Inject
    lateinit var listeningCoordinator: VoiceListeningCoordinator

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            val pending = goAsync()
            CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
                try {
                    taskScheduler.rescheduleAllEnabled()
                    listeningCoordinator.ensureBackgroundListeningIfEnabled()
                } finally {
                    pending.finish()
                }
            }
        }
    }
}
