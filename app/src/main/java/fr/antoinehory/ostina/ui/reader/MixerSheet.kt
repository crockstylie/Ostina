package fr.antoinehory.ostina.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Switch
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.antoinehory.ostina.R
import fr.antoinehory.ostina.data.storage.SoundFontEntry
import fr.antoinehory.ostina.domain.mixer.FocusModeState
import fr.antoinehory.ostina.domain.mixer.MixerGainCalculator
import fr.antoinehory.ostina.domain.mixer.TrackMixerState
import fr.antoinehory.ostina.domain.model.ScoreTrackInfo
import fr.antoinehory.ostina.ui.theme.OstinaColors
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Feuille modale du Mixer Acoustique « Focus 1 Clic » (ADR-004) + gestion des SoundFonts `.sf2`.
 * Respecte l'indexation strictement **0-based** des pistes musicales.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MixerSheet(
    tracks: List<ScoreTrackInfo>,
    mixerStates: List<TrackMixerState>,
    focusMode: FocusModeState,
    focusDuckDb: Float,
    soundFonts: List<SoundFontEntry>,
    activeSoundFontId: String,
    onDismiss: () -> Unit,
    onResetMixer: () -> Unit,
    onTrackSliderChanged: (Int, Float) -> Unit,
    onTrackMuteToggled: (Int) -> Unit,
    onTrackPanChanged: (Int, Float) -> Unit,
    onTrackFocusTapped: (Int) -> Unit,
    onTrackSoloToggled: (Int) -> Unit,
    onFocusDuckDbChanged: (Float) -> Unit,
    onImportSoundFontClick: () -> Unit,
    onSelectSoundFont: (String) -> Unit,
    onDeleteSoundFont: (String) -> Unit,
    hiddenTrackIndices: Set<Int> = emptySet(),
    onTrackVisibilityToggled: (Int) -> Unit = {},
    autoHideOtherTracksOnFocus: Boolean = false,
    onAutoHideOtherTracksOnFocusChanged: (Boolean) -> Unit = {},
    onToggleFocusVoiceVisibility: (Boolean) -> Unit = {}
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val configuration = LocalConfiguration.current
    val isLandscape = configuration.screenWidthDp > configuration.screenHeightDp
    val maxHeightModifier = if (!isLandscape) {
        Modifier.heightIn(max = (configuration.screenHeightDp * 0.62f).dp)
    } else {
        Modifier
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .then(maxHeightModifier)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.mixer_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = stringResource(
                            R.string.mixer_subtitle_duck,
                            String.format(Locale.US, "%.0f", focusDuckDb)
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                TextButton(onClick = onResetMixer) {
                    Text(text = stringResource(R.string.mixer_reset))
                }
            }

            // Affinement Pré-Lot 4 : synchronisation automatique FOCUS -> « Afficher ma voix seule »
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                shape = MaterialTheme.shapes.medium
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = stringResource(R.string.mixer_auto_hide_focus),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                        Switch(
                            checked = autoHideOtherTracksOnFocus,
                            onCheckedChange = onAutoHideOtherTracksOnFocusChanged
                        )
                    }
                    if (focusMode !is FocusModeState.None && tracks.size > 1) {
                        val isVoiceOnly = hiddenTrackIndices.size >= tracks.size - 1
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !isVoiceOnly,
                                onClick = { onToggleFocusVoiceVisibility(false) },
                                label = { Text(stringResource(R.string.mixer_auto_hide_all)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OstinaColors.Limetine,
                                    selectedLabelColor = OstinaColors.Obsidian
                                )
                            )
                            FilterChip(
                                selected = isVoiceOnly,
                                onClick = { onToggleFocusVoiceVisibility(true) },
                                label = { Text(stringResource(R.string.mixer_auto_hide_voice)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OstinaColors.Limetine,
                                    selectedLabelColor = OstinaColors.Obsidian
                                )
                            )
                        }
                    }
                }
            }

            // Réglage global de l'atténuation du fond en mode Focus (compensation 1/√N)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.focus_duck_label),
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        text = "${focusDuckDb.roundToInt()} dB",
                        style = MaterialTheme.typography.labelLarge,
                        color = OstinaColors.Limetine
                    )
                }
                Slider(
                    value = focusDuckDb,
                    onValueChange = onFocusDuckDbChanged,
                    valueRange = MixerGainCalculator.MIN_FOCUS_DUCK_DB..MixerGainCalculator.MAX_FOCUS_DUCK_DB,
                    colors = SliderDefaults.colors(
                        thumbColor = OstinaColors.Limetine,
                        activeTrackColor = OstinaColors.Limetine
                    )
                )
            }

            HorizontalDivider()

            // Pistes / voix (0-based)
            tracks.forEachIndexed { index, track ->
                val state = mixerStates.getOrNull(index) ?: TrackMixerState(trackIndex = index)
                val isFocused = focusMode is FocusModeState.Focus && focusMode.trackIndex == index
                val isSoloed = focusMode is FocusModeState.Solo && focusMode.trackIndex == index
                val isVisible = index !in hiddenTrackIndices
                val isLastVisible = isVisible && (tracks.size - hiddenTrackIndices.size) <= 1
                val dbValue = MixerGainCalculator.sliderToDb(state.slider01)
                val dbText = if (state.muted || dbValue.isInfinite()) "-∞ dB" else "${dbValue.roundToInt()} dB"

                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (isVisible) 0.45f else 0.25f),
                    shape = MaterialTheme.shapes.medium
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                onClick = { onTrackVisibilityToggled(index) },
                                enabled = !isLastVisible
                            ) {
                                Icon(
                                    imageVector = if (isVisible) {
                                        Icons.Rounded.Visibility
                                    } else {
                                        Icons.Rounded.VisibilityOff
                                    },
                                    contentDescription = stringResource(R.string.track_visibility_toggle),
                                    tint = if (isVisible) {
                                        OstinaColors.Limetine
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = track.name.ifBlank { "Track ${index + 1}" },
                                    style = MaterialTheme.typography.titleSmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    color = if (isVisible) {
                                        MaterialTheme.colorScheme.onSurface
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                Text(
                                    text = dbText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }

                            // Gros bouton Focus Limetine 1 clic (cycle Focus -> Solo -> Normal)
                            FilledTonalButton(
                                onClick = { onTrackFocusTapped(index) },
                                colors = when {
                                    isFocused || isSoloed -> ButtonDefaults.filledTonalButtonColors(
                                        containerColor = OstinaColors.Limetine,
                                        contentColor = OstinaColors.Obsidian
                                    )
                                    else -> ButtonDefaults.filledTonalButtonColors()
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.CenterFocusStrong,
                                    contentDescription = stringResource(R.string.focus_label)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isSoloed) {
                                        stringResource(R.string.solo_label)
                                    } else {
                                        stringResource(R.string.focus_label)
                                    }
                                )
                            }

                            IconButton(onClick = { onTrackMuteToggled(index) }) {
                                Icon(
                                    imageVector = if (state.muted) {
                                        Icons.AutoMirrored.Rounded.VolumeOff
                                    } else {
                                        Icons.AutoMirrored.Rounded.VolumeUp
                                    },
                                    contentDescription = stringResource(R.string.mute_label),
                                    tint = if (state.muted) {
                                        MaterialTheme.colorScheme.error
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }

                        // Fader logarithmique dB
                        Slider(
                            value = state.slider01,
                            onValueChange = { onTrackSliderChanged(index, it) },
                            valueRange = 0f..1f,
                            colors = SliderDefaults.colors(
                                thumbColor = if (isFocused || isSoloed) OstinaColors.Limetine else MaterialTheme.colorScheme.primary,
                                activeTrackColor = if (isFocused || isSoloed) OstinaColors.Limetine else MaterialTheme.colorScheme.primary
                            )
                        )

                        // Panoramique + accès direct Solo
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "${stringResource(R.string.pan_label)} ${(state.pan * 100).roundToInt()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.width(68.dp)
                            )
                            Slider(
                                value = state.pan,
                                onValueChange = { onTrackPanChanged(index, it) },
                                valueRange = -1f..1f,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { onTrackSoloToggled(index) }) {
                                Text(
                                    text = "S",
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSoloed) OstinaColors.Limetine else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            // Section SoundFonts (.sf2) embarquée + import SAF
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.soundfonts_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                OutlinedButton(onClick = onImportSoundFontClick) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(text = stringResource(R.string.import_sf2))
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                soundFonts.forEach { sf2 ->
                    val isActive = sf2.id == activeSoundFontId
                    Surface(
                        onClick = { onSelectSoundFont(sf2.id) },
                        color = if (isActive) {
                            OstinaColors.Limetine.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                        },
                        shape = MaterialTheme.shapes.small
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = if (isActive) OstinaColors.Limetine else MaterialTheme.colorScheme.outline
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = sf2.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                val subtitle = if (sf2.isBuiltIn) {
                                    stringResource(R.string.built_in_badge)
                                } else {
                                    val mb = sf2.sizeBytes / (1024f * 1024f)
                                    String.format(Locale.US, "%.1f Mo", mb)
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (!sf2.isBuiltIn) {
                                IconButton(onClick = { onDeleteSoundFont(sf2.id) }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Delete,
                                        contentDescription = stringResource(R.string.delete_sf2),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}
