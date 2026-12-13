package de.emilio.stickerforge.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Healing
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.emilio.stickerforge.data.StickerRepository
import de.emilio.stickerforge.engine.BitmapUtils
import de.emilio.stickerforge.engine.CutoutEngine
import de.emilio.stickerforge.engine.StickerCompositor
import de.emilio.stickerforge.engine.StickerRenderSpec
import de.emilio.stickerforge.model.CanvasPreviewBackdrop
import de.emilio.stickerforge.model.CutoutShape
import de.emilio.stickerforge.model.DoodleStroke
import de.emilio.stickerforge.model.EditorToolMode
import de.emilio.stickerforge.model.EmojiLayer
import de.emilio.stickerforge.model.StickerPack
import de.emilio.stickerforge.model.TextFontStyle
import de.emilio.stickerforge.model.TextLayer
import de.emilio.stickerforge.ui.components.ColorSwatchRow
import de.emilio.stickerforge.ui.components.CreateOrEditPackDialog
import de.emilio.stickerforge.ui.components.EmojiPickerDialog
import de.emilio.stickerforge.ui.components.QUICK_EMOJIS
import de.emilio.stickerforge.ui.components.StickerPreviewBackdrop
import de.emilio.stickerforge.ui.theme.StudioAmber
import de.emilio.stickerforge.ui.theme.StudioBg
import de.emilio.stickerforge.ui.theme.StudioBorder
import de.emilio.stickerforge.ui.theme.StudioCoral
import de.emilio.stickerforge.ui.theme.StudioPurple
import de.emilio.stickerforge.ui.theme.StudioSurface
import de.emilio.stickerforge.ui.theme.StudioSurfaceElevated
import de.emilio.stickerforge.ui.theme.TextPrimary
import de.emilio.stickerforge.ui.theme.TextSecondary
import de.emilio.stickerforge.ui.theme.WhatsAppGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

private enum class EditorTab(val label: String, val icon: ImageVector) {
    CUTOUT("Freistellen", Icons.Rounded.ContentCut),
    OUTLINE("Rand & Look", Icons.Rounded.Tune),
    TEXT("Text", Icons.Rounded.TextFields),
    DECOR("Malen & Deko", Icons.Rounded.Brush),
    SAVE("Speichern", Icons.Rounded.Save)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StaticEditorScreen(
    sourceUri: Uri?,
    editPackId: String?,
    editStickerId: String?,
    initialTargetPackId: String?,
    staticPacks: List<StickerPack>,
    repository: StickerRepository,
    onBack: () -> Unit,
    onCreatePack: (String, String, Boolean) -> StickerPack,
    onSave: (packId: String, webpBytes: ByteArray, emojis: List<String>, replaceStickerId: String?) -> Unit,
    onToast: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Core image bitmaps (kept at crisp 768px working size -> final export at exact 512x512)
    var originalBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var workingBitmap by remember { mutableStateOf<Bitmap?>(null) }
    val undoStack = remember { mutableStateListOf<Bitmap>() }
    val redoStack = remember { mutableStateListOf<Bitmap>() }

    // Composite preview (512x512 exact preview!)
    var compositeBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var renderVersion by remember { mutableIntStateOf(0) }
    var isBusy by remember { mutableStateOf(true) }
    var busyMessage by remember { mutableStateOf("Lade Bild…") }

    // Styling state
    var autoTrim by remember { mutableStateOf(true) }
    var paddingPx by remember { mutableFloatStateOf(16f) }
    var outlineWidthPx by remember { mutableFloatStateOf(10f) }
    var outlineColor by remember { mutableIntStateOf(AndroidColor.WHITE) }
    var dropShadow by remember { mutableStateOf(true) }
    var brightness by remember { mutableFloatStateOf(0f) }
    var contrast by remember { mutableFloatStateOf(1f) }
    var saturation by remember { mutableFloatStateOf(1f) }

    // Layers
    var textLayers by remember { mutableStateOf<List<TextLayer>>(emptyList()) }
    var selectedTextId by remember { mutableStateOf<String?>(null) }
    var emojiLayers by remember { mutableStateOf<List<EmojiLayer>>(emptyList()) }
    var selectedEmojiId by remember { mutableStateOf<String?>(null) }
    var doodleStrokes by remember { mutableStateOf<List<DoodleStroke>>(emptyList()) }

    // Tool & Cutout parameters
    var activeTab by remember { mutableStateOf(EditorTab.CUTOUT) }
    var toolMode by remember { mutableStateOf(EditorToolMode.SELECT) }
    var backdrop by remember { mutableStateOf(CanvasPreviewBackdrop.CHECKERBOARD) }
    var brushRadiusNorm by remember { mutableFloatStateOf(0.055f) }
    var softBrush by remember { mutableStateOf(true) }
    var showGhostOriginal by remember { mutableStateOf(false) }
    var wandTolerance by remember { mutableFloatStateOf(30f) }
    var wandGlobal by remember { mutableStateOf(false) }
    var doodleColor by remember { mutableIntStateOf(0xFFFFE600.toInt()) }
    var doodleWidthNorm by remember { mutableFloatStateOf(0.022f) }

    // Live interactive gesture state
    var canvasScale by remember { mutableFloatStateOf(1f) }
    var canvasOffset by remember { mutableStateOf(Offset.Zero) }
    var canvasBoxSize by remember { mutableStateOf(IntSize(1, 1)) }
    val activePathPoints = remember { mutableStateListOf<Pair<Float, Float>>() }
    var activePointerNorm by remember { mutableStateOf<Pair<Float, Float>?>(null) }

    // Save options
    var selectedPackId by remember {
        mutableStateOf(
            editPackId
                ?: initialTargetPackId
                ?: staticPacks.firstOrNull { it.stickers.size < 30 }?.identifier
        )
    }
    var searchEmojis by remember { mutableStateOf(listOf("😀")) }
    var showEmojiDialog by remember { mutableStateOf(false) }
    var showCreatePackDialog by remember { mutableStateOf(false) }
    var estimatedKb by remember { mutableIntStateOf(0) }

    fun pushUndoSnapshot(nextBmp: Bitmap) {
        workingBitmap?.let { prev ->
            undoStack.add(prev.copy(Bitmap.Config.ARGB_8888, true))
            while (undoStack.size > 20) undoStack.removeAt(0)
        }
        redoStack.clear()
        workingBitmap = nextBmp
        renderVersion++
    }

    fun undo() {
        if (undoStack.isEmpty()) return
        workingBitmap?.let { redoStack.add(it) }
        workingBitmap = undoStack.removeAt(undoStack.lastIndex)
        renderVersion++
    }

    fun redo() {
        if (redoStack.isEmpty()) return
        workingBitmap?.let { undoStack.add(it) }
        workingBitmap = redoStack.removeAt(redoStack.lastIndex)
        renderVersion++
    }

    // Load source image on entry
    LaunchedEffect(sourceUri, editPackId, editStickerId) {
        isBusy = true
        busyMessage = "Lade Bild…"
        val loaded: Bitmap? = withContext(Dispatchers.IO) {
            when {
                sourceUri != null -> BitmapUtils.decodeUriSafely(context, sourceUri, maxSide = 768)
                editPackId != null && editStickerId != null -> {
                    val pack = repository.getPack(editPackId)
                    val item = pack?.stickers?.firstOrNull { it.id == editStickerId }
                    if (item != null) {
                        searchEmojis = item.emojis
                        val file = repository.getAssetFile(editPackId, item.imageFileName)
                        file?.let { BitmapFactory.decodeFile(it.absolutePath)?.let { b -> BitmapUtils.ensureMutableArgb(b) } }
                    } else null
                }
                else -> null
            }
        }
        if (loaded == null) {
            onToast("Bild konnte nicht geöffnet werden.")
            onBack()
            return@LaunchedEffect
        }
        // Normalize into square editing workspace so normalized coordinates match 1:1 with 512x512!
        val editSquare = BitmapUtils.fitIntoSquare(loaded, targetSize = 768, marginPx = 0)
        if (editSquare !== loaded) loaded.recycle()
        originalBitmap = editSquare.copy(Bitmap.Config.ARGB_8888, true)
        workingBitmap = editSquare
        // Editing an existing sticker already has border baked in
        if (editStickerId != null) {
            outlineWidthPx = 0f
            dropShadow = false
            paddingPx = 0f
            autoTrim = false
        }
        isBusy = false
        renderVersion++
    }

    // Re-render 512x512 composite whenever visual parameters change
    LaunchedEffect(
        renderVersion,
        toolMode,
        autoTrim,
        paddingPx,
        outlineWidthPx,
        outlineColor,
        dropShadow,
        brightness,
        contrast,
        saturation,
        doodleStrokes,
        textLayers,
        emojiLayers
    ) {
        val subj = workingBitmap ?: return@LaunchedEffect
        val rendered = withContext(Dispatchers.Default) {
            StickerCompositor.render(
                StickerRenderSpec(
                    subjectBitmap = subj,
                    autoTrimBounds = autoTrim && toolMode == EditorToolMode.SELECT,
                    paddingPx = paddingPx.roundToInt(),
                    outlineWidthPx = outlineWidthPx,
                    outlineColor = outlineColor,
                    dropShadow = dropShadow,
                    brightness = brightness,
                    contrast = contrast,
                    saturation = saturation,
                    doodleStrokes = doodleStrokes,
                    textLayers = textLayers,
                    emojiLayers = emojiLayers,
                    outputSize = 512
                )
            )
        }
        compositeBitmap = rendered
        // Estimate compressed WebP KB when on Save tab
        if (activeTab == EditorTab.SAVE) {
            estimatedKb = withContext(Dispatchers.Default) {
                BitmapUtils.encodeStaticStickerWebp(rendered).size / 1024
            }
        }
    }

    // Recalculate KB estimate when switching to Save tab
    LaunchedEffect(activeTab) {
        if (activeTab == EditorTab.SAVE) {
            toolMode = EditorToolMode.SELECT
            compositeBitmap?.let { bmp ->
                estimatedKb = withContext(Dispatchers.Default) {
                    BitmapUtils.encodeStaticStickerWebp(bmp).size / 1024
                }
            }
        } else if (activeTab == EditorTab.OUTLINE || activeTab == EditorTab.TEXT) {
            if (toolMode != EditorToolMode.SELECT) toolMode = EditorToolMode.SELECT
        }
    }

    // Determine what bitmap to display on canvas:
    // While actively cutting out with Brush/Wand/Lasso, display direct 1:1 workingBitmap so touch coords align 100% pixel-exact!
    val isCutoutDirectEdit = toolMode in setOf(
        EditorToolMode.MAGIC_WAND,
        EditorToolMode.LASSO_KEEP,
        EditorToolMode.LASSO_REMOVE,
        EditorToolMode.ERASER,
        EditorToolMode.RESTORE
    )
    val displayBitmap = if (isCutoutDirectEdit) workingBitmap else (compositeBitmap ?: workingBitmap)

    fun saveStickerNow() {
        val subj = workingBitmap ?: return
        scope.launch {
            isBusy = true
            busyMessage = "Optimiere 512×512 WebP (≤ 100 KB)…"
            val targetId = selectedPackId ?: onCreatePack("Meine Sticker", "StickerForge", false).identifier
            selectedPackId = targetId
            val webpBytes = withContext(Dispatchers.Default) {
                val finalBmp = StickerCompositor.render(
                    StickerRenderSpec(
                        subjectBitmap = subj,
                        autoTrimBounds = autoTrim,
                        paddingPx = paddingPx.roundToInt(),
                        outlineWidthPx = outlineWidthPx,
                        outlineColor = outlineColor,
                        dropShadow = dropShadow,
                        brightness = brightness,
                        contrast = contrast,
                        saturation = saturation,
                        doodleStrokes = doodleStrokes,
                        textLayers = textLayers,
                        emojiLayers = emojiLayers,
                        outputSize = 512
                    )
                )
                val bytes = BitmapUtils.encodeStaticStickerWebp(finalBmp)
                finalBmp.recycle()
                bytes
            }
            isBusy = false
            onSave(targetId, webpBytes, searchEmojis, editStickerId)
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
                    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { undo() }, enabled = undoStack.isNotEmpty()) {
                            Icon(
                                Icons.AutoMirrored.Rounded.Undo,
                                "Rückgängig",
                                tint = if (undoStack.isNotEmpty()) TextPrimary else TextSecondary.copy(alpha = 0.35f)
                            )
                        }
                        IconButton(onClick = { redo() }, enabled = redoStack.isNotEmpty()) {
                            Icon(
                                Icons.AutoMirrored.Rounded.Redo,
                                "Wiederholen",
                                tint = if (redoStack.isNotEmpty()) TextPrimary else TextSecondary.copy(alpha = 0.35f)
                            )
                        }
                    }
                },
                actions = {
                    // Quick cycle: Transparent -> WA Dark -> WA Light
                    Surface(
                        color = StudioSurfaceElevated,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .padding(end = 6.dp)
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
                            Icon(Icons.Rounded.Visibility, null, tint = WhatsAppGreen, modifier = Modifier.size(15.dp))
                            Text(backdrop.label, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                    Button(
                        onClick = { saveStickerNow() },
                        enabled = !isBusy && workingBitmap != null,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color(0xFF061B0E)),
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .height(34.dp)
                    ) {
                        Icon(Icons.Rounded.Check, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Fertig", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // ================= CENTER INTERACTIVE CANVAS =================
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 14.dp, vertical = 6.dp)
            ) {
                StickerPreviewBackdrop(
                    backdrop = backdrop,
                    modifier = Modifier
                        .aspectRatio(1f)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(20.dp))
                        .border(1.5.dp, StudioBorder, RoundedCornerShape(20.dp))
                        .clipToBounds()
                        .onSizeChanged { canvasBoxSize = it }
                        .pointerInput(toolMode, brushRadiusNorm, softBrush, wandTolerance, wandGlobal, doodleColor, doodleWidthNorm, selectedTextId, selectedEmojiId) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                val w = canvasBoxSize.width.coerceAtLeast(1).toFloat()
                                val h = canvasBoxSize.height.coerceAtLeast(1).toFloat()

                                fun toNorm(pos: Offset): Pair<Float, Float> {
                                    val cx = w / 2f
                                    val cy = h / 2f
                                    val ux = ((pos.x - cx - canvasOffset.x) / canvasScale + cx) / w
                                    val uy = ((pos.y - cy - canvasOffset.y) / canvasScale + cy) / h
                                    return Pair(ux.coerceIn(0f, 1f), uy.coerceIn(0f, 1f))
                                }

                                when (toolMode) {
                                    EditorToolMode.MAGIC_WAND -> {
                                        val norm = toNorm(down.position)
                                        // Wait for release without multi-touch
                                        var multi = false
                                        while (true) {
                                            val ev = awaitPointerEvent()
                                            if (ev.changes.size > 1) {
                                                multi = true
                                                val z = ev.calculateZoom()
                                                val p = ev.calculatePan()
                                                canvasScale = (canvasScale * z).coerceIn(1f, 5f)
                                                canvasOffset = if (canvasScale <= 1.01f) Offset.Zero else canvasOffset + p
                                            }
                                            if (ev.changes.none { it.pressed }) break
                                        }
                                        if (!multi) {
                                            workingBitmap?.let { cur ->
                                                scope.launch {
                                                    val next = withContext(Dispatchers.Default) {
                                                        CutoutEngine.applyMagicWand(cur, norm.first, norm.second, wandTolerance.roundToInt(), wandGlobal)
                                                    }
                                                    pushUndoSnapshot(next)
                                                }
                                            }
                                        }
                                    }

                                    EditorToolMode.ERASER, EditorToolMode.RESTORE,
                                    EditorToolMode.LASSO_KEEP, EditorToolMode.LASSO_REMOVE,
                                    EditorToolMode.DOODLE -> {
                                        activePathPoints.clear()
                                        val startNorm = toNorm(down.position)
                                        activePathPoints.add(startNorm)
                                        activePointerNorm = startNorm
                                        var wasMulti = false

                                        while (true) {
                                            val ev = awaitPointerEvent()
                                            if (ev.changes.size > 1) {
                                                wasMulti = true
                                                activePathPoints.clear()
                                                activePointerNorm = null
                                                val z = ev.calculateZoom()
                                                val p = ev.calculatePan()
                                                canvasScale = (canvasScale * z).coerceIn(1f, 5f)
                                                canvasOffset = if (canvasScale <= 1.01f) Offset.Zero else canvasOffset + p
                                            } else if (!wasMulti) {
                                                val pt = ev.changes.firstOrNull()
                                                if (pt != null && pt.pressed) {
                                                    val n = toNorm(pt.position)
                                                    activePathPoints.add(n)
                                                    activePointerNorm = n
                                                    pt.consume()
                                                }
                                            }
                                            if (ev.changes.none { it.pressed }) break
                                        }

                                        val pts = activePathPoints.toList()
                                        activePathPoints.clear()
                                        activePointerNorm = null

                                        if (!wasMulti && pts.isNotEmpty()) {
                                            when (toolMode) {
                                                EditorToolMode.ERASER, EditorToolMode.RESTORE -> {
                                                    val cur = workingBitmap
                                                    val orig = originalBitmap
                                                    if (cur != null && orig != null) {
                                                        val restore = toolMode == EditorToolMode.RESTORE
                                                        val next = CutoutEngine.applyBrushStroke(
                                                            current = cur,
                                                            original = orig,
                                                            normalizedPoints = pts,
                                                            radiusNorm = brushRadiusNorm / canvasScale,
                                                            restore = restore,
                                                            softEdge = softBrush
                                                        )
                                                        pushUndoSnapshot(next)
                                                    }
                                                }
                                                EditorToolMode.LASSO_KEEP, EditorToolMode.LASSO_REMOVE -> {
                                                    val cur = workingBitmap
                                                    if (cur != null && pts.size >= 5) {
                                                        val keep = toolMode == EditorToolMode.LASSO_KEEP
                                                        val next = CutoutEngine.applyLasso(cur, pts, keepInside = keep)
                                                        pushUndoSnapshot(next)
                                                    }
                                                }
                                                EditorToolMode.DOODLE -> {
                                                    doodleStrokes = doodleStrokes + DoodleStroke(
                                                        points = pts,
                                                        color = doodleColor,
                                                        widthNorm = doodleWidthNorm
                                                    )
                                                }
                                                else -> Unit
                                            }
                                        }
                                    }

                                    EditorToolMode.SELECT -> {
                                        // Hit-test text or emoji layers first!
                                        val norm = toNorm(down.position)
                                        val hitText = textLayers.lastOrNull { layer ->
                                            hypot(layer.x - norm.first, layer.y - norm.second) < 0.16f * layer.scale.coerceAtLeast(0.8f)
                                        }
                                        val hitEmoji = if (hitText == null) {
                                            emojiLayers.lastOrNull { layer ->
                                                hypot(layer.x - norm.first, layer.y - norm.second) < 0.14f * layer.scale.coerceAtLeast(0.8f)
                                            }
                                        } else null

                                        if (hitText != null) {
                                            selectedTextId = hitText.id
                                            selectedEmojiId = null
                                        } else if (hitEmoji != null) {
                                            selectedEmojiId = hitEmoji.id
                                            selectedTextId = null
                                        }

                                        while (true) {
                                            val ev = awaitPointerEvent()
                                            val pan = ev.calculatePan()
                                            val zoom = ev.calculateZoom()
                                            val rot = ev.calculateRotation()
                                            val activeTxt = selectedTextId
                                            val activeEmo = selectedEmojiId

                                            if (activeTxt != null && (hitText != null || ev.changes.size > 1)) {
                                                textLayers = textLayers.map { l ->
                                                    if (l.id == activeTxt) {
                                                        l.copy(
                                                            x = (l.x + pan.x / (w * canvasScale)).coerceIn(0.05f, 0.95f),
                                                            y = (l.y + pan.y / (h * canvasScale)).coerceIn(0.05f, 0.95f),
                                                            scale = (l.scale * zoom).coerceIn(0.4f, 3.2f),
                                                            rotationDeg = l.rotationDeg + rot
                                                        )
                                                    } else l
                                                }
                                            } else if (activeEmo != null && (hitEmoji != null || ev.changes.size > 1)) {
                                                emojiLayers = emojiLayers.map { l ->
                                                    if (l.id == activeEmo) {
                                                        l.copy(
                                                            x = (l.x + pan.x / (w * canvasScale)).coerceIn(0.05f, 0.95f),
                                                            y = (l.y + pan.y / (h * canvasScale)).coerceIn(0.05f, 0.95f),
                                                            scale = (l.scale * zoom).coerceIn(0.4f, 3.2f),
                                                            rotationDeg = l.rotationDeg + rot
                                                        )
                                                    } else l
                                                }
                                            } else if (ev.changes.size > 1 || canvasScale > 1.01f) {
                                                canvasScale = (canvasScale * zoom).coerceIn(1f, 5f)
                                                canvasOffset = if (canvasScale <= 1.01f) Offset.Zero else canvasOffset + pan
                                            }

                                            ev.changes.forEach { if (it.pressed) it.consume() }
                                            if (ev.changes.none { it.pressed }) break
                                        }
                                    }
                                }
                            }
                        }
                ) {
                    // Ghost original image underneath when Restore/Eraser ghost mode is active
                    if (isCutoutDirectEdit && showGhostOriginal && originalBitmap != null) {
                        Image(
                            bitmap = originalBitmap!!.asImageBitmap(),
                            contentDescription = null,
                            alpha = 0.28f,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = canvasScale
                                    scaleY = canvasScale
                                    translationX = canvasOffset.x
                                    translationY = canvasOffset.y
                                }
                        )
                    }

                    // Main Sticker Preview
                    displayBitmap?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Sticker Vorschau",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .fillMaxSize()
                                .graphicsLayer {
                                    scaleX = canvasScale
                                    scaleY = canvasScale
                                    translationX = canvasOffset.x
                                    translationY = canvasOffset.y
                                }
                        )
                    }

                    // Interactive Tool Overlay (Lasso line, Live Brush ring, Live Doodle preview, Selected layer indicator)
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                scaleX = canvasScale
                                scaleY = canvasScale
                                translationX = canvasOffset.x
                                translationY = canvasOffset.y
                            }
                    ) {
                        val cw = size.width
                        val ch = size.height

                        // Live active path (Lasso / Brush / Doodle)
                        if (activePathPoints.size >= 2) {
                            val path = Path().apply {
                                val p0 = activePathPoints.first()
                                moveTo(p0.first * cw, p0.second * ch)
                                for (i in 1 until activePathPoints.size) {
                                    lineTo(activePathPoints[i].first * cw, activePathPoints[i].second * ch)
                                }
                            }
                            when (toolMode) {
                                EditorToolMode.LASSO_KEEP, EditorToolMode.LASSO_REMOVE -> {
                                    drawPath(
                                        path = path,
                                        color = if (toolMode == EditorToolMode.LASSO_KEEP) WhatsAppGreen else StudioCoral,
                                        style = Stroke(
                                            width = 4f / canvasScale,
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                                        )
                                    )
                                }
                                EditorToolMode.ERASER, EditorToolMode.RESTORE -> {
                                    drawPath(
                                        path = path,
                                        color = if (toolMode == EditorToolMode.ERASER) StudioCoral.copy(alpha = 0.45f) else WhatsAppGreen.copy(alpha = 0.45f),
                                        style = Stroke(
                                            width = (brushRadiusNorm / canvasScale) * min(cw, ch) * 2f,
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round
                                        )
                                    )
                                }
                                EditorToolMode.DOODLE -> {
                                    drawPath(
                                        path = path,
                                        color = Color(doodleColor),
                                        style = Stroke(
                                            width = doodleWidthNorm * cw,
                                            cap = StrokeCap.Round,
                                            join = StrokeJoin.Round
                                        )
                                    )
                                }
                                else -> Unit
                            }
                        }

                        // Brush cursor circle
                        activePointerNorm?.let { (nx, ny) ->
                            if (toolMode == EditorToolMode.ERASER || toolMode == EditorToolMode.RESTORE) {
                                drawCircle(
                                    color = if (toolMode == EditorToolMode.ERASER) StudioCoral else WhatsAppGreen,
                                    radius = (brushRadiusNorm / canvasScale) * min(cw, ch),
                                    center = Offset(nx * cw, ny * ch),
                                    style = Stroke(width = 2.5f / canvasScale)
                                )
                            }
                        }

                        // Selected layer crosshair dot in Select mode
                        if (!isCutoutDirectEdit) {
                            textLayers.firstOrNull { it.id == selectedTextId }?.let { l ->
                                drawCircle(
                                    color = WhatsAppGreen,
                                    radius = 8f,
                                    center = Offset(l.x * cw, l.y * ch),
                                    style = Stroke(width = 2.5f)
                                )
                            }
                            emojiLayers.firstOrNull { it.id == selectedEmojiId }?.let { l ->
                                drawCircle(
                                    color = StudioAmber,
                                    radius = 8f,
                                    center = Offset(l.x * cw, l.y * ch),
                                    style = Stroke(width = 2.5f)
                                )
                            }
                        }
                    }

                    // REAL-TIME MAGNIFYING LOUPE while painting with Eraser / Restore!
                    activePointerNorm?.let { (nx, ny) ->
                        if ((toolMode == EditorToolMode.ERASER || toolMode == EditorToolMode.RESTORE) && workingBitmap != null) {
                            MagnifierLoupe(
                                bitmap = workingBitmap!!,
                                normX = nx,
                                normY = ny,
                                isRestore = toolMode == EditorToolMode.RESTORE,
                                modifier = Modifier
                                    .align(if (nx < 0.45f && ny < 0.45f) Alignment.TopEnd else Alignment.TopStart)
                                    .padding(10.dp)
                            )
                        }
                    }

                    // Active tool banner & Zoom reset chip
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (toolMode != EditorToolMode.SELECT) {
                            Surface(
                                color = Color(0xCC0C0F14),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.border(1.dp, WhatsAppGreen.copy(alpha = 0.6f), RoundedCornerShape(10.dp))
                            ) {
                                Text(
                                    when (toolMode) {
                                        EditorToolMode.MAGIC_WAND -> "Zauberstab: Tippe auf Hintergrundfarbe"
                                        EditorToolMode.LASSO_KEEP -> "Lasso: Umfahre was BLEIBEN soll"
                                        EditorToolMode.LASSO_REMOVE -> "Lasso: Umfahre was WEG soll"
                                        EditorToolMode.ERASER -> "Radierer: Wischen (2 Finger = Zoom)"
                                        EditorToolMode.RESTORE -> "Herstellen: Original zurückmalen"
                                        EditorToolMode.DOODLE -> "Zeichnen aktiv"
                                        else -> ""
                                    },
                                    fontSize = 11.sp,
                                    color = TextPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                )
                            }
                        }
                        if (canvasScale > 1.05f) {
                            Surface(
                                color = Color(0xCC0C0F14),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.clickable {
                                    canvasScale = 1f
                                    canvasOffset = Offset.Zero
                                }
                            ) {
                                Text(
                                    "${String.format("%.1f", canvasScale)}× Reset",
                                    fontSize = 11.sp,
                                    color = WhatsAppGreen,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    // Busy overlay
                    if (isBusy) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0xAA0C0F14))
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CircularProgressIndicator(color = WhatsAppGreen)
                                Text(busyMessage, style = MaterialTheme.typography.labelLarge)
                            }
                        }
                    }
                }
            }

            // ================= CONTEXTUAL TOOL PANEL =================
            Surface(
                color = StudioSurface,
                shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(238.dp)
                    .border(1.dp, StudioBorder, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp))
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Tool Panel Body
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 14.dp, vertical = 10.dp)
                    ) {
                        when (activeTab) {
                            EditorTab.CUTOUT -> CutoutToolPanel(
                                toolMode = toolMode,
                                brushRadiusNorm = brushRadiusNorm,
                                softBrush = softBrush,
                                showGhostOriginal = showGhostOriginal,
                                wandTolerance = wandTolerance,
                                wandGlobal = wandGlobal,
                                onSelectTool = { toolMode = it },
                                onBrushRadius = { brushRadiusNorm = it },
                                onSoftBrush = { softBrush = it },
                                onGhostOriginal = { showGhostOriginal = it },
                                onWandTolerance = { wandTolerance = it },
                                onWandGlobal = { wandGlobal = it },
                                onAutoCutoutSmart = {
                                    val src = originalBitmap ?: workingBitmap ?: return@CutoutToolPanel
                                    scope.launch {
                                        isBusy = true
                                        busyMessage = "KI stellt Motiv frei…"
                                        val outcome = CutoutEngine.autoCutoutSmart(context, src)
                                        pushUndoSnapshot(outcome.bitmap)
                                        toolMode = EditorToolMode.SELECT
                                        isBusy = false
                                        onToast(outcome.fallbackNote ?: "${outcome.methodLabel} fertig ✓")
                                    }
                                },
                                onPersonCutout = {
                                    val src = originalBitmap ?: workingBitmap ?: return@CutoutToolPanel
                                    scope.launch {
                                        isBusy = true
                                        busyMessage = "Personen-KI arbeitet…"
                                        val outcome = CutoutEngine.cutoutPersonOnly(src)
                                        pushUndoSnapshot(outcome.bitmap)
                                        toolMode = EditorToolMode.SELECT
                                        isBusy = false
                                        onToast(outcome.fallbackNote ?: "Person freigestellt ✓")
                                    }
                                },
                                onShapeCrop = { shape ->
                                    val cur = workingBitmap ?: return@CutoutToolPanel
                                    if (shape == CutoutShape.NONE) {
                                        originalBitmap?.let { pushUndoSnapshot(it.copy(Bitmap.Config.ARGB_8888, true)) }
                                    } else {
                                        val cropped = CutoutEngine.applyShapeCrop(cur, shape)
                                        val sq = BitmapUtils.fitIntoSquare(cropped, 768, 0)
                                        cropped.recycle()
                                        pushUndoSnapshot(sq)
                                    }
                                    toolMode = EditorToolMode.SELECT
                                },
                                onResetOriginal = {
                                    originalBitmap?.let {
                                        pushUndoSnapshot(it.copy(Bitmap.Config.ARGB_8888, true))
                                        onToast("Original wiederhergestellt")
                                    }
                                }
                            )

                            EditorTab.OUTLINE -> OutlineLookPanel(
                                outlineWidthPx = outlineWidthPx,
                                outlineColor = outlineColor,
                                dropShadow = dropShadow,
                                paddingPx = paddingPx,
                                autoTrim = autoTrim,
                                brightness = brightness,
                                contrast = contrast,
                                saturation = saturation,
                                onOutlineWidth = { outlineWidthPx = it },
                                onOutlineColor = { outlineColor = it },
                                onDropShadow = { dropShadow = it },
                                onPadding = { paddingPx = it },
                                onAutoTrim = { autoTrim = it },
                                onBrightness = { brightness = it },
                                onContrast = { contrast = it },
                                onSaturation = { saturation = it },
                                onRotate90 = {
                                    workingBitmap?.let { pushUndoSnapshot(BitmapUtils.rotate90(it, true)) }
                                    originalBitmap = originalBitmap?.let { BitmapUtils.rotate90(it, true) }
                                },
                                onFlipH = {
                                    workingBitmap?.let { pushUndoSnapshot(BitmapUtils.flipHorizontal(it)) }
                                    originalBitmap = originalBitmap?.let { BitmapUtils.flipHorizontal(it) }
                                }
                            )

                            EditorTab.TEXT -> TextToolPanel(
                                layers = textLayers,
                                selectedId = selectedTextId,
                                onSelectLayer = {
                                    selectedTextId = it
                                    selectedEmojiId = null
                                },
                                onAddLayer = {
                                    val newLayer = TextLayer(text = "MOIN", y = if (textLayers.isEmpty()) 0.82f else 0.22f)
                                    textLayers = textLayers + newLayer
                                    selectedTextId = newLayer.id
                                    selectedEmojiId = null
                                },
                                onUpdateLayer = { updated ->
                                    textLayers = textLayers.map { if (it.id == updated.id) updated else it }
                                },
                                onDeleteLayer = { id ->
                                    textLayers = textLayers.filterNot { it.id == id }
                                    selectedTextId = textLayers.lastOrNull()?.id
                                }
                            )

                            EditorTab.DECOR -> DecorToolPanel(
                                isDoodleActive = toolMode == EditorToolMode.DOODLE,
                                doodleColor = doodleColor,
                                doodleWidthNorm = doodleWidthNorm,
                                hasDoodles = doodleStrokes.isNotEmpty(),
                                emojiLayers = emojiLayers,
                                selectedEmojiId = selectedEmojiId,
                                onToggleDoodle = { active ->
                                    toolMode = if (active) EditorToolMode.DOODLE else EditorToolMode.SELECT
                                },
                                onDoodleColor = { doodleColor = it },
                                onDoodleWidth = { doodleWidthNorm = it },
                                onUndoDoodle = {
                                    if (doodleStrokes.isNotEmpty()) doodleStrokes = doodleStrokes.dropLast(1)
                                },
                                onAddEmoji = { emoji ->
                                    toolMode = EditorToolMode.SELECT
                                    val layer = EmojiLayer(emoji = emoji)
                                    emojiLayers = emojiLayers + layer
                                    selectedEmojiId = layer.id
                                    selectedTextId = null
                                },
                                onDeleteSelectedEmoji = {
                                    selectedEmojiId?.let { id ->
                                        emojiLayers = emojiLayers.filterNot { it.id == id }
                                        selectedEmojiId = emojiLayers.lastOrNull()?.id
                                    }
                                }
                            )

                            EditorTab.SAVE -> SaveToolPanel(
                                staticPacks = staticPacks,
                                selectedPackId = selectedPackId,
                                searchEmojis = searchEmojis,
                                estimatedKb = estimatedKb,
                                isEditingExisting = editStickerId != null,
                                onSelectPack = { selectedPackId = it },
                                onNewPack = { showCreatePackDialog = true },
                                onPickEmojis = { showEmojiDialog = true },
                                onSaveClick = { saveStickerNow() }
                            )
                        }
                    }

                    // Bottom Tab Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0F131A))
                            .border(1.dp, StudioBorder)
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        EditorTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { activeTab = tab }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(
                                    tab.icon,
                                    contentDescription = tab.label,
                                    tint = if (selected) WhatsAppGreen else TextSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                                Text(
                                    tab.label,
                                    fontSize = 10.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (selected) WhatsAppGreen else TextSecondary
                                )
                            }
                        }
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

    if (showCreatePackDialog) {
        CreateOrEditPackDialog(
            initialAnimated = false,
            allowTypeSwitch = false,
            title = "Neues Statisches Pack",
            onDismiss = { showCreatePackDialog = false },
            onConfirm = { name, pub, _ ->
                showCreatePackDialog = false
                val created = onCreatePack(name, pub, false)
                selectedPackId = created.identifier
            }
        )
    }
}

@Composable
private fun MagnifierLoupe(
    bitmap: Bitmap,
    normX: Float,
    normY: Float,
    isRestore: Boolean,
    modifier: Modifier = Modifier
) {
    val crop = remember(bitmap, normX, normY) {
        val cropSize = min(bitmap.width, bitmap.height) / 4
        val cx = (normX * bitmap.width).roundToInt()
        val cy = (normY * bitmap.height).roundToInt()
        val left = (cx - cropSize / 2).coerceIn(0, max(0, bitmap.width - cropSize))
        val top = (cy - cropSize / 2).coerceIn(0, max(0, bitmap.height - cropSize))
        val w = min(cropSize, bitmap.width - left).coerceAtLeast(1)
        val h = min(cropSize, bitmap.height - top).coerceAtLeast(1)
        Bitmap.createBitmap(bitmap, left, top, w, h)
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(92.dp)
            .clip(CircleShape)
            .background(Color(0xFF1A202C))
            .border(2.5.dp, if (isRestore) WhatsAppGreen else StudioCoral, CircleShape)
    ) {
        Image(
            bitmap = crop.asImageBitmap(),
            contentDescription = "Lupe",
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            val cx = size.width / 2f
            val cy = size.height / 2f
            drawLine(Color.White.copy(alpha = 0.85f), Offset(cx - 10f, cy), Offset(cx + 10f, cy), strokeWidth = 2f)
            drawLine(Color.White.copy(alpha = 0.85f), Offset(cx, cy - 10f), Offset(cx, cy + 10f), strokeWidth = 2f)
        }
    }
}

@Composable
private fun CutoutToolPanel(
    toolMode: EditorToolMode,
    brushRadiusNorm: Float,
    softBrush: Boolean,
    showGhostOriginal: Boolean,
    wandTolerance: Float,
    wandGlobal: Boolean,
    onSelectTool: (EditorToolMode) -> Unit,
    onBrushRadius: (Float) -> Unit,
    onSoftBrush: (Boolean) -> Unit,
    onGhostOriginal: (Boolean) -> Unit,
    onWandTolerance: (Float) -> Unit,
    onWandGlobal: (Boolean) -> Unit,
    onAutoCutoutSmart: () -> Unit,
    onPersonCutout: () -> Unit,
    onShapeCrop: (CutoutShape) -> Unit,
    onResetOriginal: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // Primary AI & Precision Cutout Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onAutoCutoutSmart,
                colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color(0xFF061B0E)),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                modifier = Modifier.height(34.dp)
            ) {
                Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(16.dp))
                Spacer(Modifier.width(5.dp))
                Text("KI Auto", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            FilterChip(
                selected = false,
                onClick = onPersonCutout,
                label = { Text("Person-KI", fontSize = 11.sp) },
                leadingIcon = { Icon(Icons.Rounded.Face, null, Modifier.size(15.dp)) }
            )
            FilterChip(
                selected = toolMode == EditorToolMode.MAGIC_WAND,
                onClick = { onSelectTool(if (toolMode == EditorToolMode.MAGIC_WAND) EditorToolMode.SELECT else EditorToolMode.MAGIC_WAND) },
                label = { Text("Zauberstab", fontSize = 11.sp) },
                leadingIcon = { Icon(Icons.Rounded.AutoFixHigh, null, Modifier.size(15.dp)) }
            )
            FilterChip(
                selected = toolMode == EditorToolMode.LASSO_KEEP,
                onClick = { onSelectTool(if (toolMode == EditorToolMode.LASSO_KEEP) EditorToolMode.SELECT else EditorToolMode.LASSO_KEEP) },
                label = { Text("Lasso Behalten", fontSize = 11.sp) },
                leadingIcon = { Icon(Icons.Rounded.Gesture, null, Modifier.size(15.dp)) }
            )
            FilterChip(
                selected = toolMode == EditorToolMode.LASSO_REMOVE,
                onClick = { onSelectTool(if (toolMode == EditorToolMode.LASSO_REMOVE) EditorToolMode.SELECT else EditorToolMode.LASSO_REMOVE) },
                label = { Text("Lasso Weg", fontSize = 11.sp) }
            )
            FilterChip(
                selected = toolMode == EditorToolMode.ERASER,
                onClick = { onSelectTool(if (toolMode == EditorToolMode.ERASER) EditorToolMode.SELECT else EditorToolMode.ERASER) },
                label = { Text("Radierer", fontSize = 11.sp) },
                leadingIcon = { Icon(Icons.Rounded.CleaningServices, null, Modifier.size(15.dp)) }
            )
            FilterChip(
                selected = toolMode == EditorToolMode.RESTORE,
                onClick = { onSelectTool(if (toolMode == EditorToolMode.RESTORE) EditorToolMode.SELECT else EditorToolMode.RESTORE) },
                label = { Text("Herstellen", fontSize = 11.sp) },
                leadingIcon = { Icon(Icons.Rounded.Healing, null, Modifier.size(15.dp)) }
            )
            FilterChip(
                selected = false,
                onClick = onResetOriginal,
                label = { Text("Original", fontSize = 11.sp) },
                leadingIcon = { Icon(Icons.Rounded.Refresh, null, Modifier.size(15.dp)) }
            )
        }

        // Contextual Sliders
        when (toolMode) {
            EditorToolMode.ERASER, EditorToolMode.RESTORE -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Pinsel", fontSize = 11.sp, color = TextSecondary, modifier = Modifier.width(46.dp))
                    Slider(
                        value = brushRadiusNorm,
                        onValueChange = onBrushRadius,
                        valueRange = 0.015f..0.14f,
                        colors = SliderDefaults.colors(thumbColor = WhatsAppGreen, activeTrackColor = WhatsAppGreen),
                        modifier = Modifier.weight(1f)
                    )
                    Text("Weich", fontSize = 11.sp, color = TextSecondary)
                    Switch(checked = softBrush, onCheckedChange = onSoftBrush)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Original durchscheinen lassen", fontSize = 12.sp, color = TextSecondary, modifier = Modifier.weight(1f))
                    Switch(checked = showGhostOriginal, onCheckedChange = onGhostOriginal)
                }
            }

            EditorToolMode.MAGIC_WAND -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Toleranz ${wandTolerance.roundToInt()}", fontSize = 11.sp, color = TextSecondary, modifier = Modifier.width(74.dp))
                    Slider(
                        value = wandTolerance,
                        onValueChange = onWandTolerance,
                        valueRange = 6f..80f,
                        colors = SliderDefaults.colors(thumbColor = WhatsAppGreen, activeTrackColor = WhatsAppGreen),
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Alle gleichen Farben im ganzen Bild entfernen", fontSize = 12.sp, color = TextSecondary, modifier = Modifier.weight(1f))
                    Switch(checked = wandGlobal, onCheckedChange = onWandGlobal)
                }
            }

            else -> {
                Text("Form-Zuschnitt", fontSize = 11.sp, color = TextSecondary)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    CutoutShape.entries.forEach { shape ->
                        FilterChip(
                            selected = false,
                            onClick = { onShapeCrop(shape) },
                            label = { Text(shape.label, fontSize = 11.sp) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OutlineLookPanel(
    outlineWidthPx: Float,
    outlineColor: Int,
    dropShadow: Boolean,
    paddingPx: Float,
    autoTrim: Boolean,
    brightness: Float,
    contrast: Float,
    saturation: Float,
    onOutlineWidth: (Float) -> Unit,
    onOutlineColor: (Int) -> Unit,
    onDropShadow: (Boolean) -> Unit,
    onPadding: (Float) -> Unit,
    onAutoTrim: (Boolean) -> Unit,
    onBrightness: (Float) -> Unit,
    onContrast: (Float) -> Unit,
    onSaturation: (Float) -> Unit,
    onRotate90: () -> Unit,
    onFlipH: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Rand ${outlineWidthPx.roundToInt()}px", fontSize = 11.sp, color = TextSecondary, modifier = Modifier.width(64.dp))
            Slider(
                value = outlineWidthPx,
                onValueChange = onOutlineWidth,
                valueRange = 0f..26f,
                colors = SliderDefaults.colors(thumbColor = WhatsAppGreen, activeTrackColor = WhatsAppGreen),
                modifier = Modifier.weight(1f)
            )
            Text("Schatten", fontSize = 11.sp, color = TextSecondary)
            Switch(checked = dropShadow, onCheckedChange = onDropShadow)
        }

        ColorSwatchRow(
            selectedColor = outlineColor,
            onSelect = onOutlineColor,
            modifier = Modifier.horizontalScroll(rememberScrollState())
        )

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onRotate90, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                Icon(Icons.AutoMirrored.Rounded.RotateRight, null, Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("90°", fontSize = 11.sp)
            }
            OutlinedButton(onClick = onFlipH, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                Icon(Icons.Rounded.Flip, null, Modifier.size(15.dp))
                Spacer(Modifier.width(4.dp))
                Text("Spiegeln", fontSize = 11.sp)
            }
            FilterChip(
                selected = autoTrim,
                onClick = { onAutoTrim(!autoTrim) },
                label = { Text("Auto-Zentrieren", fontSize = 11.sp) }
            )
        }

        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Abstand", fontSize = 11.sp, color = TextSecondary, modifier = Modifier.width(56.dp))
            Slider(value = paddingPx, onValueChange = onPadding, valueRange = 0f..48f, modifier = Modifier.weight(1f))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Hell", fontSize = 11.sp, color = TextSecondary, modifier = Modifier.width(44.dp))
            Slider(value = brightness, onValueChange = onBrightness, valueRange = -0.35f..0.35f, modifier = Modifier.weight(1f))
            Text("Farbe", fontSize = 11.sp, color = TextSecondary, modifier = Modifier.width(38.dp))
            Slider(value = saturation, onValueChange = onSaturation, valueRange = 0f..1.8f, modifier = Modifier.weight(1f))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Kontrast", fontSize = 11.sp, color = TextSecondary, modifier = Modifier.width(56.dp))
            Slider(value = contrast, onValueChange = onContrast, valueRange = 0.6f..1.6f, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun TextToolPanel(
    layers: List<TextLayer>,
    selectedId: String?,
    onSelectLayer: (String) -> Unit,
    onAddLayer: () -> Unit,
    onUpdateLayer: (TextLayer) -> Unit,
    onDeleteLayer: (String) -> Unit
) {
    val active = layers.firstOrNull { it.id == selectedId } ?: layers.lastOrNull()

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = onAddLayer,
                colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color(0xFF061B0E)),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                modifier = Modifier.height(32.dp)
            ) {
                Icon(Icons.Rounded.Add, null, Modifier.size(15.dp))
                Spacer(Modifier.width(3.dp))
                Text("Text", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
            layers.forEachIndexed { idx, l ->
                FilterChip(
                    selected = l.id == active?.id,
                    onClick = { onSelectLayer(l.id) },
                    label = { Text(l.text.take(10).ifBlank { "Text ${idx + 1}" }, fontSize = 11.sp) }
                )
            }
        }

        if (active == null) {
            Text(
                "Tippe auf „+ Text“, um eine oder mehrere Text-Ebenen anzulegen. Du kannst sie auf der Leinwand frei ziehen, drehen und skalieren!",
                fontSize = 12.sp,
                color = TextSecondary
            )
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = active.text,
                    onValueChange = { onUpdateLayer(active.copy(text = it)) },
                    placeholder = { Text("Sticker-Text…") },
                    maxLines = 2,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = { onDeleteLayer(active.id) }) {
                    Icon(Icons.Rounded.Delete, "Löschen", tint = StudioCoral)
                }
            }

            // Font styles
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TextFontStyle.entries.forEach { st ->
                    FilterChip(
                        selected = active.fontStyle == st,
                        onClick = { onUpdateLayer(active.copy(fontStyle = st)) },
                        label = { Text(st.label, fontSize = 11.sp) }
                    )
                }
            }

            // Text Color
            Text("Textfarbe", fontSize = 10.sp, color = TextSecondary)
            ColorSwatchRow(
                selectedColor = active.textColor,
                onSelect = { onUpdateLayer(active.copy(textColor = it)) },
                modifier = Modifier.horizontalScroll(rememberScrollState())
            )

            // Pill Background
            Text("Hintergrund-Bubble (Label)", fontSize = 10.sp, color = TextSecondary)
            ColorSwatchRow(
                selectedColor = active.backgroundColor ?: 0,
                allowNone = true,
                isNoneSelected = active.backgroundColor == null,
                onSelectNone = { onUpdateLayer(active.copy(backgroundColor = null)) },
                onSelect = { onUpdateLayer(active.copy(backgroundColor = it)) },
                modifier = Modifier.horizontalScroll(rememberScrollState())
            )

            // Stroke Color & Width
            Text("Umrandung & Größe", fontSize = 10.sp, color = TextSecondary)
            ColorSwatchRow(
                selectedColor = active.strokeColor,
                onSelect = { onUpdateLayer(active.copy(strokeColor = it)) },
                modifier = Modifier.horizontalScroll(rememberScrollState())
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Kontur", fontSize = 11.sp, color = TextSecondary, modifier = Modifier.width(46.dp))
                Slider(
                    value = active.strokeWidth,
                    onValueChange = { onUpdateLayer(active.copy(strokeWidth = it)) },
                    valueRange = 0f..18f,
                    modifier = Modifier.weight(1f)
                )
                Text("Größe", fontSize = 11.sp, color = TextSecondary, modifier = Modifier.width(38.dp))
                Slider(
                    value = active.scale,
                    onValueChange = { onUpdateLayer(active.copy(scale = it)) },
                    valueRange = 0.45f..2.6f,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun DecorToolPanel(
    isDoodleActive: Boolean,
    doodleColor: Int,
    doodleWidthNorm: Float,
    hasDoodles: Boolean,
    emojiLayers: List<EmojiLayer>,
    selectedEmojiId: String?,
    onToggleDoodle: (Boolean) -> Unit,
    onDoodleColor: (Int) -> Unit,
    onDoodleWidth: (Float) -> Unit,
    onUndoDoodle: () -> Unit,
    onAddEmoji: (String) -> Unit,
    onDeleteSelectedEmoji: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = isDoodleActive,
                onClick = { onToggleDoodle(!isDoodleActive) },
                label = { Text(if (isDoodleActive) "Stift AKTIV" else "Freihand zeichnen", fontSize = 11.sp) },
                leadingIcon = { Icon(Icons.Rounded.Brush, null, Modifier.size(15.dp)) }
            )
            if (hasDoodles) {
                OutlinedButton(onClick = onUndoDoodle, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                    Text("Linie zurück", fontSize = 11.sp)
                }
            }
            if (selectedEmojiId != null && emojiLayers.any { it.id == selectedEmojiId }) {
                OutlinedButton(
                    onClick = onDeleteSelectedEmoji,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = StudioCoral),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text("Emoji weg", fontSize = 11.sp)
                }
            }
        }

        if (isDoodleActive) {
            ColorSwatchRow(
                selectedColor = doodleColor,
                onSelect = onDoodleColor,
                modifier = Modifier.horizontalScroll(rememberScrollState())
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Stiftdicke", fontSize = 11.sp, color = TextSecondary, modifier = Modifier.width(62.dp))
                Slider(value = doodleWidthNorm, onValueChange = onDoodleWidth, valueRange = 0.008f..0.06f, modifier = Modifier.weight(1f))
            }
        }

        Text("Deko-Emoji auf den Sticker legen (frei zieh- & drehbar):", fontSize = 11.sp, color = TextSecondary)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            QUICK_EMOJIS.take(20).forEach { emoji ->
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(StudioSurfaceElevated)
                        .clickable { onAddEmoji(emoji) }
                ) {
                    Text(emoji, fontSize = 20.sp)
                }
            }
        }
    }
}

@Composable
private fun SaveToolPanel(
    staticPacks: List<StickerPack>,
    selectedPackId: String?,
    searchEmojis: List<String>,
    estimatedKb: Int,
    isEditingExisting: Boolean,
    onSelectPack: (String) -> Unit,
    onNewPack: () -> Unit,
    onPickEmojis: () -> Unit,
    onSaveClick: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("WhatsApp-Emojis:", fontSize = 12.sp, color = TextSecondary)
                OutlinedButton(onClick = onPickEmojis, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                    Text(searchEmojis.joinToString(" "), fontSize = 15.sp)
                }
            }
            Surface(
                color = WhatsAppGreen.copy(alpha = 0.16f),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    if (estimatedKb > 0) "$estimatedKb KB / 100 KB ✓" else "512×512 WebP ✓",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = WhatsAppGreen,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                )
            }
        }

        if (!isEditingExisting) {
            Text("Ziel-Pack:", fontSize = 11.sp, color = TextSecondary)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                staticPacks.filter { it.stickers.size < 30 }.forEach { pack ->
                    FilterChip(
                        selected = pack.identifier == selectedPackId,
                        onClick = { onSelectPack(pack.identifier) },
                        label = { Text("${pack.name} (${pack.stickers.size})", fontSize = 11.sp) }
                    )
                }
                OutlinedButton(onClick = onNewPack, contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)) {
                    Icon(Icons.Rounded.Add, null, Modifier.size(15.dp))
                    Text("Neues Pack", fontSize = 11.sp)
                }
            }
        }

        Button(
            onClick = onSaveClick,
            colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color(0xFF061B0E)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Rounded.Save, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                if (isEditingExisting) "Änderungen speichern" else "In Pack speichern",
                fontWeight = FontWeight.Bold
            )
        }
    }
}
