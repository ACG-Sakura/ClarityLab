package com.claritylab.app.engine.tiles

/**
 * One axis-aligned segment of an image.
 *
 * [coreStart, coreEnd) is the region this tile owns in the final output.
 * [readStart, readEnd) is the larger region supplied to the model so it has
 * neighboring context around the core region.
 */
data class AxisTile(
    val coreStart: Int,
    val coreEnd: Int,
    val readStart: Int,
    val readEnd: Int
) {
    val cropBefore: Int get() = coreStart - readStart
    val cropAfter: Int get() = readEnd - coreEnd

    fun cropBeforeOutput(scale: Int): Int {
        require(scale > 0) { "scale must be positive" }
        return cropBefore * scale
    }

    fun cropAfterOutput(scale: Int): Int {
        require(scale > 0) { "scale must be positive" }
        return cropAfter * scale
    }
}

/** A 2D tile. Read bounds include context; core bounds are written to output. */
data class TileRegion(
    val x: AxisTile,
    val y: AxisTile
) {
    val readWidth: Int get() = x.readEnd - x.readStart
    val readHeight: Int get() = y.readEnd - y.readStart
    val coreWidth: Int get() = x.coreEnd - x.coreStart
    val coreHeight: Int get() = y.coreEnd - y.coreStart
}

/**
 * Creates a deterministic, gap-free tile plan.
 *
 * `tileSize` is the maximum core-region side, not the model input side. An
 * interior tile can therefore read up to `tileSize + 2 * overlap` pixels on
 * one axis. The model output should be cropped by the overlap (multiplied by
 * the model scale) before its core is copied into the final image.
 *
 * This planner does not choose a safe tile size for a device. That decision
 * must be calibrated against the selected model, available memory and GPU
 * driver on the target phone.
 */
object TilePlanner {
    fun plan(
        imageWidth: Int,
        imageHeight: Int,
        tileSize: Int,
        overlap: Int
    ): List<TileRegion> {
        require(imageWidth > 0) { "imageWidth must be positive" }
        require(imageHeight > 0) { "imageHeight must be positive" }
        require(tileSize > 0) { "tileSize must be positive" }
        require(overlap >= 0) { "overlap cannot be negative" }
        require(overlap < tileSize) { "overlap must be smaller than tileSize" }

        val xTiles = axisTiles(imageWidth, tileSize, overlap)
        val yTiles = axisTiles(imageHeight, tileSize, overlap)
        return buildList(xTiles.size * yTiles.size) {
            for (y in yTiles) {
                for (x in xTiles) {
                    add(TileRegion(x = x, y = y))
                }
            }
        }
    }

    private fun axisTiles(length: Int, tileSize: Int, overlap: Int): List<AxisTile> {
        val tiles = mutableListOf<AxisTile>()
        var coreStart = 0
        while (coreStart < length) {
            val coreEnd = minOf(coreStart + tileSize, length)
            val readStart = maxOf(0, coreStart - overlap)
            val readEnd = minOf(length, coreEnd + overlap)
            tiles += AxisTile(
                coreStart = coreStart,
                coreEnd = coreEnd,
                readStart = readStart,
                readEnd = readEnd
            )
            coreStart = coreEnd
        }
        return tiles
    }
}
