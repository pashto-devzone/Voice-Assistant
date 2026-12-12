package com.example

import com.example.data.speech.VoskSpeechEngine
import com.example.domain.model.UserPreferences
import com.example.ui.i18n.AppStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WakeWordAndPreferencesTest {

    @Test
    fun always_run_in_background_and_wake_word_default_on() {
        val prefs = UserPreferences()
        assertTrue(prefs.alwaysRunInBackground)
        assertTrue(prefs.wakeWordEnabled)
        assertEquals("Agent", prefs.wakeWordPhrase)
    }

    @Test
    fun single_breath_wake_word_strips_custom_agent_name() {
        val outcome = VoskSpeechEngine.evaluateWakeWordUtterance(
            rawText = "Jarvis open WhatsApp",
            wakePhrase = "Jarvis",
            wasPartialWakeDetected = false,
            isArmedWindowActive = false
        )
        assertEquals(VoskSpeechEngine.Companion.WakeMatchOutcome.Command("open WhatsApp"), outcome)
    }

    @Test
    fun hey_prefix_plus_custom_agent_name_works_like_siri() {
        val outcome = VoskSpeechEngine.evaluateWakeWordUtterance(
            rawText = "Hey Noor set alarm 6 am",
            wakePhrase = "Noor",
            wasPartialWakeDetected = false,
            isArmedWindowActive = false
        )
        assertEquals(VoskSpeechEngine.Companion.WakeMatchOutcome.Command("set alarm 6 am"), outcome)
    }

    @Test
    fun calling_agent_name_alone_arms_next_utterance() {
        val wakeOutcome = VoskSpeechEngine.evaluateWakeWordUtterance(
            rawText = "Jarvis",
            wakePhrase = "Jarvis",
            wasPartialWakeDetected = false,
            isArmedWindowActive = false
        )
        assertEquals(VoskSpeechEngine.Companion.WakeMatchOutcome.WakeOnly("jarvis"), wakeOutcome)

        val followUp = VoskSpeechEngine.evaluateWakeWordUtterance(
            rawText = "open Settings",
            wakePhrase = "Jarvis",
            wasPartialWakeDetected = false,
            isArmedWindowActive = true
        )
        assertEquals(VoskSpeechEngine.Companion.WakeMatchOutcome.Command("open Settings"), followUp)
    }

    @Test
    fun ignores_background_speech_without_wake_word_when_unarmed() {
        val outcome = VoskSpeechEngine.evaluateWakeWordUtterance(
            rawText = "what time is it",
            wakePhrase = "Jarvis",
            wasPartialWakeDetected = false,
            isArmedWindowActive = false
        )
        assertEquals(VoskSpeechEngine.Companion.WakeMatchOutcome.Ignored, outcome)
    }

    @Test
    fun personalized_greeting_and_prompt_include_both_names() {
        val enGreeting = AppStrings.wakeGreeting("en", "Arman")
        assertEquals("Yes, Arman?", enGreeting)

        val urGreeting = AppStrings.wakeGreeting("ur", "Arman")
        assertTrue(urGreeting.contains("Arman"))

        val instruction = AppStrings.fluentResponseInstruction("en", agentName = "Jarvis", userName = "Arman")
        assertTrue(instruction.contains("Jarvis"))
        assertTrue(instruction.contains("Arman"))
    }
}
