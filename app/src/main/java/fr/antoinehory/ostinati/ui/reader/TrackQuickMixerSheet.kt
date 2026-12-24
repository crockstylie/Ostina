package fr.antoinehory.ostinati.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.antoinehory.ostinati.R
import fr.antoinehory.ostinati.domain.mixer.FocusModeState
import fr.antoinehory.ostinati.domain.mixer.MixerGainCalculator
import fr.antoinehory.ostinati.domain.mixer.TrackMixerState
import fr.antoinehory.ostinati.domain.mixer.containsTrack
import fr.antoinehory.ostinati.domain.model.ScoreTrackInfo
import fr.antoinehory.ostinati.ui.components.resolveIconRes
import fr.antoinehory.ostinati.ui.theme.OstinatiTheme
import kotlin.math.roundToInt

/**
 * Mixeur rapide contextuel ouvert par appui long sur le nom d'un instrument sur la partition
 * (Lot 9.4 + modernisé Lot 10.5/10.7 avec tokens d'accent, dB tabulaire et Multi-Focus/Multi-Solo).
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TrackQuickMixerSheet(
    track: ScoreTrackInfo,
    trackState: TrackMixerState,
    focusMode: FocusModeState,
    isIsolated: Boolean,
    onFocusToggle: () -> Unit,
    onSoloToggle: () -> Unit,
    onMuteToggle: () -> Unit,
    onIsolateVisible: () -> Unit,
    onHideTrack: () -> Unit,
    onSliderChange: (Float) -> Unit,
    onOpenFullMixer: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val accent = OstinatiTheme.accent
    val onAccent = OstinatiTheme.onAccent
    val accentText = OstinatiTheme.accentTextOnLight
    val isFocused = focusMode is FocusModeState.Focus && focusMode.containsTrack(trackState.trackIndex)
    val isSoloed = focusMode is FocusModeState.Solo && focusMode.containsTrack(trackState.trackIndex)
    val dbValue = MixerGainCalculator.sliderToDb(trackState.slider01)
    val dbLabel = if (trackState.muted || dbValue.isInfinite()) "-∞ dB" else "${dbValue.roundToInt()} dB"
    val activeChipColors = FilterChipDefaults.filterChipColors(
        selectedContainerColor = accent,
        selectedLabelColor = onAccent,
        selectedLeadingIconColor = onAccent
    )

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .navigationBarsPadding(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    painter = painterResource(track.resolveIconRes()),
                    contentDescription = null,
                    tint = if (isFocused || isSoloed) accentText else MaterialTheme.colorScheme.onSurface
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    val modeTag = when {
                        trackState.muted -> stringResource(R.string.mute_label)
                        focusMode is FocusModeState.Solo && trackState.trackIndex in focusMode.trackIndices ->
                            if (focusMode.trackIndices.size > 1) {
                                "${stringResource(R.string.mixer_solo)} (${focusMode.trackIndices.size})"
                            } else stringResource(R.string.mixer_solo)
                        focusMode is FocusModeState.Focus && trackState.trackIndex in focusMode.trackIndices ->
                            if (focusMode.trackIndices.size > 1) {
                                "${stringResource(R.string.mixer_focus)} (${focusMode.trackIndices.size})"
                            } else stringResource(R.string.mixer_focus)
                        else -> null
                    }
                    Text(
                        text = listOfNotNull(modeTag, dbLabel).joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                        color = when {
                            trackState.muted -> MaterialTheme.colorScheme.error
                            isFocused || isSoloed -> accentText
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
                TextButton(onClick = {
                    onDismiss()
                    onOpenFullMixer()
                }) {
                    Icon(Icons.Rounded.Tune, contentDescription = null)
                    Text(
                        text = stringResource(R.string.quick_mixer_open_full),
                        modifier = Modifier.padding(start = 4.dp)
                    )
                }
            }

            // Actions rapides (Multi-Focus / Multi-Solo additifs)
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = isFocused,
                    onClick = onFocusToggle,
                    leadingIcon = { Icon(Icons.Rounded.CenterFocusStrong, contentDescription = null) },
                    label = { Text(stringResource(R.string.mixer_focus)) },
                    colors = activeChipColors
                )
                FilterChip(
                    selected = isSoloed,
                    onClick = onSoloToggle,
                    label = { Text(stringResource(R.string.mixer_solo)) },
                    colors = activeChipColors
                )
                FilterChip(
                    selected = trackState.muted,
                    onClick = onMuteToggle,
                    leadingIcon = {
                        Icon(
                            if (trackState.muted) Icons.Rounded.VolumeOff else Icons.Rounded.VolumeUp,
                            contentDescription = null
                        )
                    },
                    label = { Text(stringResource(R.string.mixer_mute)) }
                )
            }

            // Volume logarithmique avec affichage dB & % tabulaire
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(stringResource(R.string.quick_mixer_volume), style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "${(trackState.slider01 * 100f).roundToInt()} % • $dbLabel",
                    style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                    color = accentText
                )
            }
            Slider(
                value = trackState.slider01,
                onValueChange = onSliderChange,
                valueRange = 0f..1f,
                modifier = Modifier.fillMaxWidth(),
                colors = SliderDefaults.colors(
                    thumbColor = accent,
                    activeTrackColor = accent,
                    inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
                )
            )

            // Visibilité de la piste
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        onIsolateVisible()
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Visibility, contentDescription = null)
                    Text(
                        text = if (isIsolated) {
                            stringResource(R.string.mixer_show_all)
                        } else {
                            stringResource(R.string.quick_mixer_show_only)
                        },
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
                FilledTonalButton(
                    onClick = {
                        onHideTrack()
                        onDismiss()
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.VisibilityOff, contentDescription = null)
                    Text(
                        text = stringResource(R.string.quick_mixer_hide_track),
                        modifier = Modifier.padding(start = 6.dp)
                    )
                }
            }
        }
    }
}
