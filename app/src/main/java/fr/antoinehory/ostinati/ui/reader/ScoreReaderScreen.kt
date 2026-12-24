package fr.antoinehory.ostinati.ui.reader

import android.app.Activity
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.DisplaySettings
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.LockOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.antoinehory.ostinati.R
import fr.antoinehory.ostinati.data.engine.verovio.VerovioScoreHostView
import fr.antoinehory.ostinati.data.engine.verovio.VerovioViewportEngine
import fr.antoinehory.ostinati.domain.mixer.FocusModeState
import fr.antoinehory.ostinati.domain.model.RehearsalSection
import fr.antoinehory.ostinati.domain.model.SheetThemeMode
import fr.antoinehory.ostinati.domain.model.StaffLabelsMode
import fr.antoinehory.ostinati.domain.music.EnharmonicPreference
import fr.antoinehory.ostinati.domain.music.InstrumentProfile
import fr.antoinehory.ostinati.domain.playback.PlaybackStatus
import fr.antoinehory.ostinati.domain.playback.ScoreAudioEngine
import fr.antoinehory.ostinati.domain.playback.ScoreRenderRequest
import fr.antoinehory.ostinati.domain.playback.SpeedTrainerConfig
import fr.antoinehory.ostinati.ui.theme.OstinatiColors
import fr.antoinehory.ostinati.ui.theme.OstinatiTheme
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun ScoreReaderRoute(
    viewModel: ScoreReaderViewModel,
    onImportClick: () -> Unit,
    modifier: Modifier = Modifier,
    onImportSoundFontClick: () -> Unit = {},
    onBackClick: (() -> Unit)? = null,
    nearbySyncLeaderName: String? = null,
    isNearbySyncPaused: Boolean = false,
    onToggleNearbySyncPause: () -> Unit = {},
    onRejoinNearbySync: () -> Unit = {},
    keepScreenOnEnabled: Boolean = true,
    ecoModeEnabled: Boolean = true
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val renderRequest by viewModel.renderRequest.collectAsStateWithLifecycle()

    ScoreReaderScreen(
        uiState = uiState,
        renderRequest = renderRequest,
        readCurrentTick = { viewModel.audioEngine.currentTickAtomic.get() },
        onImportClick = onImportClick,
        onImportSoundFontClick = onImportSoundFontClick,
        onToggleSheetTheme = viewModel::toggleSheetTheme,
        onTogglePlayPause = viewModel::togglePlayPause,
        onStop = viewModel::stopPlayback,
        onShowWarnings = { viewModel.setShowWarningsDialog(true) },
        onDismissWarnings = { viewModel.setShowWarningsDialog(false) },
        onLayoutReady = viewModel::onViewportLayoutReady,
        onMeasureTapped = viewModel::onMeasureTapped,
        onLoopRangeSelected = viewModel::onLoopRangeSelected,
        onTrackHeaderLongPressed = viewModel::onTrackHeaderLongPressed,
        onDismissQuickMixer = viewModel::dismissTrackQuickMixer,
        onOpenDisplaySheet = { viewModel.setShowDisplaySheet(true) },
        onDismissDisplaySheet = { viewModel.setShowDisplaySheet(false) },
        onZoomCommitted = viewModel::setZoomScale,
        onStaffLabelsModeSelected = viewModel::setScoreStaffLabelsMode,
        onResetScoreSettings = viewModel::resetAllScoreSettings,
        // Mixer & SoundFonts
        onOpenMixer = { viewModel.setShowMixerSheet(true) },
        onDismissMixer = { viewModel.setShowMixerSheet(false) },
        onResetMixer = viewModel::resetMixer,
        onTrackSliderChanged = viewModel::onTrackSliderChanged,
        onTrackMuteToggled = viewModel::onTrackMuteToggled,
        onTrackPanChanged = viewModel::onTrackPanChanged,
        onTrackProgramChanged = viewModel::onTrackProgramChanged,
        onTrackFocusTapped = viewModel::onTrackFocusTapped,
        onAutoHideOtherTracksOnFocusChanged = viewModel::setAutoHideOtherTracksOnFocus,
        onToggleFocusVoiceVisibility = viewModel::toggleFocusVoiceVisibility,
        onBackClick = onBackClick,
        onToggleTouchLock = viewModel::toggleTouchLock,
        onToggleFullscreen = viewModel::toggleFullscreen,
        onEcoDimmedChanged = viewModel::setEcoDimmed,
        onOpenPrevInSetlist = viewModel::openPreviousInSetlist,
        onOpenNextInSetlist = viewModel::openNextInSetlist,
        onOpenSetlistIndex = viewModel::openSetlistAtIndex,
        onToggleSetlistPanel = viewModel::toggleSetlistPanel,
        onTrackSoloToggled = viewModel::onTrackSoloToggled,
        onClearFocusOrSolo = viewModel::clearFocusOrSolo,
        onSetAllTracksMuted = viewModel::setAllTracksMuted,
        midiPostProcessor = viewModel::postProcessMidi,
        onTrackVisibilityToggled = viewModel::onTrackVisibilityToggled,
        onSetAllTracksVisible = viewModel::setAllTracksVisible,
        onIsolateTrackVisible = viewModel::isolateTrackVisible,
        onFocusDuckDbChanged = viewModel::setFocusDuckDb,
        onSelectSoundFont = viewModel::selectSoundFont,
        onDeleteSoundFont = viewModel::deleteCustomSoundFont,
        // Loop, tempo, metronome & Speed Trainer
        onOpenLoopSheet = { viewModel.setShowLoopSheet(true) },
        onDismissLoopSheet = { viewModel.setShowLoopSheet(false) },
        onToggleTapSelectMode = viewModel::toggleLoopSelectMode,
        onTempoRatioChanged = viewModel::setTempoRatio,
        onMetronomeVolumeChanged = viewModel::setMetronomeVolume,
        onCountInBarsChanged = viewModel::setCountInBars,
        onSetLoopMeasures = viewModel::setLoopMeasures,
        onSelectSection = viewModel::selectLoopSection,
        onSelectWholeScore = viewModel::selectWholeScoreLoop,
        onClearLoop = viewModel::clearLoop,
        onSaveActiveLoop = viewModel::saveActiveLoop,
        onActivateNamedLoop = viewModel::activateNamedLoop,
        onRemoveNamedLoop = viewModel::removeNamedLoop,
        onConfigureSpeedTrainer = viewModel::configureSpeedTrainer,
        // Lot 3: Transposition Helper
        onOpenTransposeSheet = { viewModel.setShowTransposeSheet(true) },
        onDismissTransposeSheet = { viewModel.setShowTransposeSheet(false) },
        onSelectTransposeTab = viewModel::onTransposeTabSelected,
        onSelectTransposePart = viewModel::onTransposePartSelected,
        onTransposeSearchChanged = viewModel::onTransposeSearchChanged,
        onSelectTargetInstrument = viewModel::onTransposeTargetSelected,
        onToggleFavoriteInstrument = viewModel::onToggleFavoriteInstrument,
        onOctaveShiftChanged = viewModel::onTransposeOctaveShiftChanged,
        onGlobalSemitonesChanged = viewModel::onGlobalSemitonesChanged,
        onEnharmonicPreferenceChanged = viewModel::onEnharmonicPreferenceChanged,
        onApplyTranspose = viewModel::applyTranspose,
        onResetTranspose = viewModel::resetTranspose,
        // Zoom manuel (60 %..180 %)
        onZoomIn = viewModel::zoomIn,
        onZoomOut = viewModel::zoomOut,
        onResetZoom = viewModel::resetZoom,
        nearbySyncLeaderName = nearbySyncLeaderName,
        isNearbySyncPaused = isNearbySyncPaused,
        onToggleNearbySyncPause = onToggleNearbySyncPause,
        onRejoinNearbySync = onRejoinNearbySync,
        audioEngine = viewModel.audioEngine,
        viewportEngine = viewModel.viewportEngine as? VerovioViewportEngine,
        keepScreenOnEnabled = keepScreenOnEnabled,
        ecoModeEnabled = ecoModeEnabled,
        modifier = modifier
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ScoreReaderScreen(
    uiState: ScoreReaderUiState,
    renderRequest: ScoreRenderRequest,
    readCurrentTick: () -> Long,
    onImportClick: () -> Unit,
    onImportSoundFontClick: () -> Unit,
    onToggleSheetTheme: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit,
    onShowWarnings: () -> Unit,
    onDismissWarnings: () -> Unit,
    onLayoutReady: () -> Unit,
    onMeasureTapped: (Int) -> Unit,
    onLoopRangeSelected: (Int, Int) -> Unit = { _, _ -> },
    onTrackHeaderLongPressed: (Int) -> Unit = {},
    onDismissQuickMixer: () -> Unit = {},
    onOpenDisplaySheet: () -> Unit = {},
    onDismissDisplaySheet: () -> Unit = {},
    onZoomCommitted: (Float) -> Unit = {},
    onStaffLabelsModeSelected: (StaffLabelsMode?) -> Unit = {},
    onResetScoreSettings: () -> Unit = {},
    onOpenMixer: () -> Unit,
    onDismissMixer: () -> Unit,
    onResetMixer: () -> Unit,
    onTrackSliderChanged: (Int, Float) -> Unit,
    onTrackMuteToggled: (Int) -> Unit,
    onTrackPanChanged: (Int, Float) -> Unit,
    onTrackFocusTapped: (Int) -> Unit,
    onTrackSoloToggled: (Int) -> Unit,
    onClearFocusOrSolo: () -> Unit = {},
    onSetAllTracksMuted: (Boolean) -> Unit = {},
    midiPostProcessor: ((ByteArray) -> ByteArray)? = null,
    onTrackProgramChanged: (Int, Int?) -> Unit = { _, _ -> },
    onFocusDuckDbChanged: (Float) -> Unit,
    onSelectSoundFont: (String) -> Unit,
    onDeleteSoundFont: (String) -> Unit,
    onTrackVisibilityToggled: (Int) -> Unit = {},
    onSetAllTracksVisible: (Boolean) -> Unit = {},
    onIsolateTrackVisible: (Int) -> Unit = {},
    onOpenLoopSheet: () -> Unit,
    onDismissLoopSheet: () -> Unit,
    onToggleTapSelectMode: () -> Unit,
    onTempoRatioChanged: (Float) -> Unit,
    onMetronomeVolumeChanged: (Float) -> Unit,
    onCountInBarsChanged: (Int) -> Unit,
    onSetLoopMeasures: (Int, Int) -> Unit,
    onSelectSection: (RehearsalSection) -> Unit,
    onSelectWholeScore: () -> Unit,
    onClearLoop: () -> Unit,
    onSaveActiveLoop: (String) -> Unit,
    onActivateNamedLoop: (String) -> Unit,
    onRemoveNamedLoop: (String) -> Unit,
    onConfigureSpeedTrainer: (SpeedTrainerConfig) -> Unit,
    modifier: Modifier = Modifier,
    // Lot 3: Transposition Helper
    onOpenTransposeSheet: () -> Unit = {},
    onDismissTransposeSheet: () -> Unit = {},
    onSelectTransposeTab: (TransposeTab) -> Unit = {},
    onSelectTransposePart: (String) -> Unit = {},
    onTransposeSearchChanged: (String) -> Unit = {},
    onSelectTargetInstrument: (InstrumentProfile) -> Unit = {},
    onToggleFavoriteInstrument: (String) -> Unit = {},
    onOctaveShiftChanged: (Int) -> Unit = {},
    onGlobalSemitonesChanged: (Int) -> Unit = {},
    onEnharmonicPreferenceChanged: (EnharmonicPreference) -> Unit = {},
    onApplyTranspose: () -> Unit = {},
    onResetTranspose: () -> Unit = {},
    onZoomIn: () -> Unit = {},
    onZoomOut: () -> Unit = {},
    onResetZoom: () -> Unit = {},
    onAutoHideOtherTracksOnFocusChanged: (Boolean) -> Unit = {},
    onToggleFocusVoiceVisibility: (Boolean) -> Unit = {},
    onBackClick: (() -> Unit)? = null,
    onToggleTouchLock: () -> Unit = {},
    onToggleFullscreen: () -> Unit = {},
    onEcoDimmedChanged: (Boolean) -> Unit = {},
    onOpenPrevInSetlist: () -> Unit = {},
    onOpenNextInSetlist: () -> Unit = {},
    onOpenSetlistIndex: (Int) -> Unit = {},
    onToggleSetlistPanel: () -> Unit = {},
    nearbySyncLeaderName: String? = null,
    isNearbySyncPaused: Boolean = false,
    onToggleNearbySyncPause: () -> Unit = {},
    onRejoinNearbySync: () -> Unit = {},
    audioEngine: ScoreAudioEngine? = null,
    viewportEngine: VerovioViewportEngine? = null,
    keepScreenOnEnabled: Boolean = true,
    ecoModeEnabled: Boolean = true
) {
    val sheetBg = if (uiState.sheetTheme == SheetThemeMode.NIGHT) {
        OstinatiColors.SheetNight
    } else {
        OstinatiColors.SheetPaper
    }

    // Mode Éco Pupitre : abaisse la luminosité à 15 % après 120 s en pause
    val isPlaying = uiState.playbackStatus == PlaybackStatus.PLAYING
    LaunchedEffect(isPlaying, uiState.isEcoDimmed, uiState.scoreDocument, ecoModeEnabled) {
        if (ecoModeEnabled && !isPlaying && !uiState.isEcoDimmed && uiState.scoreDocument != null) {
            delay(120_000L.milliseconds)
            onEcoDimmedChanged(true)
        }
    }
    val context = LocalContext.current
    val view = LocalView.current
    LaunchedEffect(uiState.isFullscreen) {
        val window = (context as? Activity)?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (uiState.isFullscreen) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            val window = (context as? Activity)?.window ?: return@onDispose
            WindowCompat.getInsetsController(window, view)
                .show(WindowInsetsCompat.Type.systemBars())
        }
    }

    DisposableEffect(uiState.isEcoDimmed, ecoModeEnabled) {
        val window = (context as? Activity)?.window
        if (window != null) {
            val params = window.attributes
            params.screenBrightness = if (ecoModeEnabled && uiState.isEcoDimmed) {
                0.15f
            } else {
                WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            }
            window.attributes = params
        }
        onDispose {
            if (window != null && uiState.isEcoDimmed) {
                val params = window.attributes
                params.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                window.attributes = params
            }
        }
    }

    val horizontalBarInsets = WindowInsets.displayCutout
        .only(WindowInsetsSides.Horizontal)
        .union(WindowInsets.navigationBarsIgnoringVisibility.only(WindowInsetsSides.Horizontal))

    Box(
        modifier = modifier
            .fillMaxSize()
            .then(if (keepScreenOnEnabled) Modifier.keepScreenOn() else Modifier)
            .background(sheetBg)
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Barre supérieure minimaliste 48.dp (masquée en mode Plein Écran)
            if (!uiState.isFullscreen) {
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 1.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(
                            WindowInsets.statusBarsIgnoringVisibility.union(horizontalBarInsets)
                        )
                        .height(48.dp)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (onBackClick != null) {
                        IconButton(onClick = onBackClick, modifier = Modifier.size(40.dp)) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.back)
                            )
                        }
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = uiState.scoreDocument?.title ?: stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = uiState.scoreDocument?.let { doc ->
                            val totalM = doc.measureCount.coerceAtLeast(1)
                            val curM = (uiState.currentMeasureIndex + 1).coerceIn(1, totalM)
                            stringResource(R.string.reader_measure_progress, curM, totalM)
                        }
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (uiState.warnings.isNotEmpty()) {
                        IconButton(onClick = onShowWarnings, modifier = Modifier.size(38.dp)) {
                            Box {
                                Icon(
                                    imageVector = Icons.Rounded.WarningAmber,
                                    contentDescription = stringResource(R.string.import_warnings_title),
                                    tint = OstinatiTheme.accent
                                )
                                Badge(modifier = Modifier.align(Alignment.TopEnd)) {
                                    Text(text = uiState.warnings.size.toString())
                                }
                            }
                        }
                    }

                    if (uiState.setlistQueue.isNotEmpty()) {
                        IconButton(
                            onClick = onToggleSetlistPanel,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                contentDescription = stringResource(R.string.reader_setlist_queue),
                                tint = if (uiState.showSetlistPanel) OstinatiTheme.accent else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }

                    // Affichage (zoom & noms d'instruments en modale — Lot 9.4)
                    if (uiState.scoreDocument != null) {
                        IconButton(
                            onClick = onOpenDisplaySheet,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DisplaySettings,
                                contentDescription = stringResource(R.string.display_sheet_title),
                                tint = if (
                                    kotlin.math.abs(uiState.zoomScale - 1.0f) >= 0.01f ||
                                    uiState.staffLabelsModeOverride != null
                                ) OstinatiTheme.accent else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    // Bascule 1 tap Papier / Nuit
                    IconButton(onClick = onToggleSheetTheme, modifier = Modifier.size(38.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Contrast,
                            contentDescription = if (uiState.sheetTheme == SheetThemeMode.PAPER) {
                                stringResource(R.string.theme_night)
                            } else {
                                stringResource(R.string.theme_paper)
                            }
                        )
                    }

                    // Plein écran pupitre (masque toute l'interface)
                    IconButton(
                        onClick = onToggleFullscreen,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Fullscreen,
                            contentDescription = stringResource(R.string.reader_fullscreen_enter),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    // Verrou anti-touche (couleur accent quand actif)
                    IconButton(
                        onClick = onToggleTouchLock,
                        modifier = Modifier.size(38.dp)
                    ) {
                        Icon(
                            imageVector = if (uiState.isTouchLocked) Icons.Rounded.Lock else Icons.Rounded.LockOpen,
                            contentDescription = stringResource(R.string.reader_lock_touch),
                            tint = if (uiState.isTouchLocked) OstinatiTheme.accent else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
            }

            // Bandeau discret Setlist (précédent / suivant + morceau N+1 préchargé)
            if (!uiState.isFullscreen && uiState.setlistQueue.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(horizontalBarInsets)
                            .padding(horizontal = 8.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        IconButton(
                            onClick = onOpenPrevInSetlist,
                            enabled = uiState.hasPrevInSetlist,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = stringResource(R.string.reader_prev_score),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = uiState.preloadedNextTitle?.let {
                                "${uiState.currentSetlistIndex + 1}/${uiState.setlistQueue.size} • " +
                                    stringResource(R.string.reader_next_ready, it)
                            } ?: "${uiState.currentSetlistIndex + 1}/${uiState.setlistQueue.size}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                            textAlign = TextAlign.Center
                        )
                        IconButton(
                            onClick = onOpenNextInSetlist,
                            enabled = uiState.hasNextInSetlist,
                            modifier = Modifier.size(28.dp)
                        ) {
                            Icon(
                                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = stringResource(R.string.reader_next_score),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }

            // Pilule discrète Synchro Pupitre Nearby (pause locale en 1 tap + Rejoindre)
            if (!uiState.isFullscreen && !nearbySyncLeaderName.isNullOrBlank()) {
                Surface(
                    color = if (isNearbySyncPaused) {
                        OstinatiColors.WarningAmber.copy(alpha = 0.16f)
                    } else {
                        OstinatiTheme.accent.copy(alpha = 0.14f)
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(horizontalBarInsets)
                            .padding(horizontal = 12.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isNearbySyncPaused) {
                                stringResource(R.string.nearby_sync_paused)
                            } else {
                                stringResource(R.string.nearby_sync_pill, nearbySyncLeaderName)
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (isNearbySyncPaused) OstinatiColors.WarningAmber else OstinatiTheme.accent,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier
                                .weight(1f)
                                .clickable { onToggleNearbySyncPause() }
                        )
                        if (isNearbySyncPaused) {
                            Text(
                                text = stringResource(R.string.nearby_sync_rejoin),
                                style = MaterialTheme.typography.labelSmall,
                                color = OstinatiTheme.accent,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .clickable { onRejoinNearbySync() }
                                    .padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }

            // Zone principale de la partition (~80 % hauteur) + panneau latéral Setlist en Paysage/Tablette
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .windowInsetsPadding(WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal))
            ) {
                val showSideQueue = !uiState.isFullscreen && uiState.showSetlistPanel && maxWidth >= 600.dp && uiState.setlistQueue.isNotEmpty()
                Row(modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(sheetBg)
                    ) {
            when {
                uiState.isLoading && uiState.scoreDocument == null -> {
                    ScoreEngravingOverlay(
                        visible = true,
                        stage = uiState.loadingStage,
                        sheetTheme = uiState.sheetTheme
                    )
                }

                uiState.scoreDocument == null -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.empty_reader_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = if (uiState.sheetTheme == SheetThemeMode.NIGHT) {
                                OstinatiColors.SheetPaper
                            } else {
                                OstinatiColors.InkLight
                            },
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.empty_reader_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (uiState.sheetTheme == SheetThemeMode.NIGHT) {
                                OstinatiColors.SheetPaper.copy(alpha = 0.72f)
                            } else {
                                OstinatiColors.InkLight.copy(alpha = 0.72f)
                            },
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = onImportClick,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = OstinatiColors.Limetine,
                                contentColor = OstinatiColors.Obsidian
                            )
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(text = stringResource(R.string.import_score))
                        }
                    }
                }

                else -> {
                    VerovioScoreHostView(
                        renderRequest = renderRequest,
                        onLayoutReady = onLayoutReady,
                        modifier = Modifier.fillMaxSize(),
                        audioEngine = audioEngine,
                        viewportEngine = viewportEngine,
                        touchLocked = uiState.isTouchLocked,
                        onMeasureTapped = onMeasureTapped,
                        onLoopRangeSelected = onLoopRangeSelected,
                        onTrackHeaderLongPressed = onTrackHeaderLongPressed,
                        midiPostProcessor = midiPostProcessor
                    )

                    // Lot 7.1 : État vide non destructif lorsque toutes les pistes sont masquées (audio préservé)
                    if (uiState.allTracksHidden) {
                        val inkColor = if (uiState.sheetTheme == SheetThemeMode.NIGHT) {
                            OstinatiColors.SheetPaper
                        } else {
                            OstinatiColors.InkLight
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(sheetBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(
                                modifier = Modifier.padding(32.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.VisibilityOff,
                                    contentDescription = null,
                                    tint = inkColor.copy(alpha = 0.55f),
                                    modifier = Modifier.size(44.dp)
                                )
                                Text(
                                    text = stringResource(R.string.reader_all_tracks_hidden_title),
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = inkColor,
                                    textAlign = TextAlign.Center
                                )
                                Text(
                                    text = stringResource(R.string.reader_all_tracks_hidden_subtitle),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = inkColor.copy(alpha = 0.72f),
                                    textAlign = TextAlign.Center
                                )
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(top = 4.dp)
                                ) {
                                    Button(
                                        onClick = { onSetAllTracksVisible(true) },
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = OstinatiColors.Limetine,
                                            contentColor = OstinatiColors.Obsidian
                                        )
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Visibility,
                                            contentDescription = null,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(text = stringResource(R.string.mixer_show_all))
                                    }
                                    OutlinedButton(onClick = onOpenMixer) {
                                        Text(
                                            text = stringResource(R.string.reader_open_mixer),
                                            color = inkColor
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Lot 7.2 : Overlay de chargement progressif thématisé (zéro flash blanc, 0 FPS dès READY)
                    if (!uiState.allTracksHidden) {
                        ScoreEngravingOverlay(
                            visible = uiState.isLoading || !uiState.isLayoutReady,
                            stage = uiState.loadingStage,
                            sheetTheme = uiState.sheetTheme
                        )
                    }

                    // Couche de verrou anti-touche : absorbe les taps/zooms accidentels
                    if (uiState.isTouchLocked) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onClick = {}
                                )
                        )
                    }
                }
            }

            uiState.errorMessage?.let { err ->
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .padding(12.dp)
                ) {
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }
                    }

                    // Panneau latéral rétractable Setlist en Paysage / Tablette
                    if (showSideQueue) {
                        Surface(
                            modifier = Modifier
                                .width(220.dp)
                                .fillMaxHeight(),
                            color = MaterialTheme.colorScheme.surface,
                            tonalElevation = 2.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = stringResource(R.string.reader_setlist_queue),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                HorizontalDivider()
                                uiState.setlistQueue.forEachIndexed { idx, s ->
                                    val isCurrent = idx == uiState.currentSetlistIndex
                                    Surface(
                                        onClick = { onOpenSetlistIndex(idx) },
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (isCurrent) {
                                            OstinatiColors.Limetine.copy(alpha = 0.16f)
                                        } else {
                                            Color.Transparent
                                        }
                                    ) {
                                        Text(
                                            text = "${idx + 1}. ${s.title}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (isCurrent) OstinatiColors.Limetine else MaterialTheme.colorScheme.onSurface,
                                            fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Normal,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 8.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Bandeau discret de boucle A/B & sélection tactile (masqué en Plein Écran)
            if (!uiState.isFullscreen) {
                LoopBarOverlay(
                    loopState = uiState.loopState,
                    isLoopSelectMode = uiState.isLoopSelectMode,
                    onOpenLoopSheet = onOpenLoopSheet,
                    onCancelSelectOrClear = onClearLoop,
                    modifier = Modifier.windowInsetsPadding(horizontalBarInsets)
                )

                // Dock inférieur à 1 main : 5 emplacements équilibrés (UI_UX_SPEC.md §2.4)
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    tonalElevation = 2.dp
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .windowInsetsPadding(
                                WindowInsets.navigationBarsIgnoringVisibility.union(horizontalBarInsets)
                            )
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        val hasScore = uiState.scoreDocument != null
                        val focusActive = uiState.focusMode !is FocusModeState.None
                        val isEnded = uiState.playbackStatus == PlaybackStatus.ENDED

                        // 1. Tempo
                        DockSlotButton(
                            icon = Icons.Rounded.Speed,
                            label = "${(uiState.tempoRatio * 100).roundToInt()}%",
                            active = kotlin.math.abs(uiState.tempoRatio - 1.0f) >= 0.01f,
                            enabled = hasScore,
                            onClick = onOpenLoopSheet
                        )

                        // 2. Boucle
                        DockSlotButton(
                            icon = Icons.Rounded.Repeat,
                            label = stringResource(R.string.loop_button),
                            active = uiState.loopState.isLoopEnabled || uiState.isLoopSelectMode,
                            enabled = hasScore && !uiState.isTouchLocked,
                            onClick = onOpenLoopSheet
                        )

                        // 3. Play / Pause / Retour au début (en fin de partition) 48.dp
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(
                                    if (hasScore) OstinatiTheme.accent
                                    else MaterialTheme.colorScheme.surfaceVariant
                                )
                                .clickable(enabled = hasScore, onClick = onTogglePlayPause),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when {
                                    isPlaying -> Icons.Rounded.Pause
                                    isEnded -> Icons.Rounded.Replay
                                    else -> Icons.Rounded.PlayArrow
                                },
                                contentDescription = when {
                                    isPlaying -> stringResource(R.string.pause)
                                    isEnded -> stringResource(R.string.reader_rewind_start)
                                    else -> stringResource(R.string.play)
                                },
                                tint = if (hasScore) OstinatiTheme.onAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(28.dp)
                            )
                        }

                        // 4. Mixer (pastille Limetine si Focus/Solo actif)
                        DockSlotButton(
                            icon = Icons.Rounded.Tune,
                            label = stringResource(R.string.mixer_button),
                            active = focusActive,
                            showDot = focusActive,
                            enabled = hasScore,
                            onClick = onOpenMixer
                        )

                        // 5. Transposition
                        DockSlotButton(
                            icon = Icons.Rounded.SwapVert,
                            label = if (uiState.transposeState.isActive) {
                                val st = uiState.transposeState.previewDeltaSemitones
                                if (st >= 0) "+$st" else "$st"
                            } else {
                                stringResource(R.string.transpose_button)
                            },
                            active = uiState.transposeState.isActive,
                            enabled = hasScore,
                            onClick = onOpenTransposeSheet
                        )
                    }
                }
            }
        }

        // Plein écran ultra-épuré (Lot 9.4) : uniquement Quitter en haut à droite + Play/Pause/Replay flottant en bas au centre
        if (uiState.isFullscreen) {
            Surface(
                onClick = onToggleFullscreen,
                shape = CircleShape,
                color = OstinatiColors.Obsidian.copy(alpha = 0.72f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(WindowInsets.displayCutout)
                    .padding(10.dp)
                    .size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.FullscreenExit,
                        contentDescription = stringResource(R.string.reader_fullscreen_exit),
                        tint = OstinatiTheme.accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            if (uiState.scoreDocument != null) {
                val isEndedFs = uiState.playbackStatus == PlaybackStatus.ENDED
                Surface(
                    onClick = onTogglePlayPause,
                    shape = CircleShape,
                    color = OstinatiColors.Obsidian.copy(alpha = 0.72f),
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.displayCutout)
                        .padding(bottom = 16.dp)
                        .size(56.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = when {
                                isPlaying -> Icons.Rounded.Pause
                                isEndedFs -> Icons.Rounded.Replay
                                else -> Icons.Rounded.PlayArrow
                            },
                            contentDescription = when {
                                isPlaying -> stringResource(R.string.pause)
                                isEndedFs -> stringResource(R.string.reader_rewind_start)
                                else -> stringResource(R.string.play)
                            },
                            tint = OstinatiTheme.accent,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }
            }
        }

        // Voile Mode Éco Pupitre : 1er tap non destructif restaure la luminosité
        if (uiState.isEcoDimmed) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.55f))
                    .clickable(onClick = { onEcoDimmedChanged(false) }),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = OstinatiColors.SurfaceDark.copy(alpha = 0.9f)
                ) {
                    Text(
                        text = stringResource(R.string.reader_eco_dimmed),
                        style = MaterialTheme.typography.labelLarge,
                        color = OstinatiColors.Limetine,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }

    if (uiState.showDisplaySheet) {
        ScoreDisplaySheet(
            zoomScale = uiState.zoomScale,
            staffLabelsModeOverride = uiState.staffLabelsModeOverride,
            defaultStaffLabelsMode = uiState.defaultStaffLabelsMode,
            onZoomCommitted = onZoomCommitted,
            onStaffLabelsModeSelected = onStaffLabelsModeSelected,
            onDismiss = onDismissDisplaySheet,
            scoreTitle = uiState.scoreDocument?.title.orEmpty(),
            onResetScoreSettings = onResetScoreSettings
        )
    }

    val quickTrackIdx = uiState.quickMixerTrackIndex
    if (quickTrackIdx != null) {
        val track = uiState.tracks.getOrNull(quickTrackIdx)
        val trackState = uiState.trackMixerStates.firstOrNull { it.trackIndex == quickTrackIdx }
        if (track != null && trackState != null) {
            val onlyThisVisible = uiState.tracks.indices.filter { it != quickTrackIdx }.toSet()
            TrackQuickMixerSheet(
                track = track,
                trackState = trackState,
                focusMode = uiState.focusMode,
                isIsolated = uiState.hiddenTrackIndices == onlyThisVisible && uiState.tracks.size > 1,
                onFocusToggle = { onTrackFocusTapped(quickTrackIdx) },
                onSoloToggle = { onTrackSoloToggled(quickTrackIdx) },
                onMuteToggle = { onTrackMuteToggled(quickTrackIdx) },
                onIsolateVisible = { onIsolateTrackVisible(quickTrackIdx) },
                onHideTrack = { onTrackVisibilityToggled(quickTrackIdx) },
                onSliderChange = { onTrackSliderChanged(quickTrackIdx, it) },
                onOpenFullMixer = onOpenMixer,
                onDismiss = onDismissQuickMixer
            )
        }
    }

    if (uiState.showMixerSheet) {
        MixerSheet(
            tracks = uiState.tracks,
            mixerStates = uiState.trackMixerStates,
            focusMode = uiState.focusMode,
            focusDuckDb = uiState.focusDuckDb,
            soundFonts = uiState.soundFonts,
            activeSoundFontId = uiState.activeSoundFontId,
            onDismiss = onDismissMixer,
            onResetMixer = onResetMixer,
            onTrackSliderChanged = onTrackSliderChanged,
            onTrackMuteToggled = onTrackMuteToggled,
            onTrackPanChanged = onTrackPanChanged,
            onTrackProgramChanged = onTrackProgramChanged,
            onTrackFocusTapped = onTrackFocusTapped,
            onTrackSoloToggled = onTrackSoloToggled,
            onFocusDuckDbChanged = onFocusDuckDbChanged,
            onImportSoundFontClick = onImportSoundFontClick,
            onSelectSoundFont = onSelectSoundFont,
            onDeleteSoundFont = onDeleteSoundFont,
            hiddenTrackIndices = uiState.hiddenTrackIndices,
            onTrackVisibilityToggled = onTrackVisibilityToggled,
            onSetAllTracksVisible = onSetAllTracksVisible,
            onIsolateTrackVisible = onIsolateTrackVisible,
            autoHideOtherTracksOnFocus = uiState.autoHideOtherTracksOnFocus,
            onAutoHideOtherTracksOnFocusChanged = onAutoHideOtherTracksOnFocusChanged,
            onToggleFocusVoiceVisibility = onToggleFocusVoiceVisibility,
            onClearFocusOrSolo = onClearFocusOrSolo,
            onSetAllTracksMuted = onSetAllTracksMuted
        )
    }

    if (uiState.showLoopSheet) {
        LoopSheet(
            totalMeasures = uiState.scoreDocument?.measureCount ?: 0,
            sections = uiState.scoreDocument?.sections.orEmpty(),
            loopState = uiState.loopState,
            baseTempoBpm = uiState.baseTempoBpm,
            effectiveTempoBpm = uiState.effectiveTempoBpm,
            tempoRatio = uiState.tempoRatio,
            metronomeVolume = uiState.metronomeVolume,
            countInBars = uiState.countInBars,
            onDismiss = onDismissLoopSheet,
            onTempoRatioChanged = onTempoRatioChanged,
            onMetronomeVolumeChanged = onMetronomeVolumeChanged,
            onCountInBarsChanged = onCountInBarsChanged,
            onToggleTapSelectMode = onToggleTapSelectMode,
            onSetLoopMeasures = onSetLoopMeasures,
            onSelectSection = onSelectSection,
            onSelectWholeScore = onSelectWholeScore,
            onClearLoop = onClearLoop,
            onSaveActiveLoop = onSaveActiveLoop,
            onActivateNamedLoop = onActivateNamedLoop,
            onRemoveNamedLoop = onRemoveNamedLoop,
            onConfigureSpeedTrainer = onConfigureSpeedTrainer,
            currentMeasureIndex = uiState.currentMeasureIndex
        )
    }

    if (uiState.showTransposeSheet) {
        TransposeSheet(
            state = uiState.transposeState,
            tracks = uiState.tracks,
            onDismiss = onDismissTransposeSheet,
            onSelectTab = onSelectTransposeTab,
            onSelectPart = onSelectTransposePart,
            onSearchQueryChanged = onTransposeSearchChanged,
            onSelectTargetInstrument = onSelectTargetInstrument,
            onToggleFavorite = onToggleFavoriteInstrument,
            onOctaveShiftChanged = onOctaveShiftChanged,
            onGlobalSemitonesChanged = onGlobalSemitonesChanged,
            onEnharmonicPreferenceChanged = onEnharmonicPreferenceChanged,
            onApply = onApplyTranspose,
            onReset = onResetTranspose
        )
    }

    if (uiState.showWarningsDialog) {
        AlertDialog(
            onDismissRequest = onDismissWarnings,
            title = { Text(text = stringResource(R.string.import_warnings_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    uiState.warnings.forEach { w ->
                        Text(
                            text = "• [${w.code}] ${w.message}",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissWarnings) {
                    Text(text = stringResource(R.string.close))
                }
            }
        )
    }
}

@Composable
private fun DockSlotButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    active: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    showDot: Boolean = false
) {
    val tint = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        active -> OstinatiTheme.accent
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp)
    ) {
        Box {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
            if (showDot) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(OstinatiTheme.accent)
                        .align(Alignment.TopEnd)
                )
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.copy(
                fontSize = 10.sp,
                fontFeatureSettings = "tnum"
            ),
            color = tint,
            maxLines = 1
        )
    }
}
