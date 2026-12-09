package com.claritylab.app

import android.app.ActivityManager
import android.content.ContentResolver
import android.content.Context
import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.PowerManager
import android.provider.OpenableColumns
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.claritylab.app.data.ImageCategory
import com.claritylab.app.data.ModelCatalog
import com.claritylab.app.data.ModelSpec
import com.claritylab.app.engine.DeviceResourcePolicy
import com.claritylab.app.engine.EngineResult
import com.claritylab.app.engine.ImageProcessingRequest
import com.claritylab.app.engine.InferenceBackend
import com.claritylab.app.engine.InferenceDiagnostics
import com.claritylab.app.engine.InferenceStatus
import com.claritylab.app.engine.NcnnImageProcessingEngine
import com.claritylab.app.engine.OutputScalePolicy
import com.claritylab.app.engine.TileExecutionPolicy
import com.claritylab.app.engine.TilePauseGate
import com.claritylab.app.util.CacheSessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import java.io.File
import java.io.FileInputStream
import java.util.UUID

private const val MAX_BATCH_IMAGES = 10

class MainActivity : ComponentActivity() {
    private lateinit var cacheSessionManager: CacheSessionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cacheSessionManager = CacheSessionManager(applicationContext)
        setContent { ClarityLabTheme { ClarityLabApp() } }
    }

    override fun onDestroy() {
        if (::cacheSessionManager.isInitialized && isFinishing) runCatching { cacheSessionManager.clearSession() }
        super.onDestroy()
    }
}

private enum class SettingsSheet { CATEGORY, MODELS, OUTPUT }
private enum class AppPage { HOME, PROCESSING, RESULT, VIEWER }

private enum class DenoisePreset(val title: String, val normalizedValue: Float) {
    OFF("关闭", 0f),
    LIGHT("轻度", 0.25f),
    STANDARD("标准", 0.5f),
    STRONG("强力", 1f)
}

private enum class BatchStatus(val title: String) {
    QUEUED("等待中"),
    PROCESSING("处理中"),
    COMPLETED("已完成"),
    FAILED("处理失败"),
    BLOCKED("暂不可处理"),
    CANCELLING("正在取消"),
    CANCELLED("已取消")
}

private data class ImageInfo(
    val width: Int,
    val height: Int,
    val mimeType: String,
    val sizeBytes: Long?
) {
    val resolution: String get() = "$width × $height"
    val pixelCount: Long get() = OutputScalePolicy.pixelCount(width, height)
    fun expectedResolution(scale: Int): String = "${width.toLong() * scale} × ${height.toLong() * scale}"
}

private data class PreviewData(val bitmap: Bitmap?, val info: ImageInfo?)
private data class PickedImage(val uri: Uri, val info: ImageInfo, val thumbnail: Bitmap?)
private data class BatchTask(
    val image: PickedImage,
    val status: BatchStatus = BatchStatus.QUEUED,
    val message: String? = null,
    val progress: Float = 0f,
    val outputUris: List<Uri> = emptyList(),
    val savedUris: List<Uri> = emptyList(),
    val inferenceStatus: InferenceStatus? = null,
    val inferenceDiagnostics: InferenceDiagnostics? = null
)

@Composable
private fun ClarityLabTheme(content: @Composable () -> Unit) {
    val colors = lightColorScheme(
        primary = Color(0xFF245CC8),
        onPrimary = Color.White,
        primaryContainer = Color(0xFFDCE7FF),
        onPrimaryContainer = Color(0xFF102E68),
        secondary = Color(0xFF4F668D),
        background = Color(0xFFF5F8FF),
        surface = Color.White,
        surfaceVariant = Color(0xFFECF1FA),
        outline = Color(0xFFB8C6DD)
    )
    MaterialTheme(colorScheme = colors, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ClarityLabApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = remember(context) { NcnnImageProcessingEngine(context.applicationContext) }
    val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }
    val tilePauseGate = remember { TilePauseGate() }

    var selectedCategory by remember { mutableStateOf(ImageCategory.ANIME) }
    val selectedImages = remember { mutableStateListOf<PickedImage>() }
    var currentUri by remember { mutableStateOf<Uri?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var viewerBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var previewLoading by remember { mutableStateOf(false) }
    var viewerLoading by remember { mutableStateOf(false) }
    var scale by remember { mutableIntStateOf(4) }
    var denoisePreset by remember { mutableStateOf(DenoisePreset.STANDARD) }
    var activeSheet by remember { mutableStateOf<SettingsSheet?>(null) }
    var page by remember { mutableStateOf(AppPage.HOME) }
    var dialogMessage by remember { mutableStateOf<String?>(null) }
    val selectedModels = remember { mutableStateListOf("realesrgan_anime") }

    val batchTasks = remember { mutableStateListOf<BatchTask>() }
    var batchJob by remember { mutableStateOf<Job?>(null) }
    var isBatchPaused by remember { mutableStateOf(false) }
    var cancelAfterCurrent by remember { mutableStateOf(false) }
    var cancelAllRequested by remember { mutableStateOf(false) }
    var cancelNotice by remember { mutableStateOf<String?>(null) }
    var showCancelAllDialog by remember { mutableStateOf(false) }
    var resumeSignal by remember {
        mutableStateOf(CompletableDeferred<Unit>().also { it.complete(Unit) })
    }
    var batchPolicy by remember { mutableStateOf(TileExecutionPolicy.default()) }
    var batchSummary by remember { mutableStateOf("") }
    var savingOutputs by remember { mutableStateOf(false) }
    var isReturningHome by remember { mutableStateOf(false) }
    var saveOutputsMessage by remember { mutableStateOf<String?>(null) }

    fun loadCurrentPreview(uri: Uri?) {
        val selectedInfo = uri?.let { selected -> selectedImages.firstOrNull { it.uri == selected }?.info }
        if (selectedInfo != null) {
            val allowed = OutputScalePolicy.allowedScales(selectedInfo.width, selectedInfo.height)
            if (scale !in allowed) scale = OutputScalePolicy.maxAllowedScale(selectedInfo.width, selectedInfo.height) ?: 1
        }
        currentUri = uri
        previewBitmap = null
        if (uri == null) {
            previewLoading = false
            return
        }
        previewLoading = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                loadDownsampledPreview(context.contentResolver, uri, maxPreviewSide = 1500)
            }
            if (currentUri == uri) {
                previewBitmap = result.bitmap
                previewLoading = false
                if (result.bitmap == null) snackbarHostState.showSnackbar("无法读取这张图片，请尝试重新选择。")
            }
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(maxItems = MAX_BATCH_IMAGES)
    ) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val known = selectedImages.map { it.uri.toString() }.toSet()
                val newUris = uris.distinctBy { it.toString() }.filterNot { it.toString() in known }
                val capacity = (MAX_BATCH_IMAGES - selectedImages.size).coerceAtLeast(0)
                val accepted = newUris.take(capacity)
                val loaded = withContext(Dispatchers.IO) {
                    accepted.mapNotNull { uri ->
                        val thumb = loadDownsampledPreview(context.contentResolver, uri, maxPreviewSide = 240)
                        val info = thumb.info
                        if (info == null) null else PickedImage(uri, info, thumb.bitmap)
                    }
                }
                val wasEmpty = selectedImages.isEmpty()
                selectedImages.addAll(loaded)
                if (wasEmpty && loaded.isNotEmpty()) loadCurrentPreview(loaded.first().uri)
                if (newUris.size > accepted.size) {
                    snackbarHostState.showSnackbar("一次最多保留 $MAX_BATCH_IMAGES 张图片。")
                }
                if (loaded.size < accepted.size) snackbarHostState.showSnackbar("有图片无法读取，已跳过。")
            }
        }
    }

    fun openViewer() {
        val uri = currentUri ?: return
        page = AppPage.VIEWER
        viewerBitmap = previewBitmap
        viewerLoading = true
        scope.launch {
            val largePreview = withContext(Dispatchers.IO) {
                loadDownsampledPreview(context.contentResolver, uri, maxPreviewSide = 3200)
            }
            if (currentUri == uri) viewerBitmap = largePreview.bitmap ?: previewBitmap
            viewerLoading = false
        }
    }

    fun removeImage(index: Int) {
        if (index !in selectedImages.indices) return
        val removedUri = selectedImages.removeAt(index).uri
        if (removedUri == currentUri) {
            val next = selectedImages.getOrNull(index.coerceAtMost(selectedImages.lastIndex))
                ?: selectedImages.lastOrNull()
            loadCurrentPreview(next?.uri)
        }
    }

    fun clearBatchSelection() {
        val bitmapsToRelease = (selectedImages.mapNotNull { it.thumbnail } + listOfNotNull(previewBitmap)).distinct()
        selectedImages.clear()
        loadCurrentPreview(null)
        scope.launch {
            withFrameNanos { }
            withContext(Dispatchers.IO) {
                bitmapsToRelease.forEach { bitmap ->
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }
        }
    }

    /**
     * Leaving the result page ends the current batch session. This clears only
     * transient input/preview/task/output state; user settings and images already
     * saved into MediaStore are deliberately left untouched.
     */
    fun returnToHomeAndClearBatch() {
        if (savingOutputs || isReturningHome) {
            val message = if (savingOutputs) "正在保存图片，保存完成后再返回首页。" else "正在清理本次任务，请稍候。"
            scope.launch { snackbarHostState.showSnackbar(message) }
            return
        }

        val bitmapsToRelease = buildList {
            selectedImages.mapNotNullTo(this) { it.thumbnail }
            batchTasks.mapNotNullTo(this) { it.image.thumbnail }
            previewBitmap?.let { add(it) }
            viewerBitmap?.let { add(it) }
        }.distinct()

        isReturningHome = true
        scope.launch {
            // Finish deleting the previous output directory before enabling a new
            // batch. This avoids a cleanup/new-output race if the user taps Start
            // immediately after returning to Home.
            val cleanupFailure = runCatching {
                withContext(Dispatchers.IO) {
                    CacheSessionManager(context.applicationContext).clearSession()
                }
            }.exceptionOrNull()
            if (cleanupFailure != null) {
                isReturningHome = false
                snackbarHostState.showSnackbar("临时文件清理失败：${cleanupFailure.message ?: "请重启应用后重试。"}")
                return@launch
            }

            selectedImages.clear()
            batchTasks.clear()
            currentUri = null
            previewBitmap = null
            viewerBitmap = null
            previewLoading = false
            viewerLoading = false
            activeSheet = null
            isBatchPaused = false
            cancelAfterCurrent = false
            cancelAllRequested = false
            cancelNotice = null
            resumeSignal = CompletableDeferred<Unit>().also { it.complete(Unit) }
            tilePauseGate.reset()
            batchPolicy = TileExecutionPolicy.default()
            batchSummary = ""
            saveOutputsMessage = null
            batchJob = null
            page = AppPage.HOME
            isReturningHome = false

            // Wait until the old Home/Result composition is gone before explicitly
            // recycling bitmaps that may have been referenced by its Image nodes.
            withFrameNanos { }
            withContext(Dispatchers.IO) {
                bitmapsToRelease.forEach { bitmap ->
                    if (!bitmap.isRecycled) bitmap.recycle()
                }
            }
        }
    }

    fun updateTask(index: Int, task: BatchTask) {
        if (index in batchTasks.indices) batchTasks[index] = task
    }

    fun markQueuedTasksCancelled(message: String) {
        for (pending in batchTasks.indices) {
            val queued = batchTasks[pending]
            if (queued.status == BatchStatus.QUEUED) {
                updateTask(pending, queued.copy(status = BatchStatus.CANCELLED, message = message))
            }
        }
    }

    fun startBatch() {
        if (selectedImages.isEmpty()) {
            scope.launch { snackbarHostState.showSnackbar("请先选择图片。") }
            return
        }
        if (selectedModels.isEmpty()) {
            scope.launch { snackbarHostState.showSnackbar("请至少选择一个 AI 模型。") }
            return
        }
        batchJob?.cancel()
        tilePauseGate.reset()
        batchTasks.clear()
        batchTasks.addAll(selectedImages.map { BatchTask(it) })
        isBatchPaused = false
        cancelAfterCurrent = false
        cancelAllRequested = false
        cancelNotice = null
        resumeSignal = CompletableDeferred<Unit>().also { it.complete(Unit) }
        batchPolicy = DeviceResourcePolicy.current(context)
        batchSummary = "正在准备批量任务。"
        saveOutputsMessage = null
        savingOutputs = false
        page = AppPage.PROCESSING

        val modelIds = selectedModels.toList()
        val category = selectedCategory
        val outputScale = scale
        val denoise = denoisePreset.normalizedValue
        batchJob = scope.launch {
            var blocked = false
            for (index in batchTasks.indices) {
                if (cancelAllRequested || cancelAfterCurrent) break
                if (isBatchPaused) resumeSignal.await()
                if (cancelAllRequested || cancelAfterCurrent) break

                val task = batchTasks[index]
                // Recheck system thermal/memory pressure between images; the native engine
                // dispatches only one tile at a time and yields after each completed tile.
                val livePolicy = DeviceResourcePolicy.current(context)
                batchPolicy = livePolicy
                updateTask(
                    index,
                    task.copy(
                        status = BatchStatus.PROCESSING,
                        message = "正在检测推理设备。",
                        inferenceStatus = null,
                        inferenceDiagnostics = null
                    )
                )
                val result = try {
                    withContext(Dispatchers.Default) {
                        engine.process(
                            ImageProcessingRequest(
                                source = task.image.uri,
                                category = category,
                                modelIds = modelIds,
                                scale = outputScale,
                                denoiseStrength = denoise,
                                tileSize = livePolicy.tileCoreSize,
                                tileOverlap = livePolicy.tileOverlap,
                                maxConcurrentTiles = livePolicy.maxConcurrentTiles,
                                yieldBetweenTiles = livePolicy.yieldBetweenTiles,
                                tilePolicyProvider = { DeviceResourcePolicy.current(context) },
                                onTilePolicyChanged = { updatedPolicy ->
                                    scope.launch(Dispatchers.Main.immediate) {
                                        batchPolicy = updatedPolicy
                                    }
                                },
                                onProgress = { fraction ->
                                    scope.launch(Dispatchers.Main.immediate) {
                                        val latest = batchTasks.getOrNull(index) ?: return@launch
                                        val progressMessage = if (latest.status == BatchStatus.CANCELLING) latest.message else "当前图片处理 ${(fraction * 100).toInt()}%"
                                        updateTask(index, latest.copy(progress = fraction.coerceIn(0f, 1f), message = progressMessage))
                                    }
                                },
                                onTileBoundary = { tilePauseGate.awaitIfPaused() },
                                checkCancelled = { tilePauseGate.throwIfCancelled() },
                                onInferenceStatus = { status ->
                                    scope.launch(Dispatchers.Main.immediate) {
                                        val latest = batchTasks.getOrNull(index) ?: return@launch
                                        updateTask(index, latest.copy(inferenceStatus = status))
                                    }
                                }
                            )
                        )
                    }
                } catch (cancelled: com.claritylab.app.engine.ProcessingCancelledException) {
                    if (!cancelAllRequested) throw cancelled
                    val latest = batchTasks.getOrNull(index) ?: task
                    updateTask(
                        index,
                        latest.copy(
                            status = BatchStatus.CANCELLED,
                            progress = 0f,
                            message = "已取消当前图片；未完成的临时输出已清理。",
                            outputUris = emptyList()
                        )
                    )
                    markQueuedTasksCancelled("用户取消了全部任务。")
                    null
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (error: Exception) {
                    EngineResult.Failure(error.message ?: "处理时发生未知错误。")
                }
                if (result == null) break
                when (result) {
                    is EngineResult.Success -> {
                        val latest = batchTasks.getOrNull(index) ?: task
                        updateTask(
                            index,
                            latest.copy(
                                status = BatchStatus.COMPLETED,
                                progress = 1f,
                                message = result.warning?.let { "处理完成。$it" } ?: "处理完成。",
                                outputUris = result.outputUris,
                                inferenceStatus = result.diagnostics?.toStatus() ?: latest.inferenceStatus,
                                inferenceDiagnostics = result.diagnostics
                            )
                        )
                    }
                    is EngineResult.Failure -> {
                        val latest = batchTasks.getOrNull(index) ?: task
                        updateTask(index, latest.copy(status = BatchStatus.FAILED, progress = 0f, message = result.reason))
                    }
                    is EngineResult.Blocked -> {
                        val latest = batchTasks.getOrNull(index) ?: task
                        updateTask(index, latest.copy(status = BatchStatus.BLOCKED, progress = 0f, message = result.reason))
                    }
                    is EngineResult.Unavailable -> {
                        updateTask(index, task.copy(status = BatchStatus.BLOCKED, progress = 0f, message = result.reason))
                        for (pending in index + 1 until batchTasks.size) {
                            val cancellationRequested = cancelAfterCurrent || cancelAllRequested
                            val stopStatus = if (cancellationRequested) BatchStatus.CANCELLED else BatchStatus.BLOCKED
                            val stopMessage = if (cancellationRequested) "用户取消了剩余任务。" else "推理环境不可用，未启动此图片。"
                            updateTask(pending, batchTasks[pending].copy(status = stopStatus, message = stopMessage))
                        }
                        blocked = !(cancelAfterCurrent || cancelAllRequested)
                        break
                    }
                }
            }
            val policyBlockedCount = batchTasks.count { it.status == BatchStatus.BLOCKED }
            tilePauseGate.reset()
            isBatchPaused = false
            batchSummary = when {
                cancelAllRequested -> "已取消全部未完成任务。已完成图片的结果会保留；正在处理的图片会在安全边界停止并清理未完成的临时输出。"
                blocked -> "推理环境不可用或模型不匹配，剩余图片已安全停止。"
                cancelAfterCurrent -> "已停止后续图片任务。"
                policyBlockedCount > 0 -> "批量任务已执行完毕，${policyBlockedCount} 张图片因像素数或处理条件不符合而跳过。"
                else -> "批量任务已执行完毕。"
            }
            page = AppPage.RESULT
            batchJob = null
        }
    }

    fun saveCompletedOutputs() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            saveOutputsMessage = "保存到系统相册需要 Android 10 或更高版本。"
            return
        }
        if (savingOutputs) return
        val pendingCount = batchTasks.sumOf { it.outputUris.size }
        if (pendingCount == 0) {
            saveOutputsMessage = "没有待保存的处理结果。"
            return
        }
        savingOutputs = true
        saveOutputsMessage = null
        scope.launch {
            var savedCount = 0
            var failedCount = 0
            for (index in batchTasks.indices) {
                val task = batchTasks[index]
                if (task.outputUris.isEmpty()) continue
                val savedForTask = mutableListOf<Uri>()
                val failedForTask = mutableListOf<Uri>()
                task.outputUris.forEach { outputUri ->
                    try {
                        val galleryUri = withContext(Dispatchers.IO) {
                            saveCachedOutputToGallery(context, outputUri)
                        }
                        savedForTask += galleryUri
                        savedCount++
                        outputUri.path?.let { File(it).delete() }
                    } catch (_: Exception) {
                        failedForTask += outputUri
                        failedCount++
                    }
                }
                updateTask(
                    index,
                    task.copy(
                        outputUris = failedForTask,
                        savedUris = task.savedUris + savedForTask,
                        message = if (failedForTask.isEmpty()) "已保存到系统相册。" else "部分保存失败，可再次尝试。"
                    )
                )
            }
            saveOutputsMessage = when {
                savedCount > 0 && failedCount == 0 -> "已成功保存 $savedCount 张图片到 Pictures/ClarityLab。"
                savedCount > 0 -> "成功保存 $savedCount 张，另有 $failedCount 张保存失败。"
                else -> "保存失败，请检查存储空间后重试。"
            }
            savingOutputs = false
        }
    }

    BackHandler(enabled = activeSheet != null || page == AppPage.VIEWER || page == AppPage.RESULT) {
        when {
            activeSheet != null -> activeSheet = null
            page == AppPage.VIEWER -> {
                page = AppPage.HOME
                viewerBitmap = null
                viewerLoading = false
            }
            page == AppPage.RESULT -> returnToHomeAndClearBatch()
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            if (page != AppPage.VIEWER) {
                TopAppBar(
                    title = { Text("ClarityLab", fontWeight = FontWeight.Bold) },
                    actions = {
                        AssistChip(
                            onClick = {
                                dialogMessage = "ClarityLab 在本机完成图片处理，不上传图片。当前版本 v0.2.1；Real-ESRGAN Anime 已支持 Vulkan/CPU 推理，其他模型仍在适配。"
                            },
                            label = { Text("纯本地") },
                            leadingIcon = {
                                androidx.compose.material3.Icon(Icons.Rounded.Lock, null, Modifier.size(16.dp))
                            },
                            modifier = Modifier.padding(end = 8.dp)
                        )
                    }
                )
            }
        },
        snackbarHost = { androidx.compose.material3.SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        when (page) {
            AppPage.HOME -> HomePage(
                modifier = Modifier.padding(innerPadding),
                images = selectedImages,
                currentUri = currentUri,
                previewBitmap = previewBitmap,
                previewLoading = previewLoading,
                scale = scale,
                selectedCategory = selectedCategory,
                selectedModels = selectedModels.mapNotNull { id -> ModelCatalog.all.find { it.id == id } },
                denoisePreset = denoisePreset,
                onPickImages = {
                    if (selectedImages.size >= MAX_BATCH_IMAGES) {
                        scope.launch { snackbarHostState.showSnackbar("已达到 $MAX_BATCH_IMAGES 张图片上限。") }
                    } else {
                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    }
                },
                onSelectImage = { image -> loadCurrentPreview(image.uri) },
                onRemoveImage = ::removeImage,
                onClearImages = ::clearBatchSelection,
                onOpenViewer = ::openViewer,
                onOpenSheet = { activeSheet = it },
                onStartProcessing = ::startBatch
            )
            AppPage.PROCESSING -> BatchProcessingPage(
                modifier = Modifier.padding(innerPadding),
                tasks = batchTasks,
                isPaused = isBatchPaused,
                cancelNotice = cancelNotice,
                cancelRequested = cancelAfterCurrent || cancelAllRequested,
                cancelAllRequested = cancelAllRequested,
                policy = batchPolicy,
                onPause = {
                    if (!isBatchPaused) {
                        tilePauseGate.pause()
                        resumeSignal = CompletableDeferred()
                        isBatchPaused = true
                    }
                },
                onResume = {
                    isBatchPaused = false
                    tilePauseGate.resume()
                    resumeSignal.complete(Unit)
                },
                onCancel = {
                    if (!cancelAfterCurrent && !cancelAllRequested) {
                        cancelAfterCurrent = true
                        cancelNotice = "已取消后续任务；当前图片会继续处理，完成后停止队列。"
                        markQueuedTasksCancelled("用户取消了剩余任务。")
                        isBatchPaused = false
                        tilePauseGate.resume()
                        resumeSignal.complete(Unit)
                    }
                },
                onRequestCancelAll = { showCancelAllDialog = true }
            )
            AppPage.RESULT -> BatchResultPage(
                modifier = Modifier.padding(innerPadding),
                tasks = batchTasks,
                summary = batchSummary,
                saving = savingOutputs,
                returningHome = isReturningHome,
                saveMessage = saveOutputsMessage,
                onSaveOutputs = ::saveCompletedOutputs,
                onBack = ::returnToHomeAndClearBatch
            )
            AppPage.VIEWER -> FullScreenImageViewer(
                bitmap = viewerBitmap ?: previewBitmap,
                loading = viewerLoading,
                info = selectedImages.firstOrNull { it.uri == currentUri }?.info,
                onClose = {
                    page = AppPage.HOME
                    viewerBitmap = null
                    viewerLoading = false
                },
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    if (activeSheet != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { activeSheet = null },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            when (activeSheet) {
                SettingsSheet.CATEGORY -> CategorySettingsSheet(
                    selected = selectedCategory,
                    onSelect = { category ->
                        selectedCategory = category
                        val hasApplicableSelection = selectedModels.any { id ->
                            ModelCatalog.all.find { it.id == id }?.let { it.availableInApp && it.isRecommendedFor(category) } == true
                        }
                        if (!hasApplicableSelection) {
                            selectedModels.clear()
                            ModelCatalog.recommendedFirst(category).firstOrNull { it.availableInApp }?.let { selectedModels.add(it.id) }
                        }
                        activeSheet = null
                    }
                )
                SettingsSheet.MODELS -> ModelSettingsSheet(
                    category = selectedCategory,
                    selectedIds = selectedModels.toSet(),
                    onToggle = { id ->
                        if (id in selectedModels) selectedModels.remove(id)
                        else if (selectedModels.size < 3) selectedModels.add(id)
                    }
                )
                SettingsSheet.OUTPUT -> {
                    val activeInfo = selectedImages.firstOrNull { it.uri == currentUri }?.info
                    OutputSettingsSheet(
                        scale = scale,
                        denoisePreset = denoisePreset,
                        allowedScales = activeInfo?.let { OutputScalePolicy.allowedScales(it.width, it.height) }
                            ?: OutputScalePolicy.supportedScales.toSet(),
                        currentPixelCount = activeInfo?.pixelCount,
                        onScaleChange = { scale = it },
                        onDenoiseChange = { denoisePreset = it }
                    )
                }
                null -> Unit
            }
        }
    }

    if (showCancelAllDialog) {
        AlertDialog(
            onDismissRequest = { showCancelAllDialog = false },
            title = { Text("取消全部任务？") },
            text = { Text("尚未开始的图片会立即标记为已取消。正在处理的图片会在当前不可中断的 AI 分块结束后停止，未完成的临时输出会被清理。") },
            confirmButton = {
                Button(
                    onClick = {
                        showCancelAllDialog = false
                        if (!cancelAllRequested) {
                            cancelAllRequested = true
                            cancelNotice = "已请求取消全部任务：等待当前 AI 分块安全结束后停止。"
                            markQueuedTasksCancelled("用户取消了全部任务。")
                            batchTasks.indexOfFirst { it.status == BatchStatus.PROCESSING }.takeIf { it >= 0 }?.let { activeIndex ->
                                val active = batchTasks[activeIndex]
                                updateTask(activeIndex, active.copy(status = BatchStatus.CANCELLING, message = "已请求取消，正在等待当前 AI 分块结束。"))
                            }
                            isBatchPaused = false
                            tilePauseGate.cancel()
                            resumeSignal.complete(Unit)
                        }
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) { Text("确认取消全部") }
            },
            dismissButton = { TextButton(onClick = { showCancelAllDialog = false }) { Text("继续处理") } }
        )
    }

    if (dialogMessage != null) {
        AlertDialog(
            onDismissRequest = { dialogMessage = null },
            confirmButton = { Button(onClick = { dialogMessage = null }) { Text("知道了") } },
            title = { Text("ClarityLab") },
            text = { Text(dialogMessage.orEmpty()) }
        )
    }
}

@Composable
private fun HomePage(
    modifier: Modifier,
    images: List<PickedImage>,
    currentUri: Uri?,
    previewBitmap: Bitmap?,
    previewLoading: Boolean,
    scale: Int,
    selectedCategory: ImageCategory,
    selectedModels: List<ModelSpec>,
    denoisePreset: DenoisePreset,
    onPickImages: () -> Unit,
    onSelectImage: (PickedImage) -> Unit,
    onRemoveImage: (Int) -> Unit,
    onClearImages: () -> Unit,
    onOpenViewer: () -> Unit,
    onOpenSheet: (SettingsSheet) -> Unit,
    onStartProcessing: () -> Unit
) {
    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 9.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        ImagePreviewPanel(
            images = images,
            currentUri = currentUri,
            bitmap = previewBitmap,
            loading = previewLoading,
            scale = scale,
            onPick = onPickImages,
            onSelect = onSelectImage,
            onRemove = onRemoveImage,
            onClear = onClearImages,
            onOpenViewer = onOpenViewer,
            modifier = Modifier.fillMaxWidth().height(310.dp)
        )
        SettingSummaryCard(
            title = "图片类型",
            value = selectedCategory.title,
            description = "手动选择，不进行自动识别",
            onClick = { onOpenSheet(SettingsSheet.CATEGORY) }
        )
        SettingSummaryCard(
            title = "AI 模型",
            value = when (selectedModels.size) {
                0 -> "尚未选择模型"
                1 -> selectedModels.first().name
                else -> "已选择 ${selectedModels.size} 个模型"
            },
            description = selectedModels.joinToString("、") { it.name }.ifBlank { "最多选择 3 个模型进行效果对比" },
            onClick = { onOpenSheet(SettingsSheet.MODELS) }
        )
        SettingSummaryCard(
            title = "输出设置",
            value = (if (scale == 1) "1× 原尺寸增强" else "${scale}× 放大") + " · ${denoisePreset.title}降噪",
            description = images.firstOrNull { it.uri == currentUri }?.info?.let { info ->
                OutputScalePolicy.blockReason(info.width, info.height, scale)
                    ?: "单张预计输出 ${info.expectedResolution(scale)}"
            } ?: "放大倍率与降噪档位",
            onClick = { onOpenSheet(SettingsSheet.OUTPUT) }
        )
        Button(
            onClick = onStartProcessing,
            enabled = images.isNotEmpty() && !previewLoading && selectedModels.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(18.dp)
        ) {
            androidx.compose.material3.Icon(Icons.Rounded.AutoAwesome, null)
            Spacer(Modifier.width(9.dp))
            Text(if (images.size > 1) "开始批量增强（${images.size} 张）" else "开始图片增强", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ImagePreviewPanel(
    images: List<PickedImage>,
    currentUri: Uri?,
    bitmap: Bitmap?,
    loading: Boolean,
    scale: Int,
    onPick: () -> Unit,
    onSelect: (PickedImage) -> Unit,
    onRemove: (Int) -> Unit,
    onClear: () -> Unit,
    onOpenViewer: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(10.dp)) {
            Box(
                modifier = Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(17.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize().blur(26.dp),
                        contentScale = ContentScale.Crop
                    )
                    Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.22f)))
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "点击全屏查看图片",
                        modifier = Modifier.fillMaxSize().clickable(onClick = onOpenViewer),
                        contentScale = ContentScale.Fit
                    )
                    Row(
                        modifier = Modifier.align(Alignment.TopEnd).padding(7.dp),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        TextButton(onClick = onOpenViewer, contentPadding = PaddingValues(horizontal = 9.dp, vertical = 3.dp)) {
                            androidx.compose.material3.Icon(Icons.Rounded.Fullscreen, null, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(3.dp))
                            Text("全屏查看")
                        }
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        if (loading) CircularProgressIndicator() else androidx.compose.material3.Icon(
                            Icons.Rounded.PhotoLibrary,
                            null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(42.dp)
                        )
                        Spacer(Modifier.height(9.dp))
                        Text(if (loading) "正在读取图片…" else "选择图片或批量导入", fontWeight = FontWeight.Bold)
                        Text("一次最多选择 $MAX_BATCH_IMAGES 张", color = MaterialTheme.colorScheme.secondary, style = MaterialTheme.typography.bodySmall)
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = onPick, enabled = !loading) { Text("从相册选择") }
                    }
                }
            }

            if (images.isNotEmpty()) {
                val current = images.firstOrNull { it.uri == currentUri }
                Spacer(Modifier.height(7.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(current?.info?.resolution ?: "已选择 ${images.size} 张", fontWeight = FontWeight.SemiBold)
                        Text(
                            current?.info?.let { "${it.mimeType} · ${formatFileSize(it.sizeBytes)} · 预计 ${it.expectedResolution(scale)}" }
                                ?: "已选 ${images.size} 张图片",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(onClick = {
                        val index = images.indexOfFirst { it.uri == currentUri }
                        if (index >= 0) onRemove(index)
                    }) { Text("移除当前") }
                    if (images.size > 1) TextButton(onClick = onClear) { Text("清空") }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("已选择 ${images.size} / $MAX_BATCH_IMAGES 张", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onPick) { Text("继续添加") }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    images.forEachIndexed { index, image ->
                        Box(
                            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(9.dp))
                                .border(
                                    width = if (image.uri == currentUri) 2.dp else 1.dp,
                                    color = if (image.uri == currentUri) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                    shape = RoundedCornerShape(9.dp)
                                )
                                .clickable { onSelect(image) },
                            contentAlignment = Alignment.BottomStart
                        ) {
                            image.thumbnail?.let {
                                Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                            }
                            Surface(color = Color.Black.copy(alpha = 0.58f), shape = RoundedCornerShape(topEnd = 6.dp)) {
                                Text("${index + 1}", color = Color.White, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                            }
                            Surface(
                                modifier = Modifier.align(Alignment.TopEnd).size(18.dp).clickable { onRemove(index) },
                                color = Color.Black.copy(alpha = 0.68f),
                                shape = CircleShape
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    androidx.compose.material3.Icon(Icons.Rounded.Close, "移除图片", tint = Color.White, modifier = Modifier.size(12.dp))
                                }
                            }
                        }
                    }
                    Surface(
                        modifier = Modifier.size(48.dp).clickable(onClick = onPick),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(9.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            androidx.compose.material3.Icon(Icons.Rounded.Add, "继续添加", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingSummaryCard(title: String, value: String, description: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(horizontal = 15.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                Text(value, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(description, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text("修改  ›", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        }
    }
}

@Composable
private fun SheetHeader(title: String, subtitle: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 14.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(4.dp))
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
    }
}

@Composable
private fun CategorySettingsSheet(selected: ImageCategory, onSelect: (ImageCategory) -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        SheetHeader("选择图片类型", "点击后立即生效。ClarityLab 不会自动识别图片内容。")
        ImageCategory.entries.forEach { category ->
            Card(
                modifier = Modifier.fillMaxWidth().clickable { onSelect(category) },
                shape = RoundedCornerShape(15.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (selected == category) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                ),
                border = if (selected == category) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = selected == category, onClick = { onSelect(category) })
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(category.title, fontWeight = FontWeight.SemiBold)
                        Text(category.hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                    }
                }
            }
        }
    }
}

@Composable
private fun ModelSettingsSheet(category: ImageCategory, selectedIds: Set<String>, onToggle: (String) -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().heightIn(max = 680.dp).verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp).padding(bottom = 24.dp)
    ) {
        SheetHeader("选择 AI 模型", "目前先接入 Real-ESRGAN Anime；其他模型正在适配。")
        ModelCatalog.recommendedFirst(category).forEach { model ->
            val selected = model.id in selectedIds
            val enabled = model.availableInApp && (selected || selectedIds.size < 3)
            ModelSelectionCard(model, category, selected, enabled) { onToggle(model.id) }
            Spacer(Modifier.height(9.dp))
        }
        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(13.dp), modifier = Modifier.fillMaxWidth()) {
            Text(
                "已选择 ${selectedIds.size} / 3 个模型。只有标记“已接入”的模型当前可以运行。",
                modifier = Modifier.padding(12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun ModelSelectionCard(
    model: ModelSpec,
    category: ImageCategory,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val recommended = model.isRecommendedFor(category)
    val contentAlpha = if (enabled) 1f else 0.42f
    Card(
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f) else MaterialTheme.colorScheme.surface
        ),
        border = if (selected) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = selected, onCheckedChange = { if (enabled) onClick() }, enabled = enabled)
            Spacer(Modifier.width(7.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(model.name, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false), color = MaterialTheme.colorScheme.onSurface.copy(alpha = contentAlpha))
                    Spacer(Modifier.width(6.dp))
                    Surface(
                        color = if (model.availableInApp) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        shape = CircleShape
                    ) {
                        Text(
                            if (model.availableInApp) "已接入" else "开发中",
                            color = if (model.availableInApp) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.secondary,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    if (recommended) {
                        Spacer(Modifier.width(7.dp))
                        Surface(color = MaterialTheme.colorScheme.primary, shape = CircleShape) {
                            Text("推荐", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp))
                        }
                    }
                }
                Spacer(Modifier.height(5.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    model.tags.forEach { tag ->
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(6.dp)) {
                            Text(tag, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                        }
                    }
                }
                Spacer(Modifier.height(5.dp))
                Text(model.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary.copy(alpha = contentAlpha))
            }
        }
    }
}

@Composable
private fun OutputSettingsSheet(
    scale: Int,
    denoisePreset: DenoisePreset,
    allowedScales: Set<Int>,
    currentPixelCount: Long?,
    onScaleChange: (Int) -> Unit,
    onDenoiseChange: (DenoisePreset) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
        SheetHeader("输出设置", "倍率按原图总像素数限制；选择后立即生效。")
        Text("输出倍率", fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 9.dp, bottom = 8.dp)) {
            listOf(1, 2, 4).forEach { value ->
                FilterChip(
                    selected = scale == value,
                    onClick = { if (value in allowedScales) onScaleChange(value) },
                    enabled = value in allowedScales,
                    label = { Text(if (value == 1) "1× 原尺寸" else "${value}×") }
                )
            }
        }
        Text(
            currentPixelCount?.let { "当前原图约 ${String.format(Locale.US, "%.2f", it / 1_000_000.0)} MP。${if (allowedScales.isEmpty()) "当前图片暂不支持处理。" else "已禁用超过当前图片上限的倍率。"}" }
                ?: "4×：原图不超过 500 万像素；2×：不超过 1200 万像素；1×：不超过 3000 万像素。超过 3000 万像素暂不支持。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "当前 Real-ESRGAN Anime 模型始终执行 4× AI 推理，1×/2× 是将 4× 结果滤镜缩小。较低倍率可以减少最终图片尺寸和临时存储，但不会同比降低模型推理计算量。批量图片逐张校验，超限图片会单独跳过，不影响其他图片。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary
        )
        Spacer(Modifier.height(18.dp))
        Text("降噪强度", fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 10.dp)) {
            DenoisePreset.entries.forEach { preset ->
                FilterChip(
                    selected = denoisePreset == preset,
                    onClick = { onDenoiseChange(preset) },
                    label = { Text(preset.title) }
                )
            }
        }
        Spacer(Modifier.height(9.dp))
        Text(
            "当前首个接入的 Real-ESRGAN Anime 不支持独立降噪控制；该档位暂不影响此模型，后续会由支持降噪参数的模型读取。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary
        )
    }
}

@Composable
private fun BatchProcessingPage(
    modifier: Modifier,
    tasks: List<BatchTask>,
    isPaused: Boolean,
    cancelNotice: String?,
    cancelRequested: Boolean,
    cancelAllRequested: Boolean,
    policy: TileExecutionPolicy,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onCancel: () -> Unit,
    onRequestCancelAll: () -> Unit
) {
    val terminalCount = tasks.count { it.status in setOf(BatchStatus.COMPLETED, BatchStatus.FAILED, BatchStatus.BLOCKED, BatchStatus.CANCELLED) }
    val activeProgress = tasks.firstOrNull { it.status == BatchStatus.PROCESSING || it.status == BatchStatus.CANCELLING }?.progress ?: 0f
    val progress = if (tasks.isEmpty()) 0f else (terminalCount + activeProgress) / tasks.size.toFloat()
    Column(modifier = modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("批量处理", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("已结束 $terminalCount / ${tasks.size} 张 · 单张顺序执行", color = MaterialTheme.colorScheme.secondary)
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(13.dp)) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "资源保护策略：每次只运行一个分块，核心尺寸 ${policy.tileCoreSize}px；暂停会在当前分块完成后生效。",
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    style = MaterialTheme.typography.bodySmall
                )
                if (cancelNotice != null) {
                    Text(cancelNotice, color = MaterialTheme.colorScheme.onPrimaryContainer, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                }
            }
        }
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            tasks.forEachIndexed { index, task ->
                BatchTaskRow(index + 1, task)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = if (isPaused) onResume else onPause, enabled = !cancelAllRequested, modifier = Modifier.weight(1f)) {
                Text(if (isPaused) "继续" else "暂停")
            }
            OutlinedButton(onClick = onCancel, enabled = !cancelRequested, modifier = Modifier.weight(1f)) {
                Text(if (cancelRequested) "剩余任务已取消" else "取消剩余任务")
            }
        }
        Button(
            onClick = onRequestCancelAll,
            enabled = !cancelAllRequested,
            colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth()
        ) { Text("取消全部任务") }
        Text("取消剩余任务会让当前图片继续完成；取消全部任务会在当前不可中断的 AI 分块结束后停止当前图片，并取消队列。", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
    }
}

@Composable
private fun BatchResultPage(
    modifier: Modifier,
    tasks: List<BatchTask>,
    summary: String,
    saving: Boolean,
    returningHome: Boolean,
    saveMessage: String?,
    onSaveOutputs: () -> Unit,
    onBack: () -> Unit
) {
    val completed = tasks.count { it.status == BatchStatus.COMPLETED }
    val failed = tasks.count { it.status == BatchStatus.FAILED }
    val blocked = tasks.count { it.status == BatchStatus.BLOCKED }
    val cancelled = tasks.count { it.status == BatchStatus.CANCELLED }
    val unsavedCount = tasks.sumOf { it.outputUris.size }
    val savedCount = tasks.sumOf { it.savedUris.size }
    Column(modifier = modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("批量任务结果", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("完成 $completed · 失败 $failed · 暂不可处理 $blocked · 取消 $cancelled", color = MaterialTheme.colorScheme.secondary)
        Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(13.dp)) {
            Text(summary, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        if (saveMessage != null) {
            Text(saveMessage, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
        }
        Column(modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            tasks.forEachIndexed { index, task -> BatchTaskRow(index + 1, task) }
        }
        if (unsavedCount > 0) {
            Button(onClick = onSaveOutputs, enabled = !saving, modifier = Modifier.fillMaxWidth().height(52.dp)) {
                if (saving) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.onPrimary)
                else Text("保存已完成图片（$unsavedCount）到相册")
            }
        } else if (savedCount > 0) {
            Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                Text("已保存 $savedCount 张图片到相册。", modifier = Modifier.padding(12.dp), color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
        }
        Button(onClick = onBack, enabled = !saving && !returningHome, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text(if (returningHome) "正在清理本次任务…" else "返回首页")
        }
    }
}

@Composable
private fun BatchTaskRow(index: Int, task: BatchTask) {
    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Row(modifier = Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            if (task.image.thumbnail != null) {
                Image(task.image.thumbnail.asImageBitmap(), null, Modifier.size(54.dp).clip(RoundedCornerShape(8.dp)), contentScale = ContentScale.Crop)
            } else {
                Box(Modifier.size(54.dp).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
                    androidx.compose.material3.Icon(Icons.Rounded.PhotoLibrary, null)
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text("图片 $index · ${task.image.info.resolution}", fontWeight = FontWeight.SemiBold)
                Text(task.message ?: task.status.title, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                task.inferenceStatus?.let { status ->
                    val backendLabel = when {
                        status.backend == InferenceBackend.VULKAN && status.active && task.status == BatchStatus.COMPLETED -> "Vulkan GPU 推理完成"
                        status.backend == InferenceBackend.VULKAN && status.active -> "Vulkan GPU 正在推理"
                        status.backend == InferenceBackend.VULKAN -> "正在初始化 Vulkan GPU"
                        status.backend == InferenceBackend.CPU && status.vulkanAttempted && status.active && task.status == BatchStatus.COMPLETED -> "CPU 推理完成（Vulkan 回退）"
                        status.backend == InferenceBackend.CPU && status.vulkanAttempted && status.active -> "CPU 正在推理（Vulkan 回退）"
                        status.backend == InferenceBackend.CPU && status.vulkanAttempted -> "正在切换 CPU（Vulkan 回退）"
                        status.backend == InferenceBackend.CPU && status.active && task.status == BatchStatus.COMPLETED -> "CPU 推理完成"
                        status.backend == InferenceBackend.CPU && status.active -> "CPU 正在推理"
                        else -> "正在准备 CPU 推理"
                    }
                    val deviceSuffix = status.deviceName?.let { " · $it" }.orEmpty()
                    Text(
                        "推理设备：$backendLabel$deviceSuffix",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (status.backend == InferenceBackend.VULKAN) Color(0xFF23834A) else MaterialTheme.colorScheme.secondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (status.cpuReason != null) {
                        Text("CPU 原因：${status.cpuReason}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.error, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
                task.inferenceDiagnostics?.let { diagnostics ->
                    Text(
                        "总耗时 ${formatElapsed(diagnostics.totalElapsedMillis)} · ${diagnostics.tileCount} 个分块 · 平均单块 JNI 推理 ${diagnostics.averageTileInferenceMillis} ms",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        "核心块 ${diagnostics.tileCoreSizes.joinToString("/").ifBlank { "—" }} px · " +
                            "平均预处理 ${diagnostics.averageTilePreparationMillis} ms · " +
                            "平均后处理 ${diagnostics.averageTileOutputMillis} ms · " +
                            "PNG 编码 ${formatElapsed(diagnostics.pngEncodeElapsedMillis)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (task.status == BatchStatus.PROCESSING || task.status == BatchStatus.CANCELLING) {
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(progress = { task.progress }, modifier = Modifier.fillMaxWidth())
                }
                if (task.savedUris.isNotEmpty()) {
                    Text("已保存 ${task.savedUris.size} 张", style = MaterialTheme.typography.labelSmall, color = Color(0xFF23834A))
                }
            }
            Text(task.status.title, style = MaterialTheme.typography.labelSmall, color = when (task.status) {
                BatchStatus.COMPLETED -> Color(0xFF23834A)
                BatchStatus.FAILED, BatchStatus.BLOCKED -> MaterialTheme.colorScheme.error
                BatchStatus.CANCELLING -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.primary
            })
        }
    }
}


private fun formatElapsed(millis: Long): String {
    val safeMillis = millis.coerceAtLeast(0L)
    return if (safeMillis >= 60_000L) {
        val minutes = safeMillis / 60_000L
        val seconds = (safeMillis % 60_000L) / 1_000L
        "${minutes}分${seconds.toString().padStart(2, '0')}秒"
    } else {
        String.format(Locale.getDefault(), "%.1f 秒", safeMillis / 1_000.0)
    }
}

@androidx.annotation.RequiresApi(Build.VERSION_CODES.Q)
private fun saveCachedOutputToGallery(context: Context, sourceUri: Uri): Uri {
    val sourcePath = sourceUri.path ?: throw IllegalArgumentException("临时输出文件路径无效。")
    val sourceFile = File(sourcePath)
    if (!sourceFile.isFile || sourceFile.length() == 0L) {
        throw IllegalStateException("临时输出文件不存在或为空。")
    }

    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "ClarityLab_${UUID.randomUUID()}.png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/ClarityLab")
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    val destination = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        ?: throw IllegalStateException("系统相册未能创建图片条目。")
    try {
        FileInputStream(sourceFile).use { input ->
            context.contentResolver.openOutputStream(destination, "w")?.use { output ->
                input.copyTo(output)
                output.flush()
            } ?: throw IllegalStateException("无法写入系统相册。")
        }
        val completed = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
        context.contentResolver.update(destination, completed, null, null)
        return destination
    } catch (error: Exception) {
        context.contentResolver.delete(destination, null, null)
        throw error
    }
}

@Composable
private fun FullScreenImageViewer(
    bitmap: Bitmap?,
    loading: Boolean,
    info: ImageInfo?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var zoom by remember(bitmap) { mutableFloatStateOf(1f) }
    var offset by remember(bitmap) { mutableStateOf(Offset.Zero) }
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        zoom = (zoom * zoomChange).coerceIn(1f, 5f)
        offset = if (zoom <= 1f) Offset.Zero else offset + panChange
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(modifier = modifier.fillMaxSize().background(Color(0xFF101218))) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "全屏图片预览",
                    modifier = Modifier.fillMaxSize()
                        .pointerInput(bitmap) {
                            detectTapGestures(onDoubleTap = {
                                if (zoom > 1f) {
                                    zoom = 1f
                                    offset = Offset.Zero
                                } else {
                                    zoom = 2.5f
                                }
                            })
                        }
                        .transformable(transformState)
                        .graphicsLayer {
                            scaleX = zoom
                            scaleY = zoom
                            translationX = offset.x
                            translationY = offset.y
                        },
                    contentScale = ContentScale.Fit
                )
            } else {
                CircularProgressIndicator(Modifier.align(Alignment.Center), color = Color.White)
            }
            Row(
                modifier = Modifier.align(Alignment.TopStart).fillMaxWidth().padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(onClick = onClose) {
                    androidx.compose.material3.Icon(Icons.Rounded.Close, null, tint = Color.White)
                    Spacer(Modifier.width(5.dp))
                    Text("关闭", color = Color.White)
                }
                Spacer(Modifier.weight(1f))
                Text(info?.resolution ?: if (loading) "正在读取高清预览…" else "图片预览", color = Color.White)
            }
            Row(
                modifier = Modifier.align(Alignment.BottomCenter).padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                androidx.compose.material3.Icon(Icons.Rounded.ZoomIn, null, tint = Color.White)
                Spacer(Modifier.width(7.dp))
                Text("双指缩放 · 双击放大/还原", color = Color.White, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

private fun loadDownsampledPreview(resolver: ContentResolver, uri: Uri, maxPreviewSide: Int): PreviewData {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width <= 0 || height <= 0) return PreviewData(null, null)

        var sample = 1
        while (width / sample > maxPreviewSide || height / sample > maxPreviewSide) sample *= 2
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, options) }
        val sizeBytes = resolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (index >= 0 && !cursor.isNull(index)) cursor.getLong(index) else null
            } else null
        }
        PreviewData(
            bitmap,
            ImageInfo(width, height, resolver.getType(uri) ?: "image/*", sizeBytes)
        )
    } catch (_: Exception) {
        PreviewData(null, null)
    }
}

private fun formatFileSize(bytes: Long?): String {
    if (bytes == null || bytes < 0L) return "大小未知"
    return when {
        bytes >= 1024L * 1024L -> String.format(Locale.getDefault(), "%.1f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> String.format(Locale.getDefault(), "%.0f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}
