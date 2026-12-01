package com.claritylab.app.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.os.SystemClock
import android.net.Uri
import com.claritylab.app.data.ImageCategory
import com.claritylab.app.engine.tiles.TilePlanner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import java.io.File
import java.io.FileOutputStream
import java.util.UUID

/** Stable app-facing contract for local inference engines. */
interface ImageProcessingEngine {
    suspend fun process(request: ImageProcessingRequest): EngineResult
}

data class ImageProcessingRequest(
    val source: Uri,
    val category: ImageCategory,
    val modelIds: List<String>,
    val scale: Int,
    val denoiseStrength: Float,
    val tileSize: Int,
    val tileOverlap: Int,
    val maxConcurrentTiles: Int = 1,
    val yieldBetweenTiles: Boolean = true,
    val onProgress: (Float) -> Unit = {},
    val onInferenceStatus: (InferenceStatus) -> Unit = {}
)

enum class InferenceBackend(val displayName: String) {
    VULKAN("Vulkan GPU"),
    CPU("CPU")
}

/** NCNN GpuInfo::type(): 0 discrete, 1 integrated, 2 virtual, 3 CPU. */
internal fun isHardwareVulkanDevice(gpuCount: Int, gpuType: Int): Boolean =
    gpuCount > 0 && gpuType in 0..2

data class InferenceStatus(
    val backend: InferenceBackend,
    val deviceName: String? = null,
    val active: Boolean = false,
    val vulkanAttempted: Boolean = false,
    val cpuReason: String? = null
)

data class InferenceDiagnostics(
    val backend: InferenceBackend,
    val deviceName: String?,
    val vulkanAttempted: Boolean,
    val cpuReason: String?,
    val totalElapsedMillis: Long,
    val tileCount: Int,
    val averageTileInferenceMillis: Long
) {
    fun toStatus(): InferenceStatus = InferenceStatus(
        backend = backend,
        deviceName = deviceName,
        active = true,
        vulkanAttempted = vulkanAttempted,
        cpuReason = cpuReason
    )
}

private data class InferenceRunStats(
    val tileCount: Int,
    val totalTileInferenceNanos: Long
) {
    val averageTileInferenceMillis: Long
        get() = if (tileCount == 0) 0L else totalTileInferenceNanos / tileCount / 1_000_000L
}

sealed interface EngineResult {
    data class Success(
        val outputUris: List<Uri>,
        val warning: String? = null,
        val diagnostics: InferenceDiagnostics? = null
    ) : EngineResult
    data class Unavailable(val reason: String) : EngineResult
    data class Failure(val reason: String) : EngineResult
}

private class NativeBackendException(message: String) : Exception(message)

/**
 * First real inference backend: official Real-ESRGAN x4plus-anime NCNN model.
 * It runs one overlapped input tile at a time, crops each model output back to
 * the tile's non-overlapping core, and writes the core into the final bitmap.
 *
 * Native sessions are scoped to one image so model/GPU resources are released
 * before the next image in a batch starts. This trades a small model reload cost
 * for predictable memory use on mobile devices.
 */
class NcnnImageProcessingEngine(private val context: Context) : ImageProcessingEngine {
    override suspend fun process(request: ImageProcessingRequest): EngineResult {
        if (request.category != ImageCategory.ANIME) {
            return EngineResult.Unavailable("v0.1.12 首先接入二次元模型。请将图片类型设为“二次元 / 动漫”。")
        }
        if (request.modelIds != listOf(ANIME_MODEL_ID)) {
            return EngineResult.Unavailable("当前已接入 Real-ESRGAN Anime。其他模型仍在适配中，请只选择该模型。")
        }
        if (request.scale !in setOf(2, 4)) {
            return EngineResult.Failure("当前只支持 2× 或 4× 输出。")
        }
        if (request.tileSize < 32 || request.tileOverlap < 0 || request.tileOverlap >= request.tileSize) {
            return EngineResult.Failure("分块参数无效，请重试。")
        }
        if (request.maxConcurrentTiles != 1) {
            return EngineResult.Failure("当前移动端推理固定为单分块串行执行，以控制 GPU 和内存压力。")
        }

        val imageStartedAt = SystemClock.elapsedRealtime()
        return try {
            withContext(Dispatchers.IO) {
                val modelFiles = ensureModelFiles()
                val output = createOutputFile()
                try {
                    val gpuCount = try {
                        NcnnNative.nativeGetGpuCount()
                    } catch (error: UnsatisfiedLinkError) {
                        throw NativeBackendException("NCNN 原生库未正确加载：${error.message ?: "未知错误"}")
                    }

                    var backend = InferenceBackend.CPU
                    var deviceName: String? = null
                    var vulkanAttempted = false
                    var cpuReason: String? = null
                    val stats: InferenceRunStats

                    val gpuType = if (gpuCount > 0) {
                        runCatching { NcnnNative.nativeGetGpuType(0) }.getOrDefault(-1)
                    } else {
                        -1
                    }
                    val candidateDeviceName = if (gpuCount > 0) {
                        runCatching { NcnnNative.nativeGetGpuName(0) }
                            .getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
                    } else {
                        null
                    }
                    // NCNN GpuInfo::type(): 0 discrete, 1 integrated, 2 virtual, 3 CPU.
                    // Do not call a software Vulkan CPU device a GPU acceleration path.
                    val hasHardwareVulkanDevice = isHardwareVulkanDevice(gpuCount, gpuType)

                    if (hasHardwareVulkanDevice) {
                        deviceName = candidateDeviceName
                        backend = InferenceBackend.VULKAN
                        vulkanAttempted = true
                        request.onInferenceStatus(
                            InferenceStatus(
                                backend = InferenceBackend.VULKAN,
                                deviceName = deviceName,
                                active = false,
                                vulkanAttempted = true
                            )
                        )
                        stats = try {
                            runTiledInference(
                                request = request,
                                paramFile = modelFiles.first,
                                modelFile = modelFiles.second,
                                outputFile = output,
                                useVulkan = true,
                                gpuId = 0,
                                deviceName = deviceName,
                                vulkanAttempted = true,
                                cpuReason = null
                            )
                        } catch (error: NativeBackendException) {
                            output.delete()
                            backend = InferenceBackend.CPU
                            cpuReason = "Vulkan 推理未能完成，已回退 CPU：${error.message ?: "未知原因"}"
                            request.onProgress(0f)
                            request.onInferenceStatus(
                                InferenceStatus(
                                    backend = InferenceBackend.CPU,
                                    active = false,
                                    vulkanAttempted = true,
                                    cpuReason = cpuReason
                                )
                            )
                            runTiledInference(
                                request = request,
                                paramFile = modelFiles.first,
                                modelFile = modelFiles.second,
                                outputFile = output,
                                useVulkan = false,
                                gpuId = 0,
                                deviceName = null,
                                vulkanAttempted = vulkanAttempted,
                                cpuReason = cpuReason
                            )
                        }
                    } else {
                        backend = InferenceBackend.CPU
                        cpuReason = when {
                            gpuCount < 0 -> "Vulkan 初始化失败或系统 Vulkan 驱动不可用；本次直接使用 CPU。"
                            gpuCount == 0 -> "设备未报告可用的 Vulkan 设备；本次直接使用 CPU。"
                            gpuType == 3 -> "Vulkan 枚举到的是 CPU 软件设备${candidateDeviceName?.let { "（$it）" }.orEmpty()}，不将其计作 GPU 加速；本次直接使用 CPU。"
                            else -> "无法确认 Vulkan 设备类型（代码 $gpuType）；为避免误报 GPU 加速，本次直接使用 CPU。"
                        }
                        request.onInferenceStatus(
                            InferenceStatus(
                                backend = InferenceBackend.CPU,
                                active = false,
                                vulkanAttempted = false,
                                cpuReason = cpuReason
                            )
                        )
                        stats = runTiledInference(
                            request = request,
                            paramFile = modelFiles.first,
                            modelFile = modelFiles.second,
                            outputFile = output,
                            useVulkan = false,
                            gpuId = 0,
                            deviceName = null,
                            vulkanAttempted = false,
                            cpuReason = cpuReason
                        )
                    }

                    val totalElapsedMillis = (SystemClock.elapsedRealtime() - imageStartedAt).coerceAtLeast(0L)
                    val diagnostics = InferenceDiagnostics(
                        backend = backend,
                        deviceName = if (backend == InferenceBackend.VULKAN) deviceName else null,
                        vulkanAttempted = vulkanAttempted,
                        cpuReason = cpuReason,
                        totalElapsedMillis = totalElapsedMillis,
                        tileCount = stats.tileCount,
                        averageTileInferenceMillis = stats.averageTileInferenceMillis
                    )

                    val denoiseWarning = if (request.denoiseStrength > 0f) {
                        "Real-ESRGAN Anime 当前不提供独立降噪档位；本次使用模型默认修复方式。"
                    } else null
                    EngineResult.Success(
                        outputUris = listOf(Uri.fromFile(output)),
                        warning = denoiseWarning,
                        diagnostics = diagnostics
                    )
                } catch (error: kotlinx.coroutines.CancellationException) {
                    output.delete()
                    throw error
                } catch (error: NativeBackendException) {
                    output.delete()
                    throw error
                } catch (error: OutOfMemoryError) {
                    output.delete()
                    throw error
                } catch (error: Exception) {
                    output.delete()
                    EngineResult.Failure(error.message ?: "图片处理失败，请换一张图片重试。")
                }
            }
        } catch (error: NativeBackendException) {
            EngineResult.Unavailable(error.message ?: "NCNN 推理环境不可用。")
        } catch (error: SecurityException) {
            EngineResult.Failure("无法读取所选图片，请重新从相册选择。")
        } catch (error: OutOfMemoryError) {
            EngineResult.Failure("图片输出尺寸超出当前可用内存。")
        } catch (error: Exception) {
            EngineResult.Failure(error.message ?: "图片处理失败。")
        }
    }

    private fun ensureModelFiles(): Pair<File, File> {
        val directory = File(context.filesDir, "models/$ANIME_MODEL_ID")
        if (!directory.exists() && !directory.mkdirs()) {
            throw NativeBackendException("无法创建本地模型目录。")
        }
        val param = File(directory, "model.param")
        val weights = File(directory, "model.bin")
        try {
            copyAssetIfMissing("models/$ANIME_MODEL_ID/model.param", param)
            copyAssetIfMissing("models/$ANIME_MODEL_ID/model.bin", weights)
        } catch (error: java.io.IOException) {
            throw NativeBackendException(
                "APK 中缺少 Real-ESRGAN Anime 模型文件。请确认构建工作流已完成模型下载并重新安装。"
            )
        }
        if (!param.isFile || param.length() == 0L || !weights.isFile || weights.length() == 0L) {
            throw NativeBackendException("Real-ESRGAN Anime 模型文件不完整。请重新安装当前 APK。")
        }
        return param to weights
    }

    private fun copyAssetIfMissing(assetPath: String, destination: File) {
        if (destination.isFile && destination.length() > 0L) return
        val temporary = File(destination.parentFile, destination.name + ".tmp")
        context.assets.open(assetPath).use { input ->
            FileOutputStream(temporary).use { output -> input.copyTo(output) }
        }
        if (!temporary.renameTo(destination)) {
            temporary.copyTo(destination, overwrite = true)
            temporary.delete()
        }
    }

    private fun createOutputFile(): File {
        val directory = File(context.cacheDir, "claritylab-session")
        if (!directory.exists() && !directory.mkdirs()) {
            throw IllegalStateException("无法创建临时输出目录。")
        }
        return File(directory, "claritylab-${UUID.randomUUID()}.png")
    }

    @Suppress("DEPRECATION")
    private suspend fun runTiledInference(
        request: ImageProcessingRequest,
        paramFile: File,
        modelFile: File,
        outputFile: File,
        useVulkan: Boolean,
        gpuId: Int,
        deviceName: String?,
        vulkanAttempted: Boolean,
        cpuReason: String?
    ): InferenceRunStats {
        currentCoroutineContext().ensureActive()
        val inputStream = context.contentResolver.openInputStream(request.source)
            ?: throw IllegalStateException("无法打开所选图片。")
        val decoder = try {
            BitmapRegionDecoder.newInstance(inputStream, false)
                ?: throw IllegalStateException("当前图片格式不支持分块解码。")
        } catch (error: Exception) {
            inputStream.close()
            throw error
        }

        var outputBitmap: Bitmap? = null
        var session = 0L
        try {
            val sourceWidth = decoder.width
            val sourceHeight = decoder.height
            if (sourceWidth <= 0 || sourceHeight <= 0) {
                throw IllegalStateException("图片尺寸无效。")
            }
            val outputWidthLong = sourceWidth.toLong() * request.scale
            val outputHeightLong = sourceHeight.toLong() * request.scale
            if (outputWidthLong > Int.MAX_VALUE || outputHeightLong > Int.MAX_VALUE) {
                throw IllegalStateException("输出图片尺寸过大。")
            }
            val outputWidth = outputWidthLong.toInt()
            val outputHeight = outputHeightLong.toInt()
            val safeHeapBudget = (Runtime.getRuntime().maxMemory().toDouble() * 0.62).toLong()
            val maxOutputPixels = safeHeapBudget / 4L
            if (outputHeightLong == 0L || outputWidthLong > maxOutputPixels / outputHeightLong) {
                val allowedMegabytes = safeHeapBudget / (1024L * 1024L)
                throw IllegalStateException("预计输出图片超过当前安全内存预算 ${allowedMegabytes} MB。请降低输入图片尺寸或选择 2× 放大。")
            }
            val handle = try {
                NcnnNative.nativeCreateSession(useVulkan, gpuId, cpuThreads = 2)
            } catch (error: UnsatisfiedLinkError) {
                throw NativeBackendException("NCNN 原生库未能初始化：${error.message ?: "未知错误"}")
            }
            if (handle == 0L) {
                throw NativeBackendException(if (useVulkan) "Vulkan 设备初始化失败。" else "NCNN CPU 会话初始化失败。")
            }
            session = handle
            val loadResult = try {
                NcnnNative.nativeLoadModel(session, paramFile.absolutePath, modelFile.absolutePath)
            } catch (error: UnsatisfiedLinkError) {
                throw NativeBackendException("NCNN 模型加载 JNI 接口不可用：${error.message ?: "未知错误"}")
            }
            if (loadResult != 0) {
                throw NativeBackendException("Real-ESRGAN Anime 模型加载失败（代码 $loadResult）。")
            }

            val tiles = TilePlanner.plan(
                imageWidth = sourceWidth,
                imageHeight = sourceHeight,
                tileSize = request.tileSize,
                overlap = request.tileOverlap
            )
            val finalBitmap = Bitmap.createBitmap(outputWidth, outputHeight, Bitmap.Config.ARGB_8888)
            outputBitmap = finalBitmap
            var completedTileCount = 0
            var totalTileInferenceNanos = 0L
            finalBitmap.eraseColor(android.graphics.Color.BLACK)
            val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }

            tiles.forEachIndexed { index, tile ->
                currentCoroutineContext().ensureActive()
                val region = Rect(tile.x.readStart, tile.y.readStart, tile.x.readEnd, tile.y.readEnd)
                val inputBitmap = decoder.decodeRegion(region, options)
                    ?: throw IllegalStateException("图片分块读取失败（第 ${index + 1} 块）。")
                val inputWidth = inputBitmap.width
                val inputHeight = inputBitmap.height
                val argb = IntArray(inputWidth * inputHeight)
                inputBitmap.getPixels(argb, 0, inputWidth, 0, 0, inputWidth, inputHeight)
                // Preserve transparency independently; the neural network processes RGB only.
                val alphaBitmapX4 = Bitmap.createScaledBitmap(inputBitmap, inputWidth * MODEL_SCALE, inputHeight * MODEL_SCALE, true)
                val alphaPixelsX4 = IntArray(inputWidth * MODEL_SCALE * inputHeight * MODEL_SCALE)
                alphaBitmapX4.getPixels(alphaPixelsX4, 0, inputWidth * MODEL_SCALE, 0, 0, inputWidth * MODEL_SCALE, inputHeight * MODEL_SCALE)
                alphaBitmapX4.recycle()
                inputBitmap.recycle()

                val rgb = ByteArray(inputWidth * inputHeight * 3)
                var sourceOffset = 0
                var rgbOffset = 0
                while (sourceOffset < argb.size) {
                    val pixel = argb[sourceOffset++]
                    // Bitmap.getPixels() returns non-premultiplied ARGB values.
                    // Keep the RGB bytes as-is; alpha is carried separately into the output.
                    rgb[rgbOffset++] = ((pixel shr 16) and 0xff).toByte()
                    rgb[rgbOffset++] = ((pixel shr 8) and 0xff).toByte()
                    rgb[rgbOffset++] = (pixel and 0xff).toByte()
                }

                val tileInferenceStarted = SystemClock.elapsedRealtimeNanos()
                val modelOutput = try {
                    NcnnNative.nativeProcessTile(session, rgb, inputWidth, inputHeight)
                } catch (error: UnsatisfiedLinkError) {
                    throw NativeBackendException("NCNN 分块推理 JNI 接口不可用：${error.message ?: "未知错误"}")
                } ?: throw NativeBackendException("模型推理失败（第 ${index + 1} 块）。")
                totalTileInferenceNanos += (SystemClock.elapsedRealtimeNanos() - tileInferenceStarted).coerceAtLeast(0L)
                completedTileCount++
                if (completedTileCount == 1) {
                    request.onInferenceStatus(
                        InferenceStatus(
                            backend = if (useVulkan) InferenceBackend.VULKAN else InferenceBackend.CPU,
                            deviceName = if (useVulkan) deviceName else null,
                            active = true,
                            vulkanAttempted = vulkanAttempted,
                            cpuReason = cpuReason
                        )
                    )
                }
                val modelWidth = inputWidth * MODEL_SCALE
                val modelHeight = inputHeight * MODEL_SCALE
                val expectedBytes = modelWidth.toLong() * modelHeight.toLong() * 3L
                if (expectedBytes > Int.MAX_VALUE || modelOutput.size.toLong() != expectedBytes) {
                    throw NativeBackendException("模型输出尺寸异常（第 ${index + 1} 块）。")
                }

                val cropLeft = tile.x.cropBeforeOutput(MODEL_SCALE)
                val cropTop = tile.y.cropBeforeOutput(MODEL_SCALE)
                val coreWidthX4 = tile.coreWidth * MODEL_SCALE
                val coreHeightX4 = tile.coreHeight * MODEL_SCALE
                val corePixelsX4 = IntArray(coreWidthX4 * coreHeightX4)
                var targetIndex = 0
                for (y in 0 until coreHeightX4) {
                    val rowStart = ((cropTop + y) * modelWidth + cropLeft) * 3
                    for (x in 0 until coreWidthX4) {
                        val byteIndex = rowStart + x * 3
                        val red = modelOutput[byteIndex].toInt() and 0xff
                        val green = modelOutput[byteIndex + 1].toInt() and 0xff
                        val blue = modelOutput[byteIndex + 2].toInt() and 0xff
                        val alpha = (alphaPixelsX4[(cropTop + y) * modelWidth + cropLeft + x] ushr 24) and 0xff
                        corePixelsX4[targetIndex++] = (alpha shl 24) or (red shl 16) or (green shl 8) or blue
                    }
                }

                if (request.scale == 4) {
                    finalBitmap.setPixels(
                        corePixelsX4,
                        0,
                        coreWidthX4,
                        tile.x.coreStart * 4,
                        tile.y.coreStart * 4,
                        coreWidthX4,
                        coreHeightX4
                    )
                } else {
                    val coreBitmapX4 = Bitmap.createBitmap(corePixelsX4, coreWidthX4, coreHeightX4, Bitmap.Config.ARGB_8888)
                    val coreBitmapX2 = Bitmap.createScaledBitmap(
                        coreBitmapX4,
                        tile.coreWidth * 2,
                        tile.coreHeight * 2,
                        true
                    )
                    val scaledPixels = IntArray(tile.coreWidth * 2 * tile.coreHeight * 2)
                    coreBitmapX2.getPixels(scaledPixels, 0, tile.coreWidth * 2, 0, 0, tile.coreWidth * 2, tile.coreHeight * 2)
                    finalBitmap.setPixels(
                        scaledPixels,
                        0,
                        tile.coreWidth * 2,
                        tile.x.coreStart * 2,
                        tile.y.coreStart * 2,
                        tile.coreWidth * 2,
                        tile.coreHeight * 2
                    )
                    coreBitmapX2.recycle()
                    coreBitmapX4.recycle()
                }

                val progress = (index + 1).toFloat() / tiles.size.toFloat()
                withContext(Dispatchers.Main.immediate) { request.onProgress(progress) }
                if (request.yieldBetweenTiles) yield()
            }

            FileOutputStream(outputFile).use { stream ->
                if (!finalBitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)) {
                    throw IllegalStateException("输出图片编码失败。")
                }
                stream.flush()
            }
            return InferenceRunStats(
                tileCount = completedTileCount,
                totalTileInferenceNanos = totalTileInferenceNanos
            )
        } finally {
            if (session != 0L) runCatching { NcnnNative.nativeDestroySession(session) }
            outputBitmap?.recycle()
            decoder.recycle()
            inputStream.close()
        }
    }

    companion object {
        const val ANIME_MODEL_ID = "realesrgan_anime"
        private const val MODEL_SCALE = 4
    }
}
