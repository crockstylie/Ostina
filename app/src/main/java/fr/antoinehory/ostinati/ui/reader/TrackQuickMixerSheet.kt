package fr.antoinehory.ostinati.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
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
import fr.antoinehory.ostinati.domain.mixer.TrackMixerState
import fr.antoinehory.ostinati.domain.model.ScoreTrackInfo
import fr.antoinehory.ostinati.ui.components.resolveIconRes
import kotlin.math.roundToInt

/**
 * Mixeur rapide contextuel ouvert par appui long sur le nom d'un instrument sur la partition (Lot 9.4).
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
    val isFocused = focusMode is FocusModeState.Focus && focusMode.trackIndex == trackState.trackIndex
    val isSoloed = focusMode is FocusModeState.Solo && focusMode.trackIndex == trackState.trackIndex

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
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
                    tint = MaterialTheme.colorScheme.primary
                )
                Text(
                    text = track.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f)
                )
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

            // Actions rapides
            FlowRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = isFocused,
                    onClick = onFocusToggle,
                    leadingIcon = { Icon(Icons.Rounded.CenterFocusStrong, contentDescription = null) },
                    label = { Text(stringResource(R.string.mixer_focus)) }
                )
                FilterChip(
                    selected = isSoloed,
                    onClick = onSoloToggle,
                    label = { Text(stringResource(R.string.mixer_solo)) }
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

            // Volume
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(stringResource(R.string.quick_mixer_volume), style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "${(trackState.slider01 * 100f).roundToInt()} %",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
            Slider(
                value = trackState.slider01,
                onValueChange = onSliderChange,
                valueRange = 0f..1f,
                modifier = Modifier.fillMaxWidth()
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
