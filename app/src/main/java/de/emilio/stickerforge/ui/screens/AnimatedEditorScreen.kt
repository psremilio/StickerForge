package de.emilio.stickerforge.ui.screens

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Photo
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.emilio.stickerforge.engine.AnimatedEncodeResult
import de.emilio.stickerforge.engine.AnimatedStickerEngine
import de.emilio.stickerforge.engine.BitmapUtils
import de.emilio.stickerforge.engine.CutoutEngine
import de.emilio.stickerforge.engine.GifFrameDecoder
import de.emilio.stickerforge.engine.VideoMeta
import de.emilio.stickerforge.model.CanvasPreviewBackdrop
import de.emilio.stickerforge.model.PhotoMotionPreset
import de.emilio.stickerforge.model.StickerPack
import de.emilio.stickerforge.model.TextFontStyle
import de.emilio.stickerforge.model.TextLayer
import de.emilio.stickerforge.ui.components.ColorSwatchRow
import de.emilio.stickerforge.ui.components.CreateOrEditPackDialog
import de.emilio.stickerforge.ui.components.EmojiPickerDialog
import de.emilio.stickerforge.ui.components.StickerFileImage
import de.emilio.stickerforge.ui.components.StickerPreviewBackdrop
import de.emilio.stickerforge.ui.theme.StudioBg
import de.emilio.stickerforge.ui.theme.StudioBorder
import de.emilio.stickerforge.ui.theme.StudioPurple
import de.emilio.stickerforge.ui.theme.StudioSurface
import de.emilio.stickerforge.ui.theme.StudioSurfaceElevated
import de.emilio.stickerforge.ui.theme.TextSecondary
import de.emilio.stickerforge.ui.theme.WhatsAppGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.min
import kotlin.math.roundToLong

private enum class AnimatedSourceKind {
    VIDEO,
    GIF_OR_WEBP,
    STATIC_PHOTO
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnimatedEditorScreen(
    sourceUri: Uri?,
    isVideoHint: Boolean,
    initialTargetPackId: String?,
    animatedPacks: List<StickerPack>,
    onBack: () -> Unit,
    onPickVideoOrGif: () -> Unit,
    onPickPhotoForMotion: () -> Unit,
    onCreatePack: (String, String, Boolean) -> StickerPack,
    onSave: (packId: String, webpBytes: ByteArray, emojis: List<String>) -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var sourceKind by remember { mutableStateOf<AnimatedSourceKind?>(null) }
    var videoMeta by remember { mutableStateOf<VideoMeta?>(null) }
    var photoBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var photoOrigBitmap by remember { mutableStateOf<Bitmap?>(null) }

    // Video / GIF parameters
    var trimRangeSec by remember { mutableStateOf(0f..4f) }
    var speedMultiplier by remember { mutableFloatStateOf(1.0f) }
    var boomerang by remember { mutableStateOf(false) }
    var centerCrop by remember { mutableStateOf(true) }
    var roundedCorners by remember { mutableStateOf(true) }

    // Photo motion parameters
    var motionPreset by remember { mutableStateOf(PhotoMotionPreset.WOBBLE) }
    var outlineWidthPx by remember { mutableFloatStateOf(10f) }
    var outlineColor by remember { mutableIntStateOf(AndroidColor.WHITE) }

    // Shared overlay + preview
    var overlayText by remember { mutableStateOf("") }
    var backdrop by remember { mutableStateOf(CanvasPreviewBackdrop.CHECKERBOARD) }
    var encodedResult by remember { mutableStateOf<AnimatedEncodeResult?>(null) }
    var previewFile by remember { mutableStateOf<File?>(null) }
    var previewVersion by remember { mutableIntStateOf(0) }
    var needsRerender by remember { mutableStateOf(false) }

    LaunchedEffect(trimRangeSec, speedMultiplier, boomerang, centerCrop, roundedCorners, outlineWidthPx, outlineColor, overlayText) {
        if (encodedResult != null) needsRerender = true
    }

    var isBusy by remember { mutableStateOf(false) }
    var progress by remember { mutableFloatStateOf(0f) }
    var statusText by remember { mutableStateOf("") }

    var selectedPackId by remember {
        mutableStateOf(
            initialTargetPackId
                ?: animatedPacks.firstOrNull { it.stickers.size < 30 }?.identifier
        )
    }
    var searchEmojis by remember { mutableStateOf(listOf("🔥")) }
    var showEmojiDialog by remember { mutableStateOf(false) }
    var showCreatePack by remember { mutableStateOf(false) }

    fun buildOverlayLayer(): TextLayer? {
        val t = overlayText.trim()
        if (t.isEmpty()) return null
        return TextLayer(
            text = t,
            fontStyle = TextFontStyle.MEME_IMPACT,
            textColor = AndroidColor.WHITE,
            strokeColor = AndroidColor.BLACK,
            strokeWidth = 9f,
            y = 0.84f
        )
    }

    suspend fun renderAnimatedPreview() {
        val uri = sourceUri
        val kind = sourceKind ?: return
        isBusy = true
        progress = 0.05f
        statusText = "Rendere Animiertes WebP…"
        try {
            val result = when (kind) {
                AnimatedSourceKind.VIDEO -> {
                    requireNotNull(uri)
                    AnimatedStickerEngine.encodeVideoToAnimatedWebp(
                        context = context,
                        uri = uri,
                        startMs = (trimRangeSec.start * 1000f).roundToLong(),
                        endMs = (trimRangeSec.endInclusive * 1000f).roundToLong(),
                        speedMultiplier = speedMultiplier,
                        boomerang = boomerang,
                        centerCrop = centerCrop,
                        roundedCorners = roundedCorners,
                        textLayer = buildOverlayLayer(),
                        onProgress = { p, msg ->
                            progress = p
                            statusText = msg
                        }
                    )
                }

                AnimatedSourceKind.GIF_OR_WEBP -> {
                    requireNotNull(uri)
                    val pass = if (overlayText.isBlank() && !boomerang && speedMultiplier in 0.95f..1.05f) {
                        AnimatedStickerEngine.tryPassThroughAnimatedWebp(context, uri)
                    } else null
                    pass ?: AnimatedStickerEngine.encodeGifToAnimatedWebp(
                        context = context,
                        uri = uri,
                        speedMultiplier = speedMultiplier,
                        boomerang = boomerang,
                        textLayer = buildOverlayLayer(),
                        onProgress = { p, msg ->
                            progress = p
                            statusText = msg
                        }
                    )
                }

                AnimatedSourceKind.STATIC_PHOTO -> {
                    val bmp = requireNotNull(photoBitmap)
                    AnimatedStickerEngine.encodePhotoMotionToAnimatedWebp(
                        subject = bmp,
                        preset = motionPreset,
                        outlineWidthPx = outlineWidthPx,
                        outlineColor = outlineColor,
                        textLayer = buildOverlayLayer(),
                        onProgress = { p, msg ->
                            progress = p
                            statusText = msg
                        }
                    )
                }
            }

            // Write temp preview .webp so Coil ImageDecoder plays it LIVE!
            val tmpFile = withContext(Dispatchers.IO) {
                val dir = File(context.cacheDir, "anim_preview").apply { mkdirs() }
                val f = File(dir, "preview_${System.currentTimeMillis()}.webp")
                dir.listFiles()?.forEach { old -> if (old != f) old.delete() }
                f.writeBytes(result.webpBytes)
                f
            }
            encodedResult = result
            previewFile = tmpFile
            previewVersion++
            needsRerender = false
        } catch (e: Exception) {
            onToast("Animation fehlgeschlagen: ${e.message}")
        } finally {
            isBusy = false
        }
    }

    // Detect source kind on URI change
    LaunchedEffect(sourceUri) {
        if (sourceUri == null) {
            sourceKind = null
            return@LaunchedEffect
        }
        isBusy = true
        statusText = "Analysiere Medium…"
        val mime = context.contentResolver.getType(sourceUri).orEmpty().lowercase()
        val header = withContext(Dispatchers.IO) {
            try {
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    ByteArray(16).also { input.read(it) }
                } ?: ByteArray(0)
            } catch (_: Exception) {
                ByteArray(0)
            }
        }
        val isGif = mime.contains("gif") || GifFrameDecoder.isGif(header)
        val isAnimWebp = withContext(Dispatchers.IO) {
            AnimatedStickerEngine.tryPassThroughAnimatedWebp(context, sourceUri) != null
        }
        val isVid = !isGif && !isAnimWebp && (mime.startsWith("video/") || isVideoHint)

        when {
            isGif || isAnimWebp -> {
                sourceKind = AnimatedSourceKind.GIF_OR_WEBP
                renderAnimatedPreview()
            }
            isVid -> {
                val meta = withContext(Dispatchers.IO) { AnimatedStickerEngine.readVideoMeta(context, sourceUri) }
                if (meta != null) {
                    videoMeta = meta
                    val maxSec = (meta.durationMs / 1000f).coerceAtLeast(1f)
                    trimRangeSec = 0f..min(4.0f, min(maxSec, 9.5f))
                    sourceKind = AnimatedSourceKind.VIDEO
                    renderAnimatedPreview()
                } else {
                    // Maybe it was actually an image!
                    val bmp = withContext(Dispatchers.IO) { BitmapUtils.decodeUriSafely(context, sourceUri, 640) }
                    if (bmp != null) {
                        photoOrigBitmap = bmp.copy(Bitmap.Config.ARGB_8888, true)
                        photoBitmap = bmp
                        sourceKind = AnimatedSourceKind.STATIC_PHOTO
                        renderAnimatedPreview()
                    } else {
                        isBusy = false
                        onToast("Medium konnte nicht geladen werden.")
                    }
                }
            }
            else -> {
                val bmp = withContext(Dispatchers.IO) { BitmapUtils.decodeUriSafely(context, sourceUri, 640) }
                if (bmp != null) {
                    photoOrigBitmap = bmp.copy(Bitmap.Config.ARGB_8888, true)
                    photoBitmap = bmp
                    sourceKind = AnimatedSourceKind.STATIC_PHOTO
                    renderAnimatedPreview()
                } else {
                    isBusy = false
                    onToast("Bild konnte nicht geladen werden.")
                }
            }
        }
    }

    Scaffold(
        containerColor = StudioBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = StudioBg),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück")
                    }
                },
                title = {
                    Column {
                        Text("Animierter Sticker", fontWeight = FontWeight.Bold)
                        Text("512×512 Animiertes WebP · max. 500 KB", fontSize = 11.sp, color = TextSecondary)
                    }
                },
                actions = {
                    if (sourceKind != null) {
                        Surface(
                            color = StudioSurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    val next = (backdrop.ordinal + 1) % CanvasPreviewBackdrop.entries.size
                                    backdrop = CanvasPreviewBackdrop.entries[next]
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(Icons.Rounded.Visibility, null, tint = StudioPurple, modifier = Modifier.size(15.dp))
                                Text(backdrop.label, fontSize = 11.sp)
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        if (sourceUri == null || sourceKind == null) {
            // Source selector landing screen
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Rounded.Animation, null, tint = StudioPurple, modifier = Modifier.size(56.dp))
                Text("Animierten Sticker erstellen", style = MaterialTheme.typography.headlineSmall)
                Text(
                    "Wähle ein Video (MP4/MOV), ein GIF oder animiere ein normales Foto mit Effekten (Wackeln, Puls, Hüpfen, Neon-Rand).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
                Spacer(Modifier.height(6.dp))
                Button(
                    onClick = onPickVideoOrGif,
                    colors = ButtonDefaults.buttonColors(containerColor = StudioPurple, contentColor = Color.White),
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) {
                    Icon(Icons.Rounded.Movie, null)
                    Spacer(Modifier.width(8.dp))
                    Text("Video oder GIF wählen", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onPickPhotoForMotion,
                    modifier = Modifier.fillMaxWidth().height(52.dp)
                ) {
                    Icon(Icons.Rounded.Photo, null, tint = WhatsAppGreen)
                    Spacer(Modifier.width(8.dp))
                    Text("Foto animieren (KI-Freistellen + Effekte)", fontWeight = FontWeight.SemiBold)
                }
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Live Animated WebP Preview Box
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxWidth()
            ) {
                StickerPreviewBackdrop(
                    backdrop = backdrop,
                    modifier = Modifier
                        .size(230.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .border(1.5.dp, StudioBorder, RoundedCornerShape(20.dp))
                ) {
                    if (previewFile != null) {
                        StickerFileImage(
                            file = previewFile,
                            cacheKey = "anim_prev_$previewVersion",
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(10.dp)
                        )
                    }
                    if (isBusy) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xBB0C0F14))
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.padding(16.dp)
                            ) {
                                CircularProgressIndicator(color = StudioPurple)
                                LinearProgressIndicator(
                                    progress = { progress },
                                    color = StudioPurple,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text(statusText, fontSize = 11.sp)
                            }
                        }
                    }
                }
            }

            // Encoded Stats Chip
            encodedResult?.let { res ->
                val kb = res.webpBytes.size / 1024
                val ok = res.webpBytes.size <= 500 * 1024
                Surface(
                    color = (if (ok) WhatsAppGreen else Color(0xFFFF5E6C)).copy(alpha = 0.14f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "$kb KB / 500 KB ${if (ok) "✓" else "!"} · ${res.frameCount} Frames · ${String.format("%.1f", res.totalDurationMs / 1000f)} s",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (ok) WhatsAppGreen else Color(0xFFFF5E6C)
                        )
                        OutlinedButton(
                            onClick = { scope.launch { renderAnimatedPreview() } },
                            enabled = !isBusy,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Icon(Icons.Rounded.Refresh, null, Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Vorschau", fontSize = 11.sp)
                        }
                    }
                }
            }

            // Source-Specific Controls
            Surface(
                color = StudioSurface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, StudioBorder, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (sourceKind) {
                        AnimatedSourceKind.VIDEO -> {
                            val totalSec = ((videoMeta?.durationMs ?: 5000L) / 1000f).coerceAtLeast(1f)
                            Text(
                                "Ausschnitt: ${String.format("%.1f", trimRangeSec.start)}s – ${String.format("%.1f", trimRangeSec.endInclusive)}s (max. 10s)",
                                style = MaterialTheme.typography.labelLarge
                            )
                            RangeSlider(
                                value = trimRangeSec,
                                onValueChange = { range ->
                                    val end = if (range.endInclusive - range.start > 9.8f) {
                                        range.start + 9.8f
                                    } else {
                                        maxOf(range.start + 0.5f, range.endInclusive)
                                    }
                                    trimRangeSec = range.start..end.coerceAtMost(totalSec)
                                },
                                valueRange = 0f..totalSec
                            )
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Tempo ${String.format("%.1f", speedMultiplier)}×", fontSize = 12.sp, color = TextSecondary)
                                Slider(
                                    value = speedMultiplier,
                                    onValueChange = { speedMultiplier = it },
                                    valueRange = 0.5f..2.0f,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Boomerang-Endlosloop", fontSize = 13.sp)
                                Switch(checked = boomerang, onCheckedChange = { boomerang = it })
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = centerCrop,
                                    onClick = { centerCrop = !centerCrop },
                                    label = { Text("Quadrat ausfüllen", fontSize = 11.sp) }
                                )
                                FilterChip(
                                    selected = roundedCorners,
                                    onClick = { roundedCorners = !roundedCorners },
                                    label = { Text("Abgerundete Ecken", fontSize = 11.sp) }
                                )
                            }
                        }

                        AnimatedSourceKind.GIF_OR_WEBP -> {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Tempo ${String.format("%.1f", speedMultiplier)}×", fontSize = 12.sp, color = TextSecondary)
                                Slider(
                                    value = speedMultiplier,
                                    onValueChange = { speedMultiplier = it },
                                    valueRange = 0.5f..2.0f,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Boomerang (vorwärts + rückwärts)", fontSize = 13.sp)
                                Switch(checked = boomerang, onCheckedChange = { boomerang = it })
                            }
                        }

                        AnimatedSourceKind.STATIC_PHOTO -> {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = {
                                        val orig = photoOrigBitmap ?: return@Button
                                        scope.launch {
                                            isBusy = true
                                            statusText = "KI stellt Foto frei…"
                                            val cut = CutoutEngine.autoCutoutSmart(context, orig)
                                            photoBitmap = cut.bitmap
                                            renderAnimatedPreview()
                                        }
                                    },
                                    enabled = !isBusy,
                                    colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color(0xFF061B0E))
                                ) {
                                    Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(16.dp))
                                    Spacer(Modifier.width(5.dp))
                                    Text("KI-Freistellen", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = {
                                        photoOrigBitmap?.let {
                                            photoBitmap = it.copy(Bitmap.Config.ARGB_8888, true)
                                            scope.launch { renderAnimatedPreview() }
                                        }
                                    }
                                ) {
                                    Text("Original", fontSize = 12.sp)
                                }
                            }

                            Text("Bewegungs-Effekt", style = MaterialTheme.typography.labelLarge)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                PhotoMotionPreset.entries.forEach { preset ->
                                    FilterChip(
                                        selected = motionPreset == preset,
                                        onClick = {
                                            motionPreset = preset
                                            scope.launch { renderAnimatedPreview() }
                                        },
                                        label = { Text(preset.label, fontSize = 11.sp) }
                                    )
                                }
                            }

                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Rand ${outlineWidthPx.toInt()}px", fontSize = 11.sp, color = TextSecondary)
                                Slider(
                                    value = outlineWidthPx,
                                    onValueChange = { outlineWidthPx = it },
                                    valueRange = 0f..22f,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            ColorSwatchRow(
                                selectedColor = outlineColor,
                                onSelect = { outlineColor = it },
                                modifier = Modifier.horizontalScroll(rememberScrollState())
                            )
                        }

                        null -> Unit
                    }

                    // Shared Meme Text Overlay
                    OutlinedTextField(
                        value = overlayText,
                        onValueChange = {
                            overlayText = it
                            needsRerender = true
                        },
                        label = { Text("Optionaler Meme-Text auf allen Frames") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = { scope.launch { renderAnimatedPreview() } },
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = StudioSurfaceElevated, contentColor = Color.White),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Änderungen anwenden & neu rendern")
                    }
                }
            }

            // Target Animated Pack & Save
            Surface(
                color = StudioSurface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, StudioBorder, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Such-Emojis (WhatsApp):", fontSize = 12.sp, color = TextSecondary)
                        OutlinedButton(onClick = { showEmojiDialog = true }) {
                            Text(searchEmojis.joinToString(" "), fontSize = 16.sp)
                        }
                    }

                    Text("Ziel-Pack (Animiert):", fontSize = 12.sp, color = TextSecondary)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        animatedPacks.filter { it.stickers.size < 30 }.forEach { p ->
                            FilterChip(
                                selected = p.identifier == selectedPackId,
                                onClick = { selectedPackId = p.identifier },
                                label = { Text("${p.name} (${p.stickers.size})", fontSize = 11.sp) }
                            )
                        }
                        OutlinedButton(onClick = { showCreatePack = true }) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(15.dp))
                            Text("Neues Pack", fontSize = 11.sp)
                        }
                    }

                    Button(
                        onClick = {
                            scope.launch {
                                if (needsRerender || encodedResult == null) {
                                    renderAnimatedPreview()
                                }
                                val res = encodedResult ?: return@launch
                                val packId = selectedPackId ?: onCreatePack("Animierte Sticker", "StickerForge", true).identifier
                                selectedPackId = packId
                                onSave(packId, res.webpBytes, searchEmojis)
                            }
                        },
                        enabled = !isBusy && (encodedResult != null || sourceKind != null),
                        colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color(0xFF061B0E)),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Save, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Animierten Sticker speichern", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }

    if (showEmojiDialog) {
        EmojiPickerDialog(
            selectedEmojis = searchEmojis,
            onDismiss = { showEmojiDialog = false },
            onConfirm = {
                searchEmojis = it
                showEmojiDialog = false
            }
        )
    }

    if (showCreatePack) {
        CreateOrEditPackDialog(
            initialAnimated = true,
            allowTypeSwitch = false,
            title = "Neues Animiertes Pack",
            onDismiss = { showCreatePack = false },
            onConfirm = { name, pub, _ ->
                showCreatePack = false
                val created = onCreatePack(name, pub, true)
                selectedPackId = created.identifier
            }
        )
    }
}
