package com.claritylab.app.data

data class ModelSpec(
    val id: String,
    val name: String,
    val tags: List<String>,
    val description: String,
    val categories: Set<ImageCategory>,
    val role: String,
    val availableInApp: Boolean = false,
    val supportsDenoiseControl: Boolean = false
) {
    fun isRecommendedFor(category: ImageCategory): Boolean = category in categories
}

object ModelCatalog {
    val all = listOf(
        ModelSpec(
            id = "realesrgan_x4plus",
            name = "Real-ESRGAN x4plus",
            tags = listOf("通用", "真人", "风景"),
            description = "通用照片增强与超分辨率，适合自然纹理和真实场景。",
            categories = setOf(ImageCategory.PORTRAIT, ImageCategory.LANDSCAPE, ImageCategory.GENERAL),
            role = "通用超分"
        ),
        ModelSpec(
            id = "realesrgan_anime",
            name = "Real-ESRGAN Anime",
            tags = listOf("二次元", "动漫"),
            description = "针对动漫风格训练的放大模型，适合插画和动漫截图。",
            categories = setOf(ImageCategory.ANIME),
            role = "动漫超分",
            availableInApp = true,
            supportsDenoiseControl = false
        ),
        ModelSpec(
            id = "realcugan",
            name = "Real-CUGAN",
            tags = listOf("二次元", "动漫", "降噪"),
            description = "面向动漫图像的降噪与放大，可按模型版本选择处理强度。",
            categories = setOf(ImageCategory.ANIME),
            role = "动漫增强"
        ),
        ModelSpec(
            id = "waifu2x",
            name = "Waifu2x",
            tags = listOf("二次元", "插画", "降噪"),
            description = "适合动漫插画的降噪和放大，尤其适合带压缩噪点的图片。",
            categories = setOf(ImageCategory.ANIME),
            role = "动漫降噪"
        ),
        ModelSpec(
            id = "gfpgan",
            name = "GFPGAN",
            tags = listOf("真人", "人脸"),
            description = "人脸修复专用模型；通常与通用超分模型搭配使用。",
            categories = setOf(ImageCategory.PORTRAIT),
            role = "人脸修复"
        ),
        ModelSpec(
            id = "codeformer",
            name = "CodeFormer",
            tags = listOf("真人", "人脸"),
            description = "人脸细节重建，可在保真度和修复强度之间调整。",
            categories = setOf(ImageCategory.PORTRAIT),
            role = "人脸重建"
        )
    )

    fun recommendedFirst(category: ImageCategory): List<ModelSpec> =
        all.sortedWith(compareByDescending<ModelSpec> { it.isRecommendedFor(category) }.thenByDescending { it.availableInApp })
}
