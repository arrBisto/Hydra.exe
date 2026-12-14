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
    val bigCores: Int = 0,
    val littleCores: Int = 0,
    val recommendedThreads: Int = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(2, 6),
    val deviceLabel: String = Build.MODEL ?: "Android ARM64",
    val isThermalThrottled: Boolean = false,
    val lowMemory: Boolean = false
) {
    val ramDisplay: String
        get() = String.format(Locale.US, "%.1f/%.1fGB", usedRamGb, totalRamGb)

    val tempDisplay: String
        get() = temperatureC?.let { String.format(Locale.US, "%.1f°C", it) } ?: "N/A"

    val clusterDisplay: String
        get() = if (bigCores > 0 && littleCores > 0) {
            "${bigCores}P+${littleCores}E (${recommendedThreads}T)"
        } else {
            "${cpuCores}C (${recommendedThreads}T)"
        }
}

class DeviceTelemetryMonitor(private val context: Context) {
    private val cachedTopology: Pair<Int, Int> by lazy { detectCpuTopology() }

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
        val cores = Runtime.getRuntime().availableProcessors()
        val (bigCores, littleCores) = cachedTopology
        val baseThreads = when {
            bigCores > 0 -> bigCores.coerceIn(2, 6)
            else -> (cores / 2).coerceIn(2, 6)
        }
        val recommended = when {
            throttled -> 2
            tempC != null && tempC >= thermalLimitC - 2.5f -> (baseThreads - 1).coerceAtLeast(2)
            else -> baseThreads
        }

        return DeviceTelemetry(
            usedRamGb = usedGb,
            totalRamGb = totalGb,
            availRamGb = availGb,
            temperatureC = tempC,
            cpuCores = cores,
            bigCores = bigCores,
            littleCores = littleCores,
            recommendedThreads = recommended,
            deviceLabel = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            isThermalThrottled = throttled,
            lowMemory = memInfo.lowMemory
        )
    }

    private fun detectCpuTopology(): Pair<Int, Int> {
        return try {
            val cpuDir = File("/sys/devices/system/cpu")
            if (!cpuDir.isDirectory || !cpuDir.canRead()) return 0 to 0
            val freqs = cpuDir.listFiles { f -> Regex("cpu\\d+").matches(f.name) }
                ?.mapNotNull { dir ->
                    val f = File(dir, "cpufreq/cpuinfo_max_freq")
                    if (f.canRead()) f.readText().trim().toLongOrNull() else null
                }
                .orEmpty()
            if (freqs.size < 2) return 0 to 0
            val minFreq = freqs.minOrNull() ?: return 0 to 0
            val maxFreq = freqs.maxOrNull() ?: return 0 to 0
            if (maxFreq - minFreq < 200_000L) return 0 to 0
            val threshold = minFreq + ((maxFreq - minFreq) * 0.35).toLong()
            val big = freqs.count { it >= threshold }
            val little = freqs.size - big
            big to little
        } catch (_: Exception) {
            0 to 0
        }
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
