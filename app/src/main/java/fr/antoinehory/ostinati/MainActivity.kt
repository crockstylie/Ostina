package fr.antoinehory.ostinati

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
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.foundation.isSystemInDarkTheme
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
import fr.antoinehory.ostinati.data.engine.tsf.SoundFontTestTone
import fr.antoinehory.ostinati.data.engine.tsf.TsfNativeAudioEngine
import fr.antoinehory.ostinati.data.preferences.AppSettings
import fr.antoinehory.ostinati.data.preferences.AppThemeMode
import fr.antoinehory.ostinati.data.preferences.OstinatiPreferences
import fr.antoinehory.ostinati.data.repository.LibraryRepository
import fr.antoinehory.ostinati.data.storage.SoundFontStorage
import fr.antoinehory.ostinati.data.update.InAppUpdateController
import fr.antoinehory.ostinati.data.update.InAppUpdateUiState
import fr.antoinehory.ostinati.ui.components.InAppUpdateDialog
import fr.antoinehory.ostinati.ui.info.InfoScreen
import fr.antoinehory.ostinati.ui.library.BatchImportOptionsDialog
import fr.antoinehory.ostinati.ui.library.BatchImportProgressDialog
import fr.antoinehory.ostinati.ui.library.BatchImportReportDialog
import fr.antoinehory.ostinati.ui.library.BatchImportSource
import fr.antoinehory.ostinati.ui.library.ImportSourceChooserDialog
import fr.antoinehory.ostinati.ui.library.LibraryEvent
import fr.antoinehory.ostinati.ui.library.LibraryScreen
import fr.antoinehory.ostinati.ui.library.LibraryViewModel
import fr.antoinehory.ostinati.ui.navigation.OstinatiTab
import fr.antoinehory.ostinati.ui.nearby.NearbyLobbyScreen
import fr.antoinehory.ostinati.ui.nearby.NearbyLobbyViewModel
import fr.antoinehory.ostinati.ui.metronome.MetronomeScreen
import fr.antoinehory.ostinati.ui.nearby.NearbyUiEvent
import fr.antoinehory.ostinati.ui.playlists.PlaylistsScreen
import fr.antoinehory.ostinati.ui.reader.PedalAction
import fr.antoinehory.ostinati.ui.reader.PedalKeyHandler
import fr.antoinehory.ostinati.ui.reader.ScoreReaderRoute
import fr.antoinehory.ostinati.ui.reader.ScoreReaderViewModel
import fr.antoinehory.ostinati.ui.settings.SettingsScreen
import fr.antoinehory.ostinati.ui.share.ShareScreen
import fr.antoinehory.ostinati.ui.theme.OstinatiColors
import fr.antoinehory.ostinati.ui.theme.OstinatiTheme
import fr.antoinehory.ostinati.ui.util.LocaleHelper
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
    private lateinit var preferences: OstinatiPreferences
    private lateinit var soundFontStorage: SoundFontStorage
    private lateinit var inAppUpdateController: InAppUpdateController

    private val appUpdateLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { _ ->
        // Le résultat de l'installation flexible est suivi via InstallStateUpdatedListener.
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        preferences = OstinatiPreferences(applicationContext)
        soundFontStorage = SoundFontStorage(applicationContext)
        inAppUpdateController = InAppUpdateController(applicationContext)
        inAppUpdateController.checkForUpdate()

        libraryViewModel.attachRepository(applicationContext)
        (readerViewModel.audioEngine as? TsfNativeAudioEngine)
            ?.attachContext(applicationContext)
        readerViewModel.attachSoundFontStorage(soundFontStorage)
        libraryViewModel.getRepository()?.let { repo ->
            readerViewModel.attachLibraryRepository(repo)
            nearbyViewModel.attach(applicationContext, repo)
        }

        intent?.data?.let(::handleIncomingUri)

        setContent {
            val libraryState by libraryViewModel.uiState.collectAsStateWithLifecycle()
            val readerState by readerViewModel.uiState.collectAsStateWithLifecycle()
            val nearbyState by nearbyViewModel.sessionState.collectAsStateWithLifecycle()
            val trustedPeers by nearbyViewModel.trustedPeers.collectAsStateWithLifecycle()
            val settings by preferences.appSettingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())
            val updateState by inAppUpdateController.uiState.collectAsStateWithLifecycle()
            var selectedTab by rememberSaveable { mutableStateOf(OstinatiTab.LIBRARY) }
            var showReader by rememberSaveable { mutableStateOf(false) }
            var showSettings by rememberSaveable { mutableStateOf(false) }
            var showInfo by rememberSaveable { mutableStateOf(false) }
            var showMetronome by rememberSaveable { mutableStateOf(false) }
            var showImportChooser by remember { mutableStateOf(false) }
            isReaderVisible = showReader
            val snackbarHostState = remember { SnackbarHostState() }

            LaunchedEffect(settings.audioSyncOffsetMs) {
                readerViewModel.audioEngine.setAudioSyncOffsetMs(settings.audioSyncOffsetMs)
            }
            LaunchedEffect(settings.metronomeAccentSoundKey, settings.metronomeBeatSoundKey) {
                readerViewModel.audioEngine.setMetronomeSounds(
                    settings.metronomeAccentSoundKey,
                    settings.metronomeBeatSoundKey
                )
            }

            // Lot 8.6 : Contrôles écouteurs Bluetooth (MediaSession native API 29+)
            val mediaSessionController = remember {
                fr.antoinehory.ostinati.data.engine.OstinatiMediaSessionController(
                    context = this@MainActivity,
                    onPlay = {
                        if (readerViewModel.uiState.value.playbackStatus != fr.antoinehory.ostinati.domain.playback.PlaybackStatus.PLAYING) {
                            readerViewModel.togglePlayPause()
                        }
                    },
                    onPause = {
                        if (readerViewModel.uiState.value.playbackStatus == fr.antoinehory.ostinati.domain.playback.PlaybackStatus.PLAYING) {
                            readerViewModel.togglePlayPause()
                        }
                    },
                    onStop = { readerViewModel.stopPlayback() },
                    onSkipToNext = {
                        if (readerViewModel.uiState.value.hasNextInSetlist) readerViewModel.openNextInSetlist()
                    },
                    onSkipToPrevious = {
                        val st = readerViewModel.uiState.value
                        if (readerViewModel.audioEngine.currentTimeMsAtomic.get() > 3_000L) {
                            readerViewModel.stopPlayback()
                        } else if (st.hasPrevInSetlist) {
                            readerViewModel.openPreviousInSetlist()
                        } else {
                            readerViewModel.stopPlayback()
                        }
                    }
                )
            }
            androidx.compose.runtime.DisposableEffect(Unit) {
                onDispose { mediaSessionController.release() }
            }
            LaunchedEffect(showReader, settings.bluetoothMediaControlsEnabled) {
                mediaSessionController.setEnabled(settings.bluetoothMediaControlsEnabled)
                mediaSessionController.setActive(showReader)
            }
            LaunchedEffect(readerState.playbackStatus, readerState.scoreDocument?.title) {
                val doc = readerState.scoreDocument
                if (doc != null) {
                    mediaSessionController.updateMetadata(doc.title, doc.composer)
                }
                mediaSessionController.updatePlaybackState(
                    isPlaying = readerState.playbackStatus == fr.antoinehory.ostinati.domain.playback.PlaybackStatus.PLAYING,
                    positionMs = readerViewModel.audioEngine.currentTimeMsAtomic.get(),
                    isStopped = readerState.playbackStatus == fr.antoinehory.ostinati.domain.playback.PlaybackStatus.IDLE ||
                        readerState.playbackStatus == fr.antoinehory.ostinati.domain.playback.PlaybackStatus.ENDED
                )
            }

            LaunchedEffect(settings.pedalNextAction, settings.pedalPrevAction, settings.pedalCenterAction) {
                pedalKeyHandler.nextKeyAction = settings.pedalNextAction
                pedalKeyHandler.prevKeyAction = settings.pedalPrevAction
                pedalKeyHandler.centerKeyAction = settings.pedalCenterAction
            }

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
            val restoreBackupLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument()
            ) { uri: Uri? ->
                if (uri != null) handleRestoreBackupUri(uri)
            }

            LaunchedEffect(Unit) {
                libraryViewModel.events.collect { event ->
                    when (event) {
                        is LibraryEvent.OpenScore -> {
                            readerViewModel.openLibraryScore(event.score)
                            showReader = true
                        }
                        is LibraryEvent.ShareOstinatiFile -> {
                            shareOstinatiFile(event.file, event.title)
                        }
                    }
                }
            }

            LaunchedEffect(Unit) {
                nearbyViewModel.events.collect { event ->
                    when (event) {
                        is NearbyUiEvent.ExportReady -> {
                            if (event.title == "Ostinati Backup") {
                                lifecycleScope.launch { preferences.recordBackupNow() }
                            }
                            shareOstinatiFile(event.file, event.title)
                        }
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

            LaunchedEffect(settings.accentColorArgb) {
                readerViewModel.setAccentColorArgb(settings.accentColorArgb)
            }
            LaunchedEffect(settings.defaultStaffLabelsMode) {
                readerViewModel.setGlobalStaffLabelsMode(settings.defaultStaffLabelsMode)
            }
            LaunchedEffect(settings.midiArticulationsEnabled) {
                readerViewModel.setMidiArticulationsEnabled(settings.midiArticulationsEnabled)
            }

            // Lot 9.8 : Mémoire de scroll et état de recherche hissés au-dessus de if (showReader)
            val libraryListState = rememberLazyListState()
            val playlistsListState = rememberLazyListState()
            var librarySearchExpanded by remember { mutableStateOf(false) }

            val darkTheme = when (settings.appThemeMode) {
                AppThemeMode.DARK -> true
                AppThemeMode.LIGHT -> false
                AppThemeMode.SYSTEM -> isSystemInDarkTheme()
            }

            OstinatiTheme(darkTheme = darkTheme, accentColorArgb = settings.accentColorArgb) {
                if (showReader) {
                    BackHandler {
                        if (readerState.isFullscreen) {
                            readerViewModel.setFullscreen(false)
                        } else {
                            readerViewModel.closeReader()
                            showReader = false
                        }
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
                            ?.takeIf { nearbyState.mode == fr.antoinehory.ostinati.data.nearby.NearbySessionMode.CONNECTED_CLIENT },
                        isNearbySyncPaused = nearbyState.isLocalSyncPaused,
                        onToggleNearbySyncPause = nearbyViewModel::toggleLocalSyncPause,
                        onRejoinNearbySync = nearbyViewModel::rejoinSync,
                        keepScreenOnEnabled = settings.keepScreenOn,
                        ecoModeEnabled = settings.ecoModeEnabled
                    )
                } else if (showSettings) {
                    BackHandler { showSettings = false }
                    SettingsScreen(
                        settings = settings,
                        soundFonts = readerState.soundFonts,
                        scoreCount = libraryState.allScores.size,
                        groupTags = libraryState.groupTags,
                        onBackClick = { showSettings = false },
                        onUpdateProfile = { name, instrument ->
                            nearbyViewModel.updateProfile(name, instrument)
                        },
                        onUpdateAppThemeMode = { mode ->
                            lifecycleScope.launch { preferences.updateAppThemeMode(mode) }
                        },
                        onUpdateDefaultSheetTheme = { mode ->
                            lifecycleScope.launch { preferences.updateDefaultSheetTheme(mode) }
                        },
                        onUpdateDefaultZoomScale = { zoom ->
                            lifecycleScope.launch { preferences.updateDefaultZoomScale(zoom) }
                        },
                        onUpdateAutoScrollAnticipated = { enabled ->
                            lifecycleScope.launch { preferences.updateAutoScrollAnticipated(enabled) }
                        },
                        onUpdateKeepScreenOn = { enabled ->
                            lifecycleScope.launch { preferences.updateKeepScreenOn(enabled) }
                        },
                        onUpdateEcoModeEnabled = { enabled ->
                            lifecycleScope.launch { preferences.updateEcoModeEnabled(enabled) }
                        },
                        onUpdateDefaultTouchLock = { enabled ->
                            lifecycleScope.launch { preferences.updateDefaultTouchLock(enabled) }
                        },
                        onSelectSoundFont = { id ->
                            readerViewModel.selectSoundFont(id)
                            lifecycleScope.launch { preferences.updateActiveSoundFontId(id) }
                        },
                        onImportSoundFontClick = { sf2ImportLauncher.launch(arrayOf("*/*")) },
                        onDeleteSoundFont = { id -> readerViewModel.deleteCustomSoundFont(id) },
                        onTestSoundFontA440 = { id ->
                            lifecycleScope.launch {
                                val result = soundFontStorage.loadSoundFontBytes(id)
                                result.onSuccess { bytes ->
                                    SoundFontTestTone.playA440(bytes)
                                        .onFailure { err ->
                                            Toast.makeText(
                                                this@MainActivity,
                                                err.message ?: getString(R.string.settings_test_a440_error),
                                                Toast.LENGTH_SHORT
                                            ).show()
                                        }
                                }.onFailure { err ->
                                    Toast.makeText(
                                        this@MainActivity,
                                        err.message ?: getString(R.string.settings_test_a440_error),
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        },
                        onUpdateFocusDuckDb = { db ->
                            lifecycleScope.launch { preferences.updateDefaultFocusDuckDb(db) }
                        },
                        onUpdateCountInBars = { bars ->
                            lifecycleScope.launch { preferences.updateDefaultCountInBars(bars) }
                        },
                        onUpdateMetronomeVolume = { vol ->
                            lifecycleScope.launch { preferences.updateDefaultMetronomeVolume(vol) }
                        },
                        onUpdateEnharmonic = { pref ->
                            lifecycleScope.launch { preferences.updateDefaultEnharmonic(pref) }
                        },
                        onUpdatePedalNextAction = { act ->
                            lifecycleScope.launch { preferences.updatePedalNextAction(act) }
                        },
                        onUpdatePedalPrevAction = { act ->
                            lifecycleScope.launch { preferences.updatePedalPrevAction(act) }
                        },
                        onUpdatePedalCenterAction = { act ->
                            lifecycleScope.launch { preferences.updatePedalCenterAction(act) }
                        },
                        onExportFullBackup = { nearbyViewModel.exportFullBackupFile() },
                        onExportGroup = { tag -> nearbyViewModel.exportGroupFile(tag) },
                        onRestoreBackupClick = { restoreBackupLauncher.launch(arrayOf("*/*")) },
                        onUpdateLanguageTag = { tag ->
                            lifecycleScope.launch {
                                preferences.updateLanguageTag(tag)
                                LocaleHelper.applyRuntimeLocale(this@MainActivity, tag)
                            }
                        },
                        onResetSettingsOnly = {
                            lifecycleScope.launch {
                                preferences.resetSettingsOnly()
                                Toast.makeText(
                                    this@MainActivity,
                                    getString(R.string.settings_reset_done),
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        estimatedOutputLatencyMs = readerViewModel.audioEngine.estimatedOutputLatencyMs,
                        onUpdateAudioSyncOffsetMs = { offset ->
                            lifecycleScope.launch { preferences.updateAudioSyncOffsetMs(offset) }
                        },
                        onUpdateBluetoothMediaControls = { enabled ->
                            lifecycleScope.launch { preferences.updateBluetoothMediaControlsEnabled(enabled) }
                        },
                        onUpdateDefaultStaffLabelsMode = { mode ->
                            lifecycleScope.launch { preferences.updateDefaultStaffLabelsMode(mode) }
                        },
                        onUpdateAccentColorArgb = { argb ->
                            lifecycleScope.launch { preferences.updateAccentColorArgb(argb) }
                        },
                        onUpdateMidiArticulationsEnabled = { enabled ->
                            lifecycleScope.launch { preferences.updateMidiArticulationsEnabled(enabled) }
                        }
                    )
                } else if (showMetronome) {
                    BackHandler { showMetronome = false }
                    val activeSfName = readerState.soundFonts
                        .firstOrNull { it.id == settings.activeSoundFontId }?.displayName ?: "TimGM6mb.sf2"
                    MetronomeScreen(
                        audioEngine = readerViewModel.audioEngine,
                        initialBpm = settings.standaloneMetronomeBpm,
                        initialVolume = settings.standaloneMetronomeVolume,
                        accentSoundKey = settings.metronomeAccentSoundKey,
                        beatSoundKey = settings.metronomeBeatSoundKey,
                        activeSoundFontName = activeSfName,
                        onBpmChanged = { newBpm ->
                            lifecycleScope.launch { preferences.updateStandaloneMetronomeBpm(newBpm) }
                        },
                        onVolumeChanged = { newVol ->
                            lifecycleScope.launch { preferences.updateStandaloneMetronomeVolume(newVol) }
                        },
                        onSoundsChanged = { accent, beat ->
                            lifecycleScope.launch { preferences.updateMetronomeSounds(accent, beat) }
                        },
                        onBack = { showMetronome = false },
                        audioSyncOffsetMs = settings.audioSyncOffsetMs,
                        onAudioSyncOffsetChanged = { offset ->
                            lifecycleScope.launch { preferences.updateAudioSyncOffsetMs(offset) }
                        }
                    )
                } else if (showInfo) {
                    BackHandler { showInfo = false }
                    InfoScreen(onBackClick = { showInfo = false })
                } else {
                    if (selectedTab == OstinatiTab.LIBRARY && libraryState.isSelectionMode) {
                        BackHandler { libraryViewModel.onClearSelection() }
                    }
                    Scaffold(
                        snackbarHost = { SnackbarHost(snackbarHostState) },
                        floatingActionButton = {
                            if (selectedTab == OstinatiTab.LIBRARY && !libraryState.isSelectionMode) {
                                ExtendedFloatingActionButton(
                                    onClick = { showImportChooser = true },
                                    containerColor = OstinatiTheme.accent,
                                    contentColor = OstinatiTheme.onAccent,
                                    icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                                    text = { Text(stringResource(R.string.library_import_fab)) }
                                )
                            }
                        },
                        bottomBar = {
                            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                                OstinatiTab.entries.forEach { tab ->
                                    val selected = selectedTab == tab
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { selectedTab = tab },
                                        icon = { Icon(tab.icon, contentDescription = null) },
                                        label = { Text(stringResource(tab.labelRes)) },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = OstinatiTheme.onAccent,
                                            selectedTextColor = OstinatiTheme.accent,
                                            indicatorColor = OstinatiTheme.accent,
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
                                OstinatiTab.LIBRARY -> LibraryScreen(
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
                                    onSettingsPlaceholderClick = { showSettings = true },
                                    onInfoPlaceholderClick = { showInfo = true },
                                    onMetronomeClick = { showMetronome = true },
                                    listState = libraryListState,
                                    searchExpanded = librarySearchExpanded,
                                    onSearchExpandedChange = { librarySearchExpanded = it },
                                    onSortModeSelected = libraryViewModel::onSortModeSelected,
                                    onUpdateScoreMetadata = libraryViewModel::updateScoreMetadata,
                                    onResetScoreStats = libraryViewModel::resetScoreStats,
                                    onResetScorePreset = libraryViewModel::resetScorePreset,
                                    onImportSampleScores = {
                                        libraryViewModel.importSampleScores(
                                            context = applicationContext,
                                            groupTag = getString(R.string.sample_scores_group_tag)
                                        )
                                    }
                                )

                                OstinatiTab.PLAYLISTS -> PlaylistsScreen(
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
                                    },
                                    onLaunchSetlistAtIndex = { setlist, idx ->
                                        readerViewModel.openSetlist(setlist, startIndex = idx)
                                        showReader = true
                                    },
                                    listState = playlistsListState
                                )

                                OstinatiTab.SHARE -> ShareScreen(
                                    hasPeers = nearbyState.connectedPeers.isNotEmpty(),
                                    scores = libraryState.allScores,
                                    setlists = libraryState.setlists,
                                    groupTags = libraryState.groupTags,
                                    onShareScoreP2p = nearbyViewModel::shareScoreP2p,
                                    onShareScoresP2p = nearbyViewModel::shareScoresP2p,
                                    onShareSetlistP2p = nearbyViewModel::shareSetlistP2p,
                                    onShareGroupP2p = { groupTag -> nearbyViewModel.shareGroupP2p(groupTag, libraryState.allScores) },
                                    onShareBackupP2p = { nearbyViewModel.shareFullBackupP2p(libraryState.allScores) },
                                    onExportScoreFile = libraryViewModel::exportScore,
                                    onExportScoresFile = nearbyViewModel::exportScoresFile,
                                    onExportSetlistFile = libraryViewModel::exportPlaylist,
                                    onExportGroupFile = nearbyViewModel::exportGroupFile,
                                    onExportBackupFile = nearbyViewModel::exportFullBackupFile
                                )

                                OstinatiTab.NEARBY -> NearbyLobbyScreen(
                                    state = nearbyState,
                                    trustedPeers = trustedPeers,
                                    onCreateRoom = nearbyViewModel::createRoom,
                                    onStartDiscovery = nearbyViewModel::startDiscovery,
                                    onConnectToHost = nearbyViewModel::connectToHost,
                                    onLeaveRoom = nearbyViewModel::leaveRoom,
                                    onUpdateRoomName = nearbyViewModel::updateRoomName,
                                    onUpdateRoomMode = nearbyViewModel::updateRoomMode,
                                    onUpdateRole = nearbyViewModel::updateRole,
                                    onRegeneratePin = nearbyViewModel::regeneratePin,
                                    onToggleSyncEnabled = nearbyViewModel::toggleSyncEnabled,
                                    onToggleTrustedPeer = nearbyViewModel::toggleTrustedPeer,
                                    onRemoveTrustedPeer = nearbyViewModel::removeTrustedPeer,
                                    onOpenSettingsClick = { showSettings = true }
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
                        existingSetlists = libraryState.setlists,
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

                if (!showReader && updateState != InAppUpdateUiState.None) {
                    InAppUpdateDialog(
                        state = updateState,
                        onStartUpdate = { inAppUpdateController.startFlexibleUpdate(appUpdateLauncher) },
                        onCompleteUpdate = { inAppUpdateController.completeUpdate() },
                        onDismiss = { inAppUpdateController.dismissForSession() }
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        if (::inAppUpdateController.isInitialized) {
            inAppUpdateController.checkForUpdate()
        }
    }

    override fun onDestroy() {
        if (::inAppUpdateController.isInitialized) {
            inAppUpdateController.dispose()
        }
        super.onDestroy()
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
        private const val TAG_IMPORT = "OstinatiImport"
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

    private fun handleRestoreBackupUri(uri: Uri) {
        val fileName = queryDisplayName(uri) ?: uri.lastPathSegment ?: "backup.ostinati"
        val bytes = runCatching {
            contentResolver.openInputStream(uri)?.use { it.readBytes() }
        }.getOrNull() ?: return
        libraryViewModel.importFileBytes(fileName, bytes, openAfterImport = false)
    }

    private fun shareOstinatiFile(file: File, title: String) {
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
        startActivity(Intent.createChooser(shareIntent, getString(R.string.library_export_ostinati)))
    }

    private fun queryDisplayName(uri: Uri): String? {
        return contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            }
    }
}
