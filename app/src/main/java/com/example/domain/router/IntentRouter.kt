package com.example.domain.router

import java.util.Locale

enum class SystemNavAction {
    BACK,
    HOME,
    RECENTS
}

enum class ScrollDirection {
    UP,
    DOWN,
    LEFT,
    RIGHT
}

enum class DeviceSettingTarget {
    WIFI,
    BLUETOOTH,
    SETTINGS_HOME
}

sealed interface RoutedIntent {
    data class OpenApp(val appQuery: String) : RoutedIntent
    data class Navigation(val action: SystemNavAction) : RoutedIntent
    data class Scroll(val direction: ScrollDirection) : RoutedIntent
    data class CallTarget(val target: String) : RoutedIntent
    data class SetAlarm(val hour24: Int, val minute: Int, val label: String) : RoutedIntent
    data class ToggleSetting(val target: DeviceSettingTarget) : RoutedIntent
    data class ScheduleTask(val rawExpression: String) : RoutedIntent
    data class ComplexLlmTask(val rawCommand: String) : RoutedIntent
}

/**
 * Deterministic rule-based intent router executed FIRST before loading/invoking the local LLM.
 * Supports English and common Urdu voice patterns.
 */
object IntentRouter {

    private val openPrefixes = listOf("open ", "launch ", "start ")
    private val alarmRegex = Regex("""(?:set\s+alarm(?:\s+for)?|alarm(?:\s+for)?|wake\s+me(?:\s+up)?(?:\s+at)?)\s+(\d{1,2})(?::(\d{2}))?\s*(am|pm)?""", RegexOption.IGNORE_CASE)
    private val scheduleKeywords = listOf(
        "every day at",
        "daily at",
        "every morning at",
        "tomorrow at",
        "schedule ",
        "روزانہ ",
        "کل "
    )

    fun route(rawCommand: String): RoutedIntent {
        val cleaned = rawCommand.trim()
        if (cleaned.isEmpty()) return RoutedIntent.ComplexLlmTask(cleaned)
        val lower = cleaned.lowercase(Locale.US)

        // 1. Scheduling rules
        if (scheduleKeywords.any { lower.contains(it) }) {
            return RoutedIntent.ScheduleTask(cleaned)
        }

        // 2. Navigation shortcuts
        when {
            lower == "back" || lower == "go back" || lower == "navigate back" ||
                cleaned == "واپس" || cleaned == "واپس جاؤ" || cleaned == "پیچھے" ->
                return RoutedIntent.Navigation(SystemNavAction.BACK)

            lower == "home" || lower == "go home" || lower == "home screen" ||
                cleaned == "ہوم" || cleaned == "ہوم اسکرین" ->
                return RoutedIntent.Navigation(SystemNavAction.HOME)

            lower == "recents" || lower == "recent apps" || lower == "show recents" ||
                lower == "app switcher" ->
                return RoutedIntent.Navigation(SystemNavAction.RECENTS)
        }

        // 3. Scroll rules
        when {
            lower.startsWith("scroll down") || lower == "page down" || cleaned.contains("نیچے") && cleaned.contains("اسکرول") ->
                return RoutedIntent.Scroll(ScrollDirection.DOWN)
            lower.startsWith("scroll up") || lower == "page up" || cleaned.contains("اوپر") && cleaned.contains("اسکرول") ->
                return RoutedIntent.Scroll(ScrollDirection.UP)
            lower.startsWith("scroll left") || lower.startsWith("swipe left") ->
                return RoutedIntent.Scroll(ScrollDirection.LEFT)
            lower.startsWith("scroll right") || lower.startsWith("swipe right") ->
                return RoutedIntent.Scroll(ScrollDirection.RIGHT)
        }

        // 4. Settings toggles
        if (lower.contains("wifi") || lower.contains("wi-fi")) {
            if (lower.contains("open") || lower.contains("turn") || lower.contains("toggle") || lower.contains("settings")) {
                return RoutedIntent.ToggleSetting(DeviceSettingTarget.WIFI)
            }
        }
        if (lower.contains("bluetooth")) {
            if (lower.contains("open") || lower.contains("turn") || lower.contains("toggle") || lower.contains("settings")) {
                return RoutedIntent.ToggleSetting(DeviceSettingTarget.BLUETOOTH)
            }
        }
        if (lower == "open settings" || lower == "settings" || cleaned == "سیٹنگز کھولو") {
            return RoutedIntent.ToggleSetting(DeviceSettingTarget.SETTINGS_HOME)
        }

        // 5. Alarm parser
        val alarmMatch = alarmRegex.find(lower)
        if (alarmMatch != null) {
            val rawHour = alarmMatch.groupValues[1].toIntOrNull() ?: 7
            val minute = alarmMatch.groupValues[2].toIntOrNull() ?: 0
            val amPm = alarmMatch.groupValues[3].lowercase(Locale.US)
            val hour24 = when {
                amPm == "pm" && rawHour in 1..11 -> rawHour + 12
                amPm == "am" && rawHour == 12 -> 0
                else -> rawHour.coerceIn(0, 23)
            }
            return RoutedIntent.SetAlarm(
                hour24 = hour24,
                minute = minute.coerceIn(0, 59),
                label = "Voice Agent"
            )
        }

        // 6. Call / dial
        if (lower.startsWith("call ") || lower.startsWith("dial ")) {
            val target = cleaned.substringAfter(' ').trim()
            if (target.isNotEmpty()) {
                return RoutedIntent.CallTarget(target)
            }
        }

        // 7. Open app (only simple single-app launch; multi-step commands like "open whatsapp and send..." go to LLM!)
        val hasMultiStepConnector = lower.contains(" and ") || lower.contains(" then ") ||
            cleaned.contains(" اور ")
        if (!hasMultiStepConnector) {
            for (prefix in openPrefixes) {
                if (lower.startsWith(prefix)) {
                    val appName = cleaned.substring(prefix.length).trim()
                    if (appName.isNotEmpty()) {
                        return RoutedIntent.OpenApp(appName)
                    }
                }
            }
            if (cleaned.endsWith(" کھولو")) {
                val appName = cleaned.removeSuffix(" کھولو").trim()
                if (appName.isNotEmpty()) {
                    return RoutedIntent.OpenApp(appName)
                }
            }
        }

        // 8. Complex multi-step fallback to on-device LLM agent loop
        return RoutedIntent.ComplexLlmTask(cleaned)
    }
}
