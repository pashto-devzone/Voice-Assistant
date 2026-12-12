package com.example.automation

import com.example.data.local.db.ScheduledTaskEntity
import java.util.Locale

object ScheduleParser {
    private val timeRegex = Regex("""at\s+(\d{1,2})(?::(\d{2}))?\s*(am|pm)?""", RegexOption.IGNORE_CASE)

    fun parseVoiceSchedule(rawExpression: String): ScheduledTaskEntity {
        val lower = rawExpression.trim().lowercase(Locale.US)
        val recurrence = when {
            lower.contains("every day") || lower.contains("daily") || lower.contains("every morning") ||
                rawExpression.contains("روزانہ") -> "DAILY"
            lower.contains("weekly") || lower.contains("every week") -> "WEEKLY"
            else -> "ONCE"
        }

        val match = timeRegex.find(lower)
        val rawHour = match?.groupValues?.get(1)?.toIntOrNull() ?: 8
        val minute = match?.groupValues?.get(2)?.toIntOrNull() ?: 0
        val amPm = match?.groupValues?.get(3)?.lowercase(Locale.US).orEmpty()

        val hour24 = when {
            amPm == "pm" && rawHour in 1..11 -> rawHour + 12
            amPm == "am" && rawHour == 12 -> 0
            else -> rawHour.coerceIn(0, 23)
        }

        val commandBody = if (match != null) {
            rawExpression.substring(match.range.last + 1).trim()
                .ifBlank { rawExpression }
        } else {
            rawExpression
        }

        return ScheduledTaskEntity(
            title = commandBody.take(48),
            commandText = commandBody,
            triggerType = "TIME",
            hour24 = hour24,
            minute = minute.coerceIn(0, 59),
            recurrence = recurrence,
            isEnabled = true
        )
    }
}
