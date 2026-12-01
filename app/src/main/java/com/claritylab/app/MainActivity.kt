package com.claritylab.app

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ImageSearch
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.claritylab.app.data.ImageCategory
import com.claritylab.app.data.ModelCatalog
import com.claritylab.app.data.ModelSpec
import com.claritylab.app.engine.EngineResult
import com.claritylab.app.engine.ImageProcessingRequest
import com.claritylab.app.engine.NcnnImageProcessingEngine
import com.claritylab.app.util.CacheSessionManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

class MainActivity : ComponentActivity() {
    private lateinit var cacheSessionManager: CacheSessionManager

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        cacheSessionManager = CacheSessionManager(applicationContext)
        cacheSessionManager.prepareFreshSession()

        setContent {
            ClarityLabTheme {
                ClarityLabApp()
            }
        }
    }

    override fun onDestroy() {
        if (::cacheSessionManager.isInitialized && isFinishing) {
            cacheSessionManager.clearSession()
        }
        super.onDestroy()
    }
}

private enum class SettingsSheet {
    CATEGORY,
    MODELS,
    OUTPUT,
    ADVANCED
}

private enum class AppPage {
    HOME,
    PROCESSING,
    RESULT
}

private data class ImageInfo(
    val width: Int,
    val height: Int,
    val mimeType: String,
    val sizeBytes: Long?
) {
    val resolution: String get() = "$width × $height"
    fun expectedResolution(scale: Int): String = "${width * scale} × ${height * scale}"
}

private data class PreviewData(
    val bitmap: Bitmap?,
    val info: ImageInfo?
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

    var selectedCategory by remember { mutableStateOf(ImageCategory.ANIME) }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var imageInfo by remember { mutableStateOf<ImageInfo?>(null) }
    var previewLoading by remember { mutableStateOf(false) }
    var scale by remember { mutableIntStateOf(4) }
    var denoiseStrength by remember { mutableFloatStateOf(0.35f) }
    var activeSheet by remember { mutableStateOf<SettingsSheet?>(null) }
    var page by remember { mutableStateOf(AppPage.HOME) }
    var processingMessage by remember { mutableStateOf("正在检查本地模型…") }
    var dialogMessage by remember { mutableStateOf<String?>(null) }
    var resultUris by remember { mutableStateOf<List<Uri>>(emptyList()) }
    val selectedModels = remember { mutableStateListOf("realesrgan_anime") }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        selectedUri = uri
        previewBitmap = null
        imageInfo = null
        if (uri != null) {
            previewLoading = true
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    loadDownsampledPreview(context.contentResolver, uri)
                }
                previewBitmap = result.bitmap
                imageInfo = result.info
                previewLoading = false
                if (result.bitmap == null || result.info == null) {
                    selectedUri = null
                    snackbarHostState.showSnackbar("无法读取这张图片，请尝试选择其他图片。")
                }
            }
        }
    }

    BackHandler(enabled = page != AppPage.HOME || activeSheet != null) {
        if (activeSheet != null) activeSheet = null else page = AppPage.HOME
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text("ClarityLab", fontWeight = FontWeight.Bold)
                },
                actions = {
                    AssistChip(
                        onClick = {
                            dialogMessage = "纯本地运行：图片处理目标为在本机完成，不上传图片，也不依赖服务器。当前版本仍在接入真实 AI 推理引擎。"
                        },
                        label = { Text("纯本地") },
                        leadingIcon = {
                            androidx.compose.material3.Icon(
                                Icons.Rounded.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }
            )
        },
        snackbarHost = { androidx.compose.material3.SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        when (page) {
            AppPage.HOME -> HomePage(
                modifier = Modifier.padding(innerPadding),
                previewBitmap = previewBitmap,
                imageInfo = imageInfo,
                previewLoading = previewLoading,
                selectedCategory = selectedCategory,
                selectedModels = selectedModels.mapNotNull { id -> ModelCatalog.all.find { it.id == id } },
                scale = scale,
                denoiseStrength = denoiseStrength,
                onPickImage = {
                    imagePicker.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onRemoveImage = {
                    selectedUri = null
                    previewBitmap = null
                    imageInfo = null
                },
                onOpenSheet = { activeSheet = it },
                onStartProcessing = {
                    val uri = selectedUri
                    if (uri == null) {
                        scope.launch { snackbarHostState.showSnackbar("请先选择一张图片。") }
                    } else if (selectedModels.isEmpty()) {
                        scope.launch { snackbarHostState.showSnackbar("请至少选择一个 AI 模型。") }
                    } else {
                        page = AppPage.PROCESSING
                        processingMessage = "正在检查本地模型与推理环境…"
                        scope.launch {
                            when (val result = engine.process(
                                ImageProcessingRequest(
                                    source = uri,
                                    category = selectedCategory,
                                    modelIds = selectedModels.toList(),
                                    scale = scale,
                                    denoiseStrength = denoiseStrength,
                                    tileSize = 256,
                                    tileOverlap = 16
                                )
                            )) {
                                is EngineResult.Success -> {
                                    resultUris = result.outputUris
                                    page = AppPage.RESULT
                                }
                                is EngineResult.Unavailable -> {
                                    page = AppPage.HOME
                                    dialogMessage = result.reason
                                }
                                is EngineResult.Failure -> {
                                    page = AppPage.HOME
                                    dialogMessage = "处理失败：${result.reason}"
                                }
                            }
                        }
                    }
                }
            )
            AppPage.PROCESSING -> ProcessingPage(
                modifier = Modifier.padding(innerPadding),
                message = processingMessage,
                onCancel = {
                    page = AppPage.HOME
                    processingMessage = "已取消当前操作。"
                }
            )
            AppPage.RESULT -> ResultPage(
                modifier = Modifier.padding(innerPadding),
                originalBitmap = previewBitmap,
                originalInfo = imageInfo,
                outputUris = resultUris,
                selectedModels = selectedModels.toList(),
                onBack = { page = AppPage.HOME },
                onSave = {
                    dialogMessage = "相册保存接口将在真实 AI 推理与结果文件输出接入后启用。当前版本不会伪造保存成功状态。"
                }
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
                            ModelCatalog.all.find { it.id == id }?.isRecommendedFor(category) == true
                        }
                        if (!hasApplicableSelection) {
                            selectedModels.clear()
                            ModelCatalog.recommendedFirst(category).firstOrNull()?.let { selectedModels.add(it.id) }
                        }
                    },
                    onDone = { activeSheet = null }
                )
                SettingsSheet.MODELS -> ModelSettingsSheet(
                    category = selectedCategory,
                    selectedIds = selectedModels.toSet(),
                    onToggle = { id ->
                        if (id in selectedModels) {
                            selectedModels.remove(id)
                        } else if (selectedModels.size < 3) {
                            selectedModels.add(id)
                        } else {
                            scope.launch { snackbarHostState.showSnackbar("最多同时选择 3 个模型。") }
                        }
                    },
                    onDone = { activeSheet = null }
                )
                SettingsSheet.OUTPUT -> OutputSettingsSheet(
                    scale = scale,
                    denoiseStrength = denoiseStrength,
                    onScaleChange = { scale = it },
                    onDenoiseChange = { denoiseStrength = it },
                    onDone = { activeSheet = null }
                )
                SettingsSheet.ADVANCED -> AdvancedSettingsSheet(onDone = { activeSheet = null })
                null -> Unit
            }
        }
    }

    if (dialogMessage != null) {
        AlertDialog(
            onDismissRequest = { dialogMessage = null },
            confirmButton = {
                Button(onClick = { dialogMessage = null }) { Text("知道了") }
            },
            title = { Text("ClarityLab") },
            text = { Text(dialogMessage.orEmpty()) }
        )
    }
}

@Composable
private fun HomePage(
    modifier: Modifier = Modifier,
    previewBitmap: Bitmap?,
    imageInfo: ImageInfo?,
    previewLoading: Boolean,
    selectedCategory: ImageCategory,
    selectedModels: List<ModelSpec>,
    scale: Int,
    denoiseStrength: Float,
    onPickImage: () -> Unit,
    onRemoveImage: () -> Unit,
    onOpenSheet: (SettingsSheet) -> Unit,
    onStartProcessing: () -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        ImagePreviewPanel(
            bitmap = previewBitmap,
            imageInfo = imageInfo,
            loading = previewLoading,
            scale = scale,
            onPick = onPickImage,
            onRemove = onRemoveImage,
            modifier = Modifier
                .fillMaxWidth()
                .height(260.dp)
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
            description = if (selectedModels.size > 1) {
                selectedModels.joinToString("、") { it.name }
            } else {
                selectedModels.firstOrNull()?.tags?.joinToString(" · ") ?: "最多选择 3 个模型进行效果对比"
            },
            onClick = { onOpenSheet(SettingsSheet.MODELS) }
        )
        SettingSummaryCard(
            title = "输出设置",
            value = "${scale}× 放大 · 降噪 ${(denoiseStrength * 100).toInt()}%",
            description = imageInfo?.let { "预计输出 ${it.expectedResolution(scale)}" } ?: "放大倍率与降噪偏好",
            onClick = { onOpenSheet(SettingsSheet.OUTPUT) }
        )
        SettingSummaryCard(
            title = "高级设置",
            value = "智能分块 · 自动资源管理",
            description = "分块核心区域 256 px · 上下文重叠 16 px（规划参数）",
            onClick = { onOpenSheet(SettingsSheet.ADVANCED) }
        )

        Button(
            onClick = onStartProcessing,
            enabled = previewBitmap != null && !previewLoading && selectedModels.isNotEmpty(),
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(18.dp)
        ) {
            androidx.compose.material3.Icon(Icons.Rounded.AutoAwesome, contentDescription = null)
            Spacer(Modifier.width(9.dp))
            Text("开始图片增强", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun ImagePreviewPanel(
    bitmap: Bitmap?,
    imageInfo: ImageInfo?,
    loading: Boolean,
    scale: Int,
    onPick: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        if (bitmap == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(12.dp)
                    .clip(RoundedCornerShape(17.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(enabled = !loading, onClick = onPick),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    androidx.compose.material3.Icon(
                        if (loading) Icons.Rounded.ImageSearch else Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(42.dp)
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(if (loading) "正在读取图片…" else "选择一张图片", fontWeight = FontWeight.Bold)
                    Text(
                        if (loading) "请稍候" else "点击从手机相册导入",
                        color = MaterialTheme.colorScheme.secondary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "待增强图片",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                    Surface(
                        modifier = Modifier.align(Alignment.TopEnd).padding(8.dp),
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.58f),
                        contentColor = Color.White
                    ) {
                        TextButton(onClick = onPick, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                            Text("更换图片", color = Color.White)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(imageInfo?.resolution ?: "图片已选择", fontWeight = FontWeight.SemiBold)
                        Text(
                            imageInfo?.let { "${it.mimeType} · ${formatFileSize(it.sizeBytes)} · 预计 ${it.expectedResolution(scale)}" } ?: "已导入图片",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(onClick = onRemove) { Text("移除") }
                }
            }
        }
    }
}

@Composable
private fun SettingSummaryCard(
    title: String,
    value: String,
    description: String,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 62.dp).padding(horizontal = 15.dp, vertical = 9.dp),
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
private fun SheetDoneButton(onDone: () -> Unit, label: String = "确认选择") {
    Button(onClick = onDone, modifier = Modifier.fillMaxWidth().height(50.dp)) {
        Text(label, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun CategorySettingsSheet(
    selected: ImageCategory,
    onSelect: (ImageCategory) -> Unit,
    onDone: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 22.dp),
        verticalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        SheetHeader("选择图片类型", "由你手动指定，ClarityLab 不会自动识别图片内容。")
        ImageCategory.entries.forEach { category ->
            Card(
                onClick = { onSelect(category) },
                modifier = Modifier.fillMaxWidth(),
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
        Spacer(Modifier.height(3.dp))
        SheetDoneButton(onDone)
    }
}

@Composable
private fun ModelSettingsSheet(
    category: ImageCategory,
    selectedIds: Set<String>,
    onToggle: (String) -> Unit,
    onDone: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 680.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 22.dp)
    ) {
        SheetHeader("选择 AI 模型", "最多选择 3 个。多模型会依次执行，不会同时占用多份模型显存。")
        ModelCatalog.recommendedFirst(category).forEach { model ->
            ModelSelectionCard(
                model = model,
                category = category,
                selected = model.id in selectedIds,
                onClick = { onToggle(model.id) }
            )
            Spacer(Modifier.height(9.dp))
        }
        Surface(
            color = MaterialTheme.colorScheme.primaryContainer,
            shape = RoundedCornerShape(13.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                "已选择 ${selectedIds.size} / 3 个模型。模型名称下方会标注适用图片类型。",
                modifier = Modifier.padding(12.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
        Spacer(Modifier.height(14.dp))
        SheetDoneButton(onDone)
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ModelSelectionCard(
    model: ModelSpec,
    category: ImageCategory,
    selected: Boolean,
    onClick: () -> Unit
) {
    val recommended = model.isRecommendedFor(category)
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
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
            Checkbox(checked = selected, onCheckedChange = { onClick() })
            Spacer(Modifier.width(7.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(model.name, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f, fill = false))
                    if (recommended) {
                        Spacer(Modifier.width(7.dp))
                        Surface(color = MaterialTheme.colorScheme.primary, shape = CircleShape) {
                            Text(
                                "推荐",
                                color = MaterialTheme.colorScheme.onPrimary,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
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
                Text(model.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
            }
        }
    }
}

@Composable
private fun OutputSettingsSheet(
    scale: Int,
    denoiseStrength: Float,
    onScaleChange: (Int) -> Unit,
    onDenoiseChange: (Float) -> Unit,
    onDone: () -> Unit
) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 22.dp)
    ) {
        SheetHeader("输出设置", "调整放大倍率和降噪偏好。不同模型实际支持的参数可能不同。")
        Text("放大倍率", fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 9.dp, bottom = 20.dp)) {
            listOf(2, 4).forEach { value ->
                FilterChip(
                    selected = scale == value,
                    onClick = { onScaleChange(value) },
                    label = { Text("${value}×") }
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("降噪偏好", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            Text("${(denoiseStrength * 100).toInt()}%", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = denoiseStrength,
            onValueChange = onDenoiseChange,
            valueRange = 0f..1f,
            colors = SliderDefaults.colors()
        )
        Text(
            "当前滑块只记录用户偏好；具体模型能否接收独立降噪参数，以接入后的模型适配结果为准。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary
        )
        Spacer(Modifier.height(18.dp))
        SheetDoneButton(onDone, "确认设置")
    }
}

@Composable
private fun AdvancedSettingsSheet(onDone: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 22.dp)
    ) {
        SheetHeader("高级设置", "面向大图处理的资源保护策略。默认采用自动方案。")
        AdvancedInfoCard(
            title = "智能分块规划",
            value = "核心区域 256 px · 重叠上下文 16 px",
            description = "分块坐标与上下文裁切规划已经实现；真实模型推理、分块合成和动态尺寸校准仍在开发中。"
        )
        Spacer(Modifier.height(10.dp))
        AdvancedInfoCard(
            title = "设备资源管理",
            value = "单模型顺序执行",
            description = "计划在 NCNN 接入后增加内存预检、GPU 能力检测、CPU 回退和任务取消。当前不会假装这些推理能力已经可用。"
        )
        Spacer(Modifier.height(10.dp))
        AdvancedInfoCard(
            title = "临时文件与隐私",
            value = "无历史记录 · 本地缓存",
            description = "应用启动时清理上次遗留的会话缓存；正常退出时尽力清理。模型文件与临时文件分开保存。"
        )
        Spacer(Modifier.height(18.dp))
        SheetDoneButton(onDone, "完成")
    }
}

@Composable
private fun AdvancedInfoCard(title: String, value: String, description: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(15.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(title, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(value, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(5.dp))
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
        }
    }
}

@Composable
private fun ProcessingPage(modifier: Modifier = Modifier, message: String, onCancel: () -> Unit) {
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        androidx.compose.material3.CircularProgressIndicator()
        Spacer(Modifier.height(18.dp))
        Text("正在准备图片处理", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(7.dp))
        Text(message, color = MaterialTheme.colorScheme.secondary)
        Spacer(Modifier.height(22.dp))
        OutlinedButton(onClick = onCancel) { Text("返回") }
    }
}

@Composable
private fun ResultPage(
    modifier: Modifier = Modifier,
    originalBitmap: Bitmap?,
    originalInfo: ImageInfo?,
    outputUris: List<Uri>,
    selectedModels: List<String>,
    onBack: () -> Unit,
    onSave: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var selectedIndex by remember { mutableIntStateOf(0) }
    var outputBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var outputInfo by remember { mutableStateOf<ImageInfo?>(null) }
    var isLoading by remember { mutableStateOf(false) }
    val outputUri = outputUris.getOrNull(selectedIndex)

    LaunchedEffect(outputUri) {
        if (outputUri != null) {
            isLoading = true
            val preview = withContext(Dispatchers.IO) {
                loadDownsampledPreview(context.contentResolver, outputUri)
            }
            outputBitmap = preview.bitmap
            outputInfo = preview.info
            isLoading = false
        }
    }

    Column(
        modifier = modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("处理结果", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text("可切换不同模型的结果，与原图对照查看。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
        if (outputUris.size > 1) {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                outputUris.indices.forEach { index ->
                    FilterChip(
                        selected = selectedIndex == index,
                        onClick = { selectedIndex = index },
                        label = {
                            val id = selectedModels.getOrNull(index)
                            Text(ModelCatalog.all.firstOrNull { it.id == id }?.name ?: "结果 ${index + 1}")
                        }
                    )
                }
            }
        }
        Row(modifier = Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            ResultImageCard("原图", originalBitmap, originalInfo?.resolution, Modifier.weight(1f))
            ResultImageCard("增强结果", outputBitmap, outputInfo?.resolution, Modifier.weight(1f), loading = isLoading)
        }
        Button(onClick = onSave, enabled = false, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text("保存到相册（功能接入中）")
        }
        OutlinedButton(onClick = onBack, modifier = Modifier.fillMaxWidth()) { Text("返回首页") }
    }
}

@Composable
private fun ResultImageCard(
    title: String,
    bitmap: Bitmap?,
    resolution: String?,
    modifier: Modifier = Modifier,
    loading: Boolean = false
) {
    Card(modifier = modifier, shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.fillMaxSize().padding(9.dp)) {
            Text(title, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(7.dp))
            Box(
                modifier = Modifier.weight(1f).fillMaxWidth().clip(RoundedCornerShape(11.dp)).background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                when {
                    loading -> androidx.compose.material3.CircularProgressIndicator()
                    bitmap != null -> Image(bitmap.asImageBitmap(), contentDescription = title, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                    else -> Text("暂无预览", color = MaterialTheme.colorScheme.secondary)
                }
            }
            Spacer(Modifier.height(7.dp))
            Text(resolution ?: "—", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.secondary)
        }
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

private fun loadDownsampledPreview(resolver: ContentResolver, uri: Uri): PreviewData {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width <= 0 || height <= 0) return PreviewData(null, null)

        val maxPreviewSide = 1600
        var sample = 1
        while (width / sample > maxPreviewSide || height / sample > maxPreviewSide) {
            sample *= 2
        }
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
        val info = ImageInfo(
            width = width,
            height = height,
            mimeType = resolver.getType(uri) ?: "image/*",
            sizeBytes = sizeBytes
        )
        PreviewData(bitmap, info)
    } catch (_: Exception) {
        PreviewData(null, null)
    }
}
