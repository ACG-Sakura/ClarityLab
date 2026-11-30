package com.claritylab.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CleaningServices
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
import androidx.compose.material3.Divider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.graphics.asImageBitmap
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
        // Clear files left behind by a crash, process kill, or previous app session.
        cacheSessionManager.prepareFreshSession()

        setContent {
            ClarityLabTheme {
                ClarityLabScreen(
                    onClearTemporaryFiles = { cacheSessionManager.clearSession() }
                )
            }
        }
    }

    override fun onDestroy() {
        // Android does not guarantee an app-exit callback; this is best-effort cleanup.
        if (::cacheSessionManager.isInitialized && isFinishing) {
            cacheSessionManager.clearSession()
        }
        super.onDestroy()
    }
}

@Composable
private fun ClarityLabTheme(content: @Composable () -> Unit) {
    val colors = lightColorScheme(
        primary = androidx.compose.ui.graphics.Color(0xFF245CC8),
        onPrimary = androidx.compose.ui.graphics.Color.White,
        primaryContainer = androidx.compose.ui.graphics.Color(0xFFDCE7FF),
        onPrimaryContainer = androidx.compose.ui.graphics.Color(0xFF102E68),
        secondary = androidx.compose.ui.graphics.Color(0xFF4F668D),
        background = androidx.compose.ui.graphics.Color(0xFFF5F8FF),
        surface = androidx.compose.ui.graphics.Color.White,
        surfaceVariant = androidx.compose.ui.graphics.Color(0xFFECF1FA)
    )
    MaterialTheme(colorScheme = colors, content = content)
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun ClarityLabScreen(onClearTemporaryFiles: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = remember(context) { NcnnImageProcessingEngine(context.applicationContext) }
    val snackbarHostState = remember { androidx.compose.material3.SnackbarHostState() }

    var selectedCategory by remember { mutableStateOf(ImageCategory.ANIME) }
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var sourceSize by remember { mutableStateOf("") }
    var previewLoading by remember { mutableStateOf(false) }
    var scale by remember { mutableIntStateOf(4) }
    var denoiseStrength by remember { mutableFloatStateOf(0.35f) }
    var showEngineDialog by remember { mutableStateOf<String?>(null) }
    val selectedModels = remember { mutableStateListOf<String>() }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        selectedUri = uri
        previewBitmap = null
        sourceSize = ""
        if (uri != null) {
            previewLoading = true
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    loadDownsampledPreview(context.contentResolver, uri)
                }
                previewBitmap = result.first
                sourceSize = result.second
                previewLoading = false
                if (result.first == null) {
                    snackbarHostState.showSnackbar("无法读取这张图片，请尝试选择其他图片。")
                    selectedUri = null
                }
            }
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("清晰工坊", fontWeight = FontWeight.Bold)
                        Text(
                            "本地 AI 图片增强",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.secondary
                        )
                    }
                },
                actions = {
                    AssistChip(
                        onClick = { showEngineDialog = "隐私模式：图片只在本机处理，不配置网络权限。模型文件也保存在本机。" },
                        label = { Text("纯本地") },
                        leadingIcon = { androidx.compose.material3.Icon(Icons.Rounded.Lock, null, Modifier.size(16.dp)) },
                        modifier = Modifier.padding(end = 8.dp)
                    )
                }
            )
        },
        snackbarHost = { androidx.compose.material3.SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                IntroCard()
            }

            item {
                SectionTitle("01 选择图片", "选择一张要增强的图片")
                ImagePickerCard(
                    bitmap = previewBitmap,
                    sourceSize = sourceSize,
                    loading = previewLoading,
                    onPick = {
                        imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onClear = {
                        selectedUri = null
                        previewBitmap = null
                        sourceSize = ""
                    }
                )
            }

            item {
                SectionTitle("02 图片类型", "由你手动指定，不进行自动识别")
                CategoryPicker(
                    selected = selectedCategory,
                    onSelect = { category ->
                        selectedCategory = category
                        // Retain user selections; recommendations only change sorting and labels.
                    }
                )
            }

            item {
                SectionTitle("03 选择 AI 模型", "可选择一个模型，也可以选择多个进行效果对比")
            }
            items(ModelCatalog.recommendedFirst(selectedCategory), key = { it.id }) { model ->
                ModelCard(
                    model = model,
                    category = selectedCategory,
                    selected = model.id in selectedModels,
                    onToggle = {
                        if (model.id in selectedModels) selectedModels.remove(model.id)
                        else selectedModels.add(model.id)
                    }
                )
            }

            item {
                if (selectedModels.size >= 2) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            androidx.compose.material3.Icon(Icons.Rounded.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "已选 ${selectedModels.size} 个模型。正式推理时将依次处理并生成对比结果，避免同时运行多个模型造成内存和温度压力。",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            item {
                SectionTitle("04 输出设置", "选择放大倍率与降噪偏好")
                OutputSettings(
                    scale = scale,
                    onScaleChange = { scale = it },
                    denoiseStrength = denoiseStrength,
                    onDenoiseChange = { denoiseStrength = it }
                )
            }

            item {
                ProcessingPlanCard()
            }

            item {
                Button(
                    onClick = {
                        val uri = selectedUri
                        if (uri == null) {
                            scope.launch { snackbarHostState.showSnackbar("请先选择一张图片。") }
                        } else if (selectedModels.isEmpty()) {
                            scope.launch { snackbarHostState.showSnackbar("请至少选择一个 AI 模型。") }
                        } else {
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
                                    is EngineResult.Success -> showEngineDialog = "处理完成。"
                                    is EngineResult.Unavailable -> showEngineDialog = result.reason
                                    is EngineResult.Failure -> showEngineDialog = result.reason
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(54.dp),
                    enabled = selectedUri != null && selectedModels.isNotEmpty() && !previewLoading
                ) {
                    androidx.compose.material3.Icon(Icons.Rounded.AutoAwesome, null)
                    Spacer(Modifier.width(8.dp))
                    Text("检查模型并开始处理")
                }
                Text(
                    "当前 0.1.1 已完成分块坐标规划与 GitHub 构建配置；真实 AI 推理内核和模型权重仍在接入中。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp)
                )
            }

            item {
                OutlinedButton(
                    onClick = {
                        onClearTemporaryFiles()
                        scope.launch { snackbarHostState.showSnackbar("临时缓存已清理。") }
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    androidx.compose.material3.Icon(Icons.Rounded.CleaningServices, null)
                    Spacer(Modifier.width(8.dp))
                    Text("立即清理临时缓存")
                }
                Text(
                    "不保存处理历史。应用下次启动时会再次清理遗留临时文件；已保存到相册的图片不受影响。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp)
                )
            }
        }
    }

    if (showEngineDialog != null) {
        AlertDialog(
            onDismissRequest = { showEngineDialog = null },
            confirmButton = {
                Button(onClick = { showEngineDialog = null }) { Text("知道了") }
            },
            title = { Text("当前版本状态") },
            text = { Text(showEngineDialog.orEmpty()) }
        )
    }
}

private fun loadDownsampledPreview(
    resolver: android.content.ContentResolver,
    uri: Uri
): Pair<Bitmap?, String> {
    return try {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val width = bounds.outWidth
        val height = bounds.outHeight
        if (width <= 0 || height <= 0) return null to ""

        val maxPreviewSide = 1600
        var sample = 1
        while (width / sample > maxPreviewSide || height / sample > maxPreviewSide) {
            sample *= 2
        }
        val options = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val bitmap = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, options)
        }
        bitmap to String.format(Locale.getDefault(), "%d × %d", width, height)
    } catch (_: Exception) {
        null to ""
    }
}

@Composable
private fun IntroCard() {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = RoundedCornerShape(22.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(15.dp)).background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                androidx.compose.material3.Icon(Icons.Rounded.AutoAwesome, null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(26.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column {
                Text("让图片细节重新清晰", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(4.dp))
                Text(
                    "本地处理 · 手动选类型 · 多模型对比 · 分块增强",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String, subtitle: String) {
    Column(modifier = Modifier.padding(bottom = 9.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
    }
}

@Composable
private fun ImagePickerCard(
    bitmap: Bitmap?,
    sourceSize: String,
    loading: Boolean,
    onPick: () -> Unit,
    onClear: () -> Unit
) {
    Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "所选图片预览",
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 10f).clip(RoundedCornerShape(14.dp))
                )
                Spacer(Modifier.height(10.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("已选择图片", fontWeight = FontWeight.SemiBold)
                        Text("原始尺寸：$sourceSize", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                    }
                    OutlinedButton(onClick = onClear) { Text("移除") }
                }
            } else {
                Box(
                    modifier = Modifier.fillMaxWidth().height(160.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(enabled = !loading, onClick = onPick),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        androidx.compose.material3.Icon(
                            if (loading) Icons.Rounded.ImageSearch else Icons.Rounded.PhotoLibrary,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(34.dp)
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(if (loading) "正在读取图片预览…" else "点击选择图片", fontWeight = FontWeight.SemiBold)
                        Text("支持常见图片格式", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
                    }
                }
                Spacer(Modifier.height(10.dp))
                Button(onClick = onPick, enabled = !loading, modifier = Modifier.fillMaxWidth()) {
                    Text("从手机相册选择")
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryPicker(selected: ImageCategory, onSelect: (ImageCategory) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        ImageCategory.entries.forEach { category ->
            Card(
                onClick = { onSelect(category) },
                shape = RoundedCornerShape(15.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (selected == category) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                ),
                border = if (selected == category) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 13.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    androidx.compose.material3.RadioButton(selected = selected == category, onClick = { onSelect(category) })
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ModelCard(
    model: ModelSpec,
    category: ImageCategory,
    selected: Boolean,
    onToggle: () -> Unit
) {
    val recommended = model.isRecommendedFor(category)
    Card(
        shape = RoundedCornerShape(17.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.66f) else MaterialTheme.colorScheme.surface
        ),
        border = if (selected) androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.primary) else null,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onToggle)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Checkbox(checked = selected, onCheckedChange = { onToggle() })
            Spacer(Modifier.width(6.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(model.name, fontWeight = FontWeight.SemiBold)
                    if (recommended) {
                        Spacer(Modifier.width(7.dp))
                        Surface(color = MaterialTheme.colorScheme.primary, shape = CircleShape) {
                            Text("适合当前类型", color = MaterialTheme.colorScheme.onPrimary, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp))
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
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
private fun OutputSettings(
    scale: Int,
    onScaleChange: (Int) -> Unit,
    denoiseStrength: Float,
    onDenoiseChange: (Float) -> Unit
) {
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text("放大倍率", fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 9.dp, bottom = 14.dp)) {
                listOf(2, 4).forEach { value ->
                    FilterChip(
                        selected = scale == value,
                        onClick = { onScaleChange(value) },
                        label = { Text("${value}×") }
                    )
                }
            }
            Divider(color = MaterialTheme.colorScheme.surfaceVariant)
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("降噪偏好", fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Text("${(denoiseStrength * 100).toInt()}%", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
            }
            Slider(value = denoiseStrength, onValueChange = onDenoiseChange, valueRange = 0f..1f)
            Text("该参数会在模型支持时传入；不同模型对降噪参数的解释可能不同。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProcessingPlanCard() {
    Card(shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.material3.Icon(Icons.Rounded.Tune, null, tint = MaterialTheme.colorScheme.primary)
                Spacer(Modifier.width(8.dp))
                Text("智能分块处理", fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                "已加入分块坐标规划基础：每块读取时保留周边上下文，输出时只写入不重叠的核心区域。真正的图片分块推理、动态 tile 尺寸和边缘融合仍需在接入模型后完成实机校准。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary
            )
            Spacer(Modifier.height(9.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                AssistChip(onClick = {}, label = { Text("分块坐标已实现") })
                AssistChip(onClick = {}, label = { Text("上下文裁切规划") })
                AssistChip(onClick = {}, label = { Text("逐模型执行设计") })
            }
        }
    }
}
