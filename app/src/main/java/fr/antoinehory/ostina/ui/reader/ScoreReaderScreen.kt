package fr.antoinehory.ostina.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import fr.antoinehory.ostina.R
import fr.antoinehory.ostina.data.engine.verovio.VerovioScoreHostView
import fr.antoinehory.ostina.data.engine.verovio.VerovioViewportEngine
import fr.antoinehory.ostina.domain.mixer.FocusModeState
import fr.antoinehory.ostina.domain.model.RehearsalSection
import fr.antoinehory.ostina.domain.model.SheetThemeMode
import fr.antoinehory.ostina.domain.music.EnharmonicPreference
import fr.antoinehory.ostina.domain.music.InstrumentProfile
import fr.antoinehory.ostina.domain.playback.PlaybackStatus
import fr.antoinehory.ostina.domain.playback.ScoreAudioEngine
import fr.antoinehory.ostina.domain.playback.ScoreRenderRequest
import fr.antoinehory.ostina.domain.playback.SpeedTrainerConfig
import fr.antoinehory.ostina.ui.theme.OstinaColors
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

@Composable
fun ScoreReaderRoute(
    viewModel: ScoreReaderViewModel,
    onImportClick: () -> Unit,
    modifier: Modifier = Modifier,
    onImportSoundFontClick: () -> Unit = {}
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
        // Mixer & SoundFonts
        onOpenMixer = { viewModel.setShowMixerSheet(true) },
        onDismissMixer = { viewModel.setShowMixerSheet(false) },
        onResetMixer = viewModel::resetMixer,
        onTrackSliderChanged = viewModel::onTrackSliderChanged,
        onTrackMuteToggled = viewModel::onTrackMuteToggled,
        onTrackPanChanged = viewModel::onTrackPanChanged,
        onTrackFocusTapped = viewModel::onTrackFocusTapped,
        onTrackSoloToggled = viewModel::onTrackSoloToggled,
        onTrackVisibilityToggled = viewModel::onTrackVisibilityToggled,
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
        audioEngine = viewModel.audioEngine,
        viewportEngine = viewModel.viewportEngine as? VerovioViewportEngine,
        modifier = modifier
    )
}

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
    onOpenMixer: () -> Unit,
    onDismissMixer: () -> Unit,
    onResetMixer: () -> Unit,
    onTrackSliderChanged: (Int, Float) -> Unit,
    onTrackMuteToggled: (Int) -> Unit,
    onTrackPanChanged: (Int, Float) -> Unit,
    onTrackFocusTapped: (Int) -> Unit,
    onTrackSoloToggled: (Int) -> Unit,
    onFocusDuckDbChanged: (Float) -> Unit,
    onSelectSoundFont: (String) -> Unit,
    onDeleteSoundFont: (String) -> Unit,
    onTrackVisibilityToggled: (Int) -> Unit = {},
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
    audioEngine: ScoreAudioEngine? = null,
    viewportEngine: VerovioViewportEngine? = null
) {
    val sheetBg = if (uiState.sheetTheme == SheetThemeMode.NIGHT) {
        OstinaColors.SheetNight
    } else {
        OstinaColors.SheetPaper
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        // Barre supérieure minimaliste
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = uiState.scoreDocument?.title ?: stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitle = uiState.scoreDocument?.let { doc ->
                        val parts = buildList {
                            if (doc.composer.isNotBlank()) add(doc.composer)
                            add("${uiState.effectiveTempoBpm} BPM (${(uiState.tempoRatio * 100).roundToInt()}%)")
                        }
                        parts.joinToString(" • ")
                    }
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (uiState.warnings.isNotEmpty()) {
                    IconButton(onClick = onShowWarnings) {
                        Box {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = stringResource(R.string.import_warnings_title),
                                tint = OstinaColors.Limetine
                            )
                            Badge(modifier = Modifier.align(Alignment.TopEnd)) {
                                Text(text = uiState.warnings.size.toString())
                            }
                        }
                    }
                }

                IconButton(onClick = onToggleSheetTheme) {
                    Icon(
                        imageVector = Icons.Rounded.Contrast,
                        contentDescription = if (uiState.sheetTheme == SheetThemeMode.PAPER) {
                            stringResource(R.string.theme_night)
                        } else {
                            stringResource(R.string.theme_paper)
                        }
                    )
                }

                FilledTonalIconButton(onClick = onImportClick) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = stringResource(R.string.import_score)
                    )
                }
            }
        }

        // Zone principale de la partition
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(sheetBg)
        ) {
            when {
                uiState.isLoading -> {
                    Column(
                        modifier = Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(color = OstinaColors.Limetine)
                        Text(
                            text = stringResource(R.string.loading_score),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (uiState.sheetTheme == SheetThemeMode.NIGHT) {
                                OstinaColors.SheetPaper
                            } else {
                                OstinaColors.InkLight
                            }
                        )
                    }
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
                                OstinaColors.SheetPaper
                            } else {
                                OstinaColors.InkLight
                            },
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = stringResource(R.string.empty_reader_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (uiState.sheetTheme == SheetThemeMode.NIGHT) {
                                OstinaColors.SheetPaper.copy(alpha = 0.72f)
                            } else {
                                OstinaColors.InkLight.copy(alpha = 0.72f)
                            },
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Button(
                            onClick = onImportClick,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = OstinaColors.Limetine,
                                contentColor = OstinaColors.Obsidian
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
                        onMeasureTapped = onMeasureTapped
                    )
                    // Contrôle de zoom manuel compact (60 %..180 %) sans interruption audio
                    CompactZoomPill(
                        zoomScale = uiState.zoomScale,
                        onZoomOut = onZoomOut,
                        onResetZoom = onResetZoom,
                        onZoomIn = onZoomIn,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp)
                    )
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

        // Bandeau discret de boucle A/B & sélection tactile
        LoopBarOverlay(
            loopState = uiState.loopState,
            isLoopSelectMode = uiState.isLoopSelectMode,
            onOpenLoopSheet = onOpenLoopSheet,
            onCancelSelectOrClear = onClearLoop
        )

        // Dock de transport accessible au pouce en bas
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
            ) {
                val hasScore = uiState.scoreDocument != null
                val focusActive = uiState.focusMode !is FocusModeState.None

                FilledTonalIconButton(
                    onClick = onOpenMixer,
                    enabled = hasScore,
                    colors = if (focusActive) {
                        IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = OstinaColors.Limetine,
                            contentColor = OstinaColors.Obsidian
                        )
                    } else {
                        IconButtonDefaults.filledTonalIconButtonColors()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = stringResource(R.string.mixer_button)
                    )
                }

                FilledTonalIconButton(
                    onClick = onStop,
                    enabled = hasScore
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = stringResource(R.string.stop)
                    )
                }

                Button(
                    onClick = onTogglePlayPause,
                    enabled = hasScore,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = OstinaColors.Limetine,
                        contentColor = OstinaColors.Obsidian
                    )
                ) {
                    val isPlaying = uiState.playbackStatus == PlaybackStatus.PLAYING
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) {
                            stringResource(R.string.pause)
                        } else {
                            stringResource(R.string.play)
                        }
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isPlaying) {
                            stringResource(R.string.pause)
                        } else {
                            stringResource(R.string.play)
                        }
                    )
                }

                FilledTonalIconButton(
                    onClick = onOpenLoopSheet,
                    enabled = hasScore,
                    colors = if (uiState.loopState.isLoopEnabled || uiState.isLoopSelectMode) {
                        IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = OstinaColors.Limetine,
                            contentColor = OstinaColors.Obsidian
                        )
                    } else {
                        IconButtonDefaults.filledTonalIconButtonColors()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Repeat,
                        contentDescription = stringResource(R.string.loop_button)
                    )
                }

                FilledTonalIconButton(
                    onClick = onOpenTransposeSheet,
                    enabled = hasScore,
                    colors = if (uiState.transposeState.isActive) {
                        IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = OstinaColors.Limetine,
                            contentColor = OstinaColors.Obsidian
                        )
                    } else {
                        IconButtonDefaults.filledTonalIconButtonColors()
                    }
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapVert,
                        contentDescription = stringResource(R.string.transpose_button)
                    )
                }

                if (hasScore) {
                    CursorTickBadge(
                        isPlaying = uiState.playbackStatus == PlaybackStatus.PLAYING,
                        readCurrentTick = readCurrentTick
                    )
                }
            }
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
            onTrackFocusTapped = onTrackFocusTapped,
            onTrackSoloToggled = onTrackSoloToggled,
            onFocusDuckDbChanged = onFocusDuckDbChanged,
            onImportSoundFontClick = onImportSoundFontClick,
            onSelectSoundFont = onSelectSoundFont,
            onDeleteSoundFont = onDeleteSoundFont,
            hiddenTrackIndices = uiState.hiddenTrackIndices,
            onTrackVisibilityToggled = onTrackVisibilityToggled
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
            onConfigureSpeedTrainer = onConfigureSpeedTrainer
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

/**
 * Badge isolé lisant [readCurrentTick] à 10 Hz max uniquement pendant la lecture (ADR-003).
 * Évite toute recomposition 120 Hz de [ScoreReaderScreen] ou de [VerovioScoreHostView].
 */
@Composable
private fun CursorTickBadge(
    isPlaying: Boolean,
    readCurrentTick: () -> Long
) {
    var cursorTick by remember { mutableLongStateOf(readCurrentTick()) }
    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            while (true) {
                val next = readCurrentTick()
                if (next != cursorTick) {
                    cursorTick = next
                }
                delay(100.milliseconds)
            }
        } else {
            cursorTick = readCurrentTick()
        }
    }
    Text(
        text = "t=$cursorTick",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun CompactZoomPill(
    zoomScale: Float,
    onZoomOut: () -> Unit,
    onResetZoom: () -> Unit,
    onZoomIn: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pct = (zoomScale * 100f).roundToInt()
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        tonalElevation = 2.dp,
        shadowElevation = 2.dp
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 2.dp, vertical = 2.dp)
        ) {
            IconButton(
                onClick = onZoomOut,
                enabled = zoomScale > ScoreReaderViewModel.MIN_ZOOM_SCALE + 0.01f,
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Remove,
                    contentDescription = stringResource(R.string.zoom_out),
                    modifier = Modifier.size(16.dp)
                )
            }
            TextButton(
                onClick = onResetZoom,
                modifier = Modifier.height(30.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp, vertical = 0.dp)
            ) {
                Text(
                    text = "$pct%",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFeatureSettings = "tnum"
                    ),
                    color = if (pct != 100) OstinaColors.Limetine else MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(
                onClick = onZoomIn,
                enabled = zoomScale < ScoreReaderViewModel.MAX_ZOOM_SCALE - 0.01f,
                modifier = Modifier.size(30.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Add,
                    contentDescription = stringResource(R.string.zoom_in),
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}
