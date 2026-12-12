package com.example.automation

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.local.db.AgentDao
import com.example.domain.agent.AgentLoopOrchestrator
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject

@HiltWorker
class ScheduledTaskWorker @AssistedInject constructor(
    @Assisted appContext: Context,
    @Assisted workerParams: WorkerParameters,
    private val agentDao: AgentDao,
    private val taskScheduler: TaskScheduler,
    private val orchestrator: AgentLoopOrchestrator
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val taskId = inputData.getLong(KEY_TASK_ID, -1L)
        if (taskId <= 0L) return Result.failure()

        val task = agentDao.getScheduledTask(taskId) ?: return Result.success()
        if (!task.isEnabled) return Result.success()

        val outcome = orchestrator.executeCommand(
            rawCommand = task.commandText,
            sourceLabel = "Scheduled (${task.triggerType})"
        )

        agentDao.updateTaskExecution(
            id = task.id,
            runMs = System.currentTimeMillis(),
            status = outcome
        )

        if (task.triggerType == "TIME") {
            if (task.recurrence == "ONCE") {
                agentDao.setTaskEnabled(task.id, false)
            } else {
                taskScheduler.registerTrigger(task)
            }
        }

        return Result.success()
    }

    companion object {
        const val KEY_TASK_ID = "key_task_id"
    }
}
