package de.emilio.stickerforge.engine

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import de.emilio.stickerforge.model.DoodleStroke
import de.emilio.stickerforge.model.EmojiLayer
import de.emilio.stickerforge.model.TextFontStyle
import de.emilio.stickerforge.model.TextLayer
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

data class StickerRenderSpec(
    val subjectBitmap: Bitmap,
    val autoTrimBounds: Boolean = true,
    val paddingPx: Int = 18,
    val outlineWidthPx: Float = 10f,
    val outlineColor: Int = Color.WHITE,
    val dropShadow: Boolean = true,
    val brightness: Float = 0f,      // -0.35 .. +0.35
    val contrast: Float = 1f,        // 0.6 .. 1.6
    val saturation: Float = 1f,      // 0.0 .. 1.8
    val doodleStrokes: List<DoodleStroke> = emptyList(),
    val textLayers: List<TextLayer> = emptyList(),
    val emojiLayers: List<EmojiLayer> = emptyList(),
    val outputSize: Int = BitmapUtils.STICKER_SIZE
)

/**
 * High-precision 512x512 sticker rendering pipeline featuring an exact 2-pass
 * Euclidean Distance Transform (Felzenszwalb-Huttenlocher) for razor-sharp,
 * mathematically smooth die-cut sticker outlines + drop shadow + multi-layer text/doodle/emoji.
 */
object StickerCompositor {

    fun render(spec: StickerRenderSpec): Bitmap {
        val size = spec.outputSize
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        // 1. Prepare trimmed + color-adjusted subject inside square canvas leaving room for outline + shadow
        val trimmed = if (spec.autoTrimBounds) {
            BitmapUtils.trimTransparentBounds(spec.subjectBitmap)
        } else {
            spec.subjectBitmap
        }

        val scaleFactor = size.toFloat() / 512f
        val outlinePx = (spec.outlineWidthPx * scaleFactor).coerceIn(0f, 36f * scaleFactor)
        val shadowRoom = if (spec.dropShadow) ceil(8f * scaleFactor).toInt() else 0
        val totalMargin = (spec.paddingPx * scaleFactor).toInt() + ceil(outlinePx).toInt() + shadowRoom

        val fitted = BitmapUtils.fitIntoSquare(
            src = trimmed,
            targetSize = size,
            marginPx = totalMargin.coerceIn(0, size / 3)
        )
        if (trimmed !== spec.subjectBitmap) trimmed.recycle()

        val colorAdjusted = applyColorAdjustments(fitted, spec.brightness, spec.contrast, spec.saturation)
        if (colorAdjusted !== fitted) fitted.recycle()

        // 2. Smooth die-cut outline + optional drop shadow via Exact 2-Pass EDT
        if (outlinePx >= 0.8f || spec.dropShadow) {
            val outlineBmp = buildExactOutlineBitmap(
                subject = colorAdjusted,
                outlineWidthPx = outlinePx,
                outlineColor = spec.outlineColor,
                includeShadow = spec.dropShadow,
                shadowOffsetPx = 5f * scaleFactor,
                shadowRadiusPx = 7f * scaleFactor
            )
            canvas.drawBitmap(outlineBmp, 0f, 0f, null)
            outlineBmp.recycle()
        }

        // 3. Draw crisp subject on top
        canvas.drawBitmap(colorAdjusted, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        colorAdjusted.recycle()

        // 4. Draw freehand doodle strokes
        if (spec.doodleStrokes.isNotEmpty()) {
            drawDoodles(canvas, spec.doodleStrokes, size)
        }

        // 5. Draw decorative emoji layers
        for (emoji in spec.emojiLayers) {
            drawEmojiLayer(canvas, emoji, size)
        }

        // 6. Draw multi-layer text (Meme, Modern, Pill, Script, Mono, Serif)
        for (layer in spec.textLayers) {
            if (layer.text.isNotBlank()) {
                drawTextLayer(canvas, layer, size)
            }
        }

        return out
    }

    /**
     * Exact 2-pass Felzenszwalb-Huttenlocher Euclidean Distance Transform (O(W*H))
     * producing a mathematically smooth, round, anti-aliased die-cut sticker contour!
     */
    fun buildExactOutlineBitmap(
        subject: Bitmap,
        outlineWidthPx: Float,
        outlineColor: Int,
        includeShadow: Boolean,
        shadowOffsetPx: Float = 5f,
        shadowRadiusPx: Float = 7f
    ): Bitmap {
        val w = subject.width
        val h = subject.height
        val srcPx = IntArray(w * h)
        subject.getPixels(srcPx, 0, w, 0, 0, w, h)

        val inf = 1e12f
        val distSq = FloatArray(w * h) { idx ->
            val a = (srcPx[idx] ushr 24) and 0xFF
            if (a >= 96) 0f else inf
        }

        // Pass 1: 1D EDT along columns
        val maxDim = max(w, h)
        val f = FloatArray(maxDim)
        val v = IntArray(maxDim)
        val z = FloatArray(maxDim + 1)
        val dCol = FloatArray(maxDim)

        for (x in 0 until w) {
            for (y in 0 until h) f[y] = distSq[y * w + x]
            edt1d(f, h, v, z, dCol)
            for (y in 0 until h) distSq[y * w + x] = dCol[y]
        }

        // Pass 2: 1D EDT along rows
        for (y in 0 until h) {
            val rowOff = y * w
            System.arraycopy(distSq, rowOff, f, 0, w)
            edt1d(f, w, v, z, dCol)
            System.arraycopy(dCol, 0, distSq, rowOff, w)
        }

        val outR = Color.red(outlineColor)
        val outG = Color.green(outlineColor)
        val outB = Color.blue(outlineColor)
        val outA = Color.alpha(outlineColor)

        val contourPx = IntArray(w * h)
        val feather = 1.6f
        val outerLimit = outlineWidthPx + feather
        val outerLimitSq = outerLimit * outerLimit

        for (i in 0 until w * h) {
            val d2 = distSq[i]
            if (d2 <= outerLimitSq) {
                val dist = sqrt(d2)
                val alphaFactor = ((outlineWidthPx + feather * 0.5f - dist) / feather).coerceIn(0f, 1f)
                val a = (outA * alphaFactor).toInt().coerceIn(0, 255)
                if (a > 0) {
                    contourPx[i] = (a shl 24) or (outR shl 16) or (outG shl 8) or outB
                }
            }
        }

        val contourBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        contourBmp.setPixels(contourPx, 0, w, 0, 0, w, h)

        if (!includeShadow) return contourBmp

        // Compose soft shadow underneath contour (using alpha channel silhouette)
        val finalBmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(finalBmp)
        val alphaMask = contourBmp.extractAlpha()
        val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(95, 0, 0, 0)
            maskFilter = BlurMaskFilter(max(1f, shadowRadiusPx), BlurMaskFilter.Blur.NORMAL)
        }
        canvas.drawBitmap(alphaMask, 0f, shadowOffsetPx, shadowPaint)
        alphaMask.recycle()
        if (outlineWidthPx >= 0.8f) {
            canvas.drawBitmap(contourBmp, 0f, 0f, null)
        }
        contourBmp.recycle()
        return finalBmp
    }

    private fun edt1d(f: FloatArray, n: Int, v: IntArray, z: FloatArray, out: FloatArray) {
        var k = 0
        v[0] = 0
        z[0] = Float.NEGATIVE_INFINITY
        z[1] = Float.POSITIVE_INFINITY
        for (q in 1 until n) {
            var s: Float
            while (true) {
                val vk = v[k]
                s = ((f[q] + q * q) - (f[vk] + vk * vk)) / (2f * (q - vk))
                if (s > z[k]) break
                k--
                if (k < 0) {
                    k = 0
                    break
                }
            }
            if (k == 0 && s <= z[0]) {
                v[0] = q
                z[0] = Float.NEGATIVE_INFINITY
                z[1] = Float.POSITIVE_INFINITY
            } else {
                k++
                v[k] = q
                z[k] = s
                z[k + 1] = Float.POSITIVE_INFINITY
            }
        }
        k = 0
        for (q in 0 until n) {
            while (z[k + 1] < q) k++
            val dx = (q - v[k]).toFloat()
            out[q] = dx * dx + f[v[k]]
        }
    }

    private fun applyColorAdjustments(
        src: Bitmap,
        brightness: Float,
        contrast: Float,
        saturation: Float
    ): Bitmap {
        if (brightness in -0.005f..0.005f &&
            contrast in 0.995f..1.005f &&
            saturation in 0.995f..1.005f
        ) {
            return src
        }
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val cm = ColorMatrix()
        cm.setSaturation(saturation.coerceIn(0f, 2f))

        val c = contrast.coerceIn(0.4f, 2f)
        val b = brightness.coerceIn(-0.5f, 0.5f) * 255f
        val translate = (-0.5f * c + 0.5f) * 255f + b
        val bcMatrix = ColorMatrix(
            floatArrayOf(
                c, 0f, 0f, 0f, translate,
                0f, c, 0f, 0f, translate,
                0f, 0f, c, 0f, translate,
                0f, 0f, 0f, 1f, 0f
            )
        )
        cm.postConcat(bcMatrix)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(cm)
        }
        canvas.drawBitmap(src, 0f, 0f, paint)
        return out
    }

    private fun drawDoodles(canvas: Canvas, strokes: List<DoodleStroke>, size: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        for (stroke in strokes) {
            if (stroke.points.isEmpty()) continue
            paint.color = stroke.color
            paint.strokeWidth = max(2f, stroke.widthNorm * size)
            val path = Path()
            val first = stroke.points.first()
            path.moveTo(first.first * size, first.second * size)
            if (stroke.points.size == 1) {
                path.lineTo(first.first * size + 0.5f, first.second * size + 0.5f)
            } else {
                for (i in 1 until stroke.points.size) {
                    val prev = stroke.points[i - 1]
                    val curr = stroke.points[i]
                    path.quadTo(
                        prev.first * size,
                        prev.second * size,
                        (prev.first + curr.first) * 0.5f * size,
                        (prev.second + curr.second) * 0.5f * size
                    )
                }
                val last = stroke.points.last()
                path.lineTo(last.first * size, last.second * size)
            }
            canvas.drawPath(path, paint)
        }
    }

    private fun drawEmojiLayer(canvas: Canvas, layer: EmojiLayer, size: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = size * 0.17f * layer.scale.coerceIn(0.35f, 3.5f)
        }
        val cx = layer.x * size
        val cy = layer.y * size
        canvas.save()
        canvas.translate(cx, cy)
        canvas.rotate(layer.rotationDeg)
        val fm = paint.fontMetrics
        val baseline = -(fm.ascent + fm.descent) / 2f
        canvas.drawText(layer.emoji, 0f, baseline, paint)
        canvas.restore()
    }

    fun drawTextLayer(canvas: Canvas, layer: TextLayer, size: Int) {
        val scaleFactor = size / 512f
        val rawText = if (layer.fontStyle == TextFontStyle.MEME_IMPACT || layer.fontStyle == TextFontStyle.HEAVY_CAPS) {
            layer.text.uppercase()
        } else {
            layer.text
        }
        val lines = rawText.split("\n").filter { it.isNotEmpty() }.ifEmpty { return }

        val typeface = resolveTypeface(layer.fontStyle)
        val baseSizePx = when (layer.fontStyle) {
            TextFontStyle.MEME_IMPACT -> 58f
            TextFontStyle.HEAVY_CAPS -> 64f
            TextFontStyle.HANDWRITING -> 56f
            TextFontStyle.RETRO_MONO -> 48f
            else -> 54f
        } * scaleFactor * layer.scale.coerceIn(0.35f, 3.5f)

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.typeface = typeface
            textSize = baseSizePx
            color = layer.textColor
            textAlign = when (layer.alignment) {
                -1 -> Paint.Align.LEFT
                1 -> Paint.Align.RIGHT
                else -> Paint.Align.CENTER
            }
            if (layer.fontStyle == TextFontStyle.MEME_IMPACT || layer.fontStyle == TextFontStyle.HEAVY_CAPS) {
                textScaleX = 0.88f
            }
            if (layer.hasShadow && layer.backgroundColor == null) {
                setShadowLayer(6f * scaleFactor, 0f, 3f * scaleFactor, Color.argb(170, 0, 0, 0))
            }
        }

        val strokePaint = if (layer.strokeWidth > 0.5f) {
            Paint(fillPaint).apply {
                style = Paint.Style.STROKE
                strokeWidth = layer.strokeWidth * scaleFactor * layer.scale.coerceIn(0.5f, 2.5f)
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
                color = layer.strokeColor
                clearShadowLayer()
            }
        } else null

        val fm = fillPaint.fontMetrics
        val lineHeight = (fm.descent - fm.ascent) * 1.12f
        val totalHeight = lineHeight * lines.size
        val maxLineW = lines.maxOf { fillPaint.measureText(it) }

        canvas.save()
        canvas.translate(layer.x * size, layer.y * size)
        canvas.rotate(layer.rotationDeg)

        // Optional Pill / Label background
        layer.backgroundColor?.let { bgColor ->
            val padH = 22f * scaleFactor * layer.scale.coerceIn(0.6f, 2f)
            val padV = 12f * scaleFactor * layer.scale.coerceIn(0.6f, 2f)
            val left = when (layer.alignment) {
                -1 -> -padH
                1 -> -maxLineW - padH
                else -> -maxLineW / 2f - padH
            }
            val right = left + maxLineW + padH * 2f
            val top = -totalHeight / 2f - padV
            val bottom = totalHeight / 2f + padV
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = bgColor
                style = Paint.Style.FILL
                if (layer.hasShadow) {
                    setShadowLayer(8f * scaleFactor, 0f, 4f * scaleFactor, Color.argb(120, 0, 0, 0))
                }
            }
            canvas.drawRoundRect(RectF(left, top, right, bottom), 20f * scaleFactor, 20f * scaleFactor, bgPaint)
        }

        var yCursor = -totalHeight / 2f - fm.ascent + (lineHeight - (fm.descent - fm.ascent)) / 2f
        for (line in lines) {
            strokePaint?.let { canvas.drawText(line, 0f, yCursor, it) }
            canvas.drawText(line, 0f, yCursor, fillPaint)
            yCursor += lineHeight
        }

        canvas.restore()
    }

    private fun resolveTypeface(style: TextFontStyle): Typeface = when (style) {
        TextFontStyle.MEME_IMPACT -> Typeface.create("sans-serif-condensed", Typeface.BOLD)
        TextFontStyle.MODERN_BOLD -> Typeface.create("sans-serif", Typeface.BOLD)
        TextFontStyle.HEAVY_CAPS -> Typeface.create("sans-serif-black", Typeface.BOLD)
        TextFontStyle.HANDWRITING -> Typeface.create("cursive", Typeface.BOLD)
        TextFontStyle.RETRO_MONO -> Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        TextFontStyle.SERIF_EDITORIAL -> Typeface.create(Typeface.SERIF, Typeface.BOLD_ITALIC)
    }
}
