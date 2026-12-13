package de.emilio.stickerforge.ui

import android.app.Application
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import de.emilio.stickerforge.BuildConfig
import de.emilio.stickerforge.data.StickerPackBackup
import de.emilio.stickerforge.data.StickerRepository
import de.emilio.stickerforge.engine.BitmapUtils
import de.emilio.stickerforge.engine.CutoutEngine
import de.emilio.stickerforge.engine.StickerCompositor
import de.emilio.stickerforge.engine.StickerRenderSpec
import de.emilio.stickerforge.model.MlKitModelState
import de.emilio.stickerforge.model.PackValidationResult
import de.emilio.stickerforge.model.StickerPack
import de.emilio.stickerforge.model.WhatsAppPackStatus
import de.emilio.stickerforge.provider.WhatsAppBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

sealed interface AppRoute {
    data object Home : AppRoute
    data class PackDetail(val packId: String) : AppRoute
    data class StaticEditor(
        val sourceUri: Uri? = null,
        val targetPackId: String? = null,
        val editPackId: String? = null,
        val editStickerId: String? = null
    ) : AppRoute
    data class AnimatedEditor(
        val sourceUri: Uri? = null,
        val isVideo: Boolean = true,
        val targetPackId: String? = null
    ) : AppRoute
    data class TextSticker(val targetPackId: String? = null) : AppRoute
    data class BatchImport(val uris: List<Uri>, val targetPackId: String? = null) : AppRoute
}

data class MainUiState(
    val packs: List<StickerPack> = emptyList(),
    val whatsAppStatuses: Map<String, WhatsAppPackStatus> = emptyMap(),
    val mlKitState: MlKitModelState = MlKitModelState.UNKNOWN,
    val route: AppRoute = AppRoute.Home,
    val backStack: List<AppRoute> = emptyList()
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    val repository = StickerRepository(application.applicationContext)

    private val _uiState = MutableStateFlow(MainUiState())
    val uiState: StateFlow<MainUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    private var pendingExportPackId: String? = null

    init {
        refreshPacks()
        checkMlKitModelInBackground()
    }

    fun showMessage(msg: String) {
        _messages.tryEmit(msg)
    }

    fun checkMlKitModelInBackground() {
        viewModelScope.launch {
            CutoutEngine.ensureSubjectModelInstalled(getApplication()) { state ->
                _uiState.value = _uiState.value.copy(mlKitState = state)
            }
        }
    }

    fun refreshPacks() {
        viewModelScope.launch(Dispatchers.IO) {
            val packs = repository.loadPacks()
            val ctx = getApplication<Application>()
            val statuses = packs.associate { p ->
                p.identifier to WhatsAppBridge.getPackStatus(ctx, p.identifier)
            }
            _uiState.value = _uiState.value.copy(
                packs = packs,
                whatsAppStatuses = statuses
            )
        }
    }

    fun navigateTo(route: AppRoute) {
        val current = _uiState.value
        _uiState.value = current.copy(
            backStack = current.backStack + current.route,
            route = route
        )
    }

    fun replaceRoute(route: AppRoute) {
        _uiState.value = _uiState.value.copy(route = route)
    }

    fun navigateBack(): Boolean {
        val current = _uiState.value
        if (current.backStack.isEmpty()) {
            if (current.route != AppRoute.Home) {
                _uiState.value = current.copy(route = AppRoute.Home)
                refreshPacks()
                return true
            }
            return false
        }
        val prev = current.backStack.last()
        _uiState.value = current.copy(
            route = prev,
            backStack = current.backStack.dropLast(1)
        )
        refreshPacks()
        return true
    }

    fun createPack(name: String, publisher: String, animated: Boolean, openAfter: Boolean = false): StickerPack {
        val pack = repository.createPack(name, publisher, animated)
        refreshPacks()
        if (openAfter) navigateTo(AppRoute.PackDetail(pack.identifier))
        showMessage("Pack „${pack.name}“ erstellt")
        return pack
    }

    fun ensureDefaultPack(animated: Boolean): StickerPack {
        val existing = _uiState.value.packs.firstOrNull {
            it.animatedStickerPack == animated && it.stickers.size < 30
        }
        if (existing != null) return existing
        val created = repository.createPack(
            name = if (animated) "Animierte Sticker" else "Meine Sticker",
            publisher = "StickerForge",
            animated = animated
        )
        refreshPacks()
        return created
    }

    fun updatePackMeta(packId: String, name: String, publisher: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updatePackMeta(packId, name, publisher)
            refreshPacks()
            showMessage("Pack aktualisiert")
        }
    }

    fun deletePack(packId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deletePack(packId)
            withContext(Dispatchers.Main) {
                if ((_uiState.value.route as? AppRoute.PackDetail)?.packId == packId) {
                    _uiState.value = _uiState.value.copy(route = AppRoute.Home, backStack = emptyList())
                }
            }
            refreshPacks()
            showMessage("Pack gelöscht")
        }
    }

    fun clonePack(packId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val clone = repository.clonePackAsNew(packId)
            refreshPacks()
            if (clone != null) {
                withContext(Dispatchers.Main) {
                    navigateTo(AppRoute.PackDetail(clone.identifier))
                }
                showMessage("Kopie „${clone.name}“ erstellt – bereit zum Neu-Hinzufügen!")
            }
        }
    }

    fun saveStaticSticker(
        packId: String,
        webpBytes: ByteArray,
        emojis: List<String>,
        replaceStickerId: String? = null,
        onDone: (String) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            if (replaceStickerId != null) {
                repository.replaceSticker(packId, replaceStickerId, webpBytes, emojis)
            } else {
                repository.addSticker(packId, webpBytes, emojis, isAnimated = false)
            }
            refreshPacks()
            withContext(Dispatchers.Main) {
                showMessage("Sticker gespeichert (${webpBytes.size / 1024} KB ✓)")
                onDone(packId)
            }
        }
    }

    fun saveAnimatedSticker(
        packId: String,
        webpBytes: ByteArray,
        emojis: List<String>,
        onDone: (String) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.addSticker(packId, webpBytes, emojis, isAnimated = true)
            refreshPacks()
            withContext(Dispatchers.Main) {
                showMessage("Animierter Sticker gespeichert (${webpBytes.size / 1024} KB ✓)")
                onDone(packId)
            }
        }
    }

    fun deleteSticker(packId: String, stickerId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.deleteSticker(packId, stickerId)
            refreshPacks()
            showMessage("Sticker entfernt")
        }
    }

    fun updateStickerEmojis(packId: String, stickerId: String, emojis: List<String>) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.updateStickerEmojis(packId, stickerId, emojis)
            refreshPacks()
            showMessage("Emojis aktualisiert")
        }
    }

    fun reorderSticker(packId: String, fromIndex: Int, toIndex: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            repository.reorderSticker(packId, fromIndex, toIndex)
            refreshPacks()
        }
    }

    fun duplicateSticker(packId: String, stickerId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val dup = repository.duplicateSticker(packId, stickerId)
            refreshPacks()
            showMessage(if (dup != null) "Sticker dupliziert" else "Pack ist bereits voll (30/30)")
        }
    }

    fun moveOrCopySticker(fromPackId: String, toPackId: String, stickerId: String, move: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = repository.moveOrCopySticker(fromPackId, toPackId, stickerId, move)
            refreshPacks()
            showMessage(
                if (ok) (if (move) "Sticker verschoben" else "Sticker kopiert")
                else "Ziel-Pack voll oder anderer Typ (Statisch/Animiert)"
            )
        }
    }

    fun setTrayFromSticker(packId: String, stickerId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            if (repository.setTrayIconFromSticker(packId, stickerId)) {
                refreshPacks()
                showMessage("Pack-Symbol (Tray-Icon) aktualisiert")
            }
        }
    }

    fun setTrayFromUri(packId: String, uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val bmp = BitmapUtils.decodeUriSafely(getApplication(), uri, maxSide = 512)
            if (bmp != null) {
                repository.setTrayIconFromBitmap(packId, bmp)
                bmp.recycle()
                refreshPacks()
                showMessage("Eigenes Pack-Symbol gesetzt ✓")
            } else {
                showMessage("Bild konnte nicht geladen werden")
            }
        }
    }

    fun validatePack(pack: StickerPack): PackValidationResult {
        return WhatsAppBridge.validatePack(repository, pack)
    }

    fun prepareWhatsAppExportIntent(
        pack: StickerPack,
        targetPackage: String? = null
    ): Pair<Intent?, String?> {
        val validation = WhatsAppBridge.validatePack(repository, pack)
        if (!validation.isValid) {
            return Pair(null, validation.issues.firstOrNull() ?: "Pack ist noch nicht bereit für WhatsApp.")
        }
        val status = WhatsAppBridge.getPackStatus(getApplication(), pack.identifier)
        if (!status.anyInstalled) {
            return Pair(null, "Weder WhatsApp noch WhatsApp Business ist installiert.")
        }
        pendingExportPackId = pack.identifier
        val chosenPkg = targetPackage ?: when {
            status.consumerInstalled && !status.businessInstalled -> WhatsAppBridge.PACKAGE_WHATSAPP
            status.businessInstalled && !status.consumerInstalled -> WhatsAppBridge.PACKAGE_WHATSAPP_BUSINESS
            else -> null // Let user choose between WhatsApp & WA Business!
        }
        val intent = WhatsAppBridge.createAddToWhatsAppIntent(pack, chosenPkg)
        return Pair(intent, null)
    }

    fun onWhatsAppExportResult(resultCode: Int, data: Intent?) {
        val packId = pendingExportPackId
        pendingExportPackId = null
        val validationError = data?.getStringExtra("validation_error")
        when {
            validationError != null -> {
                showMessage("WhatsApp lehnte ab: $validationError")
            }
            resultCode == android.app.Activity.RESULT_OK -> {
                if (packId != null) {
                    viewModelScope.launch(Dispatchers.IO) {
                        repository.markExported(packId)
                        refreshPacks()
                    }
                }
                showMessage("Sticker-Pack erfolgreich zu WhatsApp hinzugefügt! ✓")
            }
            else -> {
                refreshPacks()
            }
        }
    }

    fun exportPackBackupFile(pack: StickerPack, onReady: (Uri) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val ctx = getApplication<Application>()
                val file = StickerPackBackup.exportPackToWastickers(ctx, repository, pack)
                val uri = FileProvider.getUriForFile(ctx, "${BuildConfig.APPLICATION_ID}.fileprovider", file)
                withContext(Dispatchers.Main) { onReady(uri) }
            } catch (e: Exception) {
                showMessage("Backup fehlgeschlagen: ${e.message}")
            }
        }
    }

    fun shareSingleStickerFile(packId: String, fileName: String, onReady: (Uri) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val ctx = getApplication<Application>()
                val src = repository.getAssetFile(packId, fileName) ?: return@launch
                val shareDir = File(ctx.cacheDir, "share").apply { mkdirs() }
                val dst = File(shareDir, fileName)
                src.copyTo(dst, overwrite = true)
                val uri = FileProvider.getUriForFile(ctx, "${BuildConfig.APPLICATION_ID}.fileprovider", dst)
                withContext(Dispatchers.Main) { onReady(uri) }
            } catch (e: Exception) {
                showMessage("Teilen fehlgeschlagen: ${e.message}")
            }
        }
    }

    fun importPackBackup(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val imported = StickerPackBackup.importPackFromZipUri(getApplication(), repository, uri)
                refreshPacks()
                withContext(Dispatchers.Main) {
                    showMessage("Pack „${imported.name}“ (${imported.stickers.size} Sticker) importiert ✓")
                    navigateTo(AppRoute.PackDetail(imported.identifier))
                }
            } catch (e: Exception) {
                showMessage("Import fehlgeschlagen: ${e.message}")
            }
        }
    }

    fun runBatchImport(
        uris: List<Uri>,
        packId: String,
        autoCutout: Boolean,
        outlineWidthPx: Float,
        outlineColor: Int,
        dropShadow: Boolean,
        onProgress: (Int, Int, String) -> Unit,
        onFinished: (Int) -> Unit
    ) {
        viewModelScope.launch(Dispatchers.Default) {
            val ctx = getApplication<Application>()
            val pack = repository.getPack(packId)
            val remainingSlots = (30 - (pack?.stickers?.size ?: 0)).coerceAtLeast(0)
            val toProcess = uris.take(remainingSlots)
            var successCount = 0

            toProcess.forEachIndexed { idx, uri ->
                withContext(Dispatchers.Main) {
                    onProgress(idx + 1, toProcess.size, "Verarbeite Bild ${idx + 1} von ${toProcess.size}…")
                }
                val decoded = BitmapUtils.decodeUriSafely(ctx, uri, maxSide = 900) ?: return@forEachIndexed
                try {
                    val subject = if (autoCutout) {
                        CutoutEngine.autoCutoutSmart(ctx, decoded).bitmap
                    } else {
                        decoded
                    }
                    val rendered = StickerCompositor.render(
                        StickerRenderSpec(
                            subjectBitmap = subject,
                            autoTrimBounds = autoCutout,
                            paddingPx = 18,
                            outlineWidthPx = outlineWidthPx,
                            outlineColor = outlineColor,
                            dropShadow = dropShadow,
                            outputSize = 512
                        )
                    )
                    val webp = BitmapUtils.encodeStaticStickerWebp(rendered)
                    repository.addSticker(packId, webp, listOf("😀"), isAnimated = false)
                    rendered.recycle()
                    if (subject !== decoded) subject.recycle()
                    decoded.recycle()
                    successCount++
                } catch (_: Exception) {
                    if (!decoded.isRecycled) decoded.recycle()
                }
            }
            refreshPacks()
            withContext(Dispatchers.Main) {
                showMessage("$successCount Sticker im Stapel erstellt ✓")
                onFinished(successCount)
            }
        }
    }
}
