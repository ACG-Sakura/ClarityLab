package com.claritylab.app.engine

import android.content.Context
import android.net.Uri
import com.claritylab.app.data.ImageCategory

/**
 * Stable app-facing contract for the future NCNN/Vulkan inference layer.
 * Model weights and the native runtime are intentionally not bundled in the current development milestone.
 */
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
    val tileOverlap: Int
)

sealed interface EngineResult {
    data class Success(val outputUris: List<Uri>) : EngineResult
    data class Unavailable(val reason: String) : EngineResult
    data class Failure(val reason: String) : EngineResult
}

/**
 * First milestone stub. It fails explicitly instead of pretending that AI inference ran.
 * The next implementation milestone replaces this with JNI calls into NCNN.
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
                "尚未安装模型文件：${missing.joinToString()}。当前版本先完成界面与本地图片流程。"
            }
        )
    }
}
