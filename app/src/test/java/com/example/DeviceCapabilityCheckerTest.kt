package com.example

import com.example.domain.capability.DeviceTierClassifier
import com.example.domain.model.DeviceTier
import com.example.domain.model.StorageCheckResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceCapabilityCheckerTest {

    private val gib = 1024L * 1024L * 1024L
    private val mib = 1024L * 1024L

    @Test
    fun `8GB nominal RAM classifies as HIGH tier with no low-RAM notice`() {
        // Real 8 GB Android device reports ~7.4 GiB in ActivityManager.totalMem
        val caps = DeviceTierClassifier.buildCapabilities(
            deviceModelName = "Pixel 8",
            totalRamBytes = 7_500L * mib,
            availableRamBytes = 3_800L * mib,
            freeStorageBytes = 40L * gib,
            totalStorageBytes = 128L * gib,
            supportedAbis = listOf("arm64-v8a", "armeabi-v7a"),
            sdkVersion = 35,
            androidRelease = "15",
            cpuCoreCount = 8
        )

        assertEquals(DeviceTier.HIGH, caps.tier)
        assertTrue(caps.hasDecentChip)
        assertNull(caps.lowRamNotice)
    }

    @Test
    fun `6GB nominal RAM classifies as MEDIUM tier with decent chip`() {
        // Real 6 GB Android device reports ~5.5 GiB in ActivityManager.totalMem
        val caps = DeviceTierClassifier.buildCapabilities(
            deviceModelName = "Galaxy A54",
            totalRamBytes = 5_500L * mib,
            availableRamBytes = 2_400L * mib,
            freeStorageBytes = 32L * gib,
            totalStorageBytes = 128L * gib,
            supportedAbis = listOf("arm64-v8a"),
            sdkVersion = 34,
            androidRelease = "14",
            cpuCoreCount = 8
        )

        assertEquals(DeviceTier.MEDIUM, caps.tier)
        assertTrue(caps.hasDecentChip)
        assertNull(caps.lowRamNotice)
    }

    @Test
    fun `4GB RAM classifies as LOW tier and attaches friendly low-RAM notice`() {
        val caps = DeviceTierClassifier.buildCapabilities(
            deviceModelName = "Budget Phone",
            totalRamBytes = 3_700L * mib,
            availableRamBytes = 1_400L * mib,
            freeStorageBytes = 16L * gib,
            totalStorageBytes = 64L * gib,
            supportedAbis = listOf("arm64-v8a"),
            sdkVersion = 31,
            androidRelease = "12",
            cpuCoreCount = 8
        )

        assertEquals(DeviceTier.LOW, caps.tier)
        assertFalse(caps.hasDecentChip)
        assertNotNull(caps.lowRamNotice)
        assertEquals(DeviceTier.LOW_RAM_FRIENDLY_NOTICE, caps.lowRamNotice)
    }

    @Test
    fun `32-bit device with 6GB RAM is not marked as decent chip`() {
        val decent = DeviceTierClassifier.hasDecentChip(
            totalRamBytes = 6L * gib,
            cpuCoreCount = 8,
            supportedAbis = listOf("armeabi-v7a")
        )
        assertFalse(decent)
    }

    @Test
    fun `storage check returns Insufficient with exact shortfall when free space is too low`() {
        val requiredModelBytes = 1_500L * mib
        val bufferBytes = 250L * mib
        val freeBytes = 1_200L * mib

        val result = DeviceTierClassifier.evaluateStorage(
            freeStorageBytes = freeBytes,
            requiredBytes = requiredModelBytes,
            safetyBufferBytes = bufferBytes
        )

        assertTrue(result is StorageCheckResult.Insufficient)
        val insufficient = result as StorageCheckResult.Insufficient
        assertEquals(1_750L * mib, insufficient.requiredBytes)
        assertEquals(550L * mib, insufficient.shortfallBytes)
    }

    @Test
    fun `storage check returns Sufficient when free space covers model plus buffer`() {
        val requiredModelBytes = 700L * mib
        val bufferBytes = 250L * mib
        val freeBytes = 2_000L * mib

        val result = DeviceTierClassifier.evaluateStorage(
            freeStorageBytes = freeBytes,
            requiredBytes = requiredModelBytes,
            safetyBufferBytes = bufferBytes
        )

        assertTrue(result is StorageCheckResult.Sufficient)
        val sufficient = result as StorageCheckResult.Sufficient
        assertEquals(1_050L * mib, sufficient.remainingAfterBytes)
    }
}
