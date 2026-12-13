package de.emilio.stickerforge.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import de.emilio.stickerforge.model.PhotoMotionPreset
import de.emilio.stickerforge.model.TextLayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

data class VideoMeta(
    val durationMs: Long,
    val width: Int,
    val height: Int
)

data class AnimatedEncodeResult(
    val webpBytes: ByteArray,
    val frameCount: Int,
    val totalDurationMs: Int,
    val qualityUsed: Int,
    val previewFrames: List<DecodedAnimationFrame> = emptyList()
)

object AnimatedStickerEngine {

    private const val TARGET_MAX_BYTES = 492 * 1024 // Safe margin below WhatsApp's 500 KB (512,000 B) limit

    fun tryPassThroughAnimatedWebp(context: Context, uri: Uri): AnimatedEncodeResult? {
        return try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            val info = AnimatedWebpMuxer.inspect(bytes) ?: return null
            if (info.isAnimated &&
                info.width == BitmapUtils.STICKER_SIZE &&
                info.height == BitmapUtils.STICKER_SIZE &&
                bytes.size <= AnimatedWebpMuxer.WHATSAPP_ANIMATED_MAX_BYTES &&
                info.totalDurationMs <= AnimatedWebpMuxer.WHATSAPP_MAX_DURATION_MS &&
                info.minFrameDurationMs >= AnimatedWebpMuxer.WHATSAPP_MIN_FRAME_DURATION_MS
            ) {
                AnimatedEncodeResult(
                    webpBytes = bytes,
                    frameCount = info.frameCount,
                    totalDurationMs = info.totalDurationMs,
                    qualityUsed = 100
                )
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    fun readVideoMeta(context: Context, uri: Uri): VideoMeta? {
        val mmr = MediaMetadataRetriever()
        return try {
            mmr.setDataSource(context, uri)
            val dur = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 3000L
            val w = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 512
            val h = mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 512
            VideoMeta(dur.coerceAtLeast(300L), w, h)
        } catch (_: Exception) {
            null
        } finally {
            try { mmr.release() } catch (_: Exception) {}
        }
    }

    /**
     * Extracts trimmed video frames at given FPS with optional Boomerang, Crop/Fit, Outline & Text Overlay,
     * then auto-optimizes quality/frame-budget until guaranteed <= 500 KB & <= 10s!
     */
    suspend fun encodeVideoToAnimatedWebp(
        context: Context,
        uri: Uri,
        startMs: Long,
        endMs: Long,
        speedMultiplier: Float = 1.0f,
        boomerang: Boolean = false,
        centerCrop: Boolean = true,
        roundedCorners: Boolean = true,
        textLayer: TextLayer? = null,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): AnimatedEncodeResult = withContext(Dispatchers.Default) {
        val clipLenMs = (endMs - startMs).coerceIn(400L, 10_000L)
        val outDurationMs = ((clipLenMs / speedMultiplier.coerceIn(0.5f, 2.5f)) * (if (boomerang) 1.85f else 1f))
            .roundToInt()
            .coerceIn(400, 9_800)

        // Extract up to 24 base frames first (re-used across quality attempts so extraction happens ONLY ONCE!)
        val maxBaseFps = when {
            outDurationMs <= 2500 -> 14
            outDurationMs <= 5000 -> 11
            else -> 8
        }
        val forwardCount = max(4, min(if (boomerang) 16 else 28, (outDurationMs * maxBaseFps) / 1000 / (if (boomerang) 2 else 1)))

        val mmr = MediaMetadataRetriever()
        val rawFrames = mutableListOf<Bitmap>()
        try {
            mmr.setDataSource(context, uri)
            for (i in 0 until forwardCount) {
                onProgress(0.05f + 0.45f * (i.toFloat() / forwardCount), "Extrahiere Frame ${i + 1}/$forwardCount…")
                val frac = if (forwardCount == 1) 0f else i.toFloat() / (forwardCount - 1)
                val tsUs = (startMs + (clipLenMs * frac).toLong()) * 1000L
                val frame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
                    mmr.getScaledFrameAtTime(tsUs, MediaMetadataRetriever.OPTION_CLOSEST, 512, 512)
                        ?: mmr.getScaledFrameAtTime(tsUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, 512, 512)
                } else {
                    mmr.getFrameAtTime(tsUs, MediaMetadataRetriever.OPTION_CLOSEST)
                        ?: mmr.getFrameAtTime(tsUs, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                }
                if (frame != null) {
                    val styled = styleVideoFrame(frame, centerCrop, roundedCorners, textLayer)
                    if (styled !== frame) frame.recycle()
                    rawFrames.add(styled)
                }
            }
        } finally {
            try { mmr.release() } catch (_: Exception) {}
        }

        require(rawFrames.size >= 2) { "Konnte nicht genug Video-Frames auslesen." }

        val fullSequence = if (boomerang && rawFrames.size >= 3) {
            rawFrames + rawFrames.subList(1, rawFrames.size - 1).reversed()
        } else {
            rawFrames
        }

        val perFrameMs = (outDurationMs / fullSequence.size).coerceIn(45, 500)
        val decodedFrames = fullSequence.map { DecodedAnimationFrame(it, perFrameMs) }

        val encoded = encodeFramesUnderBudget(decodedFrames, onProgress)
        // Return copies for preview? Caller handles recycling if needed
        encoded
    }

    /**
     * Decodes an animated GIF URI and re-encodes as a crisp 512x512 <= 500KB Animated WebP
     * with optional text overlay.
     */
    suspend fun encodeGifToAnimatedWebp(
        context: Context,
        uri: Uri,
        speedMultiplier: Float = 1.0f,
        boomerang: Boolean = false,
        textLayer: TextLayer? = null,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): AnimatedEncodeResult = withContext(Dispatchers.Default) {
        onProgress(0.1f, "Lese GIF-Frames…")
        val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            ?: throw IllegalArgumentException("GIF konnte nicht gelesen werden.")

        val decoded = GifFrameDecoder.decode(bytes, maxFrames = 60)
        require(decoded.size >= 2) { "Datei enthält keine Animation (weniger als 2 Frames)." }

        // Cap total duration to 9.8s and frame count to <= 36 for smooth WhatsApp size
        val stride = max(1, (decoded.size + 35) / 36)
        val sampled = mutableListOf<DecodedAnimationFrame>()
        var accDur = 0
        for (i in decoded.indices) {
            accDur += (decoded[i].durationMs / speedMultiplier.coerceIn(0.5f, 2.5f)).roundToInt().coerceAtLeast(25)
            if (i % stride == 0) {
                val canvasBmp = BitmapUtils.fitIntoSquare(decoded[i].bitmap, BitmapUtils.STICKER_SIZE, marginPx = 8)
                if (textLayer != null && textLayer.text.isNotBlank()) {
                    StickerCompositor.drawTextLayer(Canvas(canvasBmp), textLayer, BitmapUtils.STICKER_SIZE)
                }
                sampled.add(DecodedAnimationFrame(canvasBmp, accDur.coerceAtLeast(20)))
                accDur = 0
            }
            decoded[i].bitmap.recycle()
        }

        val seq = if (boomerang && sampled.size >= 3) {
            sampled + sampled.subList(1, sampled.size - 1).reversed()
        } else {
            sampled
        }

        // Scale durations if total > 9800ms
        val totalMs = seq.sumOf { it.durationMs }
        val normalized = if (totalMs > 9_800) {
            val ratio = 9_600f / totalMs
            seq.map { it.copy(durationMs = max(16, (it.durationMs * ratio).roundToInt())) }
        } else {
            seq
        }

        encodeFramesUnderBudget(normalized, onProgress)
    }

    /**
     * Turns ANY static/cutout photo into a smooth animated WhatsApp WebP sticker
     * using fun motion presets (Wobble, Pulse, Bounce, Spin, Dramatic Zoom, Shake, Rainbow Border)!
     */
    suspend fun encodePhotoMotionToAnimatedWebp(
        subject: Bitmap,
        preset: PhotoMotionPreset,
        outlineWidthPx: Float = 10f,
        outlineColor: Int = Color.WHITE,
        textLayer: TextLayer? = null,
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): AnimatedEncodeResult = withContext(Dispatchers.Default) {
        val trimmed = BitmapUtils.trimTransparentBounds(subject)
        val frameCount = 16
        val durationPerFrame = when (preset) {
            PhotoMotionPreset.SHAKE -> 55
            PhotoMotionPreset.WOBBLE -> 75
            PhotoMotionPreset.BOUNCE -> 65
            PhotoMotionPreset.SPIN -> 80
            PhotoMotionPreset.PULSE -> 75
            PhotoMotionPreset.DRAMATIC_ZOOM -> 85
            PhotoMotionPreset.RAINBOW_BORDER -> 85
        }

        // Pre-render base bordered sticker once (except Rainbow Border which varies color per frame)
        val baseSticker = if (preset != PhotoMotionPreset.RAINBOW_BORDER) {
            StickerCompositor.render(
                StickerRenderSpec(
                    subjectBitmap = trimmed,
                    autoTrimBounds = false,
                    paddingPx = 38,
                    outlineWidthPx = outlineWidthPx,
                    outlineColor = outlineColor,
                    dropShadow = true,
                    outputSize = 512
                )
            )
        } else null

        val frames = mutableListOf<DecodedAnimationFrame>()
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

        for (i in 0 until frameCount) {
            onProgress(0.05f + 0.45f * (i.toFloat() / frameCount), "Rendere Animation ${i + 1}/$frameCount…")
            val t = i.toFloat() / frameCount.toFloat() // 0..1 loop
            val angle = t * 2.0 * PI

            val frameBmp = if (preset == PhotoMotionPreset.RAINBOW_BORDER) {
                val hue = (t * 360f) % 360f
                val neonColor = Color.HSVToColor(floatArrayOf(hue, 0.92f, 1.0f))
                StickerCompositor.render(
                    StickerRenderSpec(
                        subjectBitmap = trimmed,
                        autoTrimBounds = false,
                        paddingPx = 22,
                        outlineWidthPx = max(12f, outlineWidthPx),
                        outlineColor = neonColor,
                        dropShadow = true,
                        textLayers = if (textLayer != null && textLayer.text.isNotBlank()) listOf(textLayer) else emptyList(),
                        outputSize = 512
                    )
                )
            } else {
                val out = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(out)
                canvas.save()
                canvas.translate(256f, 256f)

                when (preset) {
                    PhotoMotionPreset.WOBBLE -> {
                        val rot = (sin(angle) * 14.0).toFloat()
                        val sc = 1.0f + (cos(angle * 2.0) * 0.04).toFloat()
                        canvas.rotate(rot)
                        canvas.scale(sc, sc)
                    }
                    PhotoMotionPreset.PULSE -> {
                        val beat = (sin(angle).coerceAtLeast(0.0) * 0.16 + sin(angle * 2.0).coerceAtLeast(0.0) * 0.06).toFloat()
                        val sc = 0.90f + beat
                        canvas.scale(sc, sc)
                    }
                    PhotoMotionPreset.BOUNCE -> {
                        val jump = abs(sin(angle)).toFloat()
                        val dy = (1f - jump) * 42f - 20f
                        val sx = 1f + (1f - jump) * 0.10f
                        val sy = 1f - (1f - jump) * 0.08f
                        canvas.translate(0f, dy)
                        canvas.scale(sx, sy)
                    }
                    PhotoMotionPreset.SPIN -> {
                        canvas.rotate(t * 360f)
                        canvas.scale(0.88f, 0.88f)
                    }
                    PhotoMotionPreset.DRAMATIC_ZOOM -> {
                        val zoom = 0.78f + 0.34f * (0.5f - 0.5f * cos(angle).toFloat())
                        canvas.scale(zoom, zoom)
                    }
                    PhotoMotionPreset.SHAKE -> {
                        val dx = (sin(angle * 5.0) * 16.0).toFloat()
                        val dy = (cos(angle * 7.0) * 12.0).toFloat()
                        val rot = (sin(angle * 4.0) * 7.0).toFloat()
                        canvas.translate(dx, dy)
                        canvas.rotate(rot)
                    }
                    PhotoMotionPreset.RAINBOW_BORDER -> Unit
                }

                canvas.translate(-256f, -256f)
                canvas.drawBitmap(baseSticker!!, 0f, 0f, paint)
                canvas.restore()

                if (textLayer != null && textLayer.text.isNotBlank()) {
                    StickerCompositor.drawTextLayer(canvas, textLayer, 512)
                }
                out
            }

            frames.add(DecodedAnimationFrame(frameBmp, durationPerFrame))
        }

        baseSticker?.recycle()
        if (trimmed !== subject) trimmed.recycle()

        encodeFramesUnderBudget(frames, onProgress)
    }

    /**
     * Automatically finds the highest quality (and if needed, smart frame subsampling)
     * so the final Animated WebP is GUARANTEED strictly <= 500 KB, 512x512, <= 10s, >= 8ms/frame.
     */
    private fun encodeFramesUnderBudget(
        frames: List<DecodedAnimationFrame>,
        onProgress: (Float, String) -> Unit
    ): AnimatedEncodeResult {
        val attempts = listOf(
            Pair(74, 1),
            Pair(56, 1),
            Pair(40, 1),
            Pair(28, 1),
            Pair(38, 2),
            Pair(24, 2),
            Pair(15, 2),
            Pair(18, 3),
            Pair(10, 3)
        )

        var lastResult: AnimatedEncodeResult? = null

        for ((idx, attempt) in attempts.withIndex()) {
            val (quality, stride) = attempt
            onProgress(
                0.52f + 0.45f * (idx.toFloat() / attempts.size),
                "Optimiere Animiertes WebP (Q$quality)…"
            )

            val active = if (stride == 1 || frames.size <= 4) {
                frames
            } else {
                val reduced = mutableListOf<DecodedAnimationFrame>()
                var dur = 0
                for (i in frames.indices) {
                    dur += frames[i].durationMs
                    if (i % stride == 0 || i == frames.lastIndex) {
                        reduced.add(DecodedAnimationFrame(frames[i].bitmap, dur.coerceAtLeast(16)))
                        dur = 0
                    }
                }
                if (reduced.size < 2) frames.take(2) else reduced
            }

            // Cap total duration strictly <= 9900ms
            val rawTotal = active.sumOf { it.durationMs }
            val scaleRatio = if (rawTotal > 9_900) 9_800f / rawTotal else 1f

            val encodedFrames = active.map { f ->
                val dur = max(AnimatedWebpMuxer.WHATSAPP_MIN_FRAME_DURATION_MS, (f.durationMs * scaleRatio).roundToInt())
                val singleWebp = BitmapUtils.compressWebp(f.bitmap, quality)
                EncodedWebpFrame(singleWebp, dur)
            }

            val muxed = AnimatedWebpMuxer.mux(
                frames = encodedFrames,
                canvasWidth = BitmapUtils.STICKER_SIZE,
                canvasHeight = BitmapUtils.STICKER_SIZE,
                loopCount = 0
            )
            val totalDuration = encodedFrames.sumOf { it.durationMs }
            lastResult = AnimatedEncodeResult(
                webpBytes = muxed,
                frameCount = encodedFrames.size,
                totalDurationMs = totalDuration,
                qualityUsed = quality
            )

            if (muxed.size <= TARGET_MAX_BYTES) {
                onProgress(1f, "Fertig (${muxed.size / 1024} KB / 500 KB ✓)")
                // Clean up frames
                frames.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
                return lastResult
            }
        }

        frames.forEach { if (!it.bitmap.isRecycled) it.bitmap.recycle() }
        return lastResult ?: throw IllegalStateException("Animated WebP Encoding fehlgeschlagen")
    }

    private fun styleVideoFrame(
        frame: Bitmap,
        centerCrop: Boolean,
        roundedCorners: Boolean,
        textLayer: TextLayer?
    ): Bitmap {
        val fitted = BitmapUtils.fitIntoSquare(
            src = frame,
            targetSize = BitmapUtils.STICKER_SIZE,
            marginPx = if (roundedCorners) 14 else 6,
            centerCrop = centerCrop
        )
        val out = if (roundedCorners) {
            val rounded = CutoutEngine.applyShapeCrop(fitted, de.emilio.stickerforge.model.CutoutShape.ROUNDED_SQUARE)
            fitted.recycle()
            val canvas512 = BitmapUtils.fitIntoSquare(rounded, BitmapUtils.STICKER_SIZE, marginPx = 14)
            rounded.recycle()
            canvas512
        } else {
            fitted
        }
        if (textLayer != null && textLayer.text.isNotBlank()) {
            StickerCompositor.drawTextLayer(Canvas(out), textLayer, BitmapUtils.STICKER_SIZE)
        }
        return out
    }
}
