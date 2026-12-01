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
 * Selects conservative tile sizes from Android's system thermal and low-memory signals.
 * This is a scheduling hint for the future native inference loop, not a GPU utilization meter.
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
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            powerManager.currentThermalStatus
        } else {
            0
        }
        val lowMemory = memoryInfo.lowMemory || memoryInfo.availMem < LOW_MEMORY_FLOOR_BYTES
        return select(thermalStatus, lowMemory)
    }
}
