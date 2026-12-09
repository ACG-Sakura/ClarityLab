package com.claritylab.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class InferenceDiagnosticsTest {
    @Test
    fun vulkanDiagnosticsExposeConfirmedGpuAndDeviceName() {
        val diagnostics = InferenceDiagnostics(
            backend = InferenceBackend.VULKAN,
            deviceName = "Adreno Test GPU",
            vulkanAttempted = true,
            cpuReason = null,
            totalElapsedMillis = 12_345L,
            tileCount = 8,
            averageTileInferenceMillis = 410L
        )

        val status = diagnostics.toStatus()

        assertEquals(InferenceBackend.VULKAN, status.backend)
        assertEquals("Adreno Test GPU", status.deviceName)
        assertTrue(status.active)
        assertTrue(status.vulkanAttempted)
        assertEquals(null, status.cpuReason)
    }

    @Test
    fun cpuFallbackDiagnosticsRetainVulkanFailureReason() {
        val reason = "Vulkan 推理未能完成，已回退 CPU：测试错误"
        val diagnostics = InferenceDiagnostics(
            backend = InferenceBackend.CPU,
            deviceName = null,
            vulkanAttempted = true,
            cpuReason = reason,
            totalElapsedMillis = 20_000L,
            tileCount = 4,
            averageTileInferenceMillis = 800L
        )

        val status = diagnostics.toStatus()

        assertEquals(InferenceBackend.CPU, status.backend)
        assertTrue(status.active)
        assertTrue(status.vulkanAttempted)
        assertEquals(reason, status.cpuReason)
        assertFalse(status.deviceName != null)
    }

    @Test
    fun cpuOnlyDiagnosticsDoNotClaimVulkanWasUsed() {
        val diagnostics = InferenceDiagnostics(
            backend = InferenceBackend.CPU,
            deviceName = null,
            vulkanAttempted = false,
            cpuReason = "设备未报告可用的 Vulkan GPU；本次直接使用 CPU。",
            totalElapsedMillis = 5_000L,
            tileCount = 2,
            averageTileInferenceMillis = 150L
        )

        val status = diagnostics.toStatus()

        assertEquals(InferenceBackend.CPU, status.backend)
        assertFalse(status.vulkanAttempted)
        assertTrue(status.cpuReason!!.contains("直接使用 CPU"))
    }
    @Test
    fun softwareVulkanCpuDeviceIsNotReportedAsGpuAcceleration() {
        assertFalse(isHardwareVulkanDevice(gpuCount = 1, gpuType = 3))
        assertFalse(isHardwareVulkanDevice(gpuCount = 0, gpuType = 1))
        assertFalse(isHardwareVulkanDevice(gpuCount = -1, gpuType = -1))
        assertTrue(isHardwareVulkanDevice(gpuCount = 1, gpuType = 1))
        assertTrue(isHardwareVulkanDevice(gpuCount = 1, gpuType = 0))
        assertTrue(isHardwareVulkanDevice(gpuCount = 1, gpuType = 2))
    }

    @Test
    fun diagnosticsExposeBreakdownForPerformanceProfiling() {
        val diagnostics = InferenceDiagnostics(
            backend = InferenceBackend.VULKAN,
            deviceName = "Adreno Test GPU",
            vulkanAttempted = true,
            cpuReason = null,
            totalElapsedMillis = 90_000L,
            tileCount = 100,
            averageTileInferenceMillis = 800L,
            averageTilePreparationMillis = 12L,
            averageTileOutputMillis = 30L,
            pngEncodeElapsedMillis = 4_000L,
            tileCoreSizes = listOf(128, 192, 256)
        )

        assertEquals(12L, diagnostics.averageTilePreparationMillis)
        assertEquals(30L, diagnostics.averageTileOutputMillis)
        assertEquals(4_000L, diagnostics.pngEncodeElapsedMillis)
        assertEquals(listOf(128, 192, 256), diagnostics.tileCoreSizes)
    }

}
