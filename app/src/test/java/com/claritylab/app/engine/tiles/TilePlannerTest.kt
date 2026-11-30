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

        xCores.zipWithNext().forEach { (left, right) ->
            assertEquals(left.coreEnd, right.coreStart)
        }
        yCores.zipWithNext().forEach { (top, bottom) ->
            assertEquals(top.coreEnd, bottom.coreStart)
        }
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
}
