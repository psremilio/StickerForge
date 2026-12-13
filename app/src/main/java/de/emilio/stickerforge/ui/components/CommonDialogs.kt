package de.emilio.stickerforge.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import androidx.compose.ui.platform.LocalContext
import de.emilio.stickerforge.ui.theme.StudioBorder
import de.emilio.stickerforge.ui.theme.StudioPurple
import de.emilio.stickerforge.ui.theme.StudioSurface
import de.emilio.stickerforge.ui.theme.StudioSurfaceElevated
import de.emilio.stickerforge.ui.theme.TextSecondary
import de.emilio.stickerforge.ui.theme.WhatsAppGreen
import java.io.File

val QUICK_EMOJIS = listOf(
    "😂", "🔥", "💀", "😭", "😍", "🤯", "😎", "🥳",
    "❤️", "👍", "🙏", "👀", "💯", "✨", "⚡", "🤡",
    "🥶", "🤬", "🫡", "🤝", "🫶", "😈", "🐶", "🐱",
    "🍕", "☕", "💸", "👑", "🚀", "🎉", "💪", "🫠"
)

val EDITOR_COLOR_SWATCHES = listOf(
    0xFFFFFFFF.toInt(), // White
    0xFF000000.toInt(), // Black
    0xFF25D366.toInt(), // WhatsApp Green
    0xFFFFE600.toInt(), // Meme Yellow
    0xFFFF3B30.toInt(), // Punch Red
    0xFFFF2D87.toInt(), // Hot Pink
    0xFF00E5FF.toInt(), // Electric Cyan
    0xFF9E7BFF.toInt(), // Studio Purple
    0xFFFF8A00.toInt(), // Bright Orange
    0xFF1E88E5.toInt()  // Royal Blue
)

@Composable
fun StickerFileImage(
    file: File?,
    cacheKey: String,
    modifier: Modifier = Modifier,
    contentDescription: String? = null
) {
    val context = LocalContext.current
    if (file != null && file.exists()) {
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(file)
                .memoryCacheKey(cacheKey)
                .diskCacheKey(cacheKey)
                .build(),
            contentDescription = contentDescription,
            modifier = modifier
        )
    } else {
        Box(modifier = modifier.background(StudioSurfaceElevated))
    }
}

@Composable
fun CreateOrEditPackDialog(
    initialName: String = "",
    initialPublisher: String = "StickerForge",
    initialAnimated: Boolean = false,
    allowTypeSwitch: Boolean = true,
    title: String = "Neues Sticker-Pack",
    confirmLabel: String = "Erstellen",
    onDismiss: () -> Unit,
    onConfirm: (name: String, publisher: String, animated: Boolean) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var publisher by remember { mutableStateOf(initialPublisher) }
    var animated by remember { mutableStateOf(initialAnimated) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioSurface,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { if (it.length <= 128) name = it },
                    label = { Text("Pack-Name") },
                    placeholder = { Text("z. B. Beste Memes") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = publisher,
                    onValueChange = { if (it.length <= 128) publisher = it },
                    label = { Text("Autor / Ersteller") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (allowTypeSwitch) {
                    Text(
                        "Pack-Typ (WhatsApp trennt statisch & animiert)",
                        style = MaterialTheme.typography.labelMedium,
                        color = TextSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !animated,
                            onClick = { animated = false },
                            label = { Text("Statisch") },
                            leadingIcon = { Icon(Icons.Rounded.Image, null, Modifier.size(16.dp)) },
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = animated,
                            onClick = { animated = true },
                            label = { Text("Animiert") },
                            leadingIcon = { Icon(Icons.Rounded.Animation, null, Modifier.size(16.dp)) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onConfirm(
                        name.trim().ifEmpty { if (animated) "Animierte Sticker" else "Mein Sticker-Pack" },
                        publisher.trim().ifEmpty { "StickerForge" },
                        animated
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen)
            ) {
                Text(confirmLabel)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmojiPickerDialog(
    selectedEmojis: List<String>,
    maxSelection: Int = 3,
    title: String = "Such-Emojis für WhatsApp (1–3)",
    onDismiss: () -> Unit,
    onConfirm: (List<String>) -> Unit
) {
    var current by remember { mutableStateOf(selectedEmojis.take(maxSelection)) }
    var customInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioSurface,
        title = { Text(title, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Ausgewählt:", style = MaterialTheme.typography.labelMedium, color = TextSecondary)
                    current.forEach { emoji ->
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(10.dp))
                                .background(StudioSurfaceElevated)
                                .border(1.dp, WhatsAppGreen, RoundedCornerShape(10.dp))
                                .clickable {
                                    if (current.size > 1) current = current - emoji
                                }
                                .padding(horizontal = 10.dp, vertical = 4.dp)
                        ) {
                            Text(emoji, fontSize = 20.sp)
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedTextField(
                        value = customInput,
                        onValueChange = { customInput = it },
                        placeholder = { Text("Eigenes Emoji tippen…") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            val trimmed = customInput.trim()
                            if (trimmed.isNotEmpty()) {
                                val next = (current + trimmed).distinct().takeLast(maxSelection)
                                current = next
                                customInput = ""
                            }
                        },
                        enabled = customInput.isNotBlank()
                    ) {
                        Text("+")
                    }
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    QUICK_EMOJIS.forEach { emoji ->
                        val isSel = emoji in current
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSel) WhatsAppGreen.copy(alpha = 0.22f) else StudioSurfaceElevated)
                                .border(
                                    1.dp,
                                    if (isSel) WhatsAppGreen else Color.Transparent,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable {
                                    current = if (isSel) {
                                        if (current.size > 1) current - emoji else current
                                    } else {
                                        if (current.size < maxSelection) current + emoji
                                        else current.drop(1) + emoji
                                    }
                                }
                        ) {
                            Text(emoji, fontSize = 21.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(current.ifEmpty { listOf("😀") }) },
                colors = ButtonDefaults.buttonColors(containerColor = WhatsAppGreen)
            ) {
                Text("Übernehmen")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Abbrechen") }
        }
    )
}

@Composable
fun ColorSwatchRow(
    selectedColor: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    allowNone: Boolean = false,
    isNoneSelected: Boolean = false,
    onSelectNone: (() -> Unit)? = null
) {
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (allowNone && onSelectNone != null) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(StudioSurfaceElevated)
                    .border(
                        width = if (isNoneSelected) 2.5.dp else 1.dp,
                        color = if (isNoneSelected) WhatsAppGreen else StudioBorder,
                        shape = CircleShape
                    )
                    .clickable { onSelectNone() }
            ) {
                Icon(Icons.Rounded.Close, "Kein", tint = TextSecondary, modifier = Modifier.size(16.dp))
            }
        }
        EDITOR_COLOR_SWATCHES.forEach { argb ->
            val selected = !isNoneSelected && selectedColor == argb
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(argb))
                    .border(
                        width = if (selected) 2.5.dp else 1.dp,
                        color = if (selected) WhatsAppGreen else Color.White.copy(alpha = 0.25f),
                        shape = CircleShape
                    )
                    .clickable { onSelect(argb) }
            ) {
                if (selected) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = null,
                        tint = if (argb == 0xFFFFFFFF.toInt() || argb == 0xFFFFE600.toInt() || argb == 0xFF00E5FF.toInt()) {
                            Color.Black
                        } else Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
    }
}
