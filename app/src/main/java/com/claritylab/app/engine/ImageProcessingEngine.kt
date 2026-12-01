package com.claritylab.app.engine

import android.content.Context
import android.net.Uri
import com.claritylab.app.data.ImageCategory

/** Stable app-facing contract for the future NCNN/Vulkan inference layer. */
interface ImageProcessingEngine {
    suspend fun process(request: ImageProcessingRequest): EngineResult
}

/**
 * App-to-engine request. `tileSize`, `maxConcurrentTiles` and `yieldBetweenTiles` are
 * resource-scheduling hints; the current stub does not execute inference yet.
 */
data class ImageProcessingRequest(
    val source: Uri,
    val category: ImageCategory,
    val modelIds: List<String>,
    val scale: Int,
    val denoiseStrength: Float,
    val tileSize: Int,
    val tileOverlap: Int,
    val maxConcurrentTiles: Int = 1,
    val yieldBetweenTiles: Boolean = true
)

sealed interface EngineResult {
    data class Success(val outputUris: List<Uri>) : EngineResult
    data class Unavailable(val reason: String) : EngineResult
    data class Failure(val reason: String) : EngineResult
}

/**
 * Development stub. It reports missing native inference/model assets explicitly;
 * it never pretends that AI processing has happened.
 */
class NcnnImageProcessingEngine(private val context: Context) : ImageProcessingEngine {
    override suspend fun process(request: ImageProcessingRequest): EngineResult {
        val modelDirectory = context.filesDir.resolve("models")
        val missing = request.modelIds.filterNot { id ->
            modelDirectory.resolve(id).resolve("model.param").exists() &&
                modelDirectory.resolve(id).resolve("model.bin").exists()
        }
        return EngineResult.Unavailable(
            if (missing.isEmpty()) {
                "模型文件已找到，但 NCNN 原生推理模块尚未接入。"
            } else {
                "尚未安装模型文件：${missing.joinToString()}。当前版本已完成界面重构，真实 AI 推理仍在开发中。"
            }
        )
    }
}
