package de.emilio.stickerforge.model

import java.util.UUID

data class StickerItem(
    val id: String = UUID.randomUUID().toString().replace("-", "").take(12),
    val imageFileName: String,
    val emojis: List<String> = listOf("😀"),
    val accessibilityText: String = "",
    val fileSizeBytes: Long = 0L,
    val isAnimated: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

data class StickerPack(
    val identifier: String,
    val name: String,
    val publisher: String = "StickerForge",
    val trayImageFile: String = "tray.png",
    val imageDataVersion: String = "1",
    val animatedStickerPack: Boolean = false,
    val stickers: List<StickerItem> = emptyList(),
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val lastExportedVersion: String? = null
) {
    val hasUnpushedChanges: Boolean
        get() = lastExportedVersion != null && lastExportedVersion != imageDataVersion
}

data class WhatsAppPackStatus(
    val consumerInstalled: Boolean = false,
    val businessInstalled: Boolean = false,
    val addedToConsumer: Boolean = false,
    val addedToBusiness: Boolean = false
) {
    val anyInstalled: Boolean get() = consumerInstalled || businessInstalled
    val addedAnywhere: Boolean get() = addedToConsumer || addedToBusiness
}

data class PackValidationResult(
    val isValid: Boolean,
    val issues: List<String> = emptyList(),
    val warnings: List<String> = emptyList()
)

enum class TextFontStyle(val label: String) {
    MEME_IMPACT("Meme"),
    MODERN_BOLD("Modern"),
    HEAVY_CAPS("Plakat"),
    HANDWRITING("Handschrift"),
    RETRO_MONO("Mono"),
    SERIF_EDITORIAL("Serif")
}

data class TextLayer(
    val id: String = UUID.randomUUID().toString().take(8),
    val text: String = "TEXT",
    val fontStyle: TextFontStyle = TextFontStyle.MEME_IMPACT,
    val textColor: Int = 0xFFFFFFFF.toInt(),
    val strokeColor: Int = 0xFF000000.toInt(),
    val strokeWidth: Float = 8f,
    val backgroundColor: Int? = null,
    val hasShadow: Boolean = true,
    val x: Float = 0.5f,
    val y: Float = 0.80f,
    val scale: Float = 1.0f,
    val rotationDeg: Float = 0f,
    val alignment: Int = 0 // -1 = left, 0 = center, 1 = right
)

data class EmojiLayer(
    val id: String = UUID.randomUUID().toString().take(8),
    val emoji: String,
    val x: Float = 0.5f,
    val y: Float = 0.25f,
    val scale: Float = 1.0f,
    val rotationDeg: Float = 0f
)

data class DoodleStroke(
    val points: List<Pair<Float, Float>>,
    val color: Int,
    val widthNorm: Float // normalized against 512px canvas
)

enum class CutoutShape(val label: String) {
    NONE("Original"),
    ROUNDED_SQUARE("Abgerundet"),
    CIRCLE("Kreis"),
    SQUARE("Quadrat"),
    HEART("Herz"),
    STAR("Stern"),
    SPEECH_BUBBLE("Sprechblase")
}

enum class CanvasPreviewBackdrop(val label: String) {
    CHECKERBOARD("Transparent"),
    WHATSAPP_DARK("WA Dunkel"),
    WHATSAPP_LIGHT("WA Hell")
}

enum class PhotoMotionPreset(val label: String) {
    WOBBLE("Wackeln"),
    PULSE("Puls"),
    BOUNCE("Hüpfen"),
    SPIN("Drehen"),
    DRAMATIC_ZOOM("Zoom"),
    SHAKE("Vibe-Shake"),
    RAINBOW_BORDER("Neon-Rand")
}

enum class EditorToolMode(val label: String) {
    SELECT("Verschieben"),
    MAGIC_WAND("Zauberstab"),
    LASSO_KEEP("Lasso Behalten"),
    LASSO_REMOVE("Lasso Weg"),
    ERASER("Radierer"),
    RESTORE("Herstellen"),
    DOODLE("Malen")
}

enum class MlKitModelState {
    UNKNOWN,
    CHECKING,
    DOWNLOADING,
    READY,
    UNAVAILABLE_USING_FALLBACK
}
