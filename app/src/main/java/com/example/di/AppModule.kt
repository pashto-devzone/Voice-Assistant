package com.example.di

import android.app.AlarmManager
import android.content.Context
import androidx.room.Room
import androidx.work.WorkManager
import com.example.data.llm.LocalLlmEngineCoordinator
import com.example.data.local.db.AgentDao
import com.example.data.local.db.ModelDownloadDao
import com.example.data.local.db.VoiceAgentDatabase
import com.example.data.speech.VoskSpeechEngine
import com.example.domain.capability.DeviceCapabilityChecker
import com.example.domain.capability.SystemDeviceCapabilityChecker
import com.example.domain.llm.LocalLlmRuntime
import com.example.domain.speech.SpeechRecognitionEngine
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import java.util.concurrent.TimeUnit
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class CapabilityBindingsModule {
    @Binds
    @Singleton
    abstract fun bindDeviceCapabilityChecker(
        impl: SystemDeviceCapabilityChecker
    ): DeviceCapabilityChecker

    @Binds
    @Singleton
    abstract fun bindLocalLlmRuntime(
        impl: LocalLlmEngineCoordinator
    ): LocalLlmRuntime

    @Binds
    @Singleton
    abstract fun bindSpeechRecognitionEngine(
        impl: VoskSpeechEngine
    ): SpeechRecognitionEngine
}

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideJson(): Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        prettyPrint = true
    }

    @Provides
    @Singleton
    fun provideOkHttpClient(): OkHttpClient {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.HEADERS
        }
        return OkHttpClient.Builder()
            .connectTimeout(30, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .addInterceptor(logging)
            .build()
    }

    @Provides
    @Singleton
    fun provideVoiceAgentDatabase(
        @ApplicationContext context: Context
    ): VoiceAgentDatabase {
        return Room.databaseBuilder(
            context,
            VoiceAgentDatabase::class.java,
            "voice_agent.db"
        ).fallbackToDestructiveMigration(dropAllTables = true).build()
    }

    @Provides
    fun provideModelDownloadDao(db: VoiceAgentDatabase): ModelDownloadDao = db.modelDownloadDao()

    @Provides
    fun provideAgentDao(db: VoiceAgentDatabase): AgentDao = db.agentDao()

    @Provides
    @Singleton
    fun provideWorkManager(@ApplicationContext context: Context): WorkManager =
        WorkManager.getInstance(context)

    @Provides
    @Singleton
    fun provideAlarmManager(@ApplicationContext context: Context): AlarmManager =
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
}
