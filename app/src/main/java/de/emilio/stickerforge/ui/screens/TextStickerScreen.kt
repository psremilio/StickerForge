package de.emilio.stickerforge.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.emilio.stickerforge.engine.BitmapUtils
import de.emilio.stickerforge.engine.StickerCompositor
import de.emilio.stickerforge.model.CanvasPreviewBackdrop
import de.emilio.stickerforge.model.StickerPack
import de.emilio.stickerforge.model.TextFontStyle
import de.emilio.stickerforge.model.TextLayer
import de.emilio.stickerforge.ui.components.ColorSwatchRow
import de.emilio.stickerforge.ui.components.CreateOrEditPackDialog
import de.emilio.stickerforge.ui.components.EmojiPickerDialog
import de.emilio.stickerforge.ui.components.StickerPreviewBackdrop
import de.emilio.stickerforge.ui.theme.StudioBg
import de.emilio.stickerforge.ui.theme.StudioBorder
import de.emilio.stickerforge.ui.theme.StudioSurface
import de.emilio.stickerforge.ui.theme.StudioSurfaceElevated
import de.emilio.stickerforge.ui.theme.TextSecondary
import de.emilio.stickerforge.ui.theme.WhatsAppGreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class TextStickerPreset(
    val label: String,
    val font: TextFontStyle,
    val textColor: Int,
    val strokeColor: Int,
    val strokeWidth: Float,
    val bgColor: Int?,
    val rotation: Float = 0f,
    val badgeGradient: Pair<Int, Int>? = null
)

private val TEXT_PRESETS = listOf(
    TextStickerPreset("Meme", TextFontStyle.MEME_IMPACT, 0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 12f, null, -3f),
    TextStickerPreset("WA Bubble", TextFontStyle.MODERN_BOLD, 0xFF061B0E.toInt(), 0xFF000000.toInt(), 0f, 0xFF25D366.toInt(), -2f),
    TextStickerPreset("Neon", TextFontStyle.HEAVY_CAPS, 0xFF00E5FF.toInt(), 0xFF0B141A.toInt(), 14f, null, 0f),
    TextStickerPreset("Gelb-Tape", TextFontStyle.HEAVY_CAPS, 0xFF111111.toInt(), 0xFF000000.toInt(), 0f, 0xFFFFE600.toInt(), -5f),
    TextStickerPreset("Pink Pop", TextFontStyle.MODERN_BOLD, 0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0f, 0xFFFF2D87.toInt(), 3f),
    TextStickerPreset("Sunset", TextFontStyle.MODERN_BOLD, 0xFFFFFFFF.toInt(), 0xFF000000.toInt(), 0f, null, -2f, Pair(0xFFFF5E6C.toInt(), 0xFFFF9F1C.toInt())),
    TextStickerPreset("Clean Schwarz", TextFontStyle.MODERN_BOLD, 0xFFFFFFFF.toInt(), 0xFFFFFFFF.toInt(), 0f, 0xFF11141B.toInt(), 0f),
    TextStickerPreset("Retro Mono", TextFontStyle.RETRO_MONO, 0xFF5BFF95.toInt(), 0xFF061B0E.toInt(), 0f, 0xFF0B141A.toInt(), 0f)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextStickerScreen(
    initialTargetPackId: String?,
    staticPacks: List<StickerPack>,
    onBack: () -> Unit,
    onCreatePack: (String, String, Boolean) -> StickerPack,
    onSave: (packId: String, webpBytes: ByteArray, emojis: List<String>) -> Unit
) {
    val scope = rememberCoroutineScope()

    var text by remember { mutableStateOf("SAFE\nDIGGA 😂") }
    var presetIdx by remember { mutableIntStateOf(0) }
    var fontStyle by remember { mutableStateOf(TEXT_PRESETS[0].font) }
    var textColor by remember { mutableIntStateOf(TEXT_PRESETS[0].textColor) }
    var strokeColor by remember { mutableIntStateOf(TEXT_PRESETS[0].strokeColor) }
    var strokeWidth by remember { mutableFloatStateOf(TEXT_PRESETS[0].strokeWidth) }
    var bgColor by remember { mutableStateOf(TEXT_PRESETS[0].bgColor) }
    var gradientPair by remember { mutableStateOf(TEXT_PRESETS[0].badgeGradient) }
    var scale by remember { mutableFloatStateOf(1.28f) }
    var rotation by remember { mutableFloatStateOf(TEXT_PRESETS[0].rotation) }

    var backdrop by remember { mutableStateOf(CanvasPreviewBackdrop.WHATSAPP_DARK) }
    var previewBitmap by remember { mutableStateOf<Bitmap?>(null) }

    var selectedPackId by remember {
        mutableStateOf(
            initialTargetPackId ?: staticPacks.firstOrNull { it.stickers.size < 30 }?.identifier
        )
    }
    var searchEmojis by remember { mutableStateOf(listOf("😂")) }
    var showEmojiDialog by remember { mutableStateOf(false) }
    var showCreatePack by remember { mutableStateOf(false) }

    fun renderTextStickerBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        gradientPair?.let { (c1, c2) ->
            canvas.save()
            canvas.translate(256f, 256f)
            canvas.rotate(rotation)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(-210f, -120f, 210f, 120f, c1, c2, Shader.TileMode.CLAMP)
                setShadowLayer(12f, 0f, 6f, AndroidColor.argb(120, 0, 0, 0))
            }
            canvas.drawRoundRect(RectF(-215f, -110f, 215f, 110f), 42f, 42f, paint)
            canvas.restore()
        }
        StickerCompositor.drawTextLayer(
            canvas,
            TextLayer(
                text = text.ifBlank { "TEXT" },
                fontStyle = fontStyle,
                textColor = textColor,
                strokeColor = strokeColor,
                strokeWidth = strokeWidth,
                backgroundColor = if (gradientPair != null) null else bgColor,
                hasShadow = true,
                x = 0.5f,
                y = 0.5f,
                scale = scale,
                rotationDeg = rotation
            ),
            512
        )
        return bmp
    }

    LaunchedEffect(text, fontStyle, textColor, strokeColor, strokeWidth, bgColor, gradientPair, scale, rotation) {
        previewBitmap = withContext(Dispatchers.Default) { renderTextStickerBitmap() }
    }

    Scaffold(
        containerColor = StudioBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = StudioBg),
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück") }
                },
                title = { Text("Text-Sticker Studio", fontWeight = FontWeight.Bold) },
                actions = {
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
                            Icon(Icons.Rounded.Visibility, null, tint = WhatsAppGreen, modifier = Modifier.size(15.dp))
                            Text(backdrop.label, fontSize = 11.sp)
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxWidth()) {
                StickerPreviewBackdrop(
                    backdrop = backdrop,
                    modifier = Modifier
                        .size(220.dp)
                        .clip(RoundedCornerShape(20.dp))
                        .border(1.5.dp, StudioBorder, RoundedCornerShape(20.dp))
                ) {
                    previewBitmap?.let { bmp ->
                        Image(
                            bitmap = bmp.asImageBitmap(),
                            contentDescription = "Text Sticker",
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("Dein Spruch (Enter für neue Zeile)") },
                maxLines = 4,
                modifier = Modifier.fillMaxWidth()
            )

            // 8 Instant Presets
            Text("Vorlagen", style = MaterialTheme.typography.labelLarge)
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TEXT_PRESETS.forEachIndexed { idx, p ->
                    FilterChip(
                        selected = presetIdx == idx,
                        onClick = {
                            presetIdx = idx
                            fontStyle = p.font
                            textColor = p.textColor
                            strokeColor = p.strokeColor
                            strokeWidth = p.strokeWidth
                            bgColor = p.bgColor
                            gradientPair = p.badgeGradient
                            rotation = p.rotation
                        },
                        label = { Text(p.label, fontSize = 11.sp) }
                    )
                }
            }

            Surface(
                color = StudioSurface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, StudioBorder, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        TextFontStyle.entries.forEach { st ->
                            FilterChip(
                                selected = fontStyle == st,
                                onClick = { fontStyle = st },
                                label = { Text(st.label, fontSize = 11.sp) }
                            )
                        }
                    }

                    Text("Textfarbe", fontSize = 11.sp, color = TextSecondary)
                    ColorSwatchRow(
                        selectedColor = textColor,
                        onSelect = { textColor = it },
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    )

                    Text("Bubble-Hintergrund", fontSize = 11.sp, color = TextSecondary)
                    ColorSwatchRow(
                        selectedColor = bgColor ?: 0,
                        allowNone = true,
                        isNoneSelected = bgColor == null && gradientPair == null,
                        onSelectNone = {
                            bgColor = null
                            gradientPair = null
                        },
                        onSelect = {
                            gradientPair = null
                            bgColor = it
                        },
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    )

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Größe", fontSize = 11.sp, color = TextSecondary, modifier = Modifier.width(46.dp))
                        Slider(value = scale, onValueChange = { scale = it }, valueRange = 0.6f..2.2f, modifier = Modifier.weight(1f))
                        Text("Winkel", fontSize = 11.sp, color = TextSecondary, modifier = Modifier.width(42.dp))
                        Slider(value = rotation, onValueChange = { rotation = it }, valueRange = -25f..25f, modifier = Modifier.weight(1f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Kontur", fontSize = 11.sp, color = TextSecondary, modifier = Modifier.width(46.dp))
                        Slider(value = strokeWidth, onValueChange = { strokeWidth = it }, valueRange = 0f..18f, modifier = Modifier.weight(1f))
                    }
                }
            }

            // Target pack + Emojis + Save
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
                        Text("WhatsApp-Emojis:", fontSize = 12.sp, color = TextSecondary)
                        OutlinedButton(onClick = { showEmojiDialog = true }) {
                            Text(searchEmojis.joinToString(" "), fontSize = 16.sp)
                        }
                    }

                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        staticPacks.filter { it.stickers.size < 30 }.forEach { pack ->
                            FilterChip(
                                selected = pack.identifier == selectedPackId,
                                onClick = { selectedPackId = pack.identifier },
                                label = { Text("${pack.name} (${pack.stickers.size})", fontSize = 11.sp) }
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
                                val targetId = selectedPackId ?: onCreatePack("Meine Sticker", "StickerForge", false).identifier
                                selectedPackId = targetId
                                val webp = withContext(Dispatchers.Default) {
                                    val bmp = renderTextStickerBitmap()
                                    val out = BitmapUtils.encodeStaticStickerWebp(bmp)
                                    bmp.recycle()
                                    out
                                }
                                onSave(targetId, webp, searchEmojis)
                            }
                        },
                        enabled = text.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color(0xFF061B0E)),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Rounded.Save, null)
                        Spacer(Modifier.width(8.dp))
                        Text("Text-Sticker speichern", fontWeight = FontWeight.Bold)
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
            initialAnimated = false,
            allowTypeSwitch = false,
            title = "Neues Statisches Pack",
            onDismiss = { showCreatePack = false },
            onConfirm = { name, pub, _ ->
                showCreatePack = false
                val created = onCreatePack(name, pub, false)
                selectedPackId = created.identifier
            }
        )
    }
}
