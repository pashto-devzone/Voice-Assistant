package com.example.domain.capability

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.StatFs
import com.example.domain.model.DeviceCapabilities
import com.example.domain.model.DeviceTier
import com.example.domain.model.StorageCheckResult
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

interface DeviceCapabilityChecker {
    fun inspect(): DeviceCapabilities
    fun checkStorage(requiredBytes: Long, safetyBufferBytes: Long = DEFAULT_STORAGE_BUFFER_BYTES): StorageCheckResult

    companion object {
        const val DEFAULT_STORAGE_BUFFER_BYTES: Long = 250L * 1024L * 1024L // 250 MiB OS headroom
    }
}

/**
 * Pure deterministic tier and chip classification rules so unit tests can verify every hardware
 * boundary without Android framework dependencies.
 *
 * Note on Android RAM reporting: ActivityManager.MemoryInfo.totalMem reports kernel-accessible
 * memory (excluding modem/GPU carveouts). Nominal 8 GB phones report ~7.1–7.8 GiB, and nominal
 * 6 GB phones report ~5.3–5.8 GiB. Thresholds reflect real-world ActivityManager values.
 */
object DeviceTierClassifier {
    private const val MIB = 1024L * 1024L
    const val HIGH_TIER_MIN_RAM_BYTES: Long = 7_100L * MIB   // ~7.1 GiB (8 GB nominal RAM)
    const val MEDIUM_TIER_MIN_RAM_BYTES: Long = 5_200L * MIB // ~5.2 GiB (6 GB nominal RAM)
    const val DECENT_CHIP_MIN_CORES: Int = 6

    fun classifyTier(totalRamBytes: Long): DeviceTier {
        return when {
            totalRamBytes >= HIGH_TIER_MIN_RAM_BYTES -> DeviceTier.HIGH
            totalRamBytes >= MEDIUM_TIER_MIN_RAM_BYTES -> DeviceTier.MEDIUM
            else -> DeviceTier.LOW
        }
    }

    fun hasDecentChip(
        totalRamBytes: Long,
        cpuCoreCount: Int,
        supportedAbis: List<String>
    ): Boolean {
        val is64Bit = supportedAbis.any { it.contains("64") }
        return is64Bit &&
            cpuCoreCount >= DECENT_CHIP_MIN_CORES &&
            totalRamBytes >= MEDIUM_TIER_MIN_RAM_BYTES
    }

    fun assessChip(
        totalRamBytes: Long,
        cpuCoreCount: Int,
        supportedAbis: List<String>
    ): String {
        val is64Bit = supportedAbis.any { it.contains("64") }
        val decent = hasDecentChip(totalRamBytes, cpuCoreCount, supportedAbis)
        return when {
            totalRamBytes >= HIGH_TIER_MIN_RAM_BYTES && decent ->
                "Strong 64-bit multi-core chip ($cpuCoreCount cores) — ready for 2B–4B quantized models."
            decent ->
                "Capable 64-bit multi-core chip ($cpuCoreCount cores) — well suited for 1.5B–2B models."
            !is64Bit ->
                "32-bit CPU architecture detected — constrained to lightweight local models."
            else ->
                "Entry-tier memory/CPU profile ($cpuCoreCount cores) — compact quantized models recommended."
        }
    }

    fun buildCapabilities(
        deviceModelName: String,
        totalRamBytes: Long,
        availableRamBytes: Long,
        freeStorageBytes: Long,
        totalStorageBytes: Long,
        supportedAbis: List<String>,
        sdkVersion: Int,
        androidRelease: String,
        cpuCoreCount: Int
    ): DeviceCapabilities {
        val tier = classifyTier(totalRamBytes)
        val decentChip = hasDecentChip(totalRamBytes, cpuCoreCount, supportedAbis)
        val chipAssessment = assessChip(totalRamBytes, cpuCoreCount, supportedAbis)
        val primaryAbi = supportedAbis.firstOrNull() ?: "unknown"
        val lowRamNotice = if (tier == DeviceTier.LOW) {
            DeviceTier.LOW_RAM_FRIENDLY_NOTICE
        } else {
            null
        }

        return DeviceCapabilities(
            deviceModelName = deviceModelName,
            totalRamBytes = totalRamBytes,
            availableRamBytes = availableRamBytes,
            freeStorageBytes = freeStorageBytes,
            totalStorageBytes = totalStorageBytes,
            cpuAbi = primaryAbi,
            supportedAbis = supportedAbis,
            sdkVersion = sdkVersion,
            androidRelease = androidRelease,
            cpuCoreCount = cpuCoreCount,
            hasDecentChip = decentChip,
            chipAssessment = chipAssessment,
            tier = tier,
            lowRamNotice = lowRamNotice
        )
    }

    fun evaluateStorage(
        freeStorageBytes: Long,
        requiredBytes: Long,
        safetyBufferBytes: Long = DeviceCapabilityChecker.DEFAULT_STORAGE_BUFFER_BYTES
    ): StorageCheckResult {
        val totalNeeded = requiredBytes + safetyBufferBytes
        return if (freeStorageBytes >= totalNeeded) {
            StorageCheckResult.Sufficient(
                freeBytes = freeStorageBytes,
                requiredBytes = totalNeeded,
                remainingAfterBytes = freeStorageBytes - totalNeeded
            )
        } else {
            StorageCheckResult.Insufficient(
                freeBytes = freeStorageBytes,
                requiredBytes = totalNeeded,
                shortfallBytes = totalNeeded - freeStorageBytes
            )
        }
    }
}

@Singleton
class SystemDeviceCapabilityChecker @Inject constructor(
    @ApplicationContext private val context: Context
) : DeviceCapabilityChecker {

    override fun inspect(): DeviceCapabilities {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)

        val storagePath = context.filesDir
        val statFs = StatFs(storagePath.absolutePath)
        val freeStorageBytes = statFs.availableBytes
        val totalStorageBytes = statFs.totalBytes

        val supportedAbis = Build.SUPPORTED_ABIS?.toList().orEmpty()
        val cpuCores = Runtime.getRuntime().availableProcessors().coerceAtLeast(1)
        val manufacturer = Build.MANUFACTURER?.trim().orEmpty()
        val model = Build.MODEL?.trim().orEmpty()
        val deviceModelName = listOf(manufacturer, model)
            .filter { it.isNotBlank() }
            .distinct()
            .joinToString(" ")
            .ifBlank { "Android Device" }

        return DeviceTierClassifier.buildCapabilities(
            deviceModelName = deviceModelName,
            totalRamBytes = memoryInfo.totalMem,
            availableRamBytes = memoryInfo.availMem,
            freeStorageBytes = freeStorageBytes,
            totalStorageBytes = totalStorageBytes,
            supportedAbis = supportedAbis,
            sdkVersion = Build.VERSION.SDK_INT,
            androidRelease = Build.VERSION.RELEASE ?: Build.VERSION.SDK_INT.toString(),
            cpuCoreCount = cpuCores
        )
    }

    override fun checkStorage(
        requiredBytes: Long,
        safetyBufferBytes: Long
    ): StorageCheckResult {
        val statFs = StatFs(context.filesDir.absolutePath)
        return DeviceTierClassifier.evaluateStorage(
            freeStorageBytes = statFs.availableBytes,
            requiredBytes = requiredBytes,
            safetyBufferBytes = safetyBufferBytes
        )
    }
}
