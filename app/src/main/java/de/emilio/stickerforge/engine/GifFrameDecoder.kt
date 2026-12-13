package de.emilio.stickerforge.engine

import android.graphics.Bitmap
import android.graphics.Color
import java.io.ByteArrayInputStream
import java.io.InputStream
import kotlin.math.min

data class DecodedAnimationFrame(
    val bitmap: Bitmap,
    val durationMs: Int
)

/**
 * Pure-Kotlin GIF87a/GIF89a multi-frame decoder with proper transparency & disposal support
 * so animated GIFs convert cleanly into frame-accurate WhatsApp Animated WebP stickers.
 */
object GifFrameDecoder {

    private const val MAX_STACK_SIZE = 4096

    fun isGif(headerBytes: ByteArray): Boolean {
        if (headerBytes.size < 6) return false
        return headerBytes[0] == 'G'.code.toByte() &&
            headerBytes[1] == 'I'.code.toByte() &&
            headerBytes[2] == 'F'.code.toByte()
    }

    fun decode(bytes: ByteArray, maxFrames: Int = 90): List<DecodedAnimationFrame> {
        val reader = ByteReader(bytes)
        if (bytes.size < 13) return emptyList()
        val sig = reader.readAscii(6)
        if (!sig.startsWith("GIF")) return emptyList()

        val canvasW = reader.readU16()
        val canvasH = reader.readU16()
        if (canvasW <= 0 || canvasH <= 0 || canvasW > 4096 || canvasH > 4096) return emptyList()

        val packed = reader.readU8()
        val gctFlag = (packed and 0x80) != 0
        val gctSize = 1 shl ((packed and 0x07) + 1)
        val bgIndex = reader.readU8()
        reader.readU8() // pixel aspect ratio

        val gct = if (gctFlag) readColorTable(reader, gctSize) else IntArray(0)
        val bgColor = if (bgIndex in gct.indices) gct[bgIndex] else Color.TRANSPARENT

        val canvasPixels = IntArray(canvasW * canvasH) { Color.TRANSPARENT }
        var previousPixels: IntArray? = null
        val results = mutableListOf<DecodedAnimationFrame>()

        var delayMs = 80
        var transparentFlag = false
        var transparentIndex = 0
        var disposalMethod = 0

        while (!reader.eof && results.size < maxFrames) {
            when (val blockId = reader.readU8()) {
                0x21 -> { // Extension
                    val label = reader.readU8()
                    if (label == 0xF9) { // Graphic Control Extension
                        val blockSize = reader.readU8()
                        if (blockSize >= 4) {
                            val gcePacked = reader.readU8()
                            disposalMethod = (gcePacked ushr 2) and 0x07
                            transparentFlag = (gcePacked and 0x01) != 0
                            val delayCs = reader.readU16()
                            delayMs = if (delayCs <= 1) 80 else (delayCs * 10).coerceIn(20, 4000)
                            transparentIndex = reader.readU8()
                            // skip any extra bytes + terminator
                            repeat(maxOf(0, blockSize - 4)) { reader.readU8() }
                        }
                        skipSubBlocks(reader)
                    } else {
                        skipSubBlocks(reader)
                    }
                }
                0x2C -> { // Image Descriptor
                    val ix = reader.readU16()
                    val iy = reader.readU16()
                    val iw = reader.readU16()
                    val ih = reader.readU16()
                    val imgPacked = reader.readU8()
                    val lctFlag = (imgPacked and 0x80) != 0
                    val interlace = (imgPacked and 0x40) != 0
                    val lctSize = 1 shl ((imgPacked and 0x07) + 1)
                    val colorTable = if (lctFlag) readColorTable(reader, lctSize) else gct

                    if (disposalMethod == 3) {
                        previousPixels = canvasPixels.clone()
                    }

                    val minCodeSize = reader.readU8()
                    val compressed = readSubBlocks(reader)
                    val indices = decodeLzw(compressed, minCodeSize, iw * ih)

                    // Draw decoded indices onto canvas
                    var pass = 1
                    var inc = 8
                    var iLine = 0
                    for (row in 0 until ih) {
                        var destRow = row
                        if (interlace) {
                            if (iLine >= ih) {
                                pass++
                                when (pass) {
                                    2 -> { iLine = 4; inc = 8 }
                                    3 -> { iLine = 2; inc = 4 }
                                    4 -> { iLine = 1; inc = 2 }
                                }
                            }
                            destRow = iLine
                            iLine += inc
                        }
                        val gy = iy + destRow
                        if (gy < 0 || gy >= canvasH) continue
                        val srcRowOff = row * iw
                        val dstRowOff = gy * canvasW
                        for (col in 0 until iw) {
                            val gx = ix + col
                            if (gx < 0 || gx >= canvasW) continue
                            val colorIdx = indices[srcRowOff + col].toInt() and 0xFF
                            if (transparentFlag && colorIdx == transparentIndex) continue
                            if (colorIdx in colorTable.indices) {
                                canvasPixels[dstRowOff + gx] = colorTable[colorIdx]
                            }
                        }
                    }

                    val frameBmp = Bitmap.createBitmap(canvasW, canvasH, Bitmap.Config.ARGB_8888)
                    frameBmp.setPixels(canvasPixels, 0, canvasW, 0, 0, canvasW, canvasH)
                    results.add(DecodedAnimationFrame(frameBmp, delayMs))

                    // Apply disposal method for next frame
                    when (disposalMethod) {
                        2 -> { // Restore to background / transparent
                            val fill = if (transparentFlag) Color.TRANSPARENT else bgColor
                            for (row in 0 until ih) {
                                val gy = iy + row
                                if (gy !in 0 until canvasH) continue
                                val off = gy * canvasW
                                for (col in 0 until iw) {
                                    val gx = ix + col
                                    if (gx in 0 until canvasW) canvasPixels[off + gx] = fill
                                }
                            }
                        }
                        3 -> { // Restore to previous
                            previousPixels?.let {
                                System.arraycopy(it, 0, canvasPixels, 0, canvasPixels.size)
                            }
                        }
                    }

                    // Reset GCE state
                    delayMs = 80
                    transparentFlag = false
                    disposalMethod = 0
                }
                0x3B -> break // Trailer
                0x00 -> continue
                else -> break
            }
        }
        return results
    }

    private fun readColorTable(reader: ByteReader, count: Int): IntArray {
        val table = IntArray(count)
        for (i in 0 until count) {
            val r = reader.readU8()
            val g = reader.readU8()
            val b = reader.readU8()
            table[i] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        return table
    }

    private fun skipSubBlocks(reader: ByteReader) {
        while (!reader.eof) {
            val len = reader.readU8()
            if (len <= 0) break
            reader.skip(len)
        }
    }

    private fun readSubBlocks(reader: ByteReader): ByteArray {
        val chunks = mutableListOf<ByteArray>()
        var total = 0
        while (!reader.eof) {
            val len = reader.readU8()
            if (len <= 0) break
            val b = reader.readBytes(len)
            chunks.add(b)
            total += b.size
        }
        val out = ByteArray(total)
        var pos = 0
        for (c in chunks) {
            System.arraycopy(c, 0, out, pos, c.size)
            pos += c.size
        }
        return out
    }

    private fun decodeLzw(data: ByteArray, minCodeSize: Int, pixelCount: Int): ByteArray {
        val pixels = ByteArray(pixelCount)
        if (minCodeSize < 2 || minCodeSize > 11 || data.isEmpty()) return pixels

        val clearCode = 1 shl minCodeSize
        val eoiCode = clearCode + 1
        var available = clearCode + 2
        var oldCode = -1
        var codeSize = minCodeSize + 1
        var codeMask = (1 shl codeSize) - 1

        val prefix = ShortArray(MAX_STACK_SIZE)
        val suffix = ByteArray(MAX_STACK_SIZE)
        val pixelStack = ByteArray(MAX_STACK_SIZE + 1)

        for (code in 0 until clearCode) {
            prefix[code] = 0
            suffix[code] = code.toByte()
        }

        var dataPos = 0
        var datum = 0
        var bits = 0
        var first = 0
        var top = 0
        var pi = 0

        while (pi < pixelCount) {
            if (top == 0) {
                if (bits < codeSize) {
                    if (dataPos >= data.size) break
                    datum += (data[dataPos++].toInt() and 0xFF) shl bits
                    bits += 8
                    continue
                }
                var code = datum and codeMask
                datum = datum ushr codeSize
                bits -= codeSize

                if (code > available || code == eoiCode) break
                if (code == clearCode) {
                    codeSize = minCodeSize + 1
                    codeMask = (1 shl codeSize) - 1
                    available = clearCode + 2
                    oldCode = -1
                    continue
                }
                if (oldCode == -1) {
                    pixelStack[top++] = suffix[code]
                    oldCode = code
                    first = code
                    continue
                }
                val inCode = code
                if (code == available) {
                    pixelStack[top++] = first.toByte()
                    code = oldCode
                }
                while (code > clearCode && top < MAX_STACK_SIZE) {
                    pixelStack[top++] = suffix[code]
                    code = prefix[code].toInt() and 0xFFF
                }
                first = suffix[code].toInt() and 0xFF
                if (available >= MAX_STACK_SIZE) break
                pixelStack[top++] = first.toByte()
                prefix[available] = oldCode.toShort()
                suffix[available] = first.toByte()
                available++
                if ((available and codeMask) == 0 && available < MAX_STACK_SIZE) {
                    codeSize++
                    codeMask += available
                }
                oldCode = inCode
            }
            top--
            pixels[pi++] = pixelStack[top]
        }
        return pixels
    }

    private class ByteReader(private val data: ByteArray) {
        var pos = 0
        val eof: Boolean get() = pos >= data.size
        fun readU8(): Int = if (pos < data.size) data[pos++].toInt() and 0xFF else 0
        fun readU16(): Int {
            val lo = readU8()
            val hi = readU8()
            return lo or (hi shl 8)
        }
        fun readAscii(len: Int): String {
            val n = min(len, data.size - pos)
            val s = String(data, pos, n, Charsets.US_ASCII)
            pos += n
            return s
        }
        fun readBytes(len: Int): ByteArray {
            val n = min(len, data.size - pos)
            val out = data.copyOfRange(pos, pos + n)
            pos += n
            return out
        }
        fun skip(len: Int) {
            pos = min(data.size, pos + len)
        }
    }
}
