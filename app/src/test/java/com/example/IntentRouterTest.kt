package com.example

import com.example.domain.router.DeviceSettingTarget
import com.example.domain.router.IntentRouter
import com.example.domain.router.RoutedIntent
import com.example.domain.router.ScrollDirection
import com.example.domain.router.SystemNavAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class IntentRouterTest {

    @Test
    fun simple_open_app_routes_deterministically() {
        val routed = IntentRouter.route("Open YouTube")
        assertTrue(routed is RoutedIntent.OpenApp)
        assertEquals("YouTube", (routed as RoutedIntent.OpenApp).appQuery)

        assertEquals(
            RoutedIntent.ToggleSetting(DeviceSettingTarget.SETTINGS_HOME),
            IntentRouter.route("Open Settings")
        )
    }

    @Test
    fun urdu_open_app_routes_deterministically() {
        val routed = IntentRouter.route("واٹس ایپ کھولو")
        assertTrue(routed is RoutedIntent.OpenApp)
        assertEquals("واٹس ایپ", (routed as RoutedIntent.OpenApp).appQuery)
    }

    @Test
    fun multi_step_command_falls_back_to_llm() {
        val routed = IntentRouter.route("Open WhatsApp and send hello to Ali")
        assertTrue(routed is RoutedIntent.ComplexLlmTask)
    }

    @Test
    fun navigation_and_scroll_rules_match() {
        assertEquals(RoutedIntent.Navigation(SystemNavAction.BACK), IntentRouter.route("go back"))
        assertEquals(RoutedIntent.Navigation(SystemNavAction.HOME), IntentRouter.route("ہوم"))
        assertEquals(RoutedIntent.Navigation(SystemNavAction.RECENTS), IntentRouter.route("recent apps"))
        assertEquals(RoutedIntent.Scroll(ScrollDirection.DOWN), IntentRouter.route("scroll down"))
        assertEquals(RoutedIntent.Scroll(ScrollDirection.UP), IntentRouter.route("scroll up"))
    }

    @Test
    fun alarm_and_settings_rules_match() {
        val alarm = IntentRouter.route("set alarm for 6:30 pm")
        assertEquals(RoutedIntent.SetAlarm(18, 30, "Voice Agent"), alarm)

        val wifi = IntentRouter.route("open wifi settings")
        assertEquals(RoutedIntent.ToggleSetting(DeviceSettingTarget.WIFI), wifi)
    }

    @Test
    fun scheduling_expression_routes_to_scheduler() {
        val routed = IntentRouter.route("every day at 8am open Quran")
        assertTrue(routed is RoutedIntent.ScheduleTask)
    }
}
