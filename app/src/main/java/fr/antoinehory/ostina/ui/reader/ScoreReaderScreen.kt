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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds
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
import fr.antoinehory.ostina.domain.model.SheetThemeMode
import fr.antoinehory.ostina.domain.playback.PlaybackStatus
import fr.antoinehory.ostina.domain.playback.ScoreAudioEngine
import fr.antoinehory.ostina.domain.playback.ScoreRenderRequest
import fr.antoinehory.ostina.ui.theme.OstinaColors

@Composable
fun ScoreReaderRoute(
    viewModel: ScoreReaderViewModel,
    onImportClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val renderRequest by viewModel.renderRequest.collectAsStateWithLifecycle()

    ScoreReaderScreen(
        uiState = uiState,
        renderRequest = renderRequest,
        readCurrentTick = { viewModel.audioEngine.currentTickAtomic.get() },
        onImportClick = onImportClick,
        onToggleSheetTheme = viewModel::toggleSheetTheme,
        onTogglePlayPause = viewModel::togglePlayPause,
        onStop = viewModel::stopPlayback,
        onShowWarnings = { viewModel.setShowWarningsDialog(true) },
        onDismissWarnings = { viewModel.setShowWarningsDialog(false) },
        onLayoutReady = viewModel::onViewportLayoutReady,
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
    onToggleSheetTheme: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onStop: () -> Unit,
    onShowWarnings: () -> Unit,
    onDismissWarnings: () -> Unit,
    onLayoutReady: () -> Unit,
    modifier: Modifier = Modifier,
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
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = uiState.scoreDocument?.title ?: stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    uiState.scoreDocument?.let { doc ->
                        Text(
                            text = "${doc.defaultTempoBpm} BPM · ${doc.measureCount} m.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                if (uiState.warnings.isNotEmpty()) {
                    IconButton(onClick = onShowWarnings) {
                        Box {
                            Icon(
                                imageVector = Icons.Rounded.WarningAmber,
                                contentDescription = stringResource(R.string.import_warnings_title),
                                tint = OstinaColors.WarningAmber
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
                        contentDescription = if (uiState.sheetTheme == SheetThemeMode.NIGHT) {
                            stringResource(R.string.theme_paper)
                        } else {
                            stringResource(R.string.theme_night)
                        }
                    )
                }
                IconButton(onClick = onImportClick) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = stringResource(R.string.import_score)
                    )
                }
            }
        }

        // Zone de gravure / état vide
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(sheetBg),
            contentAlignment = Alignment.Center
        ) {
            when {
                uiState.isLoading -> {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = stringResource(R.string.loading_score),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                uiState.scoreDocument == null -> {
                    Column(
                        modifier = Modifier.padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.empty_reader_title),
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = stringResource(R.string.empty_reader_subtitle),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(20.dp))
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
                        viewportEngine = viewportEngine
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

        // Dock de transport accessible au pouce en bas
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 2.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally)
            ) {
                FilledTonalIconButton(
                    onClick = onStop,
                    enabled = uiState.scoreDocument != null
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = stringResource(R.string.stop)
                    )
                }
                Button(
                    onClick = onTogglePlayPause,
                    enabled = uiState.scoreDocument != null,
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
                if (uiState.scoreDocument != null) {
                    CursorTickBadge(
                        isPlaying = uiState.playbackStatus == PlaybackStatus.PLAYING,
                        readCurrentTick = readCurrentTick
                    )
                }
            }
        }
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
