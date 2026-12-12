package com.example

import com.example.automation.ScheduleParser
import com.example.domain.agent.AgentActionJson
import com.example.domain.agent.AgentActionType
import com.example.domain.agent.ScreenSnapshot
import com.example.domain.safety.RiskCategory
import com.example.domain.safety.SafetyGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SafetyGuardAndScheduleTest {

    @Test
    fun blocks_password_screens_and_banking_apps() {
        val passwordScreen = ScreenSnapshot(
            packageName = "com.example.chat",
            compactTreeText = "[0] Password",
            nodes = emptyList(),
            hasPasswordField = true,
            screenHash = 1
        )
        assertNotNull(SafetyGuard.isBlockedSensitiveScreen(passwordScreen))

        val bankScreen = ScreenSnapshot(
            packageName = "com.hbl.mobilebanking",
            compactTreeText = "[0] Balance",
            nodes = emptyList(),
            hasPasswordField = false,
            screenHash = 2
        )
        assertNotNull(SafetyGuard.isBlockedSensitiveScreen(bankScreen))

        val safeScreen = ScreenSnapshot(
            packageName = "com.android.settings",
            compactTreeText = "[0] Network & internet",
            nodes = emptyList(),
            hasPasswordField = false,
            screenHash = 3
        )
        assertNull(SafetyGuard.isBlockedSensitiveScreen(safeScreen))
    }

    @Test
    fun detects_risky_tap_actions_for_confirmation() {
        val sendTap = AgentActionJson(action = AgentActionType.TAP, targetText = "Send")
        assertEquals(RiskCategory.SEND_MESSAGE, SafetyGuard.detectRiskyAction(sendTap, null))

        val payTap = AgentActionJson(action = AgentActionType.TAP, targetText = "Pay now")
        assertEquals(RiskCategory.PAYMENT, SafetyGuard.detectRiskyAction(payTap, null))

        val deleteTap = AgentActionJson(action = AgentActionType.TAP, targetText = "Delete chat")
        assertEquals(RiskCategory.DELETE, SafetyGuard.detectRiskyAction(deleteTap, null))

        val normalTap = AgentActionJson(action = AgentActionType.TAP, targetText = "Next")
        assertNull(SafetyGuard.detectRiskyAction(normalTap, null))
    }

    @Test
    fun enforces_per_app_allowlist_when_restricted() {
        val allowed = setOf("com.whatsapp", "com.android.settings")
        assertTrue(SafetyGuard.isPackageAllowed("com.whatsapp", true, allowed))
        assertFalse(SafetyGuard.isPackageAllowed("com.instagram.android", true, allowed))
        assertTrue(SafetyGuard.isPackageAllowed("com.instagram.android", false, allowed))
    }

    @Test
    fun parses_voice_schedule_correctly() {
        val daily = ScheduleParser.parseVoiceSchedule("every day at 8am open Quran")
        assertEquals("DAILY", daily.recurrence)
        assertEquals(8, daily.hour24)
        assertEquals(0, daily.minute)
        assertEquals("open Quran", daily.commandText)

        val evening = ScheduleParser.parseVoiceSchedule("tomorrow at 5:30 pm open Messages")
        assertEquals("ONCE", evening.recurrence)
        assertEquals(17, evening.hour24)
        assertEquals(30, evening.minute)
        assertEquals("open Messages", evening.commandText)
    }
}
