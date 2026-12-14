package de.emilio.stickerforge.ui.screens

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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import de.emilio.stickerforge.engine.BatchImportPlanner
import de.emilio.stickerforge.model.CutoutShape
import de.emilio.stickerforge.model.StickerPack
import de.emilio.stickerforge.ui.BatchImportEntry
import de.emilio.stickerforge.ui.BatchImportSummary
import de.emilio.stickerforge.ui.components.CheckerboardBox
import de.emilio.stickerforge.ui.components.ColorSwatchRow
import de.emilio.stickerforge.ui.components.CreateOrEditPackDialog
import de.emilio.stickerforge.ui.components.EmojiPickerDialog
import de.emilio.stickerforge.ui.theme.StudioAmber
import de.emilio.stickerforge.ui.theme.StudioBg
import de.emilio.stickerforge.ui.theme.StudioBorder
import de.emilio.stickerforge.ui.theme.StudioSurface
import de.emilio.stickerforge.ui.theme.StudioSurfaceElevated
import de.emilio.stickerforge.ui.theme.TextPrimary
import de.emilio.stickerforge.ui.theme.TextSecondary
import de.emilio.stickerforge.ui.theme.WhatsAppGreen

private val BATCH_FALLBACK_SHAPES = listOf(
    CutoutShape.NONE,
    CutoutShape.ROUNDED_SQUARE,
    CutoutShape.SQUARE,
    CutoutShape.CIRCLE
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchImportScreen(
    uris: List<Uri>,
    initialTargetPackId: String?,
    staticPacks: List<StickerPack>,
    onBack: () -> Unit,
    onAddMoreImages: () -> Unit,
    onRemoveImage: (Uri) -> Unit,
    onOpenSingleInEditor: (Uri, String?) -> Unit,
    onCreatePack: (String, String, Boolean) -> StickerPack,
    onStartBatch: (
        items: List<BatchImportEntry>,
        packId: String,
        fallbackShape: CutoutShape,
        outlineWidthPx: Float,
        outlineColor: Int,
        dropShadow: Boolean,
        emojis: List<String>,
        createOverflowPack: Boolean,
        onProgress: (Int, Int, String) -> Unit,
        onFinished: (BatchImportSummary) -> Unit
    ) -> Unit
) {
    var defaultAutoCutout by remember { mutableStateOf(true) }
    var perImageCutout by remember { mutableStateOf<Map<String, Boolean>>(emptyMap()) }
    var fallbackShape by remember { mutableStateOf(CutoutShape.ROUNDED_SQUARE) }
    var outlineWidthPx by remember { mutableFloatStateOf(10f) }
    var outlineColor by remember { mutableIntStateOf(AndroidColor.WHITE) }
    var dropShadow by remember { mutableStateOf(true) }
    var searchEmojis by remember { mutableStateOf(listOf("😀")) }
    var showEmojiPicker by remember { mutableStateOf(false) }
    var createOverflowPack by remember { mutableStateOf(true) }

    var selectedPackId by remember {
        mutableStateOf(
            initialTargetPackId ?: staticPacks.firstOrNull { it.stickers.size < BatchImportPlanner.MAX_PACK_STICKERS }?.identifier
        )
    }
    var showCreatePack by remember { mutableStateOf(false) }

    var isRunning by remember { mutableStateOf(false) }
    var progressDone by remember { mutableIntStateOf(0) }
    var progressTotal by remember { mutableIntStateOf(uris.size) }
    var progressLabel by remember { mutableStateOf("") }

    val selectedPack = remember(staticPacks, selectedPackId) {
        staticPacks.firstOrNull { it.identifier == selectedPackId }
    }
    val existingInSelectedPack = selectedPack?.stickers?.size ?: 0
    val distribution = remember(uris.size, existingInSelectedPack, selectedPack, createOverflowPack) {
        if (selectedPack == null) {
            BatchImportPlanner.planPackDistribution(
                totalItems = uris.size,
                existingStickersInPack = 0,
                createOverflowPack = false
            )
        } else {
            BatchImportPlanner.planPackDistribution(
                totalItems = uris.size,
                existingStickersInPack = existingInSelectedPack,
                createOverflowPack = createOverflowPack
            )
        }
    }

    val batchEntries = remember(uris, defaultAutoCutout, perImageCutout) {
        uris.map { uri ->
            BatchImportEntry(
                uri = uri,
                autoCutout = perImageCutout[uri.toString()] ?: defaultAutoCutout
            )
        }
    }
    val cutoutEnabledCount = batchEntries.count { it.autoCutout }
    val hasNonCutoutItems = cutoutEnabledCount < batchEntries.size
    val canAddMore = uris.size < BatchImportPlanner.MAX_PACK_STICKERS && !isRunning
    val overflowAccent = Color(0xFF38BDF8)

    Scaffold(
        containerColor = StudioBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = StudioBg),
                navigationIcon = {
                    IconButton(onClick = onBack, enabled = !isRunning) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Zurück")
                    }
                },
                title = {
                    Column {
                        Text("Mehrere Bilder (${uris.size})", fontWeight = FontWeight.Bold)
                        Text("Erstellt automatisch 512×512 WebP Sticker", fontSize = 11.sp, color = TextSecondary)
                    }
                },
                actions = {
                    if (canAddMore) {
                        IconButton(onClick = onAddMoreImages) {
                            Icon(Icons.Rounded.AddPhotoAlternate, "Weitere Bilder hinzufügen", tint = WhatsAppGreen)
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
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Selected Images Preview Grid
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
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Ausgewählte Bilder (${uris.size}/${BatchImportPlanner.MAX_PACK_STICKERS})",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                "Tippe auf ein Bild für KI-Freistellen an/aus",
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                        }
                        if (canAddMore) {
                            OutlinedButton(
                                onClick = onAddMoreImages,
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.height(34.dp)
                            ) {
                                Icon(Icons.Rounded.AddPhotoAlternate, null, Modifier.size(15.dp), tint = WhatsAppGreen)
                                Spacer(Modifier.width(4.dp))
                                Text("+ Mehr", fontSize = 11.sp)
                            }
                        }
                    }

                    if (uris.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                "Noch keine Bilder ausgewählt.",
                                color = TextSecondary,
                                style = MaterialTheme.typography.bodySmall
                            )
                            Button(
                                onClick = onAddMoreImages,
                                colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color(0xFF061B0E))
                            ) {
                                Icon(Icons.Rounded.AddPhotoAlternate, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Bilder auswählen", fontWeight = FontWeight.Bold)
                            }
                        }
                    } else {
                        val gridItems: List<BatchEntryOrAddTile> = buildList {
                            batchEntries.forEachIndexed { idx, entry ->
                                add(BatchEntryOrAddTile.ImageTile(idx, entry))
                            }
                            if (canAddMore) {
                                add(BatchEntryOrAddTile.AddMoreTile)
                            }
                        }
                        val rows = gridItems.chunked(3)
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            rows.forEach { rowItems ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    rowItems.forEach { cell ->
                                        when (cell) {
                                            is BatchEntryOrAddTile.ImageTile -> {
                                                val isOverflowItem = selectedPack != null && cell.index >= distribution.primaryPackCount
                                                val isSkippedItem = selectedPack != null && cell.index >= distribution.totalPlannedImports
                                                BatchImageThumbnailTile(
                                                    index = cell.index,
                                                    entry = cell.entry,
                                                    isOverflow = isOverflowItem && !isSkippedItem,
                                                    isSkipped = isSkippedItem,
                                                    enabled = !isRunning,
                                                    overflowAccent = overflowAccent,
                                                    onToggleCutout = {
                                                        val key = cell.entry.uri.toString()
                                                        perImageCutout = perImageCutout + (key to !cell.entry.autoCutout)
                                                    },
                                                    onRemove = {
                                                        val key = cell.entry.uri.toString()
                                                        perImageCutout = perImageCutout - key
                                                        onRemoveImage(cell.entry.uri)
                                                    },
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .aspectRatio(1f)
                                                )
                                            }
                                            BatchEntryOrAddTile.AddMoreTile -> {
                                                Box(
                                                    contentAlignment = Alignment.Center,
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .aspectRatio(1f)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(StudioSurfaceElevated)
                                                        .border(1.dp, WhatsAppGreen.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                                        .clickable(enabled = !isRunning, onClick = onAddMoreImages)
                                                ) {
                                                    Column(
                                                        horizontalAlignment = Alignment.CenterHorizontally,
                                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Icon(
                                                            Icons.Rounded.AddPhotoAlternate,
                                                            contentDescription = "Mehr Bilder",
                                                            tint = WhatsAppGreen,
                                                            modifier = Modifier.size(24.dp)
                                                        )
                                                        Text(
                                                            "Mehr",
                                                            fontSize = 11.sp,
                                                            color = WhatsAppGreen,
                                                            fontWeight = FontWeight.SemiBold
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                    repeat(3 - rowItems.size) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Style & Cutout Options Card
            Surface(
                color = StudioSurface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, StudioBorder, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("KI-Auto-Freistellen", style = MaterialTheme.typography.titleSmall)
                            Text(
                                when {
                                    batchEntries.isEmpty() -> "Entfernt bei jedem Bild automatisch den Hintergrund"
                                    cutoutEnabledCount == batchEntries.size -> "Aktiv für alle ${batchEntries.size} Bilder"
                                    cutoutEnabledCount == 0 -> "Aus – Bilder bleiben komplett erhalten"
                                    else -> "Aktiv für $cutoutEnabledCount von ${batchEntries.size} Bildern"
                                },
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                        }
                        Switch(
                            checked = cutoutEnabledCount > 0 && cutoutEnabledCount == batchEntries.size || (batchEntries.isEmpty() && defaultAutoCutout),
                            onCheckedChange = { enabled ->
                                defaultAutoCutout = enabled
                                perImageCutout = emptyMap()
                            },
                            enabled = !isRunning
                        )
                    }

                    if (hasNonCutoutItems || !defaultAutoCutout) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Form für Bilder ohne Freistellen", fontSize = 12.sp, color = TextSecondary)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                BATCH_FALLBACK_SHAPES.forEach { shape ->
                                    FilterChip(
                                        selected = fallbackShape == shape,
                                        onClick = { if (!isRunning) fallbackShape = shape },
                                        label = { Text(shape.label, fontSize = 11.sp) }
                                    )
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Sticker-Rand ${outlineWidthPx.toInt()}px", fontSize = 12.sp, color = TextSecondary)
                        Slider(
                            value = outlineWidthPx,
                            onValueChange = { outlineWidthPx = it },
                            valueRange = 0f..22f,
                            enabled = !isRunning,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    ColorSwatchRow(
                        selectedColor = outlineColor,
                        onSelect = { if (!isRunning) outlineColor = it },
                        modifier = Modifier.horizontalScroll(rememberScrollState())
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Weicher Schlagschatten", fontSize = 13.sp)
                        Switch(checked = dropShadow, onCheckedChange = { dropShadow = it }, enabled = !isRunning)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.EmojiEmotions, null, tint = StudioAmber, modifier = Modifier.size(18.dp))
                            Text("Such-Emojis: ${searchEmojis.joinToString(" ")}", fontSize = 13.sp)
                        }
                        OutlinedButton(
                            onClick = { showEmojiPicker = true },
                            enabled = !isRunning,
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(32.dp)
                        ) {
                            Text("Ändern", fontSize = 11.sp)
                        }
                    }
                }
            }

            // Target Pack Card with Slot Awareness & Overflow Protection
            Surface(
                color = StudioSurface,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, StudioBorder, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Ziel-Pack", style = MaterialTheme.typography.titleSmall)
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        staticPacks.forEach { pack ->
                            FilterChip(
                                selected = pack.identifier == selectedPackId,
                                onClick = { if (!isRunning) selectedPackId = pack.identifier },
                                label = {
                                    Text(
                                        "${pack.name} (${pack.stickers.size}/${BatchImportPlanner.MAX_PACK_STICKERS})",
                                        fontSize = 11.sp
                                    )
                                }
                            )
                        }
                        OutlinedButton(onClick = { showCreatePack = true }, enabled = !isRunning) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(15.dp))
                            Text("Neues Pack", fontSize = 11.sp)
                        }
                    }

                    if (uris.isNotEmpty()) {
                        if (selectedPack == null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.CheckCircle, null, tint = WhatsAppGreen, modifier = Modifier.size(15.dp))
                                Text(
                                    "Erstellt automatisch ein neues Pack mit allen ${uris.size} Stickern.",
                                    fontSize = 11.sp,
                                    color = WhatsAppGreen
                                )
                            }
                        } else if (uris.size <= distribution.remainingSlotsInPrimary) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Rounded.CheckCircle, null, tint = WhatsAppGreen, modifier = Modifier.size(15.dp))
                                Text(
                                    "Alle ${uris.size} Bilder passen in „${selectedPack.name}“ (${selectedPack.stickers.size + uris.size}/${BatchImportPlanner.MAX_PACK_STICKERS}).",
                                    fontSize = 11.sp,
                                    color = WhatsAppGreen
                                )
                            }
                        } else {
                            val excess = uris.size - distribution.remainingSlotsInPrimary
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Rounded.Warning, null, tint = StudioAmber, modifier = Modifier.size(16.dp))
                                    Text(
                                        if (distribution.remainingSlotsInPrimary == 0) {
                                            "„${selectedPack.name}“ ist voll (30/30)."
                                        } else {
                                            "Nur ${distribution.remainingSlotsInPrimary} Plätze frei in „${selectedPack.name}“ ($excess über Limit)."
                                        },
                                        fontSize = 11.sp,
                                        color = StudioAmber
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Übrige $excess Bilder in neues Folge-Pack", fontSize = 12.sp, fontWeight = FontWeight.Medium)
                                        Text(
                                            if (createOverflowPack) "Es geht kein ausgewähltes Bild verloren"
                                            else "Ohne Folge-Pack werden $excess Bilder übersprungen",
                                            fontSize = 11.sp,
                                            color = TextSecondary
                                        )
                                    }
                                    Switch(
                                        checked = createOverflowPack,
                                        onCheckedChange = { createOverflowPack = it },
                                        enabled = !isRunning
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (isRunning) {
                Surface(
                    color = StudioSurface,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, WhatsAppGreen.copy(alpha = 0.5f), RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(progressLabel, style = MaterialTheme.typography.labelLarge)
                        LinearProgressIndicator(
                            progress = { if (progressTotal > 0) progressDone.toFloat() / progressTotal else 0f },
                            color = WhatsAppGreen,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                        )
                    }
                }
            }

            if (uris.size == 1 && !isRunning) {
                OutlinedButton(
                    onClick = { onOpenSingleInEditor(uris.first(), selectedPackId) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Edit, null, Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Dieses 1 Bild lieber im Einzel-Editor öffnen")
                }
            }

            val buttonLabel = when {
                uris.isEmpty() -> "Bilder auswählen"
                distribution.totalPlannedImports <= 0 -> "Ziel-Pack voll – neues Pack wählen"
                distribution.needsOverflowPack && distribution.primaryPackCount > 0 ->
                    "${distribution.totalPlannedImports} Sticker einfügen (${distribution.primaryPackCount} + ${distribution.overflowPackCount} neu)"
                distribution.needsOverflowPack && distribution.primaryPackCount == 0 ->
                    "Alle ${distribution.overflowPackCount} Sticker in neues Pack einfügen"
                distribution.skippedCount > 0 ->
                    "Erste ${distribution.primaryPackCount} von ${uris.size} Stickern einfügen"
                uris.size == 1 -> "1 Sticker einfügen"
                else -> "Alle ${uris.size} Sticker einfügen"
            }

            Button(
                onClick = {
                    val targetId = selectedPackId ?: onCreatePack("Mein Stapel-Pack", "StickerForge", false).identifier
                    selectedPackId = targetId
                    isRunning = true
                    progressDone = 0
                    progressTotal = distribution.totalPlannedImports.coerceAtLeast(1)
                    progressLabel = "Starte Mehrfach-Import…"
                    onStartBatch(
                        batchEntries,
                        targetId,
                        fallbackShape,
                        outlineWidthPx,
                        outlineColor,
                        dropShadow,
                        searchEmojis,
                        createOverflowPack,
                        { done, total, msg ->
                            progressDone = done
                            progressTotal = total
                            progressLabel = msg
                        },
                        {
                            isRunning = false
                        }
                    )
                },
                enabled = !isRunning && uris.isNotEmpty() && distribution.totalPlannedImports > 0,
                colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color(0xFF061B0E)),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Icon(if (cutoutEnabledCount > 0) Icons.Rounded.AutoAwesome else Icons.Rounded.Collections, null)
                Spacer(Modifier.width(8.dp))
                Text(buttonLabel, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }

    if (showCreatePack) {
        CreateOrEditPackDialog(
            initialAnimated = false,
            allowTypeSwitch = false,
            title = "Neues Pack für mehrere Bilder",
            onDismiss = { showCreatePack = false },
            onConfirm = { name, pub, _ ->
                showCreatePack = false
                val created = onCreatePack(name, pub, false)
                selectedPackId = created.identifier
            }
        )
    }

    if (showEmojiPicker) {
        EmojiPickerDialog(
            selectedEmojis = searchEmojis,
            title = "Standard-Emojis für alle Sticker",
            onDismiss = { showEmojiPicker = false },
            onConfirm = { emojis ->
                showEmojiPicker = false
                searchEmojis = emojis
            }
        )
    }
}

private sealed interface BatchEntryOrAddTile {
    data class ImageTile(val index: Int, val entry: BatchImportEntry) : BatchEntryOrAddTile
    data object AddMoreTile : BatchEntryOrAddTile
}

@Composable
private fun BatchImageThumbnailTile(
    index: Int,
    entry: BatchImportEntry,
    isOverflow: Boolean,
    isSkipped: Boolean,
    enabled: Boolean,
    overflowAccent: Color,
    onToggleCutout: () -> Unit,
    onRemove: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val borderColor = when {
        isSkipped -> StudioAmber
        isOverflow -> overflowAccent
        entry.autoCutout -> WhatsAppGreen.copy(alpha = 0.65f)
        else -> StudioBorder
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .border(1.2.dp, borderColor, RoundedCornerShape(12.dp))
            .alpha(if (isSkipped) 0.48f else 1f)
            .clickable(enabled = enabled, onClick = onToggleCutout)
    ) {
        CheckerboardBox(squareSize = 6.dp, modifier = Modifier.fillMaxSize()) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(entry.uri)
                    .size(256)
                    .crossfade(true)
                    .build(),
                contentDescription = "Bild ${index + 1}",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
        }

        // Top-left index or overflow pill
        Box(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(4.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(
                    when {
                        isSkipped -> StudioAmber
                        isOverflow -> overflowAccent
                        else -> Color(0xCC0C0F14)
                    }
                )
                .padding(horizontal = 5.dp, vertical = 1.dp)
        ) {
            Text(
                text = when {
                    isSkipped -> "Limit"
                    isOverflow -> "Teil 2"
                    else -> "#${index + 1}"
                },
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = if (isSkipped || isOverflow) Color(0xFF061B0E) else TextPrimary
            )
        }

        // Top-right remove button
        if (enabled) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(22.dp)
                    .clip(CircleShape)
                    .background(Color(0xCC0C0F14))
                    .clickable(onClick = onRemove)
            ) {
                Icon(
                    Icons.Rounded.Close,
                    contentDescription = "Entfernen",
                    tint = TextPrimary,
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        // Bottom-left per-image cutout mode badge
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(4.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (entry.autoCutout) WhatsAppGreen.copy(alpha = 0.90f) else Color(0xCC0C0F14))
                .padding(horizontal = 5.dp, vertical = 1.dp)
        ) {
            Text(
                text = if (entry.autoCutout) "KI" else "Original",
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                color = if (entry.autoCutout) Color(0xFF061B0E) else TextPrimary
            )
        }
    }
}
