package com.example.data.download

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class DownloadActionReceiver : BroadcastReceiver() {

    @Inject
    lateinit var downloadManager: ModelDownloadManager

    override fun onReceive(context: Context, intent: Intent) {
        val modelId = intent.getStringExtra(DownloadNotificationHelper.EXTRA_MODEL_ID) ?: return
        val pendingResult = goAsync()
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        scope.launch {
            try {
                when (intent.action) {
                    DownloadNotificationHelper.ACTION_PAUSE -> downloadManager.pauseDownload(modelId)
                    DownloadNotificationHelper.ACTION_CANCEL -> downloadManager.cancelDownload(modelId)
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
