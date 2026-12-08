package com.claritylab.app.engine

import java.io.BufferedOutputStream
import java.io.Closeable
import java.io.DataOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.CRC32
import java.util.zip.Deflater
import java.util.zip.DeflaterOutputStream

/**
 * Encodes a disk-backed row-major RGBA buffer as PNG without creating a full-size
 * Android Bitmap. The raw input file must contain exactly width * height * 4 bytes.
 *
 * The checkCancelled callback is invoked once per scanline so cancellation remains
 * responsive during the (potentially large) PNG encoding phase.
 */
internal object StreamingPngEncoder {
    private val PNG_SIGNATURE = byteArrayOf(
        0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a
    )
    private const val IDAT_CHUNK_SIZE = 64 * 1024
    private const val IO_BUFFER_SIZE = 64 * 1024

    fun encode(
        rgbaFile: File,
        pngFile: File,
        width: Int,
        height: Int,
        checkCancelled: () -> Unit = {}
    ) {
        require(width > 0 && height > 0) { "PNG dimensions must be positive." }
        val rowBytesLong = width.toLong() * 4L
        require(rowBytesLong <= Int.MAX_VALUE - 1L) { "PNG row is too wide." }
        val expectedLength = rowBytesLong * height.toLong()
        require(expectedLength >= 0L && rgbaFile.isFile && rgbaFile.length() == expectedLength) {
            "Raw RGBA output length does not match PNG dimensions."
        }
        val rowBytes = rowBytesLong.toInt()

        pngFile.parentFile?.let { parent ->
            if (!parent.exists() && !parent.mkdirs()) error("Cannot create PNG output directory.")
        }

        val output = DataOutputStream(BufferedOutputStream(FileOutputStream(pngFile), IO_BUFFER_SIZE))
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION)
        try {
            output.write(PNG_SIGNATURE)
            writeChunk(output, "IHDR", createHeader(width, height))

            val idat = IdatChunkOutputStream(output, IDAT_CHUNK_SIZE)
            val compressed = DeflaterOutputStream(idat, deflater, IO_BUFFER_SIZE)
            val scanline = ByteArray(rowBytes + 1)

            RandomAccessFile(rgbaFile, "r").use { raw ->
                for (y in 0 until height) {
                    checkCancelled()
                    raw.seek(y.toLong() * rowBytesLong)
                    scanline[0] = 0 // PNG filter type: None.
                    raw.readFully(scanline, 1, rowBytes)
                    compressed.write(scanline, 0, scanline.size)
                }
            }

            compressed.finish()
            idat.finishChunk()
            writeChunk(output, "IEND", ByteArray(0))
            output.flush()
        } catch (error: Throwable) {
            runCatching { output.close() }
            pngFile.delete()
            throw error
        } finally {
            deflater.end()
        }
        output.close()
    }

    private fun createHeader(width: Int, height: Int): ByteArray =
        ByteBuffer.allocate(13).order(ByteOrder.BIG_ENDIAN).apply {
            putInt(width)
            putInt(height)
            put(8) // bit depth
            put(6) // color type: RGBA
            put(0) // compression method
            put(0) // filter method
            put(0) // no interlace
        }.array()

    private fun writeChunk(output: DataOutputStream, type: String, data: ByteArray) {
        val typeBytes = type.toByteArray(Charsets.US_ASCII)
        require(typeBytes.size == 4) { "PNG chunk type must contain four ASCII characters." }
        output.writeInt(data.size)
        output.write(typeBytes)
        output.write(data)
        val crc = CRC32().apply {
            update(typeBytes)
            update(data)
        }
        output.writeInt(crc.value.toInt())
    }

    /** Emits multiple PNG IDAT chunks while preserving one continuous zlib stream. */
    private class IdatChunkOutputStream(
        private val output: DataOutputStream,
        private val chunkSize: Int
    ) : OutputStream(), Closeable {
        private val typeBytes = "IDAT".toByteArray(Charsets.US_ASCII)
        private val buffer = ByteArray(chunkSize)
        private var count = 0
        private var finished = false

        override fun write(value: Int) {
            ensureOpen()
            buffer[count++] = value.toByte()
            if (count == buffer.size) flushChunk()
        }

        override fun write(bytes: ByteArray, offset: Int, length: Int) {
            ensureOpen()
            require(offset >= 0 && length >= 0 && offset + length <= bytes.size) {
                "Invalid IDAT write range."
            }
            var sourceOffset = offset
            var remaining = length
            while (remaining > 0) {
                val copyLength = minOf(remaining, buffer.size - count)
                System.arraycopy(bytes, sourceOffset, buffer, count, copyLength)
                count += copyLength
                sourceOffset += copyLength
                remaining -= copyLength
                if (count == buffer.size) flushChunk()
            }
        }

        fun finishChunk() {
            if (finished) return
            if (count > 0) flushChunk()
            finished = true
        }

        override fun flush() {
            ensureOpen()
            if (count > 0) flushChunk()
            output.flush()
        }

        override fun close() {
            finishChunk()
            // Deliberately do not close the parent stream; IEND still has to be written.
        }

        private fun flushChunk() {
            if (count == 0) return
            output.writeInt(count)
            output.write(typeBytes)
            output.write(buffer, 0, count)
            val crc = CRC32().apply {
                update(typeBytes)
                update(buffer, 0, count)
            }
            output.writeInt(crc.value.toInt())
            count = 0
        }

        private fun ensureOpen() {
            check(!finished) { "IDAT stream is already finished." }
        }
    }
}
