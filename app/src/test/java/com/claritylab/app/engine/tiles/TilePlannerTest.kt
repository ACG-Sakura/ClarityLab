package com.claritylab.app.engine.tiles

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TilePlannerTest {
    @Test
    fun plan_coversWholeImageWithoutGaps() {
        val width = 1000
        val height = 701
        val tiles = TilePlanner.plan(width, height, tileSize = 256, overlap = 16)
        val xCores = tiles.map { it.x }.distinctBy { it.coreStart }
        val yCores = tiles.map { it.y }.distinctBy { it.coreStart }

        assertEquals(0, xCores.first().coreStart)
        assertEquals(width, xCores.last().coreEnd)
        assertEquals(0, yCores.first().coreStart)
        assertEquals(height, yCores.last().coreEnd)
        xCores.zipWithNext().forEach { (left, right) -> assertEquals(left.coreEnd, right.coreStart) }
        yCores.zipWithNext().forEach { (top, bottom) -> assertEquals(top.coreEnd, bottom.coreStart) }
    }

    @Test
    fun plan_addsContextAroundInteriorTilesAndClampsAtEdges() {
        val tiles = TilePlanner.plan(600, 300, tileSize = 256, overlap = 16)
        val middleColumn = tiles.first { it.x.coreStart == 256 && it.y.coreStart == 0 }
        assertEquals(240, middleColumn.x.readStart)
        assertEquals(528, middleColumn.x.readEnd)
        assertEquals(16, middleColumn.x.cropBefore)
        assertEquals(16, middleColumn.x.cropAfter)

        val firstColumn = tiles.first { it.x.coreStart == 0 && it.y.coreStart == 0 }
        assertEquals(0, firstColumn.x.readStart)
        assertEquals(272, firstColumn.x.readEnd)
        assertEquals(0, firstColumn.x.cropBefore)
    }

    @Test
    fun smallImageProducesSingleTile() {
        val tiles = TilePlanner.plan(128, 96, tileSize = 256, overlap = 16)
        assertEquals(1, tiles.size)
        assertEquals(128, tiles.single().readWidth)
        assertEquals(96, tiles.single().readHeight)
    }

    @Test
    fun outputCropIsScaledByModelFactor() {
        val tile = TilePlanner.plan(600, 300, tileSize = 256, overlap = 16)
            .first { it.x.coreStart == 256 && it.y.coreStart == 0 }
        assertEquals(32, tile.x.cropBeforeOutput(scale = 2))
        assertEquals(32, tile.x.cropAfterOutput(scale = 2))
        assertEquals(64, tile.x.cropBeforeOutput(scale = 4))
    }

    @Test
    fun invalidDimensionsAndOverlapAreRejected() {
        assertTrue(runCatching { TilePlanner.plan(0, 100, 256, 16) }.isFailure)
        assertTrue(runCatching { TilePlanner.plan(100, 100, 0, 0) }.isFailure)
        assertTrue(runCatching { TilePlanner.plan(100, 100, 64, 64) }.isFailure)
    }
    @Test
    fun adaptivePlanCoversImageExactlyWhenTileSizeChangesBetweenBands() {
        val sizes = listOf(256, 128, 192)
        var providerCalls = 0
        val width = 517
        val height = 430
        val tiles = TilePlanner.planAdaptive(
            imageWidth = width,
            imageHeight = height,
            initialTileSize = 256,
            overlap = 16
        ) {
            sizes[providerCalls++ % sizes.size]
        }.toList()

        val coverage = Array(height) { IntArray(width) }
        tiles.forEach { tile ->
            assertTrue(tile.coreWidth in 1..256)
            assertTrue(tile.coreHeight in 1..256)
            for (y in tile.y.coreStart until tile.y.coreEnd) {
                for (x in tile.x.coreStart until tile.x.coreEnd) {
                    coverage[y][x] += 1
                }
            }
        }
        assertTrue(coverage.all { row -> row.all { it == 1 } })
        assertEquals(3, providerCalls)
        assertTrue(tiles.any { it.coreHeight == 128 })
    }

    @Test
    fun adaptivePlanSamplesTileSizeOncePerBandAndKeepsOverlapWithinImage() {
        var calls = 0
        val tiles = TilePlanner.planAdaptive(301, 320, 256, 16) {
            calls++
            if (calls == 1) 192 else 128
        }.toList()

        assertEquals(2, calls)
        assertTrue(tiles.all { it.x.readStart >= 0 && it.y.readStart >= 0 })
        assertTrue(tiles.all { it.x.readEnd <= 301 && it.y.readEnd <= 320 })
        assertTrue(tiles.any { it.x.coreWidth == 128 })
        assertTrue(tiles.any { it.y.coreHeight == 128 })
    }

}
