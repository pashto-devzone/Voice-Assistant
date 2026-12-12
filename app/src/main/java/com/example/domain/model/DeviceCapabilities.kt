package com.example.domain.model

data class DeviceCapabilities(
    val deviceModelName: String,
    val totalRamBytes: Long,
    val availableRamBytes: Long,
    val freeStorageBytes: Long,
    val totalStorageBytes: Long,
    val cpuAbi: String,
    val supportedAbis: List<String>,
    val sdkVersion: Int,
    val androidRelease: String,
    val cpuCoreCount: Int,
    val hasDecentChip: Boolean,
    val chipAssessment: String,
    val tier: DeviceTier,
    val lowRamNotice: String?
) {
    val totalRamMb: Long get() = totalRamBytes / BYTES_PER_MIB
    val availableRamMb: Long get() = availableRamBytes / BYTES_PER_MIB
    val is64Bit: Boolean get() = supportedAbis.any { it.contains("64") }

    companion object {
        const val BYTES_PER_MIB = 1024L * 1024L
    }
}

sealed interface StorageCheckResult {
    data class Sufficient(
        val freeBytes: Long,
        val requiredBytes: Long,
        val remainingAfterBytes: Long
    ) : StorageCheckResult

    data class Insufficient(
        val freeBytes: Long,
        val requiredBytes: Long,
        val shortfallBytes: Long
    ) : StorageCheckResult
}
