package de.emilio.stickerforge

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.core.content.FileProvider
import de.emilio.stickerforge.engine.BatchImportPlanner
import de.emilio.stickerforge.engine.PickerRouteDecision
import de.emilio.stickerforge.ui.AppRoute
import de.emilio.stickerforge.ui.MainViewModel
import de.emilio.stickerforge.ui.screens.AnimatedEditorScreen
import de.emilio.stickerforge.ui.screens.BatchImportScreen
import de.emilio.stickerforge.ui.screens.HomeScreen
import de.emilio.stickerforge.ui.screens.PackDetailScreen
import de.emilio.stickerforge.ui.screens.StaticEditorScreen
import de.emilio.stickerforge.ui.screens.TextStickerScreen
import de.emilio.stickerforge.ui.theme.StickerForgeTheme
import java.io.File

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    private var pendingTargetPackId: String? = null
    private var pendingTrayPackId: String? = null
    private var pendingCameraUri: Uri? = null
    private var pendingAnimatedPickMode: Boolean = false
    private var pendingForceBatchMode: Boolean = false

    private val pickSinglePhoto = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            if (pendingTrayPackId != null) {
                val pId = pendingTrayPackId!!
                pendingTrayPackId = null
                viewModel.setTrayFromUri(pId, uri)
            } else if (pendingAnimatedPickMode) {
                pendingAnimatedPickMode = false
                viewModel.replaceRoute(
                    AppRoute.AnimatedEditor(
                        sourceUri = uri,
                        isVideo = false,
                        targetPackId = pendingTargetPackId
                    )
                )
            } else {
                viewModel.navigateTo(
                    AppRoute.StaticEditor(
                        sourceUri = uri,
                        targetPackId = pendingTargetPackId
                    )
                )
            }
        }
    }

    private val pickMultiplePhotos = registerForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(BatchImportPlanner.MAX_PACK_STICKERS)
    ) { uris ->
        val forceBatch = pendingForceBatchMode
        val targetPackId = pendingTargetPackId
        pendingForceBatchMode = false
        val uniqueUris = uris.distinct().take(BatchImportPlanner.MAX_PACK_STICKERS)
        when (BatchImportPlanner.routePickerSelection(uniqueUris.size, forceBatch = forceBatch)) {
            PickerRouteDecision.EMPTY -> Unit
            PickerRouteDecision.SINGLE_EDITOR -> {
                viewModel.navigateTo(
                    AppRoute.StaticEditor(
                        sourceUri = uniqueUris.first(),
                        targetPackId = targetPackId
                    )
                )
            }
            PickerRouteDecision.BATCH_IMPORT -> {
                viewModel.navigateTo(
                    AppRoute.BatchImport(
                        uris = uniqueUris,
                        targetPackId = targetPackId
                    )
                )
            }
        }
    }

    private val pickAdditionalBatchPhotos = registerForActivityResult(
        ActivityResultContracts.PickMultipleVisualMedia(BatchImportPlanner.MAX_PACK_STICKERS)
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.appendBatchUris(uris)
        }
    }

    private val pickVideoOrGif = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val mime = contentResolver.getType(uri).orEmpty()
            val isVid = mime.startsWith("video/")
            viewModel.replaceRoute(
                AppRoute.AnimatedEditor(
                    sourceUri = uri,
                    isVideo = isVid,
                    targetPackId = pendingTargetPackId
                )
            )
        }
    }

    private val takeCameraPhoto = registerForActivityResult(
        ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        pendingCameraUri = null
        if (success && uri != null) {
            viewModel.navigateTo(
                AppRoute.StaticEditor(
                    sourceUri = uri,
                    targetPackId = pendingTargetPackId
                )
            )
        }
    }

    private val importBackupPicker = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importPackBackup(uri)
        }
    }

    private val whatsAppAddLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.onWhatsAppExportResult(result.resultCode, result.data)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingShareIntent(intent)

        setContent {
            StickerForgeTheme {
                val state by viewModel.uiState.collectAsState()
                val snackbarHostState = remember { SnackbarHostState() }

                LaunchedEffect(Unit) {
                    viewModel.messages.collect { msg ->
                        snackbarHostState.showSnackbar(msg)
                    }
                }

                BackHandler(enabled = state.route != AppRoute.Home) {
                    viewModel.navigateBack()
                }

                Scaffold(
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    snackbarHost = { SnackbarHost(snackbarHostState) }
                ) { innerPadding ->
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        when (val route = state.route) {
                            is AppRoute.Home -> {
                                HomeScreen(
                                    packs = state.packs,
                                    statuses = state.whatsAppStatuses,
                                    mlKitState = state.mlKitState,
                                    repository = viewModel.repository,
                                    onPickPhoto = {
                                        pendingTargetPackId = null
                                        pendingTrayPackId = null
                                        pendingAnimatedPickMode = false
                                        pendingForceBatchMode = false
                                        pickMultiplePhotos.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onPickAnimatedMedia = {
                                        pendingTargetPackId = null
                                        viewModel.navigateTo(AppRoute.AnimatedEditor(sourceUri = null, targetPackId = null))
                                    },
                                    onCreateTextSticker = {
                                        viewModel.navigateTo(AppRoute.TextSticker(targetPackId = null))
                                    },
                                    onBatchImport = {
                                        pendingTargetPackId = null
                                        pendingForceBatchMode = true
                                        pickMultiplePhotos.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onImportBackup = {
                                        importBackupPicker.launch(arrayOf("*/*"))
                                    },
                                    onCreatePack = { name, pub, anim ->
                                        viewModel.createPack(name, pub, anim, openAfter = true)
                                    },
                                    onOpenPack = { packId ->
                                        viewModel.navigateTo(AppRoute.PackDetail(packId))
                                    },
                                    onExportPack = { pack ->
                                        launchWhatsAppExport(pack, null)
                                    }
                                )
                            }

                            is AppRoute.PackDetail -> {
                                val pack = state.packs.firstOrNull { it.identifier == route.packId }
                                if (pack == null) {
                                    LaunchedEffect(route.packId) { viewModel.navigateBack() }
                                } else {
                                    val status = state.whatsAppStatuses[pack.identifier]
                                        ?: de.emilio.stickerforge.model.WhatsAppPackStatus()
                                    val validation = remember(pack) { viewModel.validatePack(pack) }

                                    PackDetailScreen(
                                        pack = pack,
                                        allPacks = state.packs,
                                        status = status,
                                        validation = validation,
                                        repository = viewModel.repository,
                                        onBack = { viewModel.navigateBack() },
                                        onEditMeta = { name, pub ->
                                            viewModel.updatePackMeta(pack.identifier, name, pub)
                                        },
                                        onPickTrayImage = {
                                            pendingTrayPackId = pack.identifier
                                            pendingAnimatedPickMode = false
                                            pickSinglePhoto.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        onAddFromGallery = {
                                            pendingTargetPackId = pack.identifier
                                            pendingTrayPackId = null
                                            pendingAnimatedPickMode = false
                                            pendingForceBatchMode = false
                                            pickMultiplePhotos.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        onAddFromCamera = {
                                            launchCameraForPack(pack.identifier)
                                        },
                                        onAddAnimatedMedia = {
                                            pendingTargetPackId = pack.identifier
                                            viewModel.navigateTo(
                                                AppRoute.AnimatedEditor(sourceUri = null, targetPackId = pack.identifier)
                                            )
                                        },
                                        onAddTextSticker = {
                                            viewModel.navigateTo(AppRoute.TextSticker(targetPackId = pack.identifier))
                                        },
                                        onAddBatch = {
                                            pendingTargetPackId = pack.identifier
                                            pendingForceBatchMode = true
                                            pickMultiplePhotos.launch(
                                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                            )
                                        },
                                        onExportWhatsApp = { targetPkg ->
                                            launchWhatsAppExport(pack, targetPkg)
                                        },
                                        onExportBackup = {
                                            viewModel.exportPackBackupFile(pack) { uri ->
                                                val share = Intent(Intent.ACTION_SEND).apply {
                                                    type = "application/octet-stream"
                                                    putExtra(Intent.EXTRA_STREAM, uri)
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                startActivity(Intent.createChooser(share, "Pack als .wastickers teilen"))
                                            }
                                        },
                                        onClonePack = { viewModel.clonePack(pack.identifier) },
                                        onDeletePack = { viewModel.deletePack(pack.identifier) },
                                        onEditSticker = { sticker ->
                                            viewModel.navigateTo(
                                                AppRoute.StaticEditor(
                                                    editPackId = pack.identifier,
                                                    editStickerId = sticker.id
                                                )
                                            )
                                        },
                                        onUpdateEmojis = { st, emojis ->
                                            viewModel.updateStickerEmojis(pack.identifier, st.id, emojis)
                                        },
                                        onReorderSticker = { from, to ->
                                            viewModel.reorderSticker(pack.identifier, from, to)
                                        },
                                        onDuplicateSticker = { st ->
                                            viewModel.duplicateSticker(pack.identifier, st.id)
                                        },
                                        onSetTrayFromSticker = { st ->
                                            viewModel.setTrayFromSticker(pack.identifier, st.id)
                                        },
                                        onMoveOrCopySticker = { st, targetId, move ->
                                            viewModel.moveOrCopySticker(pack.identifier, targetId, st.id, move)
                                        },
                                        onShareSticker = { st ->
                                            viewModel.shareSingleStickerFile(pack.identifier, st.imageFileName) { uri ->
                                                val share = Intent(Intent.ACTION_SEND).apply {
                                                    type = "image/webp"
                                                    putExtra(Intent.EXTRA_STREAM, uri)
                                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                                }
                                                startActivity(Intent.createChooser(share, "Sticker teilen"))
                                            }
                                        },
                                        onDeleteSticker = { st ->
                                            viewModel.deleteSticker(pack.identifier, st.id)
                                        }
                                    )
                                }
                            }

                            is AppRoute.StaticEditor -> {
                                StaticEditorScreen(
                                    sourceUri = route.sourceUri,
                                    editPackId = route.editPackId,
                                    editStickerId = route.editStickerId,
                                    initialTargetPackId = route.targetPackId,
                                    staticPacks = state.packs.filter { !it.animatedStickerPack },
                                    repository = viewModel.repository,
                                    onBack = { viewModel.navigateBack() },
                                    onCreatePack = { name, pub, anim -> viewModel.createPack(name, pub, anim, openAfter = false) },
                                    onSave = { packId, webpBytes, emojis, replaceId ->
                                        viewModel.saveStaticSticker(packId, webpBytes, emojis, replaceId) { savedPackId ->
                                            viewModel.navigateToPackDetailClean(savedPackId)
                                        }
                                    },
                                    onToast = { viewModel.showMessage(it) }
                                )
                            }

                            is AppRoute.AnimatedEditor -> {
                                AnimatedEditorScreen(
                                    sourceUri = route.sourceUri,
                                    isVideoHint = route.isVideo,
                                    initialTargetPackId = route.targetPackId,
                                    animatedPacks = state.packs.filter { it.animatedStickerPack },
                                    onBack = { viewModel.navigateBack() },
                                    onPickVideoOrGif = {
                                        pendingTargetPackId = route.targetPackId
                                        pickVideoOrGif.launch(arrayOf("video/*", "image/gif", "image/webp"))
                                    },
                                    onPickPhotoForMotion = {
                                        pendingTargetPackId = route.targetPackId
                                        pendingTrayPackId = null
                                        pendingAnimatedPickMode = true
                                        pickSinglePhoto.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onCreatePack = { name, pub, anim -> viewModel.createPack(name, pub, anim, openAfter = false) },
                                    onSave = { packId, webpBytes, emojis ->
                                        viewModel.saveAnimatedSticker(packId, webpBytes, emojis) { savedPackId ->
                                            viewModel.replaceRoute(AppRoute.PackDetail(savedPackId))
                                        }
                                    },
                                    onToast = { viewModel.showMessage(it) }
                                )
                            }

                            is AppRoute.TextSticker -> {
                                TextStickerScreen(
                                    initialTargetPackId = route.targetPackId,
                                    staticPacks = state.packs.filter { !it.animatedStickerPack },
                                    onBack = { viewModel.navigateBack() },
                                    onCreatePack = { name, pub, anim -> viewModel.createPack(name, pub, anim, openAfter = false) },
                                    onSave = { packId, webpBytes, emojis ->
                                        viewModel.saveStaticSticker(packId, webpBytes, emojis, null) { savedPackId ->
                                            viewModel.replaceRoute(AppRoute.PackDetail(savedPackId))
                                        }
                                    }
                                )
                            }

                            is AppRoute.BatchImport -> {
                                BatchImportScreen(
                                    uris = route.uris,
                                    initialTargetPackId = route.targetPackId,
                                    staticPacks = state.packs.filter { !it.animatedStickerPack },
                                    onBack = { viewModel.navigateBack() },
                                    onAddMoreImages = {
                                        pickAdditionalBatchPhotos.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    onRemoveImage = { uri -> viewModel.removeBatchUri(uri) },
                                    onOpenSingleInEditor = { uri, packId ->
                                        viewModel.replaceRoute(
                                            AppRoute.StaticEditor(
                                                sourceUri = uri,
                                                targetPackId = packId
                                            )
                                        )
                                    },
                                    onCreatePack = { name, pub, anim -> viewModel.createPack(name, pub, anim, openAfter = false) },
                                    onStartBatch = { items, packId, fallbackShape, outlineW, outlineCol, shadow, emojis, createOverflow, onProg, onDone ->
                                        viewModel.runBatchImport(
                                            items = items,
                                            packId = packId,
                                            fallbackShape = fallbackShape,
                                            outlineWidthPx = outlineW,
                                            outlineColor = outlineCol,
                                            dropShadow = shadow,
                                            emojis = emojis,
                                            createOverflowPack = createOverflow,
                                            onProgress = onProg,
                                            onFinished = { summary ->
                                                onDone(summary)
                                                viewModel.navigateToPackDetailClean(summary.destinationPackId)
                                            }
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        viewModel.refreshPacks()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingShareIntent(intent)
    }

    private fun launchWhatsAppExport(pack: de.emilio.stickerforge.model.StickerPack, targetPackage: String?) {
        val (intent, error) = viewModel.prepareWhatsAppExportIntent(pack, targetPackage)
        if (error != null || intent == null) {
            viewModel.showMessage(error ?: "WhatsApp Export nicht möglich.")
            return
        }
        try {
            if (targetPackage == null) {
                whatsAppAddLauncher.launch(Intent.createChooser(intent, "Zu WhatsApp hinzufügen"))
            } else {
                whatsAppAddLauncher.launch(intent)
            }
        } catch (_: Exception) {
            viewModel.showMessage("WhatsApp konnte nicht geöffnet werden – bitte prüfen ob WhatsApp aktuell ist.")
        }
    }

    private fun launchCameraForPack(packId: String) {
        try {
            val camDir = File(cacheDir, "camera").apply { mkdirs() }
            val photoFile = File(camDir, "capture_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(this, "${BuildConfig.APPLICATION_ID}.fileprovider", photoFile)
            pendingTargetPackId = packId
            pendingCameraUri = uri
            takeCameraPhoto.launch(uri)
        } catch (e: Exception) {
            viewModel.showMessage("Kamera konnte nicht gestartet werden: ${e.message}")
        }
    }

    private fun handleIncomingShareIntent(intent: Intent?) {
        if (intent == null) return
        val type = intent.type.orEmpty().lowercase()
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val uri = getParcelableUri(intent, Intent.EXTRA_STREAM) ?: return
                if (type.startsWith("video/") || type.contains("gif")) {
                    viewModel.navigateTo(AppRoute.AnimatedEditor(sourceUri = uri, isVideo = type.startsWith("video/")))
                } else if (type.startsWith("image/")) {
                    viewModel.navigateTo(AppRoute.StaticEditor(sourceUri = uri))
                }
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val streamUris = getParcelableUriList(intent, Intent.EXTRA_STREAM)
                val clipUris = buildList {
                    val clip = intent.clipData
                    if (clip != null) {
                        for (i in 0 until clip.itemCount) {
                            clip.getItemAt(i).uri?.let { add(it) }
                        }
                    }
                }
                val combined = (streamUris + clipUris)
                    .distinct()
                    .filter { uri ->
                        if (type.startsWith("image/")) true
                        else contentResolver.getType(uri).orEmpty().lowercase().startsWith("image/")
                    }
                    .take(BatchImportPlanner.MAX_PACK_STICKERS)
                if (combined.isNotEmpty()) {
                    viewModel.navigateTo(AppRoute.BatchImport(uris = combined))
                }
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun getParcelableUri(intent: Intent, key: String): Uri? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(key, Uri::class.java)
        } else {
            intent.getParcelableExtra(key)
        }
    }

    @Suppress("DEPRECATION")
    private fun getParcelableUriList(intent: Intent, key: String): List<Uri> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableArrayListExtra(key, Uri::class.java).orEmpty()
        } else {
            intent.getParcelableArrayListExtra<Uri>(key).orEmpty()
        }
    }
}
