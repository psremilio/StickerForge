package de.emilio.stickerforge.ui.screens

import android.graphics.Color as AndroidColor
import android.net.Uri
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Collections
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.emilio.stickerforge.model.StickerPack
import de.emilio.stickerforge.ui.components.ColorSwatchRow
import de.emilio.stickerforge.ui.components.CreateOrEditPackDialog
import de.emilio.stickerforge.ui.theme.StudioBg
import de.emilio.stickerforge.ui.theme.StudioBorder
import de.emilio.stickerforge.ui.theme.StudioSurface
import de.emilio.stickerforge.ui.theme.TextSecondary
import de.emilio.stickerforge.ui.theme.WhatsAppGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatchImportScreen(
    uris: List<Uri>,
    initialTargetPackId: String?,
    staticPacks: List<StickerPack>,
    onBack: () -> Unit,
    onCreatePack: (String, String, Boolean) -> StickerPack,
    onStartBatch: (
        uris: List<Uri>,
        packId: String,
        autoCutout: Boolean,
        outlineWidthPx: Float,
        outlineColor: Int,
        dropShadow: Boolean,
        onProgress: (Int, Int, String) -> Unit,
        onFinished: (String) -> Unit
    ) -> Unit
) {
    var autoCutout by remember { mutableStateOf(true) }
    var outlineWidthPx by remember { mutableFloatStateOf(10f) }
    var outlineColor by remember { mutableIntStateOf(AndroidColor.WHITE) }
    var dropShadow by remember { mutableStateOf(true) }
    var selectedPackId by remember {
        mutableStateOf(
            initialTargetPackId ?: staticPacks.firstOrNull { it.stickers.size < 30 }?.identifier
        )
    }
    var showCreatePack by remember { mutableStateOf(false) }

    var isRunning by remember { mutableStateOf(false) }
    var progressDone by remember { mutableIntStateOf(0) }
    var progressTotal by remember { mutableIntStateOf(uris.size) }
    var progressLabel by remember { mutableStateOf("") }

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
                        Text("Stapel-Import (${uris.size} Bilder)", fontWeight = FontWeight.Bold)
                        Text("Erstellt automatisch 512×512 WebP Sticker", fontSize = 11.sp, color = TextSecondary)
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
                            Text("Entfernt bei jedem Bild automatisch den Hintergrund", fontSize = 11.sp, color = TextSecondary)
                        }
                        Switch(checked = autoCutout, onCheckedChange = { autoCutout = it }, enabled = !isRunning)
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
                }
            }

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
                        staticPacks.filter { it.stickers.size < 30 }.forEach { pack ->
                            FilterChip(
                                selected = pack.identifier == selectedPackId,
                                onClick = { if (!isRunning) selectedPackId = pack.identifier },
                                label = { Text("${pack.name} (${pack.stickers.size}/30)", fontSize = 11.sp) }
                            )
                        }
                        OutlinedButton(onClick = { showCreatePack = true }, enabled = !isRunning) {
                            Icon(Icons.Rounded.Add, null, Modifier.size(15.dp))
                            Text("Neues Pack", fontSize = 11.sp)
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
                            modifier = Modifier.fillMaxWidth().height(8.dp)
                        )
                    }
                }
            }

            Button(
                onClick = {
                    val targetId = selectedPackId ?: onCreatePack("Mein Stapel-Pack", "StickerForge", false).identifier
                    selectedPackId = targetId
                    isRunning = true
                    onStartBatch(
                        uris,
                        targetId,
                        autoCutout,
                        outlineWidthPx,
                        outlineColor,
                        dropShadow,
                        { done, total, msg ->
                            progressDone = done
                            progressTotal = total
                            progressLabel = msg
                        },
                        { finishedPackId ->
                            isRunning = false
                            // Caller navigates to pack detail
                        }
                    )
                },
                enabled = !isRunning && uris.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen, contentColor = Color(0xFF061B0E)),
                modifier = Modifier.fillMaxWidth().height(52.dp)
            ) {
                Icon(if (autoCutout) Icons.Rounded.AutoAwesome else Icons.Rounded.Collections, null)
                Spacer(Modifier.width(8.dp))
                Text("Alle ${uris.size} Sticker erstellen", fontWeight = FontWeight.Bold)
            }
        }
    }

    if (showCreatePack) {
        CreateOrEditPackDialog(
            initialAnimated = false,
            allowTypeSwitch = false,
            title = "Neues Pack für Stapel",
            onDismiss = { showCreatePack = false },
            onConfirm = { name, pub, _ ->
                showCreatePack = false
                val created = onCreatePack(name, pub, false)
                selectedPackId = created.identifier
            }
        )
    }
}
