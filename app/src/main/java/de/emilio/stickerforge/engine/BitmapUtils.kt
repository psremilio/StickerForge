package de.emilio.stickerforge.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

object BitmapUtils {

    const val STICKER_SIZE = 512
    const val TRAY_SIZE = 96
    const val STATIC_MAX_BYTES = 100 * 1024
    const val TRAY_MAX_BYTES = 50 * 1024

    /**
     * Decodes an image URI cleanly with proper EXIF orientation and safe downsampling
     * so 12MP–50MP Pixel photos load instantly without OOM or sideways rotation.
     */
    fun decodeUriSafely(context: Context, uri: Uri, maxSide: Int = 1024): Bitmap? {
        val resolver = context.contentResolver

        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null

        var sampleSize = 1
        while (bounds.outWidth / sampleSize > maxSide * 2 || bounds.outHeight / sampleSize > maxSide * 2) {
            sampleSize *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
            inMutable = true
        }
        val raw = resolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, decodeOpts)
        } ?: return null

        val orientation = try {
            resolver.openInputStream(uri)?.use {
                ExifInterface(it).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val oriented = applyExifOrientation(raw, orientation)
        val scaled = scaleToMaxSide(oriented, maxSide)
        if (scaled !== oriented && oriented !== raw) oriented.recycle()
        if (scaled !== raw && oriented === raw) raw.recycle()
        return ensureMutableArgb(scaled)
    }

    fun ensureMutableArgb(src: Bitmap): Bitmap {
        return if (src.isMutable && src.config == Bitmap.Config.ARGB_8888) {
            src
        } else {
            src.copy(Bitmap.Config.ARGB_8888, true)
        }
    }

    fun scaleToMaxSide(bitmap: Bitmap, maxSide: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val longest = max(w, h)
        if (longest <= maxSide) return bitmap
        val ratio = maxSide.toFloat() / longest.toFloat()
        val newW = max(1, (w * ratio).roundToInt())
        val newH = max(1, (h * ratio).roundToInt())
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    fun rotate90(bitmap: Bitmap, clockwise: Boolean = true): Bitmap {
        val m = Matrix().apply { postRotate(if (clockwise) 90f else -90f) }
        return ensureMutableArgb(Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true))
    }

    fun flipHorizontal(bitmap: Bitmap): Bitmap {
        val m = Matrix().apply { postScale(-1f, 1f, bitmap.width / 2f, bitmap.height / 2f) }
        return ensureMutableArgb(Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, m, true))
    }

    /**
     * Trims fully transparent borders around a cutout bitmap so the subject
     * fills the 512x512 sticker canvas cleanly and evenly.
     */
    fun trimTransparentBounds(src: Bitmap, alphaThreshold: Int = 10): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)

        var minX = w
        var minY = h
        var maxX = -1
        var maxY = -1

        for (y in 0 until h) {
            val rowOffset = y * w
            for (x in 0 until w) {
                val a = (pixels[rowOffset + x] ushr 24) and 0xFF
                if (a > alphaThreshold) {
                    if (x < minX) minX = x
                    if (x > maxX) maxX = x
                    if (y < minY) minY = y
                    if (y > maxY) maxY = y
                }
            }
        }

        if (maxX < minX || maxY < minY) {
            return src.copy(Bitmap.Config.ARGB_8888, true)
        }
        val pad = 2
        val left = max(0, minX - pad)
        val top = max(0, minY - pad)
        val right = min(w - 1, maxX + pad)
        val bottom = min(h - 1, maxY + pad)
        val cropW = max(1, right - left + 1)
        val cropH = max(1, bottom - top + 1)
        return ensureMutableArgb(Bitmap.createBitmap(src, left, top, cropW, cropH))
    }

    /**
     * Fits any bitmap centered into an exact 512x512 transparent square with optional margin.
     */
    fun fitIntoSquare(
        src: Bitmap,
        targetSize: Int = STICKER_SIZE,
        marginPx: Int = 16,
        centerCrop: Boolean = false
    ): Bitmap {
        val out = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        val safeMargin = marginPx.coerceIn(0, targetSize / 3)
        val avail = (targetSize - safeMargin * 2).toFloat()

        if (centerCrop) {
            val scale = max(avail / src.width.toFloat(), avail / src.height.toFloat())
            val drawW = src.width * scale
            val drawH = src.height * scale
            val left = (targetSize - drawW) / 2f
            val top = (targetSize - drawH) / 2f
            canvas.save()
            canvas.clipRect(
                safeMargin.toFloat(),
                safeMargin.toFloat(),
                (targetSize - safeMargin).toFloat(),
                (targetSize - safeMargin).toFloat()
            )
            canvas.drawBitmap(src, null, RectF(left, top, left + drawW, top + drawH), paint)
            canvas.restore()
        } else {
            val scale = min(avail / src.width.toFloat(), avail / src.height.toFloat())
            val drawW = src.width * scale
            val drawH = src.height * scale
            val left = (targetSize - drawW) / 2f
            val top = (targetSize - drawH) / 2f
            canvas.drawBitmap(src, null, RectF(left, top, left + drawW, top + drawH), paint)
        }
        return out
    }

    /**
     * Compresses a single bitmap to WebP using Android's native libwebp encoder.
     */
    @Suppress("DEPRECATION")
    fun compressWebp(bitmap: Bitmap, quality: Int): ByteArray {
        val out = ByteArrayOutputStream()
        val format = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            Bitmap.CompressFormat.WEBP
        }
        bitmap.compress(format, quality.coerceIn(1, 100), out)
        return out.toByteArray()
    }

    /**
     * Encodes a static 512x512 WhatsApp sticker guaranteed strictly <= 100 KB (102,400 bytes).
     * Uses binary search over WebP quality to maximize crispness while strictly respecting WhatsApp's limit.
     */
    fun encodeStaticStickerWebp(bitmap512: Bitmap): ByteArray {
        val exact = if (bitmap512.width == STICKER_SIZE && bitmap512.height == STICKER_SIZE) {
            bitmap512
        } else {
            fitIntoSquare(bitmap512, STICKER_SIZE, 0)
        }

        // Fast path: high quality 90
        val highQ = compressWebp(exact, 90)
        if (highQ.size <= STATIC_MAX_BYTES) return highQ

        // Binary search between quality 8..89
        var lo = 8
        var hi = 89
        var best: ByteArray? = null
        while (lo <= hi) {
            val mid = (lo + hi) / 2
            val attempt = compressWebp(exact, mid)
            if (attempt.size <= STATIC_MAX_BYTES) {
                best = attempt
                lo = mid + 1
            } else {
                hi = mid - 1
            }
        }
        if (best != null) return best

        // Extreme edge case (pure noise 512x512): shrink inner detail slightly onto 512x512 canvas
        for (innerSize in listOf(420, 360, 300, 240)) {
            val small = Bitmap.createScaledBitmap(exact, innerSize, innerSize, true)
            val repadded = Bitmap.createBitmap(STICKER_SIZE, STICKER_SIZE, Bitmap.Config.ARGB_8888)
            val c = Canvas(repadded)
            val off = (STICKER_SIZE - innerSize) / 2f
            c.drawBitmap(small, off, off, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            small.recycle()
            val attempt = compressWebp(repadded, 50)
            repadded.recycle()
            if (attempt.size <= STATIC_MAX_BYTES) return attempt
        }

        return compressWebp(exact, 5)
    }

    /**
     * Generates a WhatsApp-compliant 96x96 PNG tray icon strictly <= 50 KB.
     */
    fun encodeTrayIconPng(src: Bitmap): ByteArray {
        val tray = fitIntoSquare(src, TRAY_SIZE, marginPx = 4)
        val out = ByteArrayOutputStream()
        tray.compress(Bitmap.CompressFormat.PNG, 100, out)
        val bytes = out.toByteArray()
        if (bytes.size <= TRAY_MAX_BYTES) {
            tray.recycle()
            return bytes
        }
        // Fallback: slightly quantized colors if 96x96 PNG somehow exceeded 50KB
        val w = tray.width
        val h = tray.height
        val px = IntArray(w * h)
        tray.getPixels(px, 0, w, 0, 0, w, h)
        for (i in px.indices) {
            val c = px[i]
            val a = Color.alpha(c) and 0xF0
            val r = Color.red(c) and 0xE0
            val g = Color.green(c) and 0xE0
            val b = Color.blue(c) and 0xE0
            px[i] = Color.argb(a, r, g, b)
        }
        tray.setPixels(px, 0, w, 0, 0, w, h)
        val out2 = ByteArrayOutputStream()
        tray.compress(Bitmap.CompressFormat.PNG, 100, out2)
        tray.recycle()
        return out2.toByteArray()
    }

    private fun applyExifOrientation(bitmap: Bitmap, orientation: Int): Bitmap {
        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                matrix.postRotate(90f)
                matrix.postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                matrix.postRotate(270f)
                matrix.postScale(-1f, 1f)
            }
            else -> return bitmap
        }
        return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
    }
}
