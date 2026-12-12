package com.example.domain.agent

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

data class DeviceHealthStatus(
    val batteryPercent: Int,
    val isCharging: Boolean,
    val thermalStatusCode: Int,
    val thermalLabel: String,
    val shouldPauseHeavyModels: Boolean,
    val advisoryMessage: String?
)

@Singleton
class DeviceHealthMonitor @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun inspect(): DeviceHealthStatus {
        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) ((level * 100f) / scale).toInt() else 100

        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val thermalCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            pm.currentThermalStatus
        } else {
            0
        }

        val thermalLabel = when {
            Build.VERSION.SDK_INT < Build.VERSION_CODES.Q -> "Normal"
            thermalCode >= PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
            thermalCode >= PowerManager.THERMAL_STATUS_SEVERE -> "Hot"
            thermalCode >= PowerManager.THERMAL_STATUS_MODERATE -> "Warm"
            else -> "Cool"
        }

        val hotThermal = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            thermalCode >= PowerManager.THERMAL_STATUS_SEVERE
        val lowBattery = batteryPct <= 15 && !isCharging

        val advisory = when {
            hotThermal -> "Device is warm ($thermalLabel). Pausing heavy on-device LLM steps."
            lowBattery -> "Battery at $batteryPct%. Using fast rules and pausing heavy models."
            else -> null
        }

        return DeviceHealthStatus(
            batteryPercent = batteryPct,
            isCharging = isCharging,
            thermalStatusCode = thermalCode,
            thermalLabel = thermalLabel,
            shouldPauseHeavyModels = hotThermal || lowBattery,
            advisoryMessage = advisory
        )
    }
}
