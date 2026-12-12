package com.example.ui.i18n

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.LayoutDirection
import java.util.Locale

@Immutable
data class AppStrings(
    val languageCode: String,
    val isRtl: Boolean,
    val navAssistant: String,
    val navRoutines: String,
    val navModels: String,
    val navSettings: String,
    val onboardingTitle: String,
    val onboardingPickLanguage: String,
    val onboardingDeviceReady: String,
    val onboardingDownloadBundle: String,
    val onboardingContinue: String,
    val onboardingSkip: String,
    val assistantReady: String,
    val assistantSetupNeeded: String,
    val assistantListening: String,
    val assistantHint: String,
    val assistantStop: String,
    val assistantEmptyTitle: String,
    val routinesTabScheduled: String,
    val routinesTabRoutines: String,
    val routinesTabHistory: String,
    val modelsTitle: String,
    val settingsTitle: String,
    val settingsLanguageVoice: String,
    val settingsPhoneControl: String,
    val settingsStorageDevice: String,
    val settingsSubscription: String,
    val settingsBackup: String,
    val settingsPrivacyPolicy: String,
    val settingsAbout: String
) {
    val layoutDirection: LayoutDirection
        get() = if (isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr

    val locale: Locale
        get() = Locale.forLanguageTag(languageCode)

    companion object {
        fun forLanguage(code: String): AppStrings = when (code.lowercase()) {
            "ur" -> UrduStrings
            "ar" -> ArabicStrings
            else -> EnglishStrings
        }

        fun fluentResponseInstruction(
            languageCode: String,
            agentName: String = "Agent",
            userName: String = ""
        ): String {
            val langRule = when (languageCode.lowercase()) {
                "ur" -> "Respond naturally and fluently in clear Urdu (اردو)."
                "ar" -> "Respond naturally and fluently in clear Arabic (العربية)."
                "hi" -> "Respond naturally and fluently in clear Hindi (हिन्दी)."
                "es" -> "Respond naturally and fluently in clear Spanish (Español)."
                else -> "Respond naturally and concisely in clear English."
            }
            val cleanAgent = agentName.trim().ifBlank { "Agent" }
            val cleanUser = userName.trim()
            val identityRule = if (cleanUser.isNotBlank()) {
                "Your name is $cleanAgent. Address the user as $cleanUser."
            } else {
                "Your name is $cleanAgent."
            }
            return "$identityRule $langRule"
        }

        fun wakeGreeting(languageCode: String, userName: String): String {
            val name = userName.trim()
            return when (languageCode.lowercase()) {
                "ur" -> if (name.isNotBlank()) "جی $name، فرمائیے؟" else "جی، فرمائیے؟"
                "ar" -> if (name.isNotBlank()) "نعم $name؟" else "نعم؟"
                "hi" -> if (name.isNotBlank()) "जी $name?" else "जी?"
                "es" -> if (name.isNotBlank()) "¿Sí, $name?" else "¿Sí?"
                else -> if (name.isNotBlank()) "Yes, $name?" else "Yes?"
            }
        }

        fun personalizeReply(reply: String, userName: String): String {
            val cleanUser = userName.trim()
            if (cleanUser.isBlank() || reply.contains(cleanUser, ignoreCase = true)) {
                return reply
            }
            return "$cleanUser, $reply"
        }
    }
}

val EnglishStrings = AppStrings(
    languageCode = "en",
    isRtl = false,
    navAssistant = "Assistant",
    navRoutines = "Routines",
    navModels = "Models",
    navSettings = "Settings",
    onboardingTitle = "Voice Agent",
    onboardingPickLanguage = "Choose your language",
    onboardingDeviceReady = "Recommended for your phone",
    onboardingDownloadBundle = "Download Voice & AI",
    onboardingContinue = "Start Assistant",
    onboardingSkip = "Skip for now",
    assistantReady = "Offline ready",
    assistantSetupNeeded = "Models needed",
    assistantListening = "Listening…",
    assistantHint = "Ask Voice Agent to open or control an app…",
    assistantStop = "Stop",
    assistantEmptyTitle = "Tap mic or try a quick command",
    routinesTabScheduled = "Scheduled",
    routinesTabRoutines = "Routines",
    routinesTabHistory = "History",
    modelsTitle = "Models",
    settingsTitle = "Settings",
    settingsLanguageVoice = "Language & Voice",
    settingsPhoneControl = "Phone Control & Safety",
    settingsStorageDevice = "Storage & Hardware",
    settingsSubscription = "Voice Agent Pro",
    settingsBackup = "Backup & Restore",
    settingsPrivacyPolicy = "Privacy Policy",
    settingsAbout = "About"
)

val UrduStrings = AppStrings(
    languageCode = "ur",
    isRtl = true,
    navAssistant = "اسسٹنٹ",
    navRoutines = "روٹینز",
    navModels = "ماڈلز",
    navSettings = "سیٹنگز",
    onboardingTitle = "وائس ایجنٹ",
    onboardingPickLanguage = "اپنی زبان منتخب کریں",
    onboardingDeviceReady = "آپ کے فون کے لیے موزوں",
    onboardingDownloadBundle = "وائس اور اے آئی ڈاؤن لوڈ کریں",
    onboardingContinue = "اسسٹنٹ شروع کریں",
    onboardingSkip = "ابھی چھوڑیں",
    assistantReady = "آف لائن تیار",
    assistantSetupNeeded = "ماڈل درکار ہیں",
    assistantListening = "سن رہا ہے…",
    assistantHint = "کوئی کمانڈ بولیں یا لکھیں…",
    assistantStop = "روکیں",
    assistantEmptyTitle = "مائیک دبائیں یا فوری کمانڈ آزمائیں",
    routinesTabScheduled = "شیڈول",
    routinesTabRoutines = "روٹینز",
    routinesTabHistory = "ہسٹری",
    modelsTitle = "ماڈلز",
    settingsTitle = "سیٹنگز",
    settingsLanguageVoice = "زبان اور آواز",
    settingsPhoneControl = "فون کنٹرول اور تحفظ",
    settingsStorageDevice = "اسٹوریج اور ہارڈویئر",
    settingsSubscription = "وائس ایجنٹ پرو",
    settingsBackup = "بیک اپ اور بحالی",
    settingsPrivacyPolicy = "پرائیویسی پالیسی",
    settingsAbout = "تعارف"
)

val ArabicStrings = AppStrings(
    languageCode = "ar",
    isRtl = true,
    navAssistant = "المساعد",
    navRoutines = "الروتين",
    navModels = "النماذج",
    navSettings = "الإعدادات",
    onboardingTitle = "وكيل الصوت",
    onboardingPickLanguage = "اختر لغتك",
    onboardingDeviceReady = "مناسب لجهازك",
    onboardingDownloadBundle = "تنزيل الصوت والذكاء",
    onboardingContinue = "ابدأ المساعد",
    onboardingSkip = "تخطي الآن",
    assistantReady = "جاهز دون إنترنت",
    assistantSetupNeeded = "يلزم تنزيل النماذج",
    assistantListening = "جارٍ الاستماع…",
    assistantHint = "اكتب أمراً أو اضغط الميكروفون…",
    assistantStop = "إيقاف",
    assistantEmptyTitle = "اضغط الميكروفون أو جرّب أمراً سريعاً",
    routinesTabScheduled = "المجدولة",
    routinesTabRoutines = "الروتين",
    routinesTabHistory = "السجل",
    modelsTitle = "النماذج",
    settingsTitle = "الإعدادات",
    settingsLanguageVoice = "اللغة والصوت",
    settingsPhoneControl = "التحكم والأمان",
    settingsStorageDevice = "التخزين والجهاز",
    settingsSubscription = "النسخة الاحترافية",
    settingsBackup = "النسخ الاحتياطي",
    settingsPrivacyPolicy = "سياسة الخصوصية",
    settingsAbout = "حول التطبيق"
)

val LocalAppStrings = staticCompositionLocalOf { EnglishStrings }
