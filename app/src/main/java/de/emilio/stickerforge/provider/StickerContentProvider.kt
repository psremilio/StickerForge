package de.emilio.stickerforge.provider

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.text.TextUtils
import de.emilio.stickerforge.BuildConfig
import de.emilio.stickerforge.data.StickerRepository
import de.emilio.stickerforge.model.StickerPack
import java.io.FileNotFoundException

/**
 * Official WhatsApp & WhatsApp Business Android Sticker ContentProvider.
 * Dynamically serves user-created static & animated sticker packs directly from internal filesDir
 * using the exact URI routes, cursor columns, and MIME types required by Meta's WhatsApp protocol.
 */
class StickerContentProvider : ContentProvider() {

    companion object {
        // Exact WhatsApp column constants — DO NOT RENAME
        const val STICKER_PACK_IDENTIFIER_IN_QUERY = "sticker_pack_identifier"
        const val STICKER_PACK_NAME_IN_QUERY = "sticker_pack_name"
        const val STICKER_PACK_PUBLISHER_IN_QUERY = "sticker_pack_publisher"
        const val STICKER_PACK_ICON_IN_QUERY = "sticker_pack_icon"
        const val ANDROID_APP_DOWNLOAD_LINK_IN_QUERY = "android_play_store_link"
        const val IOS_APP_DOWNLOAD_LINK_IN_QUERY = "ios_app_download_link"
        const val PUBLISHER_EMAIL = "sticker_pack_publisher_email"
        const val PUBLISHER_WEBSITE = "sticker_pack_publisher_website"
        const val PRIVACY_POLICY_WEBSITE = "sticker_pack_privacy_policy_website"
        const val LICENSE_AGREEMENT_WEBSITE = "sticker_pack_license_agreement_website"
        const val IMAGE_DATA_VERSION = "image_data_version"
        const val AVOID_CACHE = "whatsapp_will_not_cache_stickers"
        const val ANIMATED_STICKER_PACK = "animated_sticker_pack"

        const val STICKER_FILE_NAME_IN_QUERY = "sticker_file_name"
        const val STICKER_FILE_EMOJI_IN_QUERY = "sticker_emoji"
        const val STICKER_FILE_ACCESSIBILITY_TEXT_IN_QUERY = "sticker_accessibility_text"

        const val METADATA = "metadata"
        const val STICKERS = "stickers"
        const val STICKERS_ASSET = "stickers_asset"

        private const val METADATA_CODE = 1
        private const val METADATA_CODE_FOR_SINGLE_PACK = 2
        private const val STICKERS_CODE = 3
        private const val STICKERS_ASSET_CODE = 4
    }

    private val matcher = UriMatcher(UriMatcher.NO_MATCH)
    private lateinit var repository: StickerRepository

    override fun onCreate(): Boolean {
        val ctx = context ?: return false
        val authority = BuildConfig.CONTENT_PROVIDER_AUTHORITY
        check(authority.startsWith(ctx.packageName)) {
            "ContentProvider authority ($authority) must start with packageName (${ctx.packageName})"
        }
        repository = StickerRepository(ctx.applicationContext)

        matcher.addURI(authority, METADATA, METADATA_CODE)
        matcher.addURI(authority, "$METADATA/*", METADATA_CODE_FOR_SINGLE_PACK)
        matcher.addURI(authority, "$STICKERS/*", STICKERS_CODE)
        matcher.addURI(authority, "$STICKERS_ASSET/*/*", STICKERS_ASSET_CODE)
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor {
        return when (matcher.match(uri)) {
            METADATA_CODE -> buildPackCursor(uri, repository.loadPacks())
            METADATA_CODE_FOR_SINGLE_PACK -> {
                val id = uri.lastPathSegment.orEmpty()
                val pack = repository.getPack(id)
                buildPackCursor(uri, if (pack != null) listOf(pack) else emptyList())
            }
            STICKERS_CODE -> buildStickersCursor(uri)
            else -> throw IllegalArgumentException("Unknown URI: $uri")
        }
    }

    override fun openAssetFile(uri: Uri, mode: String): AssetFileDescriptor? {
        if (matcher.match(uri) != STICKERS_ASSET_CODE) return null
        val file = resolveAllowedStickerFile(uri) ?: return null
        return try {
            val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            AssetFileDescriptor(pfd, 0, file.length())
        } catch (_: Exception) {
            null
        }
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        if (matcher.match(uri) != STICKERS_ASSET_CODE) {
            throw FileNotFoundException("Unknown URI: $uri")
        }
        val file = resolveAllowedStickerFile(uri) ?: throw FileNotFoundException("Sticker asset not found: $uri")
        return ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun getType(uri: Uri): String {
        val authority = BuildConfig.CONTENT_PROVIDER_AUTHORITY
        return when (matcher.match(uri)) {
            METADATA_CODE -> "vnd.android.cursor.dir/vnd.$authority.$METADATA"
            METADATA_CODE_FOR_SINGLE_PACK -> "vnd.android.cursor.item/vnd.$authority.$METADATA"
            STICKERS_CODE -> "vnd.android.cursor.dir/vnd.$authority.$STICKERS"
            STICKERS_ASSET_CODE -> {
                val fileName = uri.lastPathSegment.orEmpty().lowercase()
                if (fileName.endsWith(".png")) "image/png" else "image/webp"
            }
            else -> throw IllegalArgumentException("Unknown URI: $uri")
        }
    }

    private fun buildPackCursor(uri: Uri, packs: List<StickerPack>): Cursor {
        val cursor = MatrixCursor(
            arrayOf(
                STICKER_PACK_IDENTIFIER_IN_QUERY,
                STICKER_PACK_NAME_IN_QUERY,
                STICKER_PACK_PUBLISHER_IN_QUERY,
                STICKER_PACK_ICON_IN_QUERY,
                ANDROID_APP_DOWNLOAD_LINK_IN_QUERY,
                IOS_APP_DOWNLOAD_LINK_IN_QUERY,
                PUBLISHER_EMAIL,
                PUBLISHER_WEBSITE,
                PRIVACY_POLICY_WEBSITE,
                LICENSE_AGREEMENT_WEBSITE,
                IMAGE_DATA_VERSION,
                AVOID_CACHE,
                ANIMATED_STICKER_PACK
            )
        )
        for (pack in packs) {
            cursor.newRow().apply {
                add(pack.identifier)
                add(pack.name)
                add(pack.publisher)
                add(pack.trayImageFile)
                add("") // android_play_store_link
                add("") // ios_app_download_link
                add("") // publisher_email
                add("") // publisher_website
                add("") // privacy_policy_website
                add("") // license_agreement_website
                add(pack.imageDataVersion)
                add(0) // avoid_cache (deprecated; WhatsApp refreshes via image_data_version)
                add(if (pack.animatedStickerPack) 1 else 0)
            }
        }
        context?.contentResolver?.let { cursor.setNotificationUri(it, uri) }
        return cursor
    }

    private fun buildStickersCursor(uri: Uri): Cursor {
        val identifier = uri.lastPathSegment.orEmpty()
        val cursor = MatrixCursor(
            arrayOf(
                STICKER_FILE_NAME_IN_QUERY,
                STICKER_FILE_EMOJI_IN_QUERY,
                STICKER_FILE_ACCESSIBILITY_TEXT_IN_QUERY
            )
        )
        val pack = repository.getPack(identifier)
        if (pack != null) {
            for (sticker in pack.stickers) {
                cursor.addRow(
                    arrayOf<Any>(
                        sticker.imageFileName,
                        TextUtils.join(",", sticker.emojis),
                        sticker.accessibilityText
                    )
                )
            }
        }
        context?.contentResolver?.let { cursor.setNotificationUri(it, uri) }
        return cursor
    }

    private fun resolveAllowedStickerFile(uri: Uri): java.io.File? {
        val segments = uri.pathSegments
        if (segments.size != 3) return null
        val identifier = segments[1]
        val fileName = segments[2]
        if (identifier.isBlank() || fileName.isBlank()) return null

        val pack = repository.getPack(identifier) ?: return null
        val isAllowedFile = fileName == pack.trayImageFile ||
            pack.stickers.any { it.imageFileName == fileName }
        if (!isAllowedFile) return null

        return repository.getAssetFile(identifier, fileName)
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri? =
        throw UnsupportedOperationException("Read-only sticker provider")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("Read-only sticker provider")

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = throw UnsupportedOperationException("Read-only sticker provider")
}
