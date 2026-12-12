package com.example

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.example.data.download.DownloadNotificationHelper
import com.example.data.download.ModelDownloadManager
import com.example.service.VoiceListeningCoordinator
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class VoiceAgentApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var notificationHelper: DownloadNotificationHelper

    @Inject
    lateinit var modelDownloadManager: ModelDownloadManager

    @Inject
    lateinit var listeningCoordinator: VoiceListeningCoordinator

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        notificationHelper.ensureChannelCreated()
        appScope.launch {
            modelDownloadManager.reconcileOnStartup()
            listeningCoordinator.startAutoObserveAndBootCheck()
        }
    }
}
