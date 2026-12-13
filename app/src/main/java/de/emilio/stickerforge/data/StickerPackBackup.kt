package de.emilio.stickerforge.data

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import de.emilio.stickerforge.engine.AnimatedWebpMuxer
import de.emilio.stickerforge.engine.BitmapUtils
import de.emilio.stickerforge.model.StickerPack
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Exports and imports complete sticker packs as standard .wastickers (ZIP) archives
 * for Drive backup or sharing packs directly with friends!
 */
object StickerPackBackup {

    fun exportPackToWastickers(
        context: Context,
        repo: StickerRepository,
        pack: StickerPack
    ): File {
        val shareDir = File(context.cacheDir, "share").apply { mkdirs() }
        val safeName = pack.name.replace(Regex("[^a-zA-Z0-9äöüÄÖÜß_-]"), "_").take(40).ifBlank { "sticker_pack" }
        val outFile = File(shareDir, "${safeName}.wastickers")

        ZipOutputStream(FileOutputStream(outFile)).use { zos ->
            // Standard .wastickers metadata files
            zos.putNextEntry(ZipEntry("title.txt"))
            zos.write(pack.name.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            zos.putNextEntry(ZipEntry("author.txt"))
            zos.write(pack.publisher.toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            // Rich StickerForge manifest preserving emojis & animated flag
            val manifest = JSONObject().apply {
                put("name", pack.name)
                put("publisher", pack.publisher)
                put("animated", pack.animatedStickerPack)
                val arr = JSONArray()
                pack.stickers.forEachIndexed { idx, s ->
                    arr.put(JSONObject().apply {
                        put("file", "sticker_${idx + 1}.webp")
                        put("emojis", JSONArray(s.emojis))
                    })
                }
                put("stickers", arr)
            }
            zos.putNextEntry(ZipEntry("manifest.json"))
            zos.write(manifest.toString(2).toByteArray(Charsets.UTF_8))
            zos.closeEntry()

            // Tray icon
            repo.getAssetFile(pack.identifier, pack.trayImageFile)?.let { trayFile ->
                zos.putNextEntry(ZipEntry("tray.png"))
                zos.write(trayFile.readBytes())
                zos.closeEntry()
            }

            // Stickers
            pack.stickers.forEachIndexed { idx, sticker ->
                repo.getAssetFile(pack.identifier, sticker.imageFileName)?.let { file ->
                    zos.putNextEntry(ZipEntry("sticker_${idx + 1}.webp"))
                    zos.write(file.readBytes())
                    zos.closeEntry()
                }
            }
        }
        return outFile
    }

    fun importPackFromZipUri(
        context: Context,
        repo: StickerRepository,
        uri: Uri
    ): StickerPack {
        val entries = linkedMapOf<String, ByteArray>()
        context.contentResolver.openInputStream(uri)?.use { input ->
            ZipInputStream(input).use { zis ->
                var entry = zis.nextEntry
                var count = 0
                while (entry != null && count < 60) {
                    if (!entry.isDirectory && !entry.name.contains("..")) {
                        val name = entry.name.substringAfterLast('/')
                        val buf = ByteArrayOutputStream()
                        val chunk = ByteArray(8192)
                        var n: Int
                        var total = 0
                        while (zis.read(chunk).also { n = it } != -1 && total < 2 * 1024 * 1024) {
                            buf.write(chunk, 0, n)
                            total += n
                        }
                        entries[name] = buf.toByteArray()
                        count++
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }
        } ?: throw IllegalArgumentException("Archiv konnte nicht geöffnet werden.")

        val manifestJson = entries["manifest.json"]?.let {
            try { JSONObject(String(it, Charsets.UTF_8)) } catch (_: Exception) { null }
        }
        val title = manifestJson?.optString("name")?.takeIf { it.isNotBlank() }
            ?: entries["title.txt"]?.let { String(it, Charsets.UTF_8).trim() }?.takeIf { it.isNotBlank() }
            ?: "Importiertes Pack"
        val author = manifestJson?.optString("publisher")?.takeIf { it.isNotBlank() }
            ?: entries["author.txt"]?.let { String(it, Charsets.UTF_8).trim() }?.takeIf { it.isNotBlank() }
            ?: "Import"

        val emojiMap = mutableMapOf<String, List<String>>()
        manifestJson?.optJSONArray("stickers")?.let { arr ->
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val f = obj.optString("file")
                val eArr = obj.optJSONArray("emojis")
                if (f.isNotBlank() && eArr != null) {
                    val list = mutableListOf<String>()
                    for (j in 0 until eArr.length()) list.add(eArr.optString(j))
                    emojiMap[f] = list
                }
            }
        }

        val imageEntries = entries.filterKeys { key ->
            val lower = key.lowercase()
            !lower.startsWith("tray") && (lower.endsWith(".webp") || lower.endsWith(".png") || lower.endsWith(".jpg"))
        }.toList().take(30)

        require(imageEntries.isNotEmpty()) { "Keine Sticker-Dateien im Archiv gefunden." }

        val anyAnimated = manifestJson?.optBoolean("animated", false) == true ||
            imageEntries.any { (_, bytes) -> AnimatedWebpMuxer.inspect(bytes)?.isAnimated == true }

        val pack = repo.createPack(name = title, publisher = author, animated = anyAnimated)

        // Optional tray icon
        val trayBytes = entries.entries.firstOrNull { it.key.lowercase().startsWith("tray") }?.value
        if (trayBytes != null) {
            BitmapFactory.decodeByteArray(trayBytes, 0, trayBytes.size)?.let { bmp ->
                repo.setTrayIconFromBitmap(pack.identifier, bmp)
                bmp.recycle()
            }
        }

        for ((name, bytes) in imageEntries) {
            val emojis = emojiMap[name] ?: listOf("😀")
            val webpInfo = AnimatedWebpMuxer.inspect(bytes)
            if (anyAnimated) {
                if (webpInfo != null && webpInfo.isAnimated &&
                    webpInfo.width == 512 && webpInfo.height == 512 &&
                    bytes.size <= AnimatedWebpMuxer.WHATSAPP_ANIMATED_MAX_BYTES
                ) {
                    repo.addSticker(pack.identifier, bytes, emojis, isAnimated = true)
                }
            } else {
                val finalBytes = if (webpInfo != null && !webpInfo.isAnimated &&
                    webpInfo.width == 512 && webpInfo.height == 512 &&
                    bytes.size <= AnimatedWebpMuxer.WHATSAPP_STATIC_MAX_BYTES
                ) {
                    bytes
                } else {
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: continue
                    val fitted = BitmapUtils.fitIntoSquare(bmp, BitmapUtils.STICKER_SIZE, marginPx = 8)
                    bmp.recycle()
                    val encoded = BitmapUtils.encodeStaticStickerWebp(fitted)
                    fitted.recycle()
                    encoded
                }
                repo.addSticker(pack.identifier, finalBytes, emojis, isAnimated = false)
            }
        }

        return repo.getPack(pack.identifier) ?: pack
    }
}
