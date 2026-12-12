package com.example.domain.model

import kotlinx.serialization.Serializable

@Serializable
enum class DeviceTier(
    val displayTitle: String,
    val recommendedLlmSummary: String,
    val targetParameterRange: String
) {
    HIGH(
        displayTitle = "High Performance",
        recommendedLlmSummary = "2B–4B quantized language model",
        targetParameterRange = "2B–4B INT4"
    ),
    MEDIUM(
        displayTitle = "Balanced",
        recommendedLlmSummary = "1.5B–2B quantized language model",
        targetParameterRange = "1.5B–2B INT4"
    ),
    LOW(
        displayTitle = "Compact",
        recommendedLlmSummary = "0.5B–1B quantized language model",
        targetParameterRange = "0.5B–1B INT4"
    );

    companion object {
        const val LOW_RAM_FRIENDLY_NOTICE =
            "Your device has limited memory, so the assistant may respond a little slower. Everything still works."
    }
}
