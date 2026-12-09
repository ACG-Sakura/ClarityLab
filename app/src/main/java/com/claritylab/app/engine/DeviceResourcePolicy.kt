package com.claritylab.app.engine

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager

/** Internal tile scheduling policy. A single tile is dispatched at a time to leave UI/GPU headroom. */
data class TileExecutionPolicy(
    val tileCoreSize: Int,
    val tileOverlap: Int = 16,
    val maxConcurrentTiles: Int = 1,
    val yieldBetweenTiles: Boolean = true
) {
    companion object {
        fun default() = TileExecutionPolicy(tileCoreSize = 256)
    }
}

/**
 * Selects conservative tile sizes from Android's thermal state, system memory and
 * current-process Java heap headroom. It is sampled between tile bands; it is a
 * scheduling hint, not a GPU utilization meter or a measure of native/Vulkan memory.
 */
object DeviceResourcePolicy {
    private const val THERMAL_MODERATE = 2
    private const val THERMAL_SEVERE = 3
    private const val LOW_MEMORY_FLOOR_BYTES = 512L * 1024L * 1024L

    fun select(thermalStatus: Int, lowMemory: Boolean): TileExecutionPolicy {
        val tileSize = when {
            lowMemory || thermalStatus >= THERMAL_SEVERE -> 128
            thermalStatus >= THERMAL_MODERATE -> 192
            else -> 256
        }
        return TileExecutionPolicy(
            tileCoreSize = tileSize,
            tileOverlap = 16,
            maxConcurrentTiles = 1,
            yieldBetweenTiles = true
        )
    }

    fun current(context: Context): TileExecutionPolicy {
        val memoryInfo = ActivityManager.MemoryInfo()
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        activityManager.getMemoryInfo(memoryInfo)

        val thermalStatus = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                powerManager.currentThermalStatus
            }.getOrDefault(0)
        } else {
            0
        }

        // System-wide free memory alone can look healthy while this app is close to
        // its own Java heap ceiling. Use both signals; this is a conservative tile
        // scheduling hint, not a measurement of native/Vulkan allocations.
        val runtime = Runtime.getRuntime()
        val heapUsedBytes = (runtime.totalMemory() - runtime.freeMemory()).coerceAtLeast(0L)
        val heapAvailableBytes = (runtime.maxMemory() - heapUsedBytes).coerceAtLeast(0L)
        val lowMemory = hasMemoryPressure(
            systemLowMemory = memoryInfo.lowMemory,
            availableDeviceMemoryBytes = memoryInfo.availMem,
            systemMemoryThresholdBytes = memoryInfo.threshold,
            availableHeapBytes = heapAvailableBytes,
            maximumHeapBytes = runtime.maxMemory()
        )
        return select(thermalStatus, lowMemory)
    }

    internal fun hasMemoryPressure(
        systemLowMemory: Boolean,
        availableDeviceMemoryBytes: Long,
        systemMemoryThresholdBytes: Long,
        availableHeapBytes: Long,
        maximumHeapBytes: Long
    ): Boolean {
        val deviceReserve = maxOf(LOW_MEMORY_FLOOR_BYTES, systemMemoryThresholdBytes)
        val heapReserve = (maximumHeapBytes / 8L).coerceIn(
            MIN_HEAP_RESERVE_BYTES,
            MAX_HEAP_RESERVE_BYTES
        )
        return systemLowMemory ||
            availableDeviceMemoryBytes < deviceReserve ||
            availableHeapBytes < heapReserve
    }

    private const val MIN_HEAP_RESERVE_BYTES = 32L * 1024L * 1024L
    private const val MAX_HEAP_RESERVE_BYTES = 96L * 1024L * 1024L
}
