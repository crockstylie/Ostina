package fr.antoinehory.ostina

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.util.Log
import android.view.KeyEvent
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.core.content.FileProvider
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import fr.antoinehory.ostina.data.engine.tsf.TsfNativeAudioEngine
import fr.antoinehory.ostina.data.repository.LibraryRepository
import fr.antoinehory.ostina.data.storage.SoundFontStorage
import fr.antoinehory.ostina.ui.library.BatchImportOptionsDialog
import fr.antoinehory.ostina.ui.library.BatchImportProgressDialog
import fr.antoinehory.ostina.ui.library.BatchImportReportDialog
import fr.antoinehory.ostina.ui.library.BatchImportSource
import fr.antoinehory.ostina.ui.library.ImportSourceChooserDialog
import fr.antoinehory.ostina.ui.library.LibraryEvent
import fr.antoinehory.ostina.ui.library.LibraryScreen
import fr.antoinehory.ostina.ui.library.LibraryViewModel
import fr.antoinehory.ostina.ui.navigation.OstinaTab
import fr.antoinehory.ostina.ui.nearby.NearbyLobbyScreen
import fr.antoinehory.ostina.ui.nearby.NearbyLobbyViewModel
import fr.antoinehory.ostina.ui.nearby.NearbyUiEvent
import fr.antoinehory.ostina.ui.playlists.PlaylistsScreen
import fr.antoinehory.ostina.ui.reader.PedalAction
import fr.antoinehory.ostina.ui.reader.PedalKeyHandler
import fr.antoinehory.ostina.ui.reader.ScoreReaderRoute
import fr.antoinehory.ostina.ui.reader.ScoreReaderViewModel
import fr.antoinehory.ostina.ui.theme.OstinaColors
import fr.antoinehory.ostina.ui.theme.OstinaTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

class MainActivity : ComponentActivity() {

    private val libraryViewModel: LibraryViewModel by viewModels()
    private val readerViewModel: ScoreReaderViewModel by viewModels()
    private val nearbyViewModel: NearbyLobbyViewModel by viewModels()
    private val pedalKeyHandler = PedalKeyHandler()
    private var isReaderVisible: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        libraryViewModel.attachRepository(applicationContext)
        (readerViewModel.audioEngine as? TsfNativeAudioEngine)
            ?.attachContext(applicationContext)
        readerViewModel.attachSoundFontStorage(SoundFontStorage(applicationContext))
        libraryViewModel.getRepository()?.let { repo ->
            readerViewModel.attachLibraryRepository(repo)
            nearbyViewModel.attach(applicationContext, repo)
        }

        intent?.data?.let(::handleIncomingUri)

        setContent {
            val libraryState by libraryViewModel.uiState.collectAsStateWithLifecycle()
            val nearbyState by nearbyViewModel.sessionState.collectAsStateWithLifecycle()
            val trustedPeers by nearbyViewModel.trustedPeers.collectAsStateWithLifecycle()
            var selectedTab by rememberSaveable { mutableStateOf(OstinaTab.LIBRARY) }
            var showReader by rememberSaveable { mutableStateOf(false) }
            var showImportChooser by remember { mutableStateOf(false) }
            isReaderVisible = showReader
            val snackbarHostState = remember { SnackbarHostState() }

            val importMultiLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenMultipleDocuments()
            ) { uris: List<Uri> ->
                if (uris.isNotEmpty()) handleMultipleIncomingUris(uris)
            }
            val importFolderLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocumentTree()
            ) { treeUri: Uri? ->
                if (treeUri != null) handleFolderTreeUri(treeUri)
            }
            val sf2ImportLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                if (uri != null) handleSoundFontImportUri(uri)
            }

            LaunchedEffect(Unit) {
                libraryViewModel.events.collect { event ->
                    when (event) {
                        is LibraryEvent.OpenScore -> {
                            readerViewModel.openLibraryScore(event.score)
                            showReader = true
                        }
                        is LibraryEvent.ShareOstinaFile -> {
                            shareOstinaFile(event.file, event.title)
                        }
                    }
                }
            }

            LaunchedEffect(Unit) {
                nearbyViewModel.events.collect { event ->
                    when (event) {
                        is NearbyUiEvent.ExportReady -> shareOstinaFile(event.file, event.title)
                        is NearbyUiEvent.Message -> snackbarHostState.showSnackbar(event.text)
                        is NearbyUiEvent.SyncReceived -> {
                            val sync = event.syncState
                            val targetScore = if (sync.activeScoreHash.isNotBlank()) {
                                libraryState.allScores.firstOrNull { it.contentHash == sync.activeScoreHash }
                                    ?: libraryViewModel.getRepository()?.getScoreByContentHash(sync.activeScoreHash)
                            } else null
                            readerViewModel.applyNearbySync(sync, targetScore)
                            if (targetScore != null && !showReader) {
                                showReader = true
                            }
                        }
                    }
                }
            }

            LaunchedEffect(libraryState.errorMessage, libraryState.statusMessage) {
                val msg = libraryState.errorMessage ?: libraryState.statusMessage
                if (msg != null) {
                    snackbarHostState.showSnackbar(msg)
                    libraryViewModel.clearMessages()
                }
            }

            OstinaTheme(darkTheme = true) {
                if (showReader) {
                    BackHandler {
                        readerViewModel.closeReader()
                        showReader = false
                    }
                    ScoreReaderRoute(
                        viewModel = readerViewModel,
                        onImportClick = { showImportChooser = true },
                        onImportSoundFontClick = { sf2ImportLauncher.launch(arrayOf("*/*")) },
                        onBackClick = {
                            readerViewModel.closeReader()
                            showReader = false
                        },
                        nearbySyncLeaderName = nearbyState.activeLeaderName
                            ?.takeIf { nearbyState.mode == fr.antoinehory.ostina.data.nearby.NearbySessionMode.CONNECTED_CLIENT },
                        isNearbySyncPaused = nearbyState.isLocalSyncPaused,
                        onToggleNearbySyncPause = nearbyViewModel::toggleLocalSyncPause,
                        onRejoinNearbySync = nearbyViewModel::rejoinSync
                    )
                } else {
                    if (selectedTab == OstinaTab.LIBRARY && libraryState.isSelectionMode) {
                        BackHandler { libraryViewModel.onClearSelection() }
                    }
                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        floatingActionButton = {
                            if (selectedTab == OstinaTab.LIBRARY && !libraryState.isSelectionMode) {
                                ExtendedFloatingActionButton(
                                    onClick = { showImportChooser = true },
                                    containerColor = OstinaColors.Limetine,
                                    contentColor = OstinaColors.Obsidian,
                                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                                    text = { Text(stringResource(R.string.library_import_fab)) }
                                )
                            }
                        },
                        bottomBar = {
                            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                                OstinaTab.entries.forEach { tab ->
                                    val selected = selectedTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { selectedTab = tab },
                                        icon = { Icon(tab.icon, contentDescription = null) },
                                        label = { Text(stringResource(tab.labelRes)) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = OstinaColors.Obsidian,
                                            selectedTextColor = OstinaColors.Limetine,
                                            indicatorColor = OstinaColors.Limetine,
                                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                            unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    )
                                }
                            }
                        }
                    ) { innerPadding ->
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            when (selectedTab) {
                                OstinaTab.LIBRARY -> LibraryScreen(
                                    uiState = libraryState,
                                    onSearchQueryChanged = libraryViewModel::onSearchQueryChanged,
                                    onGroupSelected = libraryViewModel::onGroupSelected,
                                    onFavoritesFilterToggled = libraryViewModel::onFavoritesFilterToggled,
                                    onToggleFavorite = libraryViewModel::toggleScoreFavorite,
                                    onToggleScoreSelection = libraryViewModel::onToggleScoreSelection,
                                    onSelectAllFiltered = libraryViewModel::onSelectAllFiltered,
                                    onClearSelection = libraryViewModel::onClearSelection,
                                    onBatchToggleFavorites = libraryViewModel::toggleSelectedFavorites,
                                    onBatchAssignGroup = libraryViewModel::assignGroupToSelected,
                                    onBatchAddToPlaylist = libraryViewModel::addSelectedToPlaylist,
                                    onBatchCreatePlaylist = libraryViewModel::createPlaylistFromSelected,
                                    onBatchDeleteSelected = libraryViewModel::deleteSelectedScores,
                                    onOpenScore = { score ->
                                        readerViewModel.openLibraryScore(score)
                                        showReader = true
                                    },
                                    onExportScore = libraryViewModel::exportScore,
                                    onUpdateScoreGroup = libraryViewModel::updateScoreGroup,
                                    onRenameGroup = libraryViewModel::renameGroupTag,
                                    onDeleteScore = libraryViewModel::deleteScore,
                                    onAddScoreToPlaylist = libraryViewModel::addScoreToPlaylist,
                                    onImportClick = { showImportChooser = true },
                                    onSettingsPlaceholderClick = {
                                        Toast.makeText(
                                            this@MainActivity,
                                            getString(R.string.library_settings_soon),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    onInfoPlaceholderClick = {
                                        Toast.makeText(
                                            this@MainActivity,
                                            getString(R.string.library_info_soon),
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                )

                                OstinaTab.PLAYLISTS -> PlaylistsScreen(
                                    uiState = libraryState,
                                    onGroupSelected = libraryViewModel::onPlaylistGroupSelected,
                                    onCreatePlaylist = libraryViewModel::createPlaylist,
                                    onRenamePlaylist = libraryViewModel::renamePlaylist,
                                    onDuplicatePlaylist = libraryViewModel::duplicatePlaylist,
                                    onDeletePlaylist = libraryViewModel::deletePlaylist,
                                    onUpdatePlaylistOrder = libraryViewModel::setPlaylistScores,
                                    onExportPlaylist = libraryViewModel::exportPlaylist,
                                    onLaunchSetlist = { setlist ->
                                        readerViewModel.openSetlist(setlist, startIndex = 0)
                                        showReader = true
                                    }
                                )

                                OstinaTab.NEARBY -> NearbyLobbyScreen(
                                    state = nearbyState,
                                    trustedPeers = trustedPeers,
                                    scores = libraryState.allScores,
                                    setlists = libraryState.setlists,
                                    groupTags = libraryState.groupTags,
                                    onCreateRoom = nearbyViewModel::createRoom,
                                    onStartDiscovery = nearbyViewModel::startDiscovery,
                                    onConnectToHost = nearbyViewModel::connectToHost,
                                    onLeaveRoom = nearbyViewModel::leaveRoom,
                                    onUpdateRoomName = nearbyViewModel::updateRoomName,
                                    onUpdateProfile = nearbyViewModel::updateProfile,
                                    onUpdateRoomMode = nearbyViewModel::updateRoomMode,
                                    onUpdateRole = nearbyViewModel::updateRole,
                                    onRegeneratePin = nearbyViewModel::regeneratePin,
                                    onToggleSyncEnabled = nearbyViewModel::toggleSyncEnabled,
                                    onToggleTrustedPeer = nearbyViewModel::toggleTrustedPeer,
                                    onRemoveTrustedPeer = nearbyViewModel::removeTrustedPeer,
                                    onShareScoreP2p = nearbyViewModel::shareScoreP2p,
                                    onShareSetlistP2p = nearbyViewModel::shareSetlistP2p,
                                    onShareGroupP2p = { groupTag -> nearbyViewModel.shareGroupP2p(groupTag, libraryState.allScores) },
                                    onShareFullBackupP2p = { nearbyViewModel.shareFullBackupP2p(libraryState.allScores) },
                                    onExportScoreFile = libraryViewModel::exportScore,
                                    onExportSetlistFile = libraryViewModel::exportPlaylist,
                                    onExportGroupFile = nearbyViewModel::exportGroupFile,
                                    onExportFullBackupFile = nearbyViewModel::exportFullBackupFile
                                )
                            }
                        }
                    }
                }

                if (showImportChooser) {
                    ImportSourceChooserDialog(
                        onPickFiles = {
                            showImportChooser = false
                            importMultiLauncher.launch(arrayOf("*/*"))
                        },
                        onPickFolder = {
                            showImportChooser = false
                            importFolderLauncher.launch(null)
                        },
                        onDismiss = { showImportChooser = false }
                    )
                }

                libraryState.pendingBatchSources?.let { pending ->
                    BatchImportOptionsDialog(
                        fileCount = pending.size,
                        existingTags = libraryState.groupTags,
                        initialGroupTag = libraryState.selectedGroupTag.orEmpty(),
                        defaultSetlistName = libraryState.pendingBatchDefaultSetlistName,
                        onConfirm = libraryViewModel::startBatchImport,
                        onDismiss = libraryViewModel::cancelPendingBatchImport
                    )
                }

                libraryState.batchImportProgress?.let { progress ->
                    BatchImportProgressDialog(
                        progress = progress,
                        onCancel = libraryViewModel::cancelActiveBatchImport
                    )
                }

                libraryState.batchImportReport?.let { report ->
                    BatchImportReportDialog(
                        report = report,
                        onDismiss = libraryViewModel::dismissBatchReport
                    )
                }
            }
        }
    }

    @SuppressLint("RestrictedApi")
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (isReaderVisible) {
            val action = pedalKeyHandler.onKeyEvent(
                action = event.action,
                keyCode = event.keyCode,
                repeatCount = event.repeatCount
            )
            if (action != null) {
                when (action) {
                    PedalAction.TOGGLE_PLAY_PAUSE -> readerViewModel.togglePlayPause()
                    PedalAction.NEXT_PAGE_OR_SCORE -> {
                        if (readerViewModel.uiState.value.hasNextInSetlist) {
                            readerViewModel.openNextInSetlist()
                        } else {
                            readerViewModel.togglePlayPause()
                        }
                    }
                    PedalAction.PREVIOUS_PAGE_OR_SCORE -> {
                        if (readerViewModel.uiState.value.hasPrevInSetlist) {
                            readerViewModel.openPreviousInSetlist()
                        } else {
                            readerViewModel.stopPlayback()
                        }
                    }
                }
                return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            readerViewModel.onBackgrounded()
        }
    }

    private fun handleIncomingUri(uri: Uri) {
        val fileName = queryDisplayName(uri) ?: uri.lastPathSegment ?: "score.musicxml"
        val bytes = runCatching {
            contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull() ?: return
        libraryViewModel.importFileBytes(fileName, bytes, openAfterImport = true)
    }

    private fun handleMultipleIncomingUris(uris: List<Uri>) {
        lifecycleScope.launch(Dispatchers.IO) {
            val sources = uris.mapIndexed { idx, uri ->
                val name = queryDisplayName(uri) ?: uri.lastPathSegment ?: "score_$idx"
                BatchImportSource(
                    fileName = name,
                    readBytes = { readUriBytesWithTimeout(uri, name) }
                )
            }
            if (sources.isNotEmpty()) {
                libraryViewModel.prepareBatchSources(sources)
            } else {
                libraryViewModel.finishScanningWithError(getString(R.string.batch_folder_empty))
            }
        }
    }

    private fun handleFolderTreeUri(treeUri: Uri) {
        libraryViewModel.updateScanningProgress(0, 0, treeUri.lastPathSegment.orEmpty())
        lifecycleScope.launch(Dispatchers.IO) {
            Log.i(TAG_IMPORT, "Scanning tree URI: $treeUri")
            val rootDocId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }
                .onFailure { Log.w(TAG_IMPORT, "getTreeDocumentId failed", it) }
                .getOrNull()
            if (rootDocId == null) {
                libraryViewModel.finishScanningWithError(
                    getString(R.string.batch_read_failed, "invalid folder URI")
                )
                return@launch
            }
            val folderName = queryTreeDisplayName(treeUri, rootDocId)
                ?: treeUri.lastPathSegment?.substringAfterLast(':').orEmpty()

            val discovered = mutableListOf<Pair<Uri, String>>()
            var queryError: String? = null
            collectTreeCandidates(treeUri, rootDocId, discovered, maxDepth = 4) { err ->
                queryError = err.message ?: err.javaClass.simpleName
                Log.w(TAG_IMPORT, "Tree query error: $queryError", err)
            }
            Log.i(TAG_IMPORT, "Discovered ${discovered.size} candidate file(s) in '$folderName'")

            if (discovered.isEmpty()) {
                libraryViewModel.finishScanningWithError(
                    if (queryError != null) {
                        getString(R.string.batch_read_failed, queryError)
                    } else {
                        getString(R.string.batch_folder_empty)
                    }
                )
                return@launch
            }

            // Ouvre immédiatement le dialogue d'options sans attendre le téléchargement Drive de 99 fichiers !
            val sources = discovered.map { (docUri, name) ->
                BatchImportSource(
                    fileName = name,
                    readBytes = { readUriBytesWithTimeout(docUri, name) }
                )
            }
            libraryViewModel.prepareBatchSources(sources, defaultSetlistName = folderName)
        }
    }

    /**
     * Lit un URI SAF (y compris Google Drive) avec timeout strict de 15 s sur un thread dédié
     * afin d'éviter tout blocage infini si le cloud provider ne répond pas.
     */
    private suspend fun readUriBytesWithTimeout(
        uri: Uri,
        label: String,
        timeoutMs: Long = READ_TIMEOUT_MS
    ): Result<ByteArray> = withContext(Dispatchers.IO) {
        val started = System.currentTimeMillis()
        Log.i(TAG_IMPORT, "Reading '$label'...")
        val executor = Executors.newSingleThreadExecutor()
        val future = executor.submit<ByteArray> {
            contentResolver.openInputStream(uri)?.use { it.readBytes() }
                ?: error("Empty input stream")
        }
        try {
            val bytes = future.get(timeoutMs, TimeUnit.MILLISECONDS)
            val elapsed = System.currentTimeMillis() - started
            Log.i(TAG_IMPORT, "Read '$label' OK (${bytes.size} bytes in ${elapsed} ms)")
            Result.success(bytes)
        } catch (_: TimeoutException) {
            future.cancel(true)
            Log.w(TAG_IMPORT, "Timeout reading '$label' after ${timeoutMs} ms")
            Result.failure(TimeoutException("Timeout after ${timeoutMs / 1000}s"))
        } catch (err: Exception) {
            val cause = err.cause ?: err
            Log.w(TAG_IMPORT, "Error reading '$label': ${cause.message}", cause)
            Result.failure(cause)
        } finally {
            executor.shutdownNow()
        }
    }

    private fun collectTreeCandidates(
        treeUri: Uri,
        parentDocId: String,
        out: MutableList<Pair<Uri, String>>,
        maxDepth: Int,
        onError: (Throwable) -> Unit
    ) {
        if (maxDepth < 0) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )
        runCatching {
            val cursor = contentResolver.query(childrenUri, projection, null, null, null)
            if (cursor == null) {
                Log.w(TAG_IMPORT, "Null cursor for $childrenUri")
                return@runCatching
            }
            cursor.use { c ->
                Log.i(TAG_IMPORT, "Listed ${c.count} item(s) in $parentDocId")
                while (c.moveToNext()) {
                    val docId = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    val mime = c.getString(2) ?: ""
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                        collectTreeCandidates(treeUri, docId, out, maxDepth - 1, onError)
                    } else if (LibraryRepository.isSupportedImportFileName(name) ||
                        name.endsWith(".zip", ignoreCase = true)
                    ) {
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                        out.add(docUri to name)
                    }
                }
            }
        }.onFailure(onError)
    }

    companion object {
        private const val TAG_IMPORT = "OstinaImport"
        private const val READ_TIMEOUT_MS = 15_000L
    }

    private fun queryTreeDisplayName(treeUri: Uri, docId: String): String? {
        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
        return runCatching {
            contentResolver.query(docUri, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)
                ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
        }.getOrNull()
    }

    private fun handleSoundFontImportUri(uri: Uri) {
        val fileName = queryDisplayName(uri) ?: uri.lastPathSegment ?: "custom.sf2"
        val bytes = runCatching {
            contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull() ?: return
        readerViewModel.importSoundFont(fileName, bytes)
    }

    private fun shareOstinaFile(file: File, title: String) {
        val uri = FileProvider.getUriForFile(
            this,
            "$packageName.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, title)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(shareIntent, getString(R.string.library_export_ostina)))
    }

    private fun queryDisplayName(uri: Uri): String? {
        return contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }
}
