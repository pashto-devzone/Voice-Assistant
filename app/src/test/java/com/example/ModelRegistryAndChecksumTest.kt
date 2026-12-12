package com.example

import com.example.data.download.ChecksumResult
import com.example.data.download.Sha256Verifier
import com.example.data.registry.ModelRegistryRepository
import com.example.domain.capability.DeviceTierClassifier
import com.example.domain.model.DeviceTier
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ModelRegistryAndChecksumTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private val repository = ModelRegistryRepository(
        Json {
            ignoreUnknownKeys = true
            isLenient = true
        }
    )

    @Test
    fun `registry loads LLM models across all tiers and recommends per tier`() {
        val highLlm = repository.recommendedLlmForTier(DeviceTier.HIGH)
        val mediumLlm = repository.recommendedLlmForTier(DeviceTier.MEDIUM)
        val lowLlm = repository.recommendedLlmForTier(DeviceTier.LOW)

        assertEquals(DeviceTier.HIGH, highLlm.tier)
        assertEquals(DeviceTier.MEDIUM, mediumLlm.tier)
        assertEquals(DeviceTier.LOW, lowLlm.tier)
    }

    @Test
    fun `registry recommends matching Vosk model for English and Urdu`() {
        val enVosk = repository.recommendedVoskForLanguage("en")
        val urVosk = repository.recommendedVoskForLanguage("ur")

        assertEquals("en", enVosk.languageCode)
        assertEquals("ur", urVosk.languageCode)
    }

    @Test
    fun `exceedsDeviceRam detects heavy model on low RAM device`() {
        val lowCaps = DeviceTierClassifier.buildCapabilities(
            deviceModelName = "Compact Phone",
            totalRamBytes = 4L * 1024L * 1024L * 1024L,
            availableRamBytes = 1500L * 1024L * 1024L,
            freeStorageBytes = 32L * 1024L * 1024L * 1024L,
            totalStorageBytes = 64L * 1024L * 1024L * 1024L,
            supportedAbis = listOf("arm64-v8a"),
            sdkVersion = 33,
            androidRelease = "13",
            cpuCoreCount = 8
        )

        val highModel = repository.recommendedLlmForTier(DeviceTier.HIGH)
        val lowModel = repository.recommendedLlmForTier(DeviceTier.LOW)

        assertTrue(repository.exceedsDeviceRam(highModel, lowCaps))
        assertFalse(repository.exceedsDeviceRam(lowModel, lowCaps))
    }

    @Test
    fun `Sha256Verifier verifies matching file digest and rejects mismatch`() {
        val file = tempFolder.newFile("sample_model.bin")
        file.writeText("voice-agent-offline-weights")

        val actualHash = Sha256Verifier.computeSha256(file)
        assertTrue(Sha256Verifier.verify(file, actualHash) is ChecksumResult.Verified)
        assertTrue(
            Sha256Verifier.verify(file, "0".repeat(64)) is ChecksumResult.Mismatch
        )
        assertTrue(
            Sha256Verifier.verify(file, "REPLACE_WITH_SHA256") is ChecksumResult.NotConfigured
        )
    }
}
