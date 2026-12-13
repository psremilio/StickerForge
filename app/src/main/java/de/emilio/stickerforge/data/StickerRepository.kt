package de.emilio.stickerforge.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import de.emilio.stickerforge.BuildConfig
import de.emilio.stickerforge.engine.BitmapUtils
import de.emilio.stickerforge.model.StickerItem
import de.emilio.stickerforge.model.StickerPack
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

class StickerRepository(private val context: Context) {

    private val lock = Any()
    private val rootDir: File
        get() = File(context.filesDir, "sticker_packs").apply { mkdirs() }
    private val indexFile: File
        get() = File(rootDir, "packs_index.json")

    fun loadPacks(): List<StickerPack> = synchronized(lock) {
        if (!indexFile.exists()) return emptyList()
        return try {
            val json = JSONObject(indexFile.readText(Charsets.UTF_8))
            val arr = json.optJSONArray("packs") ?: JSONArray()
            val list = mutableListOf<StickerPack>()
            for (i in 0 until arr.length()) {
                parsePack(arr.getJSONObject(i))?.let { list.add(it) }
            }
            list.sortedByDescending { it.updatedAt }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun getPack(identifier: String): StickerPack? = loadPacks().firstOrNull { it.identifier == identifier }

    fun getPackDir(identifier: String): File {
        require(isSafeSegment(identifier)) { "Invalid pack identifier" }
        return File(rootDir, identifier).apply { mkdirs() }
    }

    fun getAssetFile(identifier: String, fileName: String): File? {
        if (!isSafeSegment(identifier) || !isSafeSegment(fileName)) return null
        val file = File(File(rootDir, identifier), fileName)
        return if (file.exists() && file.isFile) file else null
    }

    fun createPack(
        name: String,
        publisher: String = "StickerForge",
        animated: Boolean = false
    ): StickerPack = synchronized(lock) {
        val cleanName = name.trim().ifEmpty { if (animated) "Animiertes Pack" else "Mein Sticker-Pack" }.take(128)
        val cleanPublisher = publisher.trim().ifEmpty { "StickerForge" }.take(128)
        val id = "pack_${System.currentTimeMillis()}_${UUID.randomUUID().toString().replace("-", "").take(4)}"
        val now = System.currentTimeMillis()
        val packDir = getPackDir(id)

        // Generate clean placeholder tray icon until first sticker is added
        val trayName = "tray_1.png"
        val placeholderTray = generateDefaultTrayBitmap(animated)
        File(packDir, trayName).writeBytes(BitmapUtils.encodeTrayIconPng(placeholderTray))
        placeholderTray.recycle()

        val pack = StickerPack(
            identifier = id,
            name = cleanName,
            publisher = cleanPublisher,
            trayImageFile = trayName,
            imageDataVersion = "1",
            animatedStickerPack = animated,
            stickers = emptyList(),
            createdAt = now,
            updatedAt = now
        )
        val packs = loadPacks().toMutableList()
        packs.add(0, pack)
        savePacksLocked(packs)
        notifyProviderChanged(id)
        pack
    }

    fun updatePackMeta(identifier: String, name: String, publisher: String): StickerPack? = synchronized(lock) {
        val packs = loadPacks().toMutableList()
        val idx = packs.indexOfFirst { it.identifier == identifier }
        if (idx < 0) return null
        val current = packs[idx]
        val updated = current.copy(
            name = name.trim().ifEmpty { current.name }.take(128),
            publisher = publisher.trim().ifEmpty { current.publisher }.take(128),
            imageDataVersion = bumpVersion(current.imageDataVersion),
            updatedAt = System.currentTimeMillis()
        )
        packs[idx] = updated
        savePacksLocked(packs)
        notifyProviderChanged(identifier)
        updated
    }

    fun deletePack(identifier: String) = synchronized(lock) {
        val packs = loadPacks().filterNot { it.identifier == identifier }
        savePacksLocked(packs)
        if (isSafeSegment(identifier)) {
            File(rootDir, identifier).deleteRecursively()
        }
        notifyProviderChanged(identifier)
    }

    fun addSticker(
        packId: String,
        webpBytes: ByteArray,
        emojis: List<String> = listOf("😀"),
        accessibilityText: String = "",
        isAnimated: Boolean = false
    ): StickerItem = synchronized(lock) {
        val packs = loadPacks().toMutableList()
        val idx = packs.indexOfFirst { it.identifier == packId }
        require(idx >= 0) { "Pack nicht gefunden" }
        val pack = packs[idx]
        require(pack.stickers.size < 30) { "WhatsApp erlaubt maximal 30 Sticker pro Pack." }

        val stickerId = UUID.randomUUID().toString().replace("-", "").take(12)
        val fileName = "st_${System.currentTimeMillis()}_$stickerId.webp"
        val packDir = getPackDir(packId)
        File(packDir, fileName).writeBytes(webpBytes)

        val cleanEmojis = sanitizeEmojis(emojis)
        val item = StickerItem(
            id = stickerId,
            imageFileName = fileName,
            emojis = cleanEmojis,
            accessibilityText = accessibilityText.take(if (isAnimated) 250 else 120),
            fileSizeBytes = webpBytes.size.toLong(),
            isAnimated = isAnimated,
            createdAt = System.currentTimeMillis()
        )

        var trayFileName = pack.trayImageFile
        // Automatically update tray icon from the very first real sticker!
        if (pack.stickers.isEmpty()) {
            val bmp = BitmapFactory.decodeByteArray(webpBytes, 0, webpBytes.size)
            if (bmp != null) {
                val nextTray = "tray_${System.currentTimeMillis()}.png"
                File(packDir, nextTray).writeBytes(BitmapUtils.encodeTrayIconPng(bmp))
                bmp.recycle()
                File(packDir, trayFileName).delete()
                trayFileName = nextTray
            }
        }

        val updated = pack.copy(
            trayImageFile = trayFileName,
            stickers = pack.stickers + item,
            imageDataVersion = bumpVersion(pack.imageDataVersion),
            updatedAt = System.currentTimeMillis()
        )
        packs[idx] = updated
        savePacksLocked(packs)
        notifyProviderChanged(packId)
        item
    }

    fun replaceSticker(
        packId: String,
        stickerId: String,
        webpBytes: ByteArray,
        emojis: List<String>
    ): StickerItem? = synchronized(lock) {
        val packs = loadPacks().toMutableList()
        val pIdx = packs.indexOfFirst { it.identifier == packId }
        if (pIdx < 0) return null
        val pack = packs[pIdx]
        val sIdx = pack.stickers.indexOfFirst { it.id == stickerId }
        if (sIdx < 0) return null
        val old = pack.stickers[sIdx]

        val packDir = getPackDir(packId)
        val newFileName = "st_${System.currentTimeMillis()}_${old.id}.webp"
        File(packDir, newFileName).writeBytes(webpBytes)
        File(packDir, old.imageFileName).delete()

        val updatedItem = old.copy(
            imageFileName = newFileName,
            emojis = sanitizeEmojis(emojis),
            fileSizeBytes = webpBytes.size.toLong()
        )
        val newStickers = pack.stickers.toMutableList().apply { set(sIdx, updatedItem) }
        packs[pIdx] = pack.copy(
            stickers = newStickers,
            imageDataVersion = bumpVersion(pack.imageDataVersion),
            updatedAt = System.currentTimeMillis()
        )
        savePacksLocked(packs)
        notifyProviderChanged(packId)
        updatedItem
    }

    fun updateStickerEmojis(packId: String, stickerId: String, emojis: List<String>) = synchronized(lock) {
        val packs = loadPacks().toMutableList()
        val pIdx = packs.indexOfFirst { it.identifier == packId }
        if (pIdx < 0) return
        val pack = packs[pIdx]
        val clean = sanitizeEmojis(emojis)
        val newStickers = pack.stickers.map { if (it.id == stickerId) it.copy(emojis = clean) else it }
        packs[pIdx] = pack.copy(
            stickers = newStickers,
            imageDataVersion = bumpVersion(pack.imageDataVersion),
            updatedAt = System.currentTimeMillis()
        )
        savePacksLocked(packs)
        notifyProviderChanged(packId)
    }

    fun deleteSticker(packId: String, stickerId: String) = synchronized(lock) {
        val packs = loadPacks().toMutableList()
        val pIdx = packs.indexOfFirst { it.identifier == packId }
        if (pIdx < 0) return
        val pack = packs[pIdx]
        val target = pack.stickers.firstOrNull { it.id == stickerId } ?: return
        File(getPackDir(packId), target.imageFileName).delete()
        val remaining = pack.stickers.filterNot { it.id == stickerId }
        packs[pIdx] = pack.copy(
            stickers = remaining,
            imageDataVersion = bumpVersion(pack.imageDataVersion),
            updatedAt = System.currentTimeMillis()
        )
        savePacksLocked(packs)
        notifyProviderChanged(packId)
    }

    fun reorderSticker(packId: String, fromIndex: Int, toIndex: Int) = synchronized(lock) {
        val packs = loadPacks().toMutableList()
        val pIdx = packs.indexOfFirst { it.identifier == packId }
        if (pIdx < 0) return
        val pack = packs[pIdx]
        if (fromIndex !in pack.stickers.indices || toIndex !in pack.stickers.indices || fromIndex == toIndex) return
        val list = pack.stickers.toMutableList()
        val moved = list.removeAt(fromIndex)
        list.add(toIndex, moved)
        packs[pIdx] = pack.copy(
            stickers = list,
            imageDataVersion = bumpVersion(pack.imageDataVersion),
            updatedAt = System.currentTimeMillis()
        )
        savePacksLocked(packs)
        notifyProviderChanged(packId)
    }

    fun duplicateSticker(packId: String, stickerId: String): StickerItem? = synchronized(lock) {
        val pack = getPack(packId) ?: return null
        if (pack.stickers.size >= 30) return null
        val item = pack.stickers.firstOrNull { it.id == stickerId } ?: return null
        val file = getAssetFile(packId, item.imageFileName) ?: return null
        addSticker(packId, file.readBytes(), item.emojis, item.accessibilityText, item.isAnimated)
    }

    fun moveOrCopySticker(
        fromPackId: String,
        toPackId: String,
        stickerId: String,
        move: Boolean
    ): Boolean = synchronized(lock) {
        if (fromPackId == toPackId) return false
        val fromPack = getPack(fromPackId) ?: return false
        val toPack = getPack(toPackId) ?: return false
        if (fromPack.animatedStickerPack != toPack.animatedStickerPack) return false
        if (toPack.stickers.size >= 30) return false
        val item = fromPack.stickers.firstOrNull { it.id == stickerId } ?: return false
        val file = getAssetFile(fromPackId, item.imageFileName) ?: return false
        addSticker(toPackId, file.readBytes(), item.emojis, item.accessibilityText, item.isAnimated)
        if (move) deleteSticker(fromPackId, stickerId)
        true
    }

    fun setTrayIconFromBitmap(packId: String, bitmap: Bitmap) = synchronized(lock) {
        val packs = loadPacks().toMutableList()
        val pIdx = packs.indexOfFirst { it.identifier == packId }
        if (pIdx < 0) return
        val pack = packs[pIdx]
        val packDir = getPackDir(packId)
        val newTray = "tray_${System.currentTimeMillis()}.png"
        File(packDir, newTray).writeBytes(BitmapUtils.encodeTrayIconPng(bitmap))
        File(packDir, pack.trayImageFile).delete()
        packs[pIdx] = pack.copy(
            trayImageFile = newTray,
            imageDataVersion = bumpVersion(pack.imageDataVersion),
            updatedAt = System.currentTimeMillis()
        )
        savePacksLocked(packs)
        notifyProviderChanged(packId)
    }

    fun setTrayIconFromSticker(packId: String, stickerId: String): Boolean {
        val pack = getPack(packId) ?: return false
        val item = pack.stickers.firstOrNull { it.id == stickerId } ?: return false
        val file = getAssetFile(packId, item.imageFileName) ?: return false
        val bmp = BitmapFactory.decodeFile(file.absolutePath) ?: return false
        setTrayIconFromBitmap(packId, bmp)
        bmp.recycle()
        return true
    }

    /**
     * Clones an existing pack with a fresh identifier (useful if WhatsApp caches aggressively
     * and the user wants a clean re-add alongside or replacing an older pack).
     */
    fun clonePackAsNew(packId: String): StickerPack? = synchronized(lock) {
        val src = getPack(packId) ?: return null
        val clone = createPack(
            name = "${src.name} (Kopie)".take(128),
            publisher = src.publisher,
            animated = src.animatedStickerPack
        )
        val srcTray = getAssetFile(src.identifier, src.trayImageFile)
        if (srcTray != null) {
            val bmp = BitmapFactory.decodeFile(srcTray.absolutePath)
            if (bmp != null) {
                setTrayIconFromBitmap(clone.identifier, bmp)
                bmp.recycle()
            }
        }
        for (st in src.stickers) {
            val f = getAssetFile(src.identifier, st.imageFileName) ?: continue
            addSticker(clone.identifier, f.readBytes(), st.emojis, st.accessibilityText, st.isAnimated)
        }
        getPack(clone.identifier)
    }

    fun markExported(packId: String) = synchronized(lock) {
        val packs = loadPacks().toMutableList()
        val pIdx = packs.indexOfFirst { it.identifier == packId }
        if (pIdx < 0) return
        val pack = packs[pIdx]
        packs[pIdx] = pack.copy(lastExportedVersion = pack.imageDataVersion)
        savePacksLocked(packs)
    }

    private fun savePacksLocked(packs: List<StickerPack>) {
        val arr = JSONArray()
        for (p in packs) {
            val obj = JSONObject().apply {
                put("identifier", p.identifier)
                put("name", p.name)
                put("publisher", p.publisher)
                put("trayImageFile", p.trayImageFile)
                put("imageDataVersion", p.imageDataVersion)
                put("animatedStickerPack", p.animatedStickerPack)
                put("createdAt", p.createdAt)
                put("updatedAt", p.updatedAt)
                if (p.lastExportedVersion != null) put("lastExportedVersion", p.lastExportedVersion)
                val sArr = JSONArray()
                for (s in p.stickers) {
                    sArr.put(JSONObject().apply {
                        put("id", s.id)
                        put("imageFileName", s.imageFileName)
                        put("emojis", JSONArray(s.emojis))
                        put("accessibilityText", s.accessibilityText)
                        put("fileSizeBytes", s.fileSizeBytes)
                        put("isAnimated", s.isAnimated)
                        put("createdAt", s.createdAt)
                    })
                }
                put("stickers", sArr)
            }
            arr.put(obj)
        }
        val rootObj = JSONObject().put("packs", arr)
        val tmp = File(rootDir, "packs_index.json.tmp")
        tmp.writeText(rootObj.toString(2), Charsets.UTF_8)
        if (!tmp.renameTo(indexFile)) {
            indexFile.writeText(rootObj.toString(2), Charsets.UTF_8)
            tmp.delete()
        }
    }

    private fun parsePack(obj: JSONObject): StickerPack? {
        val id = obj.optString("identifier").takeIf { it.isNotBlank() } ?: return null
        val sArr = obj.optJSONArray("stickers") ?: JSONArray()
        val stickers = mutableListOf<StickerItem>()
        for (i in 0 until sArr.length()) {
            val sObj = sArr.getJSONObject(i)
            val eArr = sObj.optJSONArray("emojis")
            val emojis = mutableListOf<String>()
            if (eArr != null) {
                for (j in 0 until eArr.length()) {
                    val e = eArr.optString(j)
                    if (e.isNotBlank()) emojis.add(e)
                }
            }
            stickers.add(
                StickerItem(
                    id = sObj.optString("id", UUID.randomUUID().toString().take(12)),
                    imageFileName = sObj.optString("imageFileName"),
                    emojis = sanitizeEmojis(emojis),
                    accessibilityText = sObj.optString("accessibilityText", ""),
                    fileSizeBytes = sObj.optLong("fileSizeBytes", 0L),
                    isAnimated = sObj.optBoolean("isAnimated", false),
                    createdAt = sObj.optLong("createdAt", System.currentTimeMillis())
                )
            )
        }
        return StickerPack(
            identifier = id,
            name = obj.optString("name", "Sticker-Pack"),
            publisher = obj.optString("publisher", "StickerForge"),
            trayImageFile = obj.optString("trayImageFile", "tray.png"),
            imageDataVersion = obj.optString("imageDataVersion", "1"),
            animatedStickerPack = obj.optBoolean("animatedStickerPack", false),
            stickers = stickers,
            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
            lastExportedVersion = obj.optString("lastExportedVersion").takeIf { it.isNotBlank() }
        )
    }

    private fun notifyProviderChanged(packId: String) {
        try {
            val authority = BuildConfig.CONTENT_PROVIDER_AUTHORITY
            val metaUri = Uri.parse("content://$authority/metadata")
            val packUri = Uri.parse("content://$authority/metadata/$packId")
            val stickersUri = Uri.parse("content://$authority/stickers/$packId")
            context.contentResolver.notifyChange(metaUri, null)
            context.contentResolver.notifyChange(packUri, null)
            context.contentResolver.notifyChange(stickersUri, null)
        } catch (_: Exception) {
        }
    }

    private fun bumpVersion(current: String): String {
        val next = (current.toIntOrNull() ?: 1) + 1
        return next.toString()
    }

    private fun sanitizeEmojis(emojis: List<String>): List<String> {
        val cleaned = emojis.map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(3)
        return cleaned.ifEmpty { listOf("😀") }
    }

    private fun isSafeSegment(seg: String): Boolean {
        if (seg.isBlank() || seg.contains("..") || seg.contains("/") || seg.contains("\\")) return false
        return seg.matches(Regex("[\\w.-]+"))
    }

    private fun generateDefaultTrayBitmap(animated: Boolean): Bitmap {
        val bmp = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val bgPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = if (animated) 0xFF7C4DFF.toInt() else 0xFF25D366.toInt()
        }
        c.drawRoundRect(6f, 6f, 90f, 90f, 24f, 24f, bgPaint)
        val txtPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFFFFFFFF.toInt()
            textSize = 42f
            textAlign = android.graphics.Paint.Align.CENTER
            isFakeBoldText = true
        }
        val fm = txtPaint.fontMetrics
        val y = 48f - (fm.ascent + fm.descent) / 2f
        c.drawText(if (animated) "GIF" else "SF", 48f, y, txtPaint)
        return bmp
    }
}
