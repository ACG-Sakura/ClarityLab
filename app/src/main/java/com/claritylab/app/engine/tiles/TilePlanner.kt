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

data class TileRegion(val x: AxisTile, val y: AxisTile) {
    val readWidth: Int get() = x.readEnd - x.readStart
    val readHeight: Int get() = y.readEnd - y.readStart
    val coreWidth: Int get() = x.coreEnd - x.coreStart
    val coreHeight: Int get() = y.coreEnd - y.coreStart
}

/** Deterministic, gap-free tile plan with contextual overlap around core output regions. */
object TilePlanner {
    fun plan(imageWidth: Int, imageHeight: Int, tileSize: Int, overlap: Int): List<TileRegion> {
        require(imageWidth > 0) { "imageWidth must be positive" }
        require(imageHeight > 0) { "imageHeight must be positive" }
        require(tileSize > 0) { "tileSize must be positive" }
        require(overlap >= 0) { "overlap cannot be negative" }
        require(overlap < tileSize) { "overlap must be smaller than tileSize" }

        val xTiles = axisTiles(imageWidth, tileSize, overlap)
        val yTiles = axisTiles(imageHeight, tileSize, overlap)
        return buildList(xTiles.size * yTiles.size) {
            for (y in yTiles) for (x in xTiles) add(TileRegion(x = x, y = y))
        }
    }

    /**
     * Lazily plans a gap-free image using a fresh core size for each horizontal band.
     * The provider is sampled only after the previous band has completed, allowing
     * thermal and memory pressure changes to affect the next band without changing
     * tile geometry that is already being processed.
     */
    fun planAdaptive(
        imageWidth: Int,
        imageHeight: Int,
        initialTileSize: Int,
        overlap: Int,
        tileSizeForNextBand: () -> Int
    ): Sequence<TileRegion> = sequence {
        require(imageWidth > 0) { "imageWidth must be positive" }
        require(imageHeight > 0) { "imageHeight must be positive" }
        require(initialTileSize > 0) { "initialTileSize must be positive" }
        require(overlap >= 0) { "overlap cannot be negative" }

        var coreTop = 0
        while (coreTop < imageHeight) {
            val tileSize = tileSizeForNextBand()
            require(tileSize > 0) { "adaptive tile size must be positive" }
            require(overlap < tileSize) { "overlap must be smaller than adaptive tile size" }
            val coreBottom = minOf(imageHeight.toLong(), coreTop.toLong() + tileSize.toLong()).toInt()
            val yAxis = AxisTile(
                coreStart = coreTop,
                coreEnd = coreBottom,
                readStart = maxOf(0, coreTop - overlap),
                readEnd = minOf(imageHeight, coreBottom + overlap)
            )

            var coreLeft = 0
            while (coreLeft < imageWidth) {
                val coreRight = minOf(imageWidth.toLong(), coreLeft.toLong() + tileSize.toLong()).toInt()
                val xAxis = AxisTile(
                    coreStart = coreLeft,
                    coreEnd = coreRight,
                    readStart = maxOf(0, coreLeft - overlap),
                    readEnd = minOf(imageWidth, coreRight + overlap)
                )
                yield(TileRegion(x = xAxis, y = yAxis))
                coreLeft = coreRight
            }
            coreTop = coreBottom
        }
    }

    private fun axisTiles(length: Int, tileSize: Int, overlap: Int): List<AxisTile> {
        val tiles = mutableListOf<AxisTile>()
        var coreStart = 0
        while (coreStart < length) {
            val coreEnd = minOf(coreStart + tileSize, length)
            tiles += AxisTile(
                coreStart = coreStart,
                coreEnd = coreEnd,
                readStart = maxOf(0, coreStart - overlap),
                readEnd = minOf(length, coreEnd + overlap)
            )
            coreStart = coreEnd
        }
        return tiles
    }
}
