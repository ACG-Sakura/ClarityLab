package com.claritylab.app.engine

import java.util.Locale

/**
 * Output-size guardrails for the current Real-ESRGAN Anime 4x model.
 * These limits are based on the source pixel count, not the aspect ratio.
 */
object OutputScalePolicy {
    const val FOUR_X_MAX_PIXELS = 5_000_000L
    const val TWO_X_MAX_PIXELS = 12_000_000L
    const val ONE_X_MAX_PIXELS = 30_000_000L

    val supportedScales: List<Int> = listOf(1, 2, 4)

    fun pixelCount(width: Int, height: Int): Long {
        if (width <= 0 || height <= 0) return 0L
        return width.toLong() * height.toLong()
    }

    fun maxAllowedScale(width: Int, height: Int): Int? {
        val pixels = pixelCount(width, height)
        if (pixels <= 0L) return null
        return when {
            pixels <= FOUR_X_MAX_PIXELS -> 4
            pixels <= TWO_X_MAX_PIXELS -> 2
            pixels <= ONE_X_MAX_PIXELS -> 1
            else -> null
        }
    }

    fun allowedScales(width: Int, height: Int): Set<Int> {
        val maximum = maxAllowedScale(width, height) ?: return emptySet()
        return supportedScales.filterTo(linkedSetOf()) { it <= maximum }
    }

    /** Returns null when the requested output scale is allowed. */
    fun blockReason(width: Int, height: Int, scale: Int): String? {
        val pixels = pixelCount(width, height)
        if (pixels <= 0L) return "图片尺寸无效，无法判断安全处理倍率。"

        val megapixels = formatMegapixels(pixels)
        val pixelText = "当前原图约 ${megapixels} MP（${pixels} 像素）"
        return when {
            pixels > ONE_X_MAX_PIXELS ->
                "$pixelText，超过 3000 万像素上限，暂不支持处理。"
            scale == 4 && pixels > FOUR_X_MAX_PIXELS ->
                "$pixelText，4× 仅适用于不超过 500 万像素的原图；请改用 2× 或 1×。"
            scale == 2 && pixels > TWO_X_MAX_PIXELS ->
                "$pixelText，2× 仅适用于不超过 1200 万像素的原图；请改用 1×。"
            scale !in supportedScales ->
                "当前仅支持 1×、2× 和 4× 输出。"
            else -> null
        }
    }

    fun limitDescription(width: Int, height: Int): String {
        val pixels = pixelCount(width, height)
        if (pixels <= 0L) return "读取图片尺寸后显示可用倍率。"
        val megapixels = formatMegapixels(pixels)
        val allowed = allowedScales(width, height)
        return when {
            allowed.isEmpty() -> "当前原图约 ${megapixels} MP，超过 3000 万像素上限，暂不支持处理。"
            else -> "当前原图约 ${megapixels} MP，可用倍率：${allowed.sortedDescending().joinToString("、") { "${it}×" }}。"
        }
    }

    private fun formatMegapixels(pixels: Long): String =
        String.format(Locale.US, "%.2f", pixels / 1_000_000.0)
}
