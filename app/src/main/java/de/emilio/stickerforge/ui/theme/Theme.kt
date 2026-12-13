package de.emilio.stickerforge.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val StudioBg = Color(0xFF0C0F14)
val StudioSurface = Color(0xFF141922)
val StudioSurfaceElevated = Color(0xFF1D2430)
val StudioSurfaceHighlight = Color(0xFF263040)
val StudioBorder = Color(0xFF2A3444)

val WhatsAppGreen = Color(0xFF25D366)
val WhatsAppGreenDark = Color(0xFF128C7E)
val StudioMint = Color(0xFF5BFF95)
val StudioPurple = Color(0xFF9E7BFF)
val StudioAmber = Color(0xFFFFB74D)
val StudioCoral = Color(0xFFFF5E6C)

val TextPrimary = Color(0xFFF3F6FA)
val TextSecondary = Color(0xFF9AA5B8)
val TextMuted = Color(0xFF6B768A)

private val StickerForgeDarkColors = darkColorScheme(
    primary = WhatsAppGreen,
    onPrimary = Color(0xFF061B0E),
    primaryContainer = Color(0xFF103821),
    onPrimaryContainer = StudioMint,
    secondary = StudioPurple,
    onSecondary = Color(0xFF140B29),
    secondaryContainer = Color(0xFF271E45),
    onSecondaryContainer = Color(0xFFD9CAFF),
    tertiary = StudioAmber,
    background = StudioBg,
    onBackground = TextPrimary,
    surface = StudioSurface,
    onSurface = TextPrimary,
    surfaceVariant = StudioSurfaceElevated,
    onSurfaceVariant = TextSecondary,
    outline = StudioBorder,
    error = StudioCoral,
    onError = Color(0xFF2A0408)
)

private val StickerForgeTypography = Typography(
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 19.sp, fontWeight = FontWeight.Bold, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
    bodyMedium = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Normal),
    bodySmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal),
    labelLarge = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium)
)

@Composable
fun StickerForgeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = StickerForgeDarkColors,
        typography = StickerForgeTypography,
        content = content
    )
}
