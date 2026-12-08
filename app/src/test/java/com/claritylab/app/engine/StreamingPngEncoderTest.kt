package com.claritylab.app.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.awt.image.BufferedImage
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import kotlin.random.Random
import javax.imageio.ImageIO

class StreamingPngEncoderTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun encodesDiskBackedRgbaRowsAsValidPngAndPreservesAlpha() {
        val raw = temporaryFolder.newFile("pixels.rgba")
        val png = File(temporaryFolder.root, "result.png")
        // 2x2 RGBA: red, green / blue, half-transparent white.
        raw.writeBytes(
            byteArrayOf(
                0xff.toByte(), 0x00, 0x00, 0xff.toByte(),
                0x00, 0xff.toByte(), 0x00, 0xff.toByte(),
                0x00, 0x00, 0xff.toByte(), 0xff.toByte(),
                0xff.toByte(), 0xff.toByte(), 0xff.toByte(), 0x80.toByte()
            )
        )

        StreamingPngEncoder.encode(raw, png, 2, 2)

        assertTrue(png.isFile)
        val decoded: BufferedImage = ImageIO.read(png)
        assertEquals(2, decoded.width)
        assertEquals(2, decoded.height)
        assertEquals(0xffff0000.toInt(), decoded.getRGB(0, 0))
        assertEquals(0xff00ff00.toInt(), decoded.getRGB(1, 0))
        assertEquals(0xff0000ff.toInt(), decoded.getRGB(0, 1))
        assertEquals(0x80ffffff.toInt(), decoded.getRGB(1, 1))
    }


    @Test
    fun emitsMultipleIdatChunksForLargeRowsAndRemainsDecodable() {
        val width = 256
        val height = 256
        val raw = temporaryFolder.newFile("large.rgba")
        val png = File(temporaryFolder.root, "large.png")
        val pixels = ByteArray(width * height * 4).also { Random(42).nextBytes(it) }
        raw.writeBytes(pixels)

        StreamingPngEncoder.encode(raw, png, width, height)

        val decoded = ImageIO.read(png)
        assertEquals(width, decoded.width)
        assertEquals(height, decoded.height)
        val pixelOffset = (100 * width + 123) * 4
        val expected = ((pixels[pixelOffset + 3].toInt() and 0xff) shl 24) or
            ((pixels[pixelOffset].toInt() and 0xff) shl 16) or
            ((pixels[pixelOffset + 1].toInt() and 0xff) shl 8) or
            (pixels[pixelOffset + 2].toInt() and 0xff)
        assertEquals(expected, decoded.getRGB(123, 100))

        var idatChunks = 0
        DataInputStream(FileInputStream(png)).use { input ->
            input.skipBytes(8) // PNG signature
            while (true) {
                val chunkLength = input.readInt()
                val typeBytes = ByteArray(4)
                input.readFully(typeBytes)
                val type = String(typeBytes, Charsets.US_ASCII)
                if (type == "IDAT") idatChunks++
                var remaining = chunkLength.toLong() + 4L // payload + CRC
                while (remaining > 0) {
                    val skipped = input.skip(remaining)
                    if (skipped <= 0L) error("Unexpected EOF while reading PNG chunk.")
                    remaining -= skipped
                }
                if (type == "IEND") break
            }
        }
        assertTrue("Expected more than one bounded IDAT chunk", idatChunks > 1)
    }

    @Test(expected = IllegalArgumentException::class)
    fun rejectsRawFileWithIncorrectLength() {
        val raw = temporaryFolder.newFile("short.rgba")
        val png = File(temporaryFolder.root, "invalid.png")
        raw.writeBytes(byteArrayOf(1, 2, 3))
        StreamingPngEncoder.encode(raw, png, 2, 2)
    }
}
