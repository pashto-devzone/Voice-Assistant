# Voice Agent

An offline, on-device Android voice assistant built with Jetpack Compose, Material 3, Hilt, Room, DataStore, WorkManager, Vosk STT, MediaPipe LLM Inference (behind `LocalLlmRuntime` for swappable `llama.cpp`), `AccessibilityService` automation, and Google Play Billing.

## Required Configuration Before Publishing / Live Model Downloads

1. **Offline Model Hosting & SHA-256 Checksums**
   Edit `/app/src/main/java/com/example/config/ModelRegistryConfig.kt`:
   - Set `LLM_BASE_URL` and `VOSK_BASE_URL` to your HTTPS CDN or release mirror.
   - Replace each `sha256` placeholder in `MODEL_REGISTRY_JSON` with the real lowercase 64-character SHA-256 digest of the hosted model file.
   - Supported languages (`en`, `ur`, `ar`, `hi`, `es`) can be extended in `SUPPORTED_SPEECH_LANGUAGES`.

2. **Google Play Billing Subscription IDs**
   Edit `/app/src/main/java/com/example/config/BillingConfig.kt`:
   - Set `SUB_MONTHLY_PRODUCT_ID`, `SUB_YEARLY_PRODUCT_ID`, and `FREE_TRIAL_OFFER_TAG` to match your Google Play Console subscription products and base plans/offers.
