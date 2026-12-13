package de.emilio.stickerforge.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.Segmentation
import com.google.mlkit.vision.segmentation.selfie.SelfieSegmenterOptions
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import de.emilio.stickerforge.model.CutoutShape
import de.emilio.stickerforge.model.MlKitModelState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.ArrayDeque
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

data class CutoutOutcome(
    val bitmap: Bitmap,
    val methodLabel: String,
    val fallbackNote: String? = null
)

object CutoutEngine {

    private fun createSubjectSegmenter() = SubjectSegmentation.getClient(
        SubjectSegmenterOptions.Builder()
            .enableForegroundConfidenceMask()
            .build()
    )

    private fun createSelfieSegmenter() = Segmentation.getClient(
        SelfieSegmenterOptions.Builder()
            .setDetectorMode(SelfieSegmenterOptions.SINGLE_IMAGE_MODE)
            .build()
    )

    /**
     * Checks & triggers Play Services download of ML Kit Subject Segmentation
     * so sideloaded APKs on Pixel automatically fetch the universal AI cutout model.
     */
    suspend fun ensureSubjectModelInstalled(
        context: Context,
        onState: (MlKitModelState) -> Unit = {}
    ): MlKitModelState = withContext(Dispatchers.IO) {
        onState(MlKitModelState.CHECKING)
        try {
            val segmenter = createSubjectSegmenter()
            val moduleInstall = ModuleInstall.getClient(context)
            val availability = moduleInstall.areModulesAvailable(segmenter).await()
            if (availability.areModulesAvailable()) {
                segmenter.close()
                onState(MlKitModelState.READY)
                return@withContext MlKitModelState.READY
            }
            onState(MlKitModelState.DOWNLOADING)
            val req = ModuleInstallRequest.newBuilder()
                .addApi(segmenter)
                .build()
            val resp = moduleInstall.installModules(req).await()
            segmenter.close()
            if (resp.areModulesAlreadyInstalled()) {
                onState(MlKitModelState.READY)
                MlKitModelState.READY
            } else {
                // Play Services accepted the background download request
                onState(MlKitModelState.DOWNLOADING)
                MlKitModelState.DOWNLOADING
            }
        } catch (_: Exception) {
            onState(MlKitModelState.UNAVAILABLE_USING_FALLBACK)
            MlKitModelState.UNAVAILABLE_USING_FALLBACK
        }
    }

    /**
     * Tier 1: Universal AI Subject Cutout (any object, person, pet, sneaker, meme).
     * Automatically falls back to bundled Person-AI + Smart Border Cutout if Play Services module
     * is still downloading or unavailable.
     */
    suspend fun autoCutoutSmart(context: Context, source: Bitmap): CutoutOutcome = withContext(Dispatchers.Default) {
        // Try ML Kit Subject Segmentation first
        try {
            val segmenter = createSubjectSegmenter()
            try {
                val input = InputImage.fromBitmap(source, 0)
                val result = segmenter.process(input).await()
                val mask = result.foregroundConfidenceMask
                if (mask != null) {
                    val out = applyConfidenceMask(source, mask, source.width, source.height)
                    if (hasMeaningfulForeground(out)) {
                        return@withContext CutoutOutcome(out, "KI-Motiv-Freistellung")
                    }
                    out.recycle()
                }
            } finally {
                segmenter.close()
            }
        } catch (_: Exception) {
            // Trigger background install for next time, then use bundled instant fallback
            try {
                val seg = createSubjectSegmenter()
                ModuleInstall.getClient(context)
                    .installModules(ModuleInstallRequest.newBuilder().addApi(seg).build())
                seg.close()
            } catch (_: Exception) {
            }
        }

        // Tier 2: Bundled offline ML Kit Selfie/Person Segmentation
        try {
            val personCutout = runSelfieSegmentation(source)
            if (personCutout != null && hasMeaningfulForeground(personCutout)) {
                return@withContext CutoutOutcome(
                    bitmap = personCutout,
                    methodLabel = "Offline-Personen-KI",
                    fallbackNote = "Universal-KI lädt noch über Google Play – Personen-KI genutzt."
                )
            }
            personCutout?.recycle()
        } catch (_: Exception) {
        }

        // Tier 3: Smart border-flood background removal
        val borderCut = removeBorderBackground(source, tolerance = 34)
        CutoutOutcome(
            bitmap = borderCut,
            methodLabel = "Smart-Hintergrund-Erkennung",
            fallbackNote = "Rand-Freistellung genutzt – bei Bedarf mit Zauberstab oder Pinsel verfeinern."
        )
    }

    /**
     * Explicit offline Person-KI cutout (bundled in APK, always works offline).
     */
    suspend fun cutoutPersonOnly(source: Bitmap): CutoutOutcome = withContext(Dispatchers.Default) {
        val result = runSelfieSegmentation(source)
        if (result != null && hasMeaningfulForeground(result)) {
            CutoutOutcome(result, "Personen-KI")
        } else {
            result?.recycle()
            CutoutOutcome(
                source.copy(Bitmap.Config.ARGB_8888, true),
                "Keine Person erkannt",
                fallbackNote = "Keine Person im Bild erkannt – nutze KI-Auto, Zauberstab oder Lasso."
            )
        }
    }

    private suspend fun runSelfieSegmentation(source: Bitmap): Bitmap? {
        val segmenter = createSelfieSegmenter()
        return try {
            val input = InputImage.fromBitmap(source, 0)
            val mask = segmenter.process(input).await()
            val floatBuf = mask.buffer.apply { rewind() }.asFloatBuffer()
            applyConfidenceMask(source, floatBuf, mask.width, mask.height)
        } finally {
            segmenter.close()
        }
    }

    private fun applyConfidenceMask(
        source: Bitmap,
        confBuf: java.nio.FloatBuffer,
        maskW: Int,
        maskH: Int
    ): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val maskData = FloatArray(maskW * maskH)
        confBuf.rewind()
        confBuf.get(maskData)

        for (y in 0 until h) {
            val my = if (maskH == h) y else (y * maskH / h).coerceIn(0, maskH - 1)
            val mRow = my * maskW
            val pRow = y * w
            for (x in 0 until w) {
                val mx = if (maskW == w) x else (x * maskW / w).coerceIn(0, maskW - 1)
                val conf = maskData[mRow + mx]
                // Smooth anti-aliased alpha transition prevents harsh jagged edges and background halos
                val smooth = smoothStep(0.32f, 0.72f, conf)
                val c = pixels[pRow + x]
                val origA = (c ushr 24) and 0xFF
                val newA = (origA * smooth).toInt().coerceIn(0, 255)
                pixels[pRow + x] = if (newA <= 3) 0 else (newA shl 24) or (c and 0x00FFFFFF)
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    private fun smoothStep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun hasMeaningfulForeground(bmp: Bitmap): Boolean {
        val w = bmp.width
        val h = bmp.height
        val step = max(1, min(w, h) / 64)
        var opaque = 0
        var total = 0
        for (y in 0 until h step step) {
            for (x in 0 until w step step) {
                total++
                if (((bmp.getPixel(x, y) ushr 24) and 0xFF) > 100) opaque++
            }
        }
        if (total == 0) return false
        val ratio = opaque.toFloat() / total.toFloat()
        return ratio in 0.015f..0.97f
    }

    /**
     * Border flood-fill background removal starting from the 4 corners & edges.
     */
    fun removeBorderBackground(source: Bitmap, tolerance: Int = 34): Bitmap {
        val w = source.width
        val h = source.height
        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val visited = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0
        var tail = 0

        // Sample corner colors
        val seeds = listOf(
            0, w - 1, (h - 1) * w, (h - 1) * w + (w - 1),
            w / 2, (h - 1) * w + w / 2, (h / 2) * w, (h / 2) * w + w - 1
        )
        val tolSq = (tolerance * 2.1f).let { it * it }

        for (seed in seeds) {
            if (seed in pixels.indices && !visited[seed]) {
                visited[seed] = true
                queue[tail++] = seed
            }
        }

        while (head < tail) {
            val idx = queue[head++]
            val refColor = pixels[idx]
            val x = idx % w
            val y = idx / w
            pixels[idx] = 0

            val neighbors = intArrayOf(
                if (x > 0) idx - 1 else -1,
                if (x < w - 1) idx + 1 else -1,
                if (y > 0) idx - w else -1,
                if (y < h - 1) idx + w else -1
            )
            for (n in neighbors) {
                if (n >= 0 && !visited[n]) {
                    val nc = pixels[n]
                    if (((nc ushr 24) and 0xFF) == 0 || colorDistSq(refColor, nc) <= tolSq) {
                        visited[n] = true
                        queue[tail++] = n
                    }
                }
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    /**
     * Magic Wand: removes contiguous region (or all matching pixels when global=true)
     * matching the tapped color at normalized (normX, normY) within [tolerance] (5..85).
     */
    fun applyMagicWand(
        source: Bitmap,
        normX: Float,
        normY: Float,
        tolerance: Int,
        globalMatch: Boolean = false
    ): Bitmap {
        val w = source.width
        val h = source.height
        val startX = (normX * w).toInt().coerceIn(0, w - 1)
        val startY = (normY * h).toInt().coerceIn(0, h - 1)

        val pixels = IntArray(w * h)
        source.getPixels(pixels, 0, w, 0, 0, w, h)

        val targetColor = pixels[startY * w + startX]
        if (((targetColor ushr 24) and 0xFF) < 8) {
            return source.copy(Bitmap.Config.ARGB_8888, true)
        }

        val hardTolSq = (tolerance * 2.3f).let { it * it }
        val softTolSq = ((tolerance + 12) * 2.3f).let { it * it }

        if (globalMatch) {
            for (i in pixels.indices) {
                val c = pixels[i]
                val a = (c ushr 24) and 0xFF
                if (a == 0) continue
                val dSq = colorDistSq(targetColor, c)
                if (dSq <= hardTolSq) {
                    pixels[i] = 0
                } else if (dSq <= softTolSq) {
                    val factor = (dSq - hardTolSq) / max(1f, softTolSq - hardTolSq)
                    val newA = (a * factor).toInt().coerceIn(0, 255)
                    pixels[i] = (newA shl 24) or (c and 0x00FFFFFF)
                }
            }
        } else {
            val visited = BooleanArray(w * h)
            val queue = IntArray(w * h)
            var head = 0
            var tail = 0
            val startIdx = startY * w + startX
            visited[startIdx] = true
            queue[tail++] = startIdx

            while (head < tail) {
                val idx = queue[head++]
                val c = pixels[idx]
                val dSq = colorDistSq(targetColor, c)
                if (dSq <= hardTolSq) {
                    pixels[idx] = 0
                    val x = idx % w
                    val y = idx / w
                    if (x > 0 && !visited[idx - 1]) {
                        visited[idx - 1] = true
                        queue[tail++] = idx - 1
                    }
                    if (x < w - 1 && !visited[idx + 1]) {
                        visited[idx + 1] = true
                        queue[tail++] = idx + 1
                    }
                    if (y > 0 && !visited[idx - w]) {
                        visited[idx - w] = true
                        queue[tail++] = idx - w
                    }
                    if (y < h - 1 && !visited[idx + w]) {
                        visited[idx + w] = true
                        queue[tail++] = idx + w
                    }
                } else if (dSq <= softTolSq) {
                    val a = (c ushr 24) and 0xFF
                    val factor = (dSq - hardTolSq) / max(1f, softTolSq - hardTolSq)
                    val newA = (a * factor).toInt().coerceIn(0, 255)
                    pixels[idx] = (newA shl 24) or (c and 0x00FFFFFF)
                }
            }
        }

        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(pixels, 0, w, 0, 0, w, h)
        return out
    }

    /**
     * Freehand Lasso: keeps only inside the closed polygon (keepInside=true)
     * or cuts out the inside (keepInside=false).
     */
    fun applyLasso(
        source: Bitmap,
        normalizedPoints: List<Pair<Float, Float>>,
        keepInside: Boolean
    ): Bitmap {
        if (normalizedPoints.size < 3) return source.copy(Bitmap.Config.ARGB_8888, true)
        val w = source.width
        val h = source.height
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)

        val path = Path().apply {
            val first = normalizedPoints.first()
            moveTo(first.first * w, first.second * h)
            for (i in 1 until normalizedPoints.size) {
                lineTo(normalizedPoints[i].first * w, normalizedPoints[i].second * h)
            }
            close()
        }

        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            style = Paint.Style.FILL
        }

        if (keepInside) {
            canvas.drawPath(path, maskPaint)
            val srcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            }
            canvas.drawBitmap(source, 0f, 0f, srcPaint)
        } else {
            canvas.drawBitmap(source, 0f, 0f, null)
            val erasePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                style = Paint.Style.FILL
            }
            canvas.drawPath(path, erasePaint)
        }
        return out
    }

    /**
     * Precision Brush stroke: erases (restore=false) or restores from originalBitmap (restore=true)
     * along normalized points with configurable radius (normalized against min(w,h)).
     */
    fun applyBrushStroke(
        current: Bitmap,
        original: Bitmap,
        normalizedPoints: List<Pair<Float, Float>>,
        radiusNorm: Float,
        restore: Boolean,
        softEdge: Boolean = true
    ): Bitmap {
        if (normalizedPoints.isEmpty()) return current.copy(Bitmap.Config.ARGB_8888, true)
        val w = current.width
        val h = current.height
        val strokePx = max(4f, radiusNorm * min(w, h) * 2f)

        val out = current.copy(Bitmap.Config.ARGB_8888, true)
        val canvas = Canvas(out)

        val path = Path()
        val p0 = normalizedPoints.first()
        path.moveTo(p0.first * w, p0.second * h)
        if (normalizedPoints.size == 1) {
            path.lineTo(p0.first * w + 0.5f, p0.second * h + 0.5f)
        } else {
            for (i in 1 until normalizedPoints.size) {
                val prev = normalizedPoints[i - 1]
                val curr = normalizedPoints[i]
                val midX = (prev.first + curr.first) * 0.5f * w
                val midY = (prev.second + curr.second) * 0.5f * h
                path.quadTo(prev.first * w, prev.second * h, midX, midY)
            }
            val last = normalizedPoints.last()
            path.lineTo(last.first * w, last.second * h)
        }

        if (!restore) {
            val erasePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokePx
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
                if (softEdge) {
                    maskFilter = android.graphics.BlurMaskFilter(max(1f, strokePx * 0.14f), android.graphics.BlurMaskFilter.Blur.NORMAL)
                }
            }
            canvas.drawPath(path, erasePaint)
        } else {
            // Paint brush stroke onto mask, mask original bitmap, draw onto out
            val patch = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val patchCanvas = Canvas(patch)
            val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                style = Paint.Style.STROKE
                strokeWidth = strokePx
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                if (softEdge) {
                    maskFilter = android.graphics.BlurMaskFilter(max(1f, strokePx * 0.14f), android.graphics.BlurMaskFilter.Blur.NORMAL)
                }
            }
            patchCanvas.drawPath(path, maskPaint)
            val scaledOrig = if (original.width == w && original.height == h) {
                original
            } else {
                Bitmap.createScaledBitmap(original, w, h, true)
            }
            val srcInPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            }
            patchCanvas.drawBitmap(scaledOrig, 0f, 0f, srcInPaint)
            canvas.drawBitmap(patch, 0f, 0f, null)
            patch.recycle()
            if (scaledOrig !== original) scaledOrig.recycle()
        }
        return out
    }

    /**
     * Applies crisp geometric shape crop (Circle, Rounded Square, Heart, Star, Speech Bubble, Square).
     */
    fun applyShapeCrop(source: Bitmap, shape: CutoutShape): Bitmap {
        if (shape == CutoutShape.NONE) return source.copy(Bitmap.Config.ARGB_8888, true)

        val size = min(source.width, source.height)
        val left = (source.width - size) / 2
        val top = (source.height - size) / 2
        val square = Bitmap.createBitmap(source, left, top, size, size)

        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val s = size.toFloat()

        val path = Path()
        when (shape) {
            CutoutShape.SQUARE -> path.addRect(0f, 0f, s, s, Path.Direction.CW)
            CutoutShape.ROUNDED_SQUARE -> path.addRoundRect(
                RectF(0f, 0f, s, s),
                s * 0.18f,
                s * 0.18f,
                Path.Direction.CW
            )
            CutoutShape.CIRCLE -> path.addOval(RectF(0f, 0f, s, s), Path.Direction.CW)
            CutoutShape.HEART -> {
                path.moveTo(s * 0.50f, s * 0.88f)
                path.cubicTo(s * 0.08f, s * 0.62f, s * 0.02f, s * 0.25f, s * 0.26f, s * 0.14f)
                path.cubicTo(s * 0.40f, s * 0.08f, s * 0.48f, s * 0.20f, s * 0.50f, s * 0.28f)
                path.cubicTo(s * 0.52f, s * 0.20f, s * 0.60f, s * 0.08f, s * 0.74f, s * 0.14f)
                path.cubicTo(s * 0.98f, s * 0.25f, s * 0.92f, s * 0.62f, s * 0.50f, s * 0.88f)
                path.close()
            }
            CutoutShape.STAR -> {
                val cx = s / 2f
                val cy = s / 2f
                val outerR = s * 0.48f
                val innerR = s * 0.21f
                for (i in 0 until 10) {
                    val angle = Math.toRadians((i * 36.0) - 90.0)
                    val r = if (i % 2 == 0) outerR else innerR
                    val px = cx + (r * cos(angle)).toFloat()
                    val py = cy + (r * sin(angle)).toFloat()
                    if (i == 0) path.moveTo(px, py) else path.lineTo(px, py)
                }
                path.close()
            }
            CutoutShape.SPEECH_BUBBLE -> {
                path.addRoundRect(RectF(s * 0.04f, s * 0.06f, s * 0.96f, s * 0.78f), s * 0.16f, s * 0.16f, Path.Direction.CW)
                path.moveTo(s * 0.24f, s * 0.74f)
                path.lineTo(s * 0.12f, s * 0.95f)
                path.lineTo(s * 0.42f, s * 0.76f)
                path.close()
            }
            CutoutShape.NONE -> Unit
        }

        val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
        canvas.drawPath(path, maskPaint)
        val srcIn = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        }
        canvas.drawBitmap(square, 0f, 0f, srcIn)
        square.recycle()
        return out
    }

    /**
     * Weighted RGB perceptual distance squared (fast and far more accurate than naive Euclidean RGB).
     */
    private fun colorDistSq(c1: Int, c2: Int): Float {
        val r1 = (c1 shr 16) and 0xFF
        val g1 = (c1 shr 8) and 0xFF
        val b1 = c1 and 0xFF
        val r2 = (c2 shr 16) and 0xFF
        val g2 = (c2 shr 8) and 0xFF
        val b2 = c2 and 0xFF
        val rMean = (r1 + r2) * 0.5f
        val dr = (r1 - r2).toFloat()
        val dg = (g1 - g2).toFloat()
        val db = (b1 - b2).toFloat()
        return (2f + rMean / 256f) * dr * dr + 4f * dg * dg + (2f + (255f - rMean) / 256f) * db * db
    }
}
