package com.claritylab.app.engine

/** JNI entry points for the bundled ncnn Vulkan/CPU runtime. */
internal object NcnnNative {
    init {
        System.loadLibrary("claritylab_ncnn")
    }

    external fun nativeGetGpuCount(): Int
    external fun nativeGetGpuName(gpuId: Int): String?
    external fun nativeGetGpuType(gpuId: Int): Int
    external fun nativeCreateSession(useVulkan: Boolean, gpuId: Int, cpuThreads: Int): Long
    external fun nativeLoadModel(handle: Long, paramPath: String, modelPath: String): Int
    external fun nativeProcessTile(handle: Long, rgbPixels: ByteArray, width: Int, height: Int): ByteArray?
    external fun nativeDestroySession(handle: Long)
}
