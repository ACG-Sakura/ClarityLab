package com.claritylab.app.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Rect
import android.os.SystemClock
import android.os.StatFs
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
import java.io.RandomAccessFile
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
    val onInferenceStatus: (InferenceStatus) -> Unit = {},
    /** Wait before dispatching the next native tile; never interrupts a tile already in JNI. */
    val onTileBoundary: suspend () -> Unit = {},
    /** Re-sampled between horizontal tile bands so thermal/memory changes affect long images. */
    val tilePolicyProvider: (() -> TileExecutionPolicy)? = null,
    /** Publishes the live tile policy to the processing UI. */
    val onTilePolicyChanged: (TileExecutionPolicy) -> Unit = {},
    /** Cooperative cancellation check used after native calls and during PNG encoding. */
    val checkCancelled: () -> Unit = {}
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
    val averageTileInferenceMillis: Long,
    /** Decode, RGB conversion and optional transparent-alpha preparation per tile. */
    val averageTilePreparationMillis: Long = 0L,
    /** Output cropping, optional downscale and RGBA disk write per tile. */
    val averageTileOutputMillis: Long = 0L,
    /** Whole-image streaming PNG encoding duration. */
    val pngEncodeElapsedMillis: Long = 0L,
    /** Core tile sizes actually used, sorted and deduplicated. */
    val tileCoreSizes: List<Int> = emptyList()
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
    val totalTileInferenceNanos: Long,
    val totalTilePreparationNanos: Long,
    val totalTileOutputNanos: Long,
    val pngEncodeNanos: Long,
    val tileCoreSizes: List<Int>
) {
    private fun averageMillis(totalNanos: Long): Long =
        if (tileCount == 0) 0L else totalNanos / tileCount / 1_000_000L

    val averageTileInferenceMillis: Long get() = averageMillis(totalTileInferenceNanos)
    val averageTilePreparationMillis: Long get() = averageMillis(totalTilePreparationNanos)
    val averageTileOutputMillis: Long get() = averageMillis(totalTileOutputNanos)
    val pngEncodeElapsedMillis: Long get() = pngEncodeNanos / 1_000_000L
}

sealed interface EngineResult {
    data class Success(
        val outputUris: List<Uri>,
        val warning: String? = null,
        val diagnostics: InferenceDiagnostics? = null
    ) : EngineResult
    data class Unavailable(val reason: String) : EngineResult
    data class Failure(val reason: String) : EngineResult
    /** A per-image policy rejection; batch processing may continue with later images. */
    data class Blocked(val reason: String) : EngineResult
}

private class NativeBackendException(message: String) : Exception(message)
private class OutputScaleLimitException(message: String) : Exception(message)
private data class PreparedRgbTile(val bytes: ByteArray, val hasTransparency: Boolean)

/**
 * First real inference backend: official Real-ESRGAN x4plus-anime NCNN model.
 * It runs one overlapped input tile at a time, crops each model output back to
 * the tile's non-overlapping core, and writes each core into a disk-backed RGBA canvas.
 *
 * Native sessions are scoped to one image so model/GPU resources are released
 * before the next image in a batch starts. This trades a small model reload cost
 * for predictable memory use on mobile devices.
 */
class NcnnImageProcessingEngine(private val context: Context) : ImageProcessingEngine {
    override suspend fun process(request: ImageProcessingRequest): EngineResult {
        if (request.category != ImageCategory.ANIME) {
            return EngineResult.Unavailable("当前已接入的模型仅适用于二次元图片。请将图片类型设为“二次元 / 动漫”。")
        }
        if (request.modelIds != listOf(ANIME_MODEL_ID)) {
            return EngineResult.Unavailable("当前已接入 Real-ESRGAN Anime。其他模型仍在适配中，请只选择该模型。")
        }
        if (request.scale !in OutputScalePolicy.supportedScales) {
            return EngineResult.Failure("当前只支持 1×、2× 和 4× 输出。")
        }
        if (request.tileSize < 32 || request.tileOverlap < 0 || request.tileOverlap >= request.tileSize) {
            return EngineResult.Failure("分块参数无效，请重试。")
        }
        if (request.maxConcurrentTiles != 1) {
            return EngineResult.Failure("当前移动端推理固定为单分块串行执行，以控制 GPU 和内存压力。")
        }
        request.checkCancelled()

        val imageStartedAt = SystemClock.elapsedRealtime()
        return try {
            withContext(Dispatchers.IO) {
                val output = createOutputFile()
                try {
                    // Validate output dimensions and cache-volume capacity before
                    // copying model files or asking NCNN to enumerate/initialize Vulkan.
                    preflightOutputStorage(request, output)
                    val modelFiles = ensureModelFiles()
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
                        averageTileInferenceMillis = stats.averageTileInferenceMillis,
                        averageTilePreparationMillis = stats.averageTilePreparationMillis,
                        averageTileOutputMillis = stats.averageTileOutputMillis,
                        pngEncodeElapsedMillis = stats.pngEncodeElapsedMillis,
                        tileCoreSizes = stats.tileCoreSizes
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
                } catch (error: ProcessingCancelledException) {
                    output.delete()
                    throw error
                } catch (error: OutputScaleLimitException) {
                    output.delete()
                    EngineResult.Blocked(error.message ?: "当前图片超过所选倍率的像素上限。")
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
        } catch (error: ProcessingCancelledException) {
            throw error
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: NativeBackendException) {
            EngineResult.Unavailable(error.message ?: "NCNN 推理环境不可用。")
        } catch (error: SecurityException) {
            EngineResult.Failure("无法读取所选图片，请重新从相册选择。")
        } catch (error: OutOfMemoryError) {
            EngineResult.Failure("图片处理期间内存不足。请降低放大倍率或使用尺寸较小的图片。")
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
        val coroutineContext = currentCoroutineContext()
        coroutineContext.ensureActive()
        val inputStream = context.contentResolver.openInputStream(request.source)
            ?: throw IllegalStateException("无法打开所选图片。")
        val decoder = try {
            BitmapRegionDecoder.newInstance(inputStream, false)
                ?: throw IllegalStateException("当前图片格式不支持分块解码。")
        } catch (error: Exception) {
            inputStream.close()
            throw error
        }

        var session = 0L
        var rawOutputFile: File? = null
        try {
            val sourceWidth = decoder.width
            val sourceHeight = decoder.height
            if (sourceWidth <= 0 || sourceHeight <= 0) {
                throw IllegalStateException("图片尺寸无效。")
            }
            OutputScalePolicy.blockReason(sourceWidth, sourceHeight, request.scale)?.let {
                throw OutputScaleLimitException(it)
            }
            val outputWidthLong = sourceWidth.toLong() * request.scale.toLong()
            val outputHeightLong = sourceHeight.toLong() * request.scale.toLong()
            if (outputWidthLong !in 1..Int.MAX_VALUE.toLong() || outputHeightLong !in 1..Int.MAX_VALUE.toLong()) {
                throw IllegalStateException("输出图片尺寸超出 PNG 格式支持范围。")
            }
            val outputWidth = outputWidthLong.toInt()
            val outputHeight = outputHeightLong.toInt()
            val rawBytes = requiredRawCanvasBytes(outputWidthLong, outputHeightLong)
            val cacheDirectory = outputFile.parentFile
                ?: throw IllegalStateException("临时输出目录无效。")
            ensureCacheCapacity(cacheDirectory, rawBytes)

            // Tile geometry is generated lazily. The policy is refreshed once per
            // horizontal band so rising thermal or memory pressure can reduce the
            // next band's core size without changing an in-flight tile.
            var activePolicy = TileExecutionPolicy(
                tileCoreSize = request.tileSize,
                tileOverlap = request.tileOverlap,
                maxConcurrentTiles = request.maxConcurrentTiles,
                yieldBetweenTiles = request.yieldBetweenTiles
            )
            val observedTileCoreSizes = sortedSetOf<Int>()
            val tiles = TilePlanner.planAdaptive(
                imageWidth = sourceWidth,
                imageHeight = sourceHeight,
                initialTileSize = request.tileSize,
                overlap = request.tileOverlap
            ) {
                activePolicy = request.tilePolicyProvider?.invoke() ?: activePolicy
                if (activePolicy.maxConcurrentTiles != 1) {
                    throw IllegalStateException("当前移动端推理固定为单分块串行执行。")
                }
                observedTileCoreSizes += activePolicy.tileCoreSize
                request.onTilePolicyChanged(activePolicy)
                activePolicy.tileCoreSize
            }
            val rawFile = File(cacheDirectory, outputFile.nameWithoutExtension + ".rgba.tmp")
            rawOutputFile = rawFile

            request.onInferenceStatus(
                InferenceStatus(
                    backend = if (useVulkan) InferenceBackend.VULKAN else InferenceBackend.CPU,
                    deviceName = if (useVulkan) deviceName else null,
                    active = false,
                    vulkanAttempted = vulkanAttempted,
                    cpuReason = cpuReason
                )
            )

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

            var completedTileCount = 0
            var nextTileNumber = 0
            var completedCorePixels = 0L
            val totalSourcePixels = sourceWidth.toLong() * sourceHeight.toLong()
            var totalTilePreparationNanos = 0L
            var totalTileInferenceNanos = 0L
            var totalTileOutputNanos = 0L
            var pngEncodeNanos = 0L
            val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888 }

            RandomAccessFile(rawFile, "rw").use { rawOutput ->
                // Pre-size the backing file. Each tile writes only its disjoint core.
                rawOutput.setLength(rawBytes)

                tiles.forEach { tile ->
                    nextTileNumber++
                    val tileNumber = nextTileNumber
                    // A pause takes effect only at a safe boundary: the previous JNI
                    // inference and its output write have completed before this gate.
                    request.onTileBoundary()
                    request.checkCancelled()
                    coroutineContext.ensureActive()

                    val tilePreparationStarted = SystemClock.elapsedRealtimeNanos()
                    val region = Rect(tile.x.readStart, tile.y.readStart, tile.x.readEnd, tile.y.readEnd)
                    val inputBitmap = decoder.decodeRegion(region, options)
                        ?: throw IllegalStateException("图片分块读取失败（第 $tileNumber 块）。")
                    val inputWidth = inputBitmap.width
                    val inputHeight = inputBitmap.height
                    val preparedInput = try {
                        // Drop the temporary source ARGB array before creating the
                        // optional 4x alpha buffer. Opaque tiles need no alpha buffer.
                        val rgbInput = prepareRgbTile(inputBitmap)
                        val alphaPixelsX4 = if (rgbInput.hasTransparency) {
                            prepareScaledAlphaPixels(inputBitmap)
                        } else {
                            null
                        }
                        Pair(rgbInput.bytes, alphaPixelsX4)
                    } finally {
                        if (!inputBitmap.isRecycled) inputBitmap.recycle()
                    }
                    val rgb = preparedInput.first
                    val alphaPixelsX4 = preparedInput.second
                    totalTilePreparationNanos += (SystemClock.elapsedRealtimeNanos() - tilePreparationStarted).coerceAtLeast(0L)

                    // Avoid dispatching another native tile if cancellation arrived while
                    // the current tile's input buffers were being prepared.
                    request.checkCancelled()
                    val tileInferenceStarted = SystemClock.elapsedRealtimeNanos()
                    val modelOutput = try {
                        NcnnNative.nativeProcessTile(session, rgb, inputWidth, inputHeight)
                    } catch (error: UnsatisfiedLinkError) {
                        throw NativeBackendException("NCNN 分块推理 JNI 接口不可用：${error.message ?: "未知错误"}")
                    } ?: throw NativeBackendException("模型推理失败（第 $tileNumber 块）。")
                    // The native call is not interruptible. Observe cancellation as soon as it
                    // returns, before allocating/copying the model's full tile output.
                    coroutineContext.ensureActive()
                    request.checkCancelled()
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

                    val tileOutputStarted = SystemClock.elapsedRealtimeNanos()
                    val modelWidth = inputWidth * MODEL_SCALE
                    val modelHeight = inputHeight * MODEL_SCALE
                    val expectedBytes = modelWidth.toLong() * modelHeight.toLong() * 3L
                    if (expectedBytes > Int.MAX_VALUE || modelOutput.size.toLong() != expectedBytes) {
                        throw NativeBackendException("模型输出尺寸异常（第 $tileNumber 块）。")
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
                            val alpha = alphaPixelsX4
                                ?.get((cropTop + y) * modelWidth + cropLeft + x)
                                ?.ushr(24)?.and(0xff) ?: 0xff
                            corePixelsX4[targetIndex++] = (alpha shl 24) or (red shl 16) or (green shl 8) or blue
                        }
                    }

                    if (request.scale == MODEL_SCALE) {
                        // Native 4x output is written without an additional resize.
                        writeArgbTileToRaw(
                            rawOutput,
                            outputWidth,
                            tile.x.coreStart * request.scale,
                            tile.y.coreStart * request.scale,
                            coreWidthX4,
                            coreHeightX4,
                            corePixelsX4
                        )
                    } else {
                        // 2x and 1x are filtered downscales of the model's native 4x
                        // output. They reduce final dimensions and disk use, but do
                        // not reduce the NCNN model's underlying 4x inference work.
                        val targetWidth = tile.coreWidth * request.scale
                        val targetHeight = tile.coreHeight * request.scale
                        val coreBitmapX4 = Bitmap.createBitmap(
                            corePixelsX4, coreWidthX4, coreHeightX4, Bitmap.Config.ARGB_8888
                        )
                        try {
                            val scaledBitmap = Bitmap.createScaledBitmap(
                                coreBitmapX4,
                                targetWidth,
                                targetHeight,
                                true
                            )
                            try {
                                val scaledPixels = IntArray(targetWidth * targetHeight)
                                scaledBitmap.getPixels(
                                    scaledPixels, 0, targetWidth,
                                    0, 0, targetWidth, targetHeight
                                )
                                writeArgbTileToRaw(
                                    rawOutput,
                                    outputWidth,
                                    tile.x.coreStart * request.scale,
                                    tile.y.coreStart * request.scale,
                                    targetWidth,
                                    targetHeight,
                                    scaledPixels
                                )
                            } finally {
                                if (scaledBitmap !== coreBitmapX4 && !scaledBitmap.isRecycled) scaledBitmap.recycle()
                            }
                        } finally {
                            if (!coreBitmapX4.isRecycled) coreBitmapX4.recycle()
                        }
                    }
                    totalTileOutputNanos += (SystemClock.elapsedRealtimeNanos() - tileOutputStarted).coerceAtLeast(0L)

                    completedCorePixels += tile.coreWidth.toLong() * tile.coreHeight.toLong()
                    // Pixel-area progress remains monotonic even when the tile size
                    // changes between bands and the total tile count is not known ahead.
                    val progress = 0.95f * completedCorePixels.toFloat() / totalSourcePixels.toFloat()
                    withContext(Dispatchers.Main.immediate) { request.onProgress(progress.coerceIn(0f, 0.95f)) }
                    if (activePolicy.yieldBetweenTiles) yield()
                }
                rawOutput.fd.sync()
            }

            coroutineContext.ensureActive()
            request.checkCancelled()
            val pngEncodeStarted = SystemClock.elapsedRealtimeNanos()
            StreamingPngEncoder.encode(
                rgbaFile = rawFile,
                pngFile = outputFile,
                width = outputWidth,
                height = outputHeight,
                checkCancelled = {
                    coroutineContext.ensureActive()
                    request.checkCancelled()
                }
            )
            pngEncodeNanos = (SystemClock.elapsedRealtimeNanos() - pngEncodeStarted).coerceAtLeast(0L)
            coroutineContext.ensureActive()
            request.checkCancelled()
            withContext(Dispatchers.Main.immediate) { request.onProgress(1f) }

            return InferenceRunStats(
                tileCount = completedTileCount,
                totalTileInferenceNanos = totalTileInferenceNanos,
                totalTilePreparationNanos = totalTilePreparationNanos,
                totalTileOutputNanos = totalTileOutputNanos,
                pngEncodeNanos = pngEncodeNanos,
                tileCoreSizes = observedTileCoreSizes.toList()
            )
        } finally {
            if (session != 0L) runCatching { NcnnNative.nativeDestroySession(session) }
            rawOutputFile?.delete()
            decoder.recycle()
            inputStream.close()
        }
    }

    /** Extract model RGB and note whether any source pixel actually needs alpha preservation. */
    private fun prepareRgbTile(inputBitmap: Bitmap): PreparedRgbTile {
        val width = inputBitmap.width
        val height = inputBitmap.height
        val sourcePixels = IntArray(width * height)
        inputBitmap.getPixels(sourcePixels, 0, width, 0, 0, width, height)

        val rgb = ByteArray(sourcePixels.size * 3)
        var hasTransparency = false
        var rgbOffset = 0
        for (pixel in sourcePixels) {
            val alpha = (pixel ushr 24) and 0xff
            if (alpha != 0xff) hasTransparency = true
            rgb[rgbOffset++] = ((pixel shr 16) and 0xff).toByte()
            rgb[rgbOffset++] = ((pixel shr 8) and 0xff).toByte()
            rgb[rgbOffset++] = (pixel and 0xff).toByte()
        }
        return PreparedRgbTile(rgb, hasTransparency)
    }

    /** Build the x4 alpha plane only for tiles that contain at least one non-opaque pixel. */
    private fun prepareScaledAlphaPixels(inputBitmap: Bitmap): IntArray {
        val scaledWidth = inputBitmap.width * MODEL_SCALE
        val scaledHeight = inputBitmap.height * MODEL_SCALE
        val scaledBitmap = Bitmap.createScaledBitmap(inputBitmap, scaledWidth, scaledHeight, true)
        try {
            return IntArray(scaledWidth * scaledHeight).also { pixels ->
                scaledBitmap.getPixels(pixels, 0, scaledWidth, 0, 0, scaledWidth, scaledHeight)
            }
        } finally {
            if (scaledBitmap !== inputBitmap && !scaledBitmap.isRecycled) scaledBitmap.recycle()
        }
    }

    @Suppress("DEPRECATION")
    private fun preflightOutputStorage(request: ImageProcessingRequest, outputFile: File) {
        val inputStream = context.contentResolver.openInputStream(request.source)
            ?: throw IllegalStateException("无法打开所选图片。")
        val decoder = try {
            BitmapRegionDecoder.newInstance(inputStream, false)
                ?: throw IllegalStateException("当前图片格式不支持分块解码。")
        } catch (error: Exception) {
            inputStream.close()
            throw error
        }
        try {
            OutputScalePolicy.blockReason(decoder.width, decoder.height, request.scale)?.let {
                throw OutputScaleLimitException(it)
            }
            val width = decoder.width.toLong() * request.scale.toLong()
            val height = decoder.height.toLong() * request.scale.toLong()
            if (width !in 1..Int.MAX_VALUE.toLong() || height !in 1..Int.MAX_VALUE.toLong()) {
                throw IllegalStateException("输出图片尺寸超出 PNG 格式支持范围。")
            }
            val cacheDirectory = outputFile.parentFile
                ?: throw IllegalStateException("临时输出目录无效。")
            ensureCacheCapacity(cacheDirectory, requiredRawCanvasBytes(width, height))
        } finally {
            decoder.recycle()
            inputStream.close()
        }
    }

    private fun requiredRawCanvasBytes(width: Long, height: Long): Long {
        val rowBytes = width * 4L
        if (rowBytes > Int.MAX_VALUE - 1L) {
            throw IllegalStateException("输出图片单行数据过大，无法安全编码。")
        }
        val rawBytes = rowBytes * height
        if (rawBytes <= 0L || rawBytes > (Long.MAX_VALUE - MIN_FREE_DISK_RESERVE_BYTES) / 2L) {
            throw IllegalStateException("预计输出文件过大，无法安全处理。")
        }
        return rawBytes
    }

    private fun ensureCacheCapacity(cacheDirectory: File, rawBytes: Long) {
        // Reserve room for the disk-backed RGBA canvas, the PNG produced beside it,
        // and a fixed margin for filesystem metadata/temporary operations.
        val requiredFreeBytes = rawBytes * 2L + MIN_FREE_DISK_RESERVE_BYTES
        val availableBytes = StatFs(cacheDirectory.absolutePath).availableBytes
        if (availableBytes < requiredFreeBytes) {
            throw IllegalStateException(
                "磁盘空间不足：当前倍率输出预计需要约 ${formatMiB(requiredFreeBytes)} MB 临时空间，" +
                    "当前可用 ${formatMiB(availableBytes)} MB。请清理存储空间或选择更低的输出倍率。"
            )
        }
    }

    private fun writeArgbTileToRaw(
        output: RandomAccessFile,
        outputImageWidth: Int,
        startX: Int,
        startY: Int,
        tileWidth: Int,
        tileHeight: Int,
        pixels: IntArray
    ) {
        require(tileWidth > 0 && tileHeight > 0 && pixels.size == tileWidth * tileHeight)
        require(startX >= 0 && startY >= 0 && startX + tileWidth <= outputImageWidth)
        val rowBytes = ByteArray(tileWidth * 4)
        for (row in 0 until tileHeight) {
            var target = 0
            val source = row * tileWidth
            for (column in 0 until tileWidth) {
                val argb = pixels[source + column]
                rowBytes[target++] = ((argb shr 16) and 0xff).toByte()
                rowBytes[target++] = ((argb shr 8) and 0xff).toByte()
                rowBytes[target++] = (argb and 0xff).toByte()
                rowBytes[target++] = ((argb ushr 24) and 0xff).toByte()
            }
            val pixelOffset = (startY.toLong() + row.toLong()) * outputImageWidth.toLong() + startX.toLong()
            output.seek(pixelOffset * 4L)
            output.write(rowBytes)
        }
    }

    private fun formatMiB(bytes: Long): Long = bytes.coerceAtLeast(0L) / (1024L * 1024L)

    companion object {
        const val ANIME_MODEL_ID = "realesrgan_anime"
        private const val MODEL_SCALE = 4
        private const val MIN_FREE_DISK_RESERVE_BYTES = 64L * 1024L * 1024L
    }
}
