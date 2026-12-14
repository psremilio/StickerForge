# StickerForge

An offline-first, ad-free Android app for creating static, text, and animated WhatsApp sticker packs directly on-device. Built with Kotlin and Jetpack Compose.

## Features

- **On-device AI background cutout**: Subject segmentation via Google ML Kit (people, pets, products, objects) with a bundled offline selfie segmentation fallback, plus manual shape crops and outlines.
- **Static sticker editor**: Combine cutout subjects, borders/outlines, text layers, emoji overlays, and freehand doodles with real-time checkerboard transparency preview.
- **Animated sticker engine**: Turn GIFs, short videos, or static photos (via built-in motion presets) into WhatsApp-compliant animated WebP stickers (`512x512`, `<= 500 KB`, clamped frame timings) using a pure-Kotlin RIFF/VP8X `AnimatedWebpMuxer`.
- **Multi-image selection & batch import**: Pick one or up to 30 gallery images in a single flow (1 photo opens the full editor; 2–30 photos open the batch studio with thumbnail previews, add-more from other folders, per-image AI cutout toggle, shape crop for non-cutout images, custom search emojis, and automatic overflow pack creation beyond WhatsApp's 30-sticker pack limit).
- **Text stickers**: Create bold typography, bubble, and neon stickers quickly on-device.
- **Direct WhatsApp & WhatsApp Business export**: Integrates via the official WhatsApp `ContentProvider` (`com.whatsapp.sticker.READ`) and supports direct Android Share intents from Gallery, Photos, Browser, or Telegram.
- **Portable `.wastickers` backups**: Export and re-import complete sticker packs locally without cloud accounts, ads, or subscriptions.

## Architecture Overview

```text
app/src/main/java/de/emilio/stickerforge/
├── data/        # Local pack repository & .wastickers backup import/export
├── engine/      # CutoutEngine (ML Kit), StickerCompositor, GifFrameDecoder,
│                # AnimatedStickerEngine, pure-Kotlin AnimatedWebpMuxer
├── model/       # StickerPack, StickerItem, Text/Emoji/Doodle layers
├── provider/    # Official WhatsApp ContentProvider & WhatsAppBridge
└── ui/          # Jetpack Compose Material 3 screens & ViewModel
```

## Requirements

- Android Studio (or Android SDK with `compileSdk = 36`, `minSdk = 26`, `targetSdk = 35`)
- JDK 17

## Building & Testing

```bash
# Run unit tests (including AnimatedWebpMuxer RIFF/WebP compliance tests)
./gradlew testDebugUnitTest

# Build debug APK
./gradlew assembleDebug
```

### Signed Release Builds

Copy `keystore.properties.example` to `keystore.properties` (gitignored) and fill in your keystore path and credentials, or provide the environment variables `KEYSTORE_FILE`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD`:

```bash
./gradlew assembleRelease
```

Without a release keystore configured, `assembleRelease` falls back to the Android debug signing config so local builds work out of the box.

## License

MIT License. See [LICENSE](LICENSE) for details.
