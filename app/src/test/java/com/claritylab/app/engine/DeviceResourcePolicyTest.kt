package com.claritylab.app.engine

import org.junit.Assert.assertEquals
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
}
