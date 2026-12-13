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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.TextFields
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.emilio.stickerforge.data.StickerRepository
import de.emilio.stickerforge.model.MlKitModelState
import de.emilio.stickerforge.model.StickerPack
import de.emilio.stickerforge.model.WhatsAppPackStatus
import de.emilio.stickerforge.ui.components.CheckerboardBox
import de.emilio.stickerforge.ui.components.CreateOrEditPackDialog
import de.emilio.stickerforge.ui.components.StickerFileImage
import de.emilio.stickerforge.ui.theme.StudioAmber
import de.emilio.stickerforge.ui.theme.StudioBg
import de.emilio.stickerforge.ui.theme.StudioBorder
import de.emilio.stickerforge.ui.theme.StudioMint
import de.emilio.stickerforge.ui.theme.StudioPurple
import de.emilio.stickerforge.ui.theme.StudioSurface
import de.emilio.stickerforge.ui.theme.StudioSurfaceElevated
import de.emilio.stickerforge.ui.theme.TextMuted
import de.emilio.stickerforge.ui.theme.TextPrimary
import de.emilio.stickerforge.ui.theme.TextSecondary
import de.emilio.stickerforge.ui.theme.WhatsAppGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    packs: List<StickerPack>,
    statuses: Map<String, WhatsAppPackStatus>,
    mlKitState: MlKitModelState,
    repository: StickerRepository,
    onPickPhoto: () -> Unit,
    onPickAnimatedMedia: () -> Unit,
    onCreateTextSticker: () -> Unit,
    onBatchImport: () -> Unit,
    onImportBackup: () -> Unit,
    onCreatePack: (name: String, publisher: String, animated: Boolean) -> Unit,
    onOpenPack: (String) -> Unit,
    onExportPack: (StickerPack) -> Unit
) {
    var showCreatePack by remember { mutableStateOf(false) }
    var filterTab by remember { mutableIntStateOf(0) } // 0=All, 1=Static, 2=Animated

    val filteredPacks = remember(packs, filterTab) {
        when (filterTab) {
            1 -> packs.filter { !it.animatedStickerPack }
            2 -> packs.filter { it.animatedStickerPack }
            else -> packs
        }
    }

    Scaffold(
        containerColor = StudioBg,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = StudioBg),
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Brush.linearGradient(listOf(WhatsAppGreen, StudioMint)))
                        ) {
                            Icon(Icons.Rounded.AutoAwesome, null, tint = Color(0xFF071B10), modifier = Modifier.size(20.dp))
                        }
                        Column {
                            Text("StickerForge", fontWeight = FontWeight.ExtraBold, fontSize = 19.sp)
                            Text(
                                "100 % lokal · Keine Werbung · WhatsApp & Business",
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                        }
                    }
                },
                actions = {
                    IconButton(onClick = onImportBackup) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = "Pack importieren", tint = TextSecondary)
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showCreatePack = true },
                containerColor = WhatsAppGreen,
                contentColor = Color(0xFF061B0E)
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Neues Pack")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 92.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Quick Studio Action Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        StudioQuickActionCard(
                            title = "Foto-Sticker",
                            subtitle = "KI-Freistellen & Rand",
                            icon = Icons.Rounded.AutoAwesome,
                            accent = WhatsAppGreen,
                            onClick = onPickPhoto,
                            modifier = Modifier.weight(1f)
                        )
                        StudioQuickActionCard(
                            title = "Animiert",
                            subtitle = "Video, GIF & Motion",
                            icon = Icons.Rounded.Animation,
                            accent = StudioPurple,
                            onClick = onPickAnimatedMedia,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        StudioQuickActionCard(
                            title = "Text-Sticker",
                            subtitle = "Meme, Bubble & Neon",
                            icon = Icons.Rounded.TextFields,
                            accent = StudioAmber,
                            onClick = onCreateTextSticker,
                            modifier = Modifier.weight(1f)
                        )
                        StudioQuickActionCard(
                            title = "Stapel (3–30)",
                            subtitle = "Ganzes Pack auf einmal",
                            icon = Icons.Rounded.Collections,
                            accent = Color(0xFF38BDF8),
                            onClick = onBatchImport,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Compact AI Cutout readiness indicator (only shown if actively downloading)
            if (mlKitState == MlKitModelState.DOWNLOADING) {
                item {
                    Surface(
                        color = StudioSurface,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.Download, null, tint = WhatsAppGreen, modifier = Modifier.size(18.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Universal-KI-Freisteller wird geladen…", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    "Offline-Personen-KI, Zauberstab & Lasso sind sofort nutzbar.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            // Section header + filter chips
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Deine Packs (${packs.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Alle", "Statisch", "Animiert").forEachIndexed { idx, label ->
                            FilterChip(
                                selected = filterTab == idx,
                                onClick = { filterTab = idx },
                                label = { Text(label, fontSize = 12.sp) }
                            )
                        }
                    }
                }
            }

            if (filteredPacks.isEmpty()) {
                item {
                    Surface(
                        color = StudioSurface,
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, StudioBorder, RoundedCornerShape(18.dp))
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Rounded.PhotoLibrary, null, tint = TextMuted, modifier = Modifier.size(42.dp))
                            Text("Noch keine Sticker-Packs", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "Tippe oben auf Foto-Sticker, Animiert oder Text-Sticker – oder erstelle direkt ein neues Pack. Du kannst Bilder & Videos auch direkt aus deiner Galerie an StickerForge teilen!",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                            Spacer(Modifier.height(4.dp))
                            Button(
                                onClick = { showCreatePack = true },
                                colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen)
                            ) {
                                Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Erstes Pack anlegen")
                            }
                        }
                    }
                }
            } else {
                items(filteredPacks, key = { it.identifier }) { pack ->
                    PackSummaryCard(
                        pack = pack,
                        status = statuses[pack.identifier] ?: WhatsAppPackStatus(),
                        repository = repository,
                        onClick = { onOpenPack(pack.identifier) },
                        onExport = { onExportPack(pack) }
                    )
                }
            }
        }
    }

    if (showCreatePack) {
        CreateOrEditPackDialog(
            onDismiss = { showCreatePack = false },
            onConfirm = { name, pub, anim ->
                showCreatePack = false
                onCreatePack(name, pub, anim)
            }
        )
    }
}

@Composable
private fun StudioQuickActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = StudioSurface,
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, accent.copy(alpha = 0.30f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(accent.copy(alpha = 0.16f))
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(21.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(subtitle, fontSize = 11.sp, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun PackSummaryCard(
    pack: StickerPack,
    status: WhatsAppPackStatus,
    repository: StickerRepository,
    onClick: () -> Unit,
    onExport: () -> Unit
) {
    val isReady = pack.stickers.size >= 3
    val badgeColor = if (pack.animatedStickerPack) StudioPurple else WhatsAppGreen

    Surface(
        color = StudioSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, StudioBorder, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                CheckerboardBox(
                    squareSize = 6.dp,
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .border(1.dp, StudioBorder, RoundedCornerShape(12.dp))
                ) {
                    StickerFileImage(
                        file = repository.getAssetFile(pack.identifier, pack.trayImageFile),
                        cacheKey = "${pack.identifier}_${pack.trayImageFile}_${pack.imageDataVersion}",
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(3.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            pack.name,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false)
                        )
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .background(badgeColor.copy(alpha = 0.16f))
                                .padding(horizontal = 6.dp, vertical = 2.dp)
                        ) {
                            Text(
                                if (pack.animatedStickerPack) "ANIMIERT" else "STATISCH",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = badgeColor
                            )
                        }
                    }
                    Text(
                        "${pack.publisher} · ${pack.stickers.size}/30 Sticker",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary
                    )
                }

                if (isReady) {
                    Button(
                        onClick = onExport,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (status.addedAnywhere && !pack.hasUnpushedChanges) {
                                StudioSurfaceElevated
                            } else WhatsAppGreen,
                            contentColor = if (status.addedAnywhere && !pack.hasUnpushedChanges) {
                                WhatsAppGreen
                            } else Color(0xFF061B0E)
                        ),
                        modifier = Modifier.height(34.dp)
                    ) {
                        Icon(
                            when {
                                pack.hasUnpushedChanges -> Icons.Rounded.Refresh
                                status.addedAnywhere -> Icons.Rounded.CheckCircle
                                else -> Icons.AutoMirrored.Rounded.Send
                            },
                            contentDescription = null,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            when {
                                pack.hasUnpushedChanges -> "Update"
                                status.addedAnywhere -> "In WA ✓"
                                else -> "WhatsApp"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }

            // Sticker thumbnail strip (up to 5 live previews)
            if (pack.stickers.isNotEmpty()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    pack.stickers.take(5).forEach { st ->
                        CheckerboardBox(
                            squareSize = 6.dp,
                            modifier = Modifier
                                .weight(1f)
                                .height(58.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, StudioBorder.copy(alpha = 0.7f), RoundedCornerShape(10.dp))
                        ) {
                            StickerFileImage(
                                file = repository.getAssetFile(pack.identifier, st.imageFileName),
                                cacheKey = "${pack.identifier}_${st.imageFileName}",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(4.dp)
                            )
                        }
                    }
                    val emptySlots = (5 - pack.stickers.size).coerceAtLeast(0)
                    repeat(emptySlots) {
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(58.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(StudioSurfaceElevated.copy(alpha = 0.45f))
                        )
                    }
                }
            }

            // Progress bar if < 3 stickers
            if (!isReady) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    LinearProgressIndicator(
                        progress = { (pack.stickers.size / 3f).coerceIn(0f, 1f) },
                        color = badgeColor,
                        trackColor = StudioSurfaceElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(5.dp)
                            .clip(CircleShape)
                    )
                    Text(
                        "Noch ${3 - pack.stickers.size} Sticker nötig (WhatsApp-Minimum: 3)",
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                }
            } else if (status.addedToConsumer || status.addedToBusiness) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (status.addedToConsumer) {
                        Text("✓ WhatsApp", fontSize = 11.sp, color = WhatsAppGreen, fontWeight = FontWeight.Medium)
                    }
                    if (status.addedToBusiness) {
                        Text("✓ WA Business", fontSize = 11.sp, color = WhatsAppGreen, fontWeight = FontWeight.Medium)
                    }
                    if (pack.hasUnpushedChanges) {
                        Text("• Änderungen noch nicht synchronisiert", fontSize = 11.sp, color = StudioAmber)
                    }
                }
            }
        }
    }
}
