package de.emilio.stickerforge.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.automirrored.rounded.DriveFileMove
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEmotions
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.emilio.stickerforge.data.StickerRepository
import de.emilio.stickerforge.model.CanvasPreviewBackdrop
import de.emilio.stickerforge.model.PackValidationResult
import de.emilio.stickerforge.model.StickerItem
import de.emilio.stickerforge.model.StickerPack
import de.emilio.stickerforge.model.WhatsAppPackStatus
import de.emilio.stickerforge.provider.WhatsAppBridge
import de.emilio.stickerforge.ui.components.CheckerboardBox
import de.emilio.stickerforge.ui.components.CreateOrEditPackDialog
import de.emilio.stickerforge.ui.components.EmojiPickerDialog
import de.emilio.stickerforge.ui.components.StickerFileImage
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PackDetailScreen(
    pack: StickerPack,
    allPacks: List<StickerPack>,
    status: WhatsAppPackStatus,
    validation: PackValidationResult,
    repository: StickerRepository,
    onBack: () -> Unit,
    onEditMeta: (String, String) -> Unit,
    onPickTrayImage: () -> Unit,
    onAddFromGallery: () -> Unit,
    onAddFromCamera: () -> Unit,
    onAddAnimatedMedia: () -> Unit,
    onAddTextSticker: () -> Unit,
    onAddBatch: () -> Unit,
    onExportWhatsApp: (targetPackage: String?) -> Unit,
    onExportBackup: () -> Unit,
    onClonePack: () -> Unit,
    onDeletePack: () -> Unit,
    onEditSticker: (StickerItem) -> Unit,
    onUpdateEmojis: (StickerItem, List<String>) -> Unit,
    onReorderSticker: (Int, Int) -> Unit,
    onDuplicateSticker: (StickerItem) -> Unit,
    onSetTrayFromSticker: (StickerItem) -> Unit,
    onMoveOrCopySticker: (StickerItem, String, Boolean) -> Unit,
    onShareSticker: (StickerItem) -> Unit,
    onDeleteSticker: (StickerItem) -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }
    var showEditMeta by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var inspectedStickerIdx by remember { mutableStateOf<Int?>(null) }
    var emojiTarget by remember { mutableStateOf<StickerItem?>(null) }
    var moveTarget by remember { mutableStateOf<Pair<StickerItem, Boolean>?>(null) } // item, isMove

    val inspectedSticker = inspectedStickerIdx?.let { pack.stickers.getOrNull(it) }
    val compatibleOtherPacks = remember(allPacks, pack) {
        allPacks.filter {
            it.identifier != pack.identifier &&
                it.animatedStickerPack == pack.animatedStickerPack &&
                it.stickers.size < 30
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
                        Text(pack.name, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Bold)
                        Text(
                            "${pack.publisher} · ${pack.stickers.size}/30 · ${if (pack.animatedStickerPack) "Animiert" else "Statisch"}",
                            fontSize = 11.sp,
                            color = TextSecondary
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showEditMeta = true }) {
                        Icon(Icons.Rounded.Edit, "Bearbeiten", tint = TextSecondary)
                    }
                    Box {
                        IconButton(onClick = { showMenu = true }) {
                            Icon(Icons.Rounded.MoreVert, "Mehr", tint = TextSecondary)
                        }
                        DropdownMenu(
                            expanded = showMenu,
                            onDismissRequest = { showMenu = false },
                            modifier = Modifier.background(StudioSurfaceElevated)
                        ) {
                            DropdownMenuItem(
                                text = { Text("Eigenes Tray-Icon wählen") },
                                leadingIcon = { Icon(Icons.Rounded.Image, null) },
                                onClick = {
                                    showMenu = false
                                    onPickTrayImage()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Als .wastickers sichern/teilen") },
                                leadingIcon = { Icon(Icons.Rounded.FileDownload, null) },
                                onClick = {
                                    showMenu = false
                                    onExportBackup()
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Pack klonen (neue ID)") },
                                leadingIcon = { Icon(Icons.Rounded.ContentCopy, null) },
                                onClick = {
                                    showMenu = false
                                    onClonePack()
                                }
                            )
                            HorizontalDivider(color = StudioBorder)
                            DropdownMenuItem(
                                text = { Text("Pack löschen", color = StudioCoral) },
                                leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = StudioCoral) },
                                onClick = {
                                    showMenu = false
                                    showDeleteConfirm = true
                                }
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
        LazyVerticalGrid(
            columns = GridCells.Fixed(3),
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header Card: Tray + Compliance + WhatsApp / WA Business Export Buttons
            item(span = { GridItemSpan(3) }) {
                Surface(
                    color = StudioSurface,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, StudioBorder, RoundedCornerShape(18.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .border(1.5.dp, WhatsAppGreen.copy(alpha = 0.5f), RoundedCornerShape(14.dp))
                                    .clickable { onPickTrayImage() }
                            ) {
                                CheckerboardBox(squareSize = 6.dp, modifier = Modifier.fillMaxSize()) {
                                    StickerFileImage(
                                        file = repository.getAssetFile(pack.identifier, pack.trayImageFile),
                                        cacheKey = "${pack.identifier}_${pack.trayImageFile}_${pack.imageDataVersion}",
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(4.dp)
                                    )
                                }
                            }

                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                if (validation.isValid) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Icon(Icons.Rounded.CheckCircle, null, tint = WhatsAppGreen, modifier = Modifier.size(16.dp))
                                        Text("Bereit für WhatsApp (v${pack.imageDataVersion})", style = MaterialTheme.typography.labelLarge, color = WhatsAppGreen)
                                    }
                                    Text(
                                        "Alle ${pack.stickers.size} Sticker erfüllen 512×512 px & Größenlimit.",
                                        fontSize = 11.sp,
                                        color = TextSecondary
                                    )
                                } else {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                                        Icon(Icons.Rounded.Warning, null, tint = StudioAmber, modifier = Modifier.size(16.dp))
                                        Text("Noch nicht exportbereit", style = MaterialTheme.typography.labelLarge, color = StudioAmber)
                                    }
                                    Text(
                                        validation.issues.firstOrNull().orEmpty(),
                                        fontSize = 11.sp,
                                        color = TextSecondary
                                    )
                                }
                                Text(
                                    "Tippe aufs Symbol links für ein eigenes Tray-Icon.",
                                    fontSize = 10.sp,
                                    color = TextSecondary.copy(alpha = 0.7f)
                                )
                            }
                        }

                        if (pack.stickers.size < 3) {
                            LinearProgressIndicator(
                                progress = { (pack.stickers.size / 3f).coerceIn(0f, 1f) },
                                color = if (pack.animatedStickerPack) StudioPurple else WhatsAppGreen,
                                trackColor = StudioSurfaceElevated,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(CircleShape)
                            )
                        }

                        // Export buttons for WhatsApp & WhatsApp Business!
                        if (status.consumerInstalled && status.businessInstalled) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    onClick = { onExportWhatsApp(WhatsAppBridge.PACKAGE_WHATSAPP) },
                                    enabled = validation.isValid,
                                    colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color(0xFF061B0E)),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        if (status.addedToConsumer) Icons.Rounded.Refresh else Icons.AutoMirrored.Rounded.Send,
                                        null,
                                        Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        if (status.addedToConsumer) "WA Update" else "WhatsApp",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onExportWhatsApp(WhatsAppBridge.PACKAGE_WHATSAPP_BUSINESS) },
                                    enabled = validation.isValid,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        if (status.addedToBusiness) Icons.Rounded.Refresh else Icons.AutoMirrored.Rounded.Send,
                                        null,
                                        Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        if (status.addedToBusiness) "Business ✓" else "WA Business",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        } else {
                            Button(
                                onClick = { onExportWhatsApp(null) },
                                enabled = validation.isValid,
                                colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color(0xFF061B0E)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(
                                    if (status.addedAnywhere) Icons.Rounded.Refresh else Icons.AutoMirrored.Rounded.Send,
                                    null,
                                    Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    when {
                                        !validation.isValid -> "Noch ${maxOf(0, 3 - pack.stickers.size)} Sticker hinzufügen"
                                        pack.hasUnpushedChanges -> "In WhatsApp aktualisieren (v${pack.imageDataVersion})"
                                        status.addedAnywhere -> "Erneut an WhatsApp senden"
                                        else -> "Zu WhatsApp hinzufügen"
                                    },
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Add Stickers Quick Strip
            if (pack.stickers.size < 30) {
                item(span = { GridItemSpan(3) }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        if (pack.animatedStickerPack) {
                            OutlinedButton(
                                onClick = onAddAnimatedMedia,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(vertical = 10.dp)
                            ) {
                                Icon(Icons.Rounded.Animation, null, Modifier.size(17.dp), tint = StudioPurple)
                                Spacer(Modifier.width(6.dp))
                                Text("+ Video / GIF / Foto animieren", fontSize = 12.sp)
                            }
                        } else {
                            OutlinedButton(
                                onClick = onAddFromGallery,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Rounded.PhotoLibrary, null, Modifier.size(15.dp), tint = WhatsAppGreen)
                                Spacer(Modifier.width(3.dp))
                                Text("Fotos", fontSize = 11.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = onAddFromCamera,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Rounded.CameraAlt, null, Modifier.size(15.dp), tint = TextPrimary)
                                Spacer(Modifier.width(3.dp))
                                Text("Kamera", fontSize = 11.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = onAddTextSticker,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Rounded.TextFields, null, Modifier.size(15.dp), tint = StudioAmber)
                                Spacer(Modifier.width(3.dp))
                                Text("Text", fontSize = 11.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                            OutlinedButton(
                                onClick = onAddBatch,
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 10.dp)
                            ) {
                                Icon(Icons.Rounded.Collections, null, Modifier.size(15.dp), tint = Color(0xFF38BDF8))
                                Spacer(Modifier.width(3.dp))
                                Text("Mehrere", fontSize = 11.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }

            if (pack.stickers.isEmpty()) {
                item(span = { GridItemSpan(3) }) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 28.dp)
                    ) {
                        Text(
                            if (pack.animatedStickerPack) {
                                "Noch leer – füge oben dein erstes Video oder GIF hinzu!"
                            } else {
                                "Noch leer – wähle oben ein oder mehrere Bilder gleichzeitig aus!"
                            },
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodyMedium
                        )
                        if (!pack.animatedStickerPack) {
                            OutlinedButton(onClick = onAddBatch) {
                                Icon(Icons.Rounded.Collections, null, Modifier.size(17.dp), tint = Color(0xFF38BDF8))
                                Spacer(Modifier.width(6.dp))
                                Text("Mehrere Bilder auf einmal wählen")
                            }
                        }
                    }
                }
            } else {
                itemsIndexed(pack.stickers, key = { _, item -> item.id }) { index, sticker ->
                    Surface(
                        color = StudioSurface,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .aspectRatio(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .border(1.dp, StudioBorder, RoundedCornerShape(14.dp))
                            .clickable { inspectedStickerIdx = index }
                    ) {
                        CheckerboardBox(squareSize = 7.dp, modifier = Modifier.fillMaxSize()) {
                            StickerFileImage(
                                file = repository.getAssetFile(pack.identifier, sticker.imageFileName),
                                cacheKey = "${pack.identifier}_${sticker.imageFileName}",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(8.dp)
                            )
                            // Emoji pill bottom-left
                            Box(
                                modifier = Modifier
                                    .align(Alignment.BottomStart)
                                    .padding(4.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xBB0C0F14))
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Text(sticker.emojis.joinToString(""), fontSize = 10.sp)
                            }
                            // KB badge top-right
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .padding(4.dp)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(Color(0xBB0C0F14))
                                    .padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    "${maxOf(1, sticker.fileSizeBytes / 1024)}KB",
                                    fontSize = 9.sp,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    // Sticker Inspector Bottom Sheet
    if (inspectedSticker != null && inspectedStickerIdx != null) {
        val currentIdx = inspectedStickerIdx!!
        var previewBackdrop by remember { mutableStateOf(CanvasPreviewBackdrop.WHATSAPP_DARK) }

        ModalBottomSheet(
            onDismissRequest = { inspectedStickerIdx = null },
            containerColor = StudioSurface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Sticker #${currentIdx + 1} · ${maxOf(1, inspectedSticker.fileSizeBytes / 1024)} KB",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        CanvasPreviewBackdrop.entries.forEach { bg ->
                            FilterChip(
                                selected = previewBackdrop == bg,
                                onClick = { previewBackdrop = bg },
                                label = { Text(bg.label, fontSize = 10.sp) }
                            )
                        }
                    }
                }

                StickerPreviewBackdrop(
                    backdrop = previewBackdrop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(210.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .border(1.dp, StudioBorder, RoundedCornerShape(16.dp))
                ) {
                    StickerFileImage(
                        file = repository.getAssetFile(pack.identifier, inspectedSticker.imageFileName),
                        cacheKey = "${pack.identifier}_${inspectedSticker.imageFileName}",
                        modifier = Modifier
                            .size(164.dp)
                            .align(Alignment.Center)
                    )
                }

                // Reorder + Primary Actions
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            onReorderSticker(currentIdx, currentIdx - 1)
                            inspectedStickerIdx = currentIdx - 1
                        },
                        enabled = currentIdx > 0,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Vor", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            onReorderSticker(currentIdx, currentIdx + 1)
                            inspectedStickerIdx = currentIdx + 1
                        },
                        enabled = currentIdx < pack.stickers.lastIndex,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Zurück", fontSize = 12.sp)
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, Modifier.size(16.dp))
                    }
                    if (!pack.animatedStickerPack) {
                        Button(
                            onClick = {
                                val target = inspectedSticker
                                inspectedStickerIdx = null
                                onEditSticker(target)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color(0xFF061B0E)),
                            modifier = Modifier.weight(1.3f)
                        ) {
                            Icon(Icons.Rounded.Edit, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Editor", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            emojiTarget = inspectedSticker
                            inspectedStickerIdx = null
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.EmojiEmotions, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(inspectedSticker.emojis.joinToString(""), fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            onSetTrayFromSticker(inspectedSticker)
                            inspectedStickerIdx = null
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Star, null, Modifier.size(16.dp), tint = StudioAmber)
                        Spacer(Modifier.width(4.dp))
                        Text("Als Symbol", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            onShareSticker(inspectedSticker)
                            inspectedStickerIdx = null
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Share, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Teilen", fontSize = 12.sp)
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = {
                            onDuplicateSticker(inspectedSticker)
                            inspectedStickerIdx = null
                        },
                        enabled = pack.stickers.size < 30,
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Duplizieren", fontSize = 12.sp)
                    }
                    if (compatibleOtherPacks.isNotEmpty()) {
                        OutlinedButton(
                            onClick = {
                                moveTarget = Pair(inspectedSticker, true)
                                inspectedStickerIdx = null
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.AutoMirrored.Rounded.DriveFileMove, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Verschieben", fontSize = 12.sp)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            val target = inspectedSticker
                            inspectedStickerIdx = null
                            onDeleteSticker(target)
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StudioCoral),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Delete, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Löschen", fontSize = 12.sp)
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
        }
    }

    if (showEditMeta) {
        CreateOrEditPackDialog(
            initialName = pack.name,
            initialPublisher = pack.publisher,
            initialAnimated = pack.animatedStickerPack,
            allowTypeSwitch = false,
            title = "Pack bearbeiten",
            confirmLabel = "Speichern",
            onDismiss = { showEditMeta = false },
            onConfirm = { name, pub, _ ->
                showEditMeta = false
                onEditMeta(name, pub)
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            containerColor = StudioSurface,
            title = { Text("Pack „${pack.name}“ löschen?") },
            text = { Text("Alle ${pack.stickers.size} Sticker in diesem Pack werden dauerhaft entfernt.") },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeletePack()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioCoral)
                ) { Text("Löschen") }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Abbrechen") }
            }
        )
    }

    emojiTarget?.let { item ->
        EmojiPickerDialog(
            selectedEmojis = item.emojis,
            onDismiss = { emojiTarget = null },
            onConfirm = { emojis ->
                emojiTarget = null
                onUpdateEmojis(item, emojis)
            }
        )
    }

    moveTarget?.let { (item, _) ->
        var isMove by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { moveTarget = null },
            containerColor = StudioSurface,
            title = { Text("In anderes Pack übertragen") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = isMove, onClick = { isMove = true }, label = { Text("Verschieben") })
                        FilterChip(selected = !isMove, onClick = { isMove = false }, label = { Text("Kopieren") })
                    }
                    compatibleOtherPacks.forEach { targetPack ->
                        Surface(
                            color = StudioSurfaceElevated,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    moveTarget = null
                                    onMoveOrCopySticker(item, targetPack.identifier, isMove)
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(targetPack.name, fontWeight = FontWeight.SemiBold)
                                Text("${targetPack.stickers.size}/30", color = TextSecondary, fontSize = 12.sp)
                            }
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { moveTarget = null }) { Text("Abbrechen") } }
        )
    }
}
