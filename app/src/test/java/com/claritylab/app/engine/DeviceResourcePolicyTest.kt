package com.claritylab.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DeviceResourcePolicyTest {
    @Test
    fun normalDeviceUsesDefaultCoreTileAndSerialDispatch() {
        val policy = DeviceResourcePolicy.select(thermalStatus = 0, lowMemory = false)
        assertEquals(256, policy.tileCoreSize)
        assertEquals(1, policy.maxConcurrentTiles)
        assertTrue(policy.yieldBetweenTiles)
    }

    @Test
    fun moderateThermalPressureReducesTileSize() {
        val policy = DeviceResourcePolicy.select(thermalStatus = 2, lowMemory = false)
        assertEquals(192, policy.tileCoreSize)
    }

    @Test
    fun severeThermalOrLowMemoryUsesSmallestTile() {
        assertEquals(128, DeviceResourcePolicy.select(thermalStatus = 3, lowMemory = false).tileCoreSize)
        assertEquals(128, DeviceResourcePolicy.select(thermalStatus = 0, lowMemory = true).tileCoreSize)
    }
    @Test
    fun processHeapHeadroomCanTriggerLowMemoryPolicy() {
        val mebibyte = 1024L * 1024L
        val pressure = DeviceResourcePolicy.hasMemoryPressure(
            systemLowMemory = false,
            availableDeviceMemoryBytes = 2_000L * mebibyte,
            systemMemoryThresholdBytes = 256L * mebibyte,
            availableHeapBytes = 60L * mebibyte,
            maximumHeapBytes = 512L * mebibyte
        )
        assertTrue(pressure)
        assertEquals(128, DeviceResourcePolicy.select(thermalStatus = 0, lowMemory = pressure).tileCoreSize)
    }

    @Test
    fun systemThresholdAndLowMemoryFlagAreRespected() {
        val mebibyte = 1024L * 1024L
        assertTrue(
            DeviceResourcePolicy.hasMemoryPressure(
                systemLowMemory = false,
                availableDeviceMemoryBytes = 400L * mebibyte,
                systemMemoryThresholdBytes = 350L * mebibyte,
                availableHeapBytes = 200L * mebibyte,
                maximumHeapBytes = 512L * mebibyte
            )
        )
        assertTrue(
            DeviceResourcePolicy.hasMemoryPressure(
                systemLowMemory = true,
                availableDeviceMemoryBytes = 2_000L * mebibyte,
                systemMemoryThresholdBytes = 256L * mebibyte,
                availableHeapBytes = 200L * mebibyte,
                maximumHeapBytes = 512L * mebibyte
            )
        )
        assertFalse(
            DeviceResourcePolicy.hasMemoryPressure(
                systemLowMemory = false,
                availableDeviceMemoryBytes = 2_000L * mebibyte,
                systemMemoryThresholdBytes = 256L * mebibyte,
                availableHeapBytes = 200L * mebibyte,
                maximumHeapBytes = 512L * mebibyte
            )
        )
    }
}
