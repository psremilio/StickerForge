package de.emilio.stickerforge.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.emilio.stickerforge.model.CanvasPreviewBackdrop
import kotlin.math.ceil

@Composable
fun CheckerboardBox(
    modifier: Modifier = Modifier,
    squareSize: Dp = 10.dp,
    lightColor: Color = Color(0xFF232A36),
    darkColor: Color = Color(0xFF191F29),
    content: @Composable BoxScope.() -> Unit
) {
    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val sq = squareSize.toPx().coerceAtLeast(4f)
            val cols = ceil(size.width / sq).toInt()
            val rows = ceil(size.height / sq).toInt()
            drawRect(color = darkColor)
            for (r in 0 until rows) {
                for (c in 0 until cols) {
                    if ((r + c) % 2 == 0) {
                        drawRect(
                            color = lightColor,
                            topLeft = Offset(c * sq, r * sq),
                            size = Size(sq, sq)
                        )
                    }
                }
            }
        }
        content()
    }
}

/**
 * Renders either the Photoshop-style transparency grid OR a realistic
 * WhatsApp Dark / Light chat wall so you immediately see how borders & text
 * read inside real WhatsApp chats!
 */
@Composable
fun StickerPreviewBackdrop(
    backdrop: CanvasPreviewBackdrop,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    when (backdrop) {
        CanvasPreviewBackdrop.CHECKERBOARD -> {
            CheckerboardBox(modifier = modifier, content = content)
        }
        CanvasPreviewBackdrop.WHATSAPP_DARK -> {
            Box(modifier = modifier.background(Color(0xFF0B141A))) {
                WhatsAppChatMockHeader(dark = true)
                content()
                WhatsAppChatMockTimestamp(dark = true, modifier = Modifier.align(Alignment.BottomEnd))
            }
        }
        CanvasPreviewBackdrop.WHATSAPP_LIGHT -> {
            Box(modifier = modifier.background(Color(0xFFEFEAE2))) {
                WhatsAppChatMockHeader(dark = false)
                content()
                WhatsAppChatMockTimestamp(dark = false, modifier = Modifier.align(Alignment.BottomEnd))
            }
        }
    }
}

@Composable
private fun WhatsAppChatMockHeader(dark: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.Start
    ) {
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 12.dp, bottomEnd = 12.dp, bottomStart = 12.dp))
                .background(if (dark) Color(0xFF202C33) else Color(0xFFFFFFFF))
                .padding(horizontal = 10.dp, vertical = 5.dp)
        ) {
            Text(
                text = "Wie sieht der Sticker im Chat aus? 👀",
                fontSize = 11.sp,
                color = if (dark) Color(0xFFE9EDEF) else Color(0xFF111B21)
            )
        }
    }
}

@Composable
private fun WhatsAppChatMockTimestamp(dark: Boolean, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .padding(10.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (dark) Color(0xAA1F2C34) else Color(0xCCFFFFFF))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = "11:42 ✓✓",
            fontSize = 10.sp,
            color = if (dark) Color(0xFF53BDEB) else Color(0xFF1D88E5)
        )
    }
}
