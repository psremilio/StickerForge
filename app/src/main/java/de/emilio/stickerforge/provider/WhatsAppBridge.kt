package de.emilio.stickerforge.provider

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import de.emilio.stickerforge.BuildConfig
import de.emilio.stickerforge.data.StickerRepository
import de.emilio.stickerforge.engine.AnimatedWebpMuxer
import de.emilio.stickerforge.model.PackValidationResult
import de.emilio.stickerforge.model.StickerPack
import de.emilio.stickerforge.model.WhatsAppPackStatus

/**
 * Handles WhatsApp & WhatsApp Business detection, whitelist queries,
 * pre-export compliance verification (matching Meta's StickerPackValidator),
 * and ENABLE_STICKER_PACK intent creation.
 */
object WhatsAppBridge {

    const val ACTION_ENABLE_STICKER_PACK = "com.whatsapp.intent.action.ENABLE_STICKER_PACK"
    const val EXTRA_STICKER_PACK_ID = "sticker_pack_id"
    const val EXTRA_STICKER_PACK_AUTHORITY = "sticker_pack_authority"
    const val EXTRA_STICKER_PACK_NAME = "sticker_pack_name"

    const val PACKAGE_WHATSAPP = "com.whatsapp"
    const val PACKAGE_WHATSAPP_BUSINESS = "com.whatsapp.w4b"

    private const val WHITELIST_PROVIDER_SUFFIX = ".provider.sticker_whitelist_check"
    private const val QUERY_PATH = "is_whitelisted"
    private const val QUERY_RESULT_COL = "result"

    fun isPackageInstalled(context: Context, packageName: String): Boolean {
        return try {
            val appInfo = context.packageManager.getApplicationInfo(packageName, 0)
            appInfo.enabled
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    fun getPackStatus(context: Context, packIdentifier: String): WhatsAppPackStatus {
        val consumerInstalled = isPackageInstalled(context, PACKAGE_WHATSAPP)
        val businessInstalled = isPackageInstalled(context, PACKAGE_WHATSAPP_BUSINESS)
        val addedConsumer = if (consumerInstalled) {
            isWhitelistedInPackage(context, packIdentifier, PACKAGE_WHATSAPP)
        } else false
        val addedBusiness = if (businessInstalled) {
            isWhitelistedInPackage(context, packIdentifier, PACKAGE_WHATSAPP_BUSINESS)
        } else false

        return WhatsAppPackStatus(
            consumerInstalled = consumerInstalled,
            businessInstalled = businessInstalled,
            addedToConsumer = addedConsumer,
            addedToBusiness = addedBusiness
        )
    }

    private fun isWhitelistedInPackage(
        context: Context,
        identifier: String,
        whatsappPackage: String
    ): Boolean {
        return try {
            val providerAuthority = whatsappPackage + WHITELIST_PROVIDER_SUFFIX
            val providerInfo = context.packageManager.resolveContentProvider(
                providerAuthority,
                PackageManager.GET_META_DATA
            ) ?: return false

            val queryUri = Uri.Builder()
                .scheme(ContentResolver.SCHEME_CONTENT)
                .authority(providerAuthority)
                .appendPath(QUERY_PATH)
                .appendQueryParameter("authority", BuildConfig.CONTENT_PROVIDER_AUTHORITY)
                .appendQueryParameter("identifier", identifier)
                .build()

            context.contentResolver.query(queryUri, null, null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val colIdx = cursor.getColumnIndex(QUERY_RESULT_COL)
                    if (colIdx >= 0) {
                        return cursor.getInt(colIdx) == 1
                    }
                }
            }
            false
        } catch (_: Exception) {
            false
        }
    }

    fun createAddToWhatsAppIntent(
        pack: StickerPack,
        targetPackage: String? = null
    ): Intent {
        return Intent(ACTION_ENABLE_STICKER_PACK).apply {
            putExtra(EXTRA_STICKER_PACK_ID, pack.identifier)
            putExtra(EXTRA_STICKER_PACK_AUTHORITY, BuildConfig.CONTENT_PROVIDER_AUTHORITY)
            putExtra(EXTRA_STICKER_PACK_NAME, pack.name)
            if (targetPackage != null) {
                setPackage(targetPackage)
            }
        }
    }

    /**
     * Strict pre-flight check matching Meta's official StickerPackValidator rules
     * so packs NEVER fail mysteriously inside WhatsApp!
     */
    fun validatePack(repo: StickerRepository, pack: StickerPack): PackValidationResult {
        val issues = mutableListOf<String>()
        val warnings = mutableListOf<String>()

        if (pack.identifier.isBlank() || pack.identifier.length > 128 || !pack.identifier.matches(Regex("[\\w.,'\\s-]+"))) {
            issues.add("Ungültige Pack-ID.")
        }
        if (pack.name.isBlank() || pack.name.length > 128) {
            issues.add("Pack-Name fehlt oder ist zu lang (max. 128 Zeichen).")
        }
        if (pack.publisher.isBlank() || pack.publisher.length > 128) {
            issues.add("Autor-Name fehlt oder ist zu lang (max. 128 Zeichen).")
        }

        // Sticker count (3..30)
        if (pack.stickers.size < 3) {
            val missing = 3 - pack.stickers.size
            issues.add("Noch $missing Sticker nötig (WhatsApp verlangt mindestens 3 Sticker pro Pack).")
        } else if (pack.stickers.size > 30) {
            issues.add("Maximal 30 Sticker pro Pack erlaubt (aktuell ${pack.stickers.size}).")
        }

        // Tray icon validation (24..512px, <= 50 KB)
        val trayFile = repo.getAssetFile(pack.identifier, pack.trayImageFile)
        if (trayFile == null) {
            issues.add("Pack-Symbol (Tray-Icon) fehlt.")
        } else {
            val trayBytes = trayFile.readBytes()
            if (trayBytes.size > 50 * 1024) {
                issues.add("Tray-Icon überschreitet 50 KB (${trayBytes.size / 1024} KB).")
            }
            val opts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(trayBytes, 0, trayBytes.size, opts)
            if (opts.outWidth !in 24..512 || opts.outHeight !in 24..512) {
                issues.add("Tray-Icon muss zwischen 24 und 512 px groß sein.")
            }
        }

        // Validate every single sticker binary!
        pack.stickers.forEachIndexed { idx, item ->
            val nr = idx + 1
            if (item.emojis.isEmpty() || item.emojis.size > 3) {
                issues.add("Sticker #$nr braucht 1 bis 3 Emojis.")
            }
            val file = repo.getAssetFile(pack.identifier, item.imageFileName)
            if (file == null) {
                issues.add("Sticker #$nr: Datei fehlt.")
                return@forEachIndexed
            }
            val bytes = file.readBytes()
            val maxBytes = if (pack.animatedStickerPack) {
                AnimatedWebpMuxer.WHATSAPP_ANIMATED_MAX_BYTES
            } else {
                AnimatedWebpMuxer.WHATSAPP_STATIC_MAX_BYTES
            }
            if (bytes.size > maxBytes) {
                issues.add("Sticker #$nr zu groß (${bytes.size / 1024} KB / Limit ${maxBytes / 1024} KB).")
            }
            val info = AnimatedWebpMuxer.inspect(bytes)
            if (info == null) {
                issues.add("Sticker #$nr ist keine gültige WebP-Datei.")
            } else {
                if (info.width != 512 || info.height != 512) {
                    issues.add("Sticker #$nr hat ${info.width}×${info.height} px statt 512×512 px.")
                }
                if (pack.animatedStickerPack) {
                    if (!info.isAnimated || info.frameCount < 2) {
                        issues.add("Sticker #$nr ist nicht animiert (Animiertes Pack verlangt nur animierte Sticker).")
                    }
                    if (info.minFrameDurationMs < AnimatedWebpMuxer.WHATSAPP_MIN_FRAME_DURATION_MS) {
                        issues.add("Sticker #$nr hat zu kurze Frame-Dauer (< 8 ms).")
                    }
                    if (info.totalDurationMs > AnimatedWebpMuxer.WHATSAPP_MAX_DURATION_MS) {
                        issues.add("Sticker #$nr ist länger als 10 Sekunden (${info.totalDurationMs / 1000f}s).")
                    }
                } else if (info.isAnimated) {
                    issues.add("Sticker #$nr ist animiert, liegt aber in einem statischen Pack.")
                }
            }
        }

        return PackValidationResult(
            isValid = issues.isEmpty(),
            issues = issues,
            warnings = warnings
        )
    }
}
