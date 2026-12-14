package com.example.core

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import java.io.File
import java.util.Locale

data class DeviceTelemetry(
    val usedRamGb: Float = 0f,
    val totalRamGb: Float = 0f,
    val availRamGb: Float = 0f,
    val temperatureC: Float? = null,
    val cpuCores: Int = Runtime.getRuntime().availableProcessors(),
    val deviceLabel: String = Build.MODEL ?: "Android ARM64",
    val isThermalThrottled: Boolean = false,
    val lowMemory: Boolean = false
) {
    val ramDisplay: String
        get() = String.format(Locale.US, "%.1f/%.1fGB", usedRamGb, totalRamGb)

    val tempDisplay: String
        get() = temperatureC?.let { String.format(Locale.US, "%.1f°C", it) } ?: "N/A"
}

class DeviceTelemetryMonitor(private val context: Context) {
    fun sample(thermalLimitC: Float = 43.0f): DeviceTelemetry {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)

        val totalBytes = readProcMemKb("MemTotal")?.times(1024L) ?: memInfo.totalMem
        val availBytes = readProcMemKb("MemAvailable")?.times(1024L) ?: memInfo.availMem
        val usedBytes = (totalBytes - availBytes).coerceAtLeast(0L)

        val totalGb = totalBytes / (1024f * 1024f * 1024f)
        val availGb = availBytes / (1024f * 1024f * 1024f)
        val usedGb = usedBytes / (1024f * 1024f * 1024f)

        val tempC = readBatteryTemperatureC() ?: readSysfsThermalC()
        val throttled = tempC != null && tempC >= thermalLimitC

        return DeviceTelemetry(
            usedRamGb = usedGb,
            totalRamGb = totalGb,
            availRamGb = availGb,
            temperatureC = tempC,
            cpuCores = Runtime.getRuntime().availableProcessors(),
            deviceLabel = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            isThermalThrottled = throttled,
            lowMemory = memInfo.lowMemory
        )
    }

    private fun readProcMemKb(key: String): Long? {
        return try {
            val file = File("/proc/meminfo")
            if (!file.canRead()) return null
            file.useLines { lines ->
                val line = lines.firstOrNull { it.startsWith("$key:") } ?: return@useLines null
                val parts = line.trim().split(Regex("\\s+"))
                parts.getOrNull(1)?.toLongOrNull()
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun readBatteryTemperatureC(): Float? {
        return try {
            val batteryStatus = context.registerReceiver(
                null,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            )
            val rawTenths = batteryStatus?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
                ?: Int.MIN_VALUE
            if (rawTenths == Int.MIN_VALUE || rawTenths <= 0) null else rawTenths / 10f
        } catch (_: Exception) {
            null
        }
    }

    private fun readSysfsThermalC(): Float? {
        return try {
            val thermalDir = File("/sys/class/thermal")
            if (!thermalDir.isDirectory || !thermalDir.canRead()) return null
            val zones = thermalDir.listFiles { f -> f.name.startsWith("thermal_zone") } ?: return null
            for (zone in zones.take(6)) {
                val tempFile = File(zone, "temp")
                if (tempFile.canRead()) {
                    val value = tempFile.readText().trim().toFloatOrNull() ?: continue
                    val celsius = if (value > 1000f) value / 1000f else value
                    if (celsius in 10f..110f) return celsius
                }
            }
            null
        } catch (_: Exception) {
            null
        }
    }
}
