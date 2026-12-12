package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.domain.capability.SystemDeviceCapabilityChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

    @Test
    fun `app name matches Voice Agent`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Voice Agent", appName)
    }

    @Test
    fun `SystemDeviceCapabilityChecker inspects device metrics cleanly`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val checker = SystemDeviceCapabilityChecker(context)
        val caps = checker.inspect()

        assertTrue(caps.cpuCoreCount >= 1)
        assertTrue(caps.sdkVersion >= 26)
    }
}
