package fr.antoinehory.ostinati.ui.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.antoinehory.ostinati.R
import fr.antoinehory.ostinati.data.storage.SoundFontEntry
import fr.antoinehory.ostinati.domain.mixer.FocusModeState
import fr.antoinehory.ostinati.domain.mixer.MixerGainCalculator
import fr.antoinehory.ostinati.domain.mixer.TrackMixerState
import fr.antoinehory.ostinati.domain.mixer.activeTrackIndices
import fr.antoinehory.ostinati.domain.mixer.containsTrack
import fr.antoinehory.ostinati.domain.model.ScoreTrackInfo
import fr.antoinehory.ostinati.domain.music.GmInstrumentCatalog
import fr.antoinehory.ostinati.ui.components.resolveIconRes
import fr.antoinehory.ostinati.ui.components.resolveIconResForGmProgram
import fr.antoinehory.ostinati.ui.components.DestructiveConfirmDialog
import fr.antoinehory.ostinati.ui.theme.OstinatiColors
import fr.antoinehory.ostinati.ui.theme.OstinatiTheme
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Feuille modale du Mixer Acoustique « Focus 1 Clic » (ADR-004) + gestion des SoundFonts `.sf2`.
 * Utilise un `LazyColumn` stable pour rester fluide même sur les grands conducteurs 23+ pistes.
 * Le Panoramique, le % précis et le remplacement d'instrument GM vivent dans une modale dédiée.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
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
    onSetAllTracksVisible: (Boolean) -> Unit = {},
    onIsolateTrackVisible: (Int) -> Unit = {},
    autoHideOtherTracksOnFocus: Boolean = false,
    onAutoHideOtherTracksOnFocusChanged: (Boolean) -> Unit = {},
    onToggleFocusVoiceVisibility: (Boolean) -> Unit = {},
    onTrackProgramChanged: (Int, Int?) -> Unit = { _, _ -> },
    onClearFocusOrSolo: () -> Unit = {},
    onSetAllTracksMuted: (Boolean) -> Unit = {}
) {
    val accent = OstinatiTheme.accent
    val onAccent = OstinatiTheme.onAccent
    val accentText = OstinatiTheme.accentTextOnLight
    var sf2PendingDelete by remember { mutableStateOf<SoundFontEntry?>(null) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val configuration = LocalConfiguration.current
    val haptic = LocalHapticFeedback.current
    var sortVisibleFirst by remember { mutableStateOf(false) }
    var editingTrackIndex by remember { mutableStateOf<Int?>(null) }
    val isLandscape = configuration.screenWidthDp > configuration.screenHeightDp
    val maxHeightModifier = if (!isLandscape) {
        Modifier.heightIn(max = (configuration.screenHeightDp * 0.72f).dp)
    } else {
        Modifier
    }

    val displayOrder = remember(tracks.size, hiddenTrackIndices, sortVisibleFirst) {
        val indices = tracks.indices.toList()
        if (sortVisibleFirst) {
            indices.sortedBy { if (it in hiddenTrackIndices) 1 else 0 }
        } else {
            indices
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.statusBarsPadding()
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .then(maxHeightModifier)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 18.dp, end = 18.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // En-tête global
            item(key = "header", contentType = "header") {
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
            }

            // Réglage global Focus / visibilité auto
            item(key = "focus_duck", contentType = "controls") {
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
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            color = accentText
                        )
                    }
                    Slider(
                        value = focusDuckDb,
                        onValueChange = onFocusDuckDbChanged,
                        valueRange = MixerGainCalculator.MIN_FOCUS_DUCK_DB..MixerGainCalculator.MAX_FOCUS_DUCK_DB,
                        colors = SliderDefaults.colors(
                            thumbColor = accent,
                            activeTrackColor = accent,
                            inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
                        )
                    )
                    // Lot 10.5 : puce récapitulative effaçable Multi-Focus/Multi-Solo + Tout muter / Tout démuter
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val activeCount = focusMode.activeTrackIndices().size
                        if (activeCount > 0) {
                            val badgeLabel = when (focusMode) {
                                is FocusModeState.Focus -> stringResource(R.string.mixer_focus_count_badge, activeCount)
                                is FocusModeState.Solo -> stringResource(R.string.mixer_solo_count_badge, activeCount)
                                FocusModeState.None -> ""
                            }
                            FilterChip(
                                selected = true,
                                onClick = onClearFocusOrSolo,
                                trailingIcon = {
                                    Icon(Icons.Rounded.Close, contentDescription = null, modifier = Modifier.size(14.dp))
                                },
                                label = {
                                    Text(
                                        text = badgeLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        maxLines = 1
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent,
                                    selectedLabelColor = onAccent,
                                    selectedTrailingIconColor = onAccent
                                )
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                        val allMuted = mixerStates.isNotEmpty() && mixerStates.all { it.muted }
                        TextButton(
                            onClick = { onSetAllTracksMuted(!allMuted) },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = stringResource(
                                    if (allMuted) R.string.mixer_unmute_all else R.string.mixer_mute_all
                                ),
                                style = MaterialTheme.typography.labelSmall
                            )
                        }
                    }
                    if (tracks.size > 1) {
                        val visibleCount = (tracks.size - hiddenTrackIndices.size).coerceIn(0, tracks.size)
                        val allVisible = hiddenTrackIndices.isEmpty()
                        val noneVisible = visibleCount == 0
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = stringResource(R.string.mixer_visible_count, visibleCount, tracks.size),
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            FilterChip(
                                selected = allVisible,
                                onClick = { onSetAllTracksVisible(true) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.Visibility, null, modifier = Modifier.size(15.dp))
                                },
                                label = { Text(stringResource(R.string.mixer_show_all), maxLines = 1) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent,
                                    selectedLabelColor = onAccent,
                                    selectedLeadingIconColor = onAccent
                                )
                            )
                            FilterChip(
                                selected = noneVisible,
                                onClick = { onSetAllTracksVisible(false) },
                                leadingIcon = {
                                    Icon(Icons.Rounded.VisibilityOff, null, modifier = Modifier.size(15.dp))
                                },
                                label = { Text(stringResource(R.string.mixer_hide_all), maxLines = 1) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent,
                                    selectedLabelColor = onAccent,
                                    selectedLeadingIconColor = onAccent
                                )
                            )
                        }
                        if (tracks.size > 4 && hiddenTrackIndices.isNotEmpty()) {
                            FilterChip(
                                selected = sortVisibleFirst,
                                onClick = { sortVisibleFirst = !sortVisibleFirst },
                                label = { Text(stringResource(R.string.mixer_visible_first)) }
                            )
                        }
                    }
                    if (focusMode is FocusModeState.Focus || focusMode is FocusModeState.Solo) {
                        val isVoiceOnly = autoHideOtherTracksOnFocus
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !isVoiceOnly,
                                onClick = {
                                    onAutoHideOtherTracksOnFocusChanged(false)
                                    onToggleFocusVoiceVisibility(false)
                                },
                                label = { Text(stringResource(R.string.mixer_auto_hide_all)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent,
                                    selectedLabelColor = onAccent
                                )
                            )
                            FilterChip(
                                selected = isVoiceOnly,
                                onClick = { onToggleFocusVoiceVisibility(true) },
                                label = { Text(stringResource(R.string.mixer_auto_hide_voice)) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = accent,
                                    selectedLabelColor = onAccent
                                )
                            )
                        }
                    }
                }
            }

            // Cartes instruments virtualisées (LazyColumn — fluide même sur 23+ pistes)
            items(
                items = displayOrder,
                key = { idx -> idx },
                contentType = { "track_card" }
            ) { index ->
                val track = tracks[index]
                val state = mixerStates.getOrNull(index) ?: TrackMixerState(trackIndex = index)
                val isFocused = focusMode is FocusModeState.Focus && focusMode.containsTrack(index)
                val isSoloed = focusMode is FocusModeState.Solo && focusMode.containsTrack(index)
                val isVisible = index !in hiddenTrackIndices
                val dbValue = MixerGainCalculator.sliderToDb(state.slider01)
                val dbText = if (state.muted || dbValue.isInfinite()) "-∞ dB" else "${dbValue.roundToInt()} dB"

                // Bordure nette sans voile vert sale / transparent sur la carte
                val borderColor = when {
                    isFocused || isSoloed -> accent
                    state.muted && isVisible -> MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                    else -> MaterialTheme.colorScheme.outlineVariant
                }
                val cardBg = if (isVisible) {
                    MaterialTheme.colorScheme.surface
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f)
                }

                Surface(
                    color = cardBg,
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(
                        width = if (isFocused || isSoloed) 1.75.dp else 1.dp,
                        color = borderColor
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                horizontal = 12.dp,
                                vertical = if (isVisible) 10.dp else 6.dp
                            ),
                        verticalArrangement = Arrangement.spacedBy(if (isVisible) 8.dp else 0.dp)
                    ) {
                        // En-tête : taper partout ouvre/ferme la tuile (appui long = isoler) ;
                        // bouton unique fixe tout à droite : Réglages (ouvert) / Mute (fermé)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 42.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .combinedClickable(
                                        onClick = { onTrackVisibilityToggled(index) },
                                        onLongClick = {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            onIsolateTrackVisible(index)
                                        },
                                        onClickLabel = stringResource(R.string.track_visibility_toggle),
                                        onLongClickLabel = stringResource(R.string.track_visibility_isolate)
                                    ),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(if (isVisible) 42.dp else 32.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant),
                                    contentAlignment = Alignment.Center
                                ) {
                                    val hasOverride = state.midiProgramOverride != null
                                    val effectiveIconRes = state.midiProgramOverride?.let {
                                        resolveIconResForGmProgram(it)
                                    } ?: track.resolveIconRes()
                                    Icon(
                                        painter = painterResource(effectiveIconRes),
                                        contentDescription = null,
                                        tint = when {
                                            hasOverride || isFocused || isSoloed -> OstinatiColors.Limetine
                                            state.muted -> MaterialTheme.colorScheme.error
                                            isVisible -> MaterialTheme.colorScheme.onSurface
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                        },
                                        modifier = Modifier.size(if (isVisible) 28.dp else 20.dp)
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.name.ifBlank { "Track ${index + 1}" },
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        color = if (isVisible) {
                                            MaterialTheme.colorScheme.onSurface
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                    state.midiProgramOverride?.let { prog ->
                                        Text(
                                            text = "→ ${GmInstrumentCatalog.nameFor(prog)} (#$prog)",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = OstinatiColors.Limetine,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    val statusParts = buildList {
                                        when {
                                            state.muted -> add(stringResource(R.string.mute_label))
                                            isSoloed -> add(stringResource(R.string.solo_label))
                                            isFocused -> {
                                                add(stringResource(R.string.focus_label))
                                                add(dbText)
                                            }
                                            else -> add(dbText)
                                        }
                                        if (abs(state.pan) >= 0.02f) {
                                            val pct = (abs(state.pan) * 100).roundToInt()
                                            add(if (state.pan < 0f) "G $pct%" else "D $pct%")
                                        }
                                    }
                                    Text(
                                        text = statusParts.joinToString(" • "),
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = when {
                                            state.muted -> MaterialTheme.colorScheme.error
                                            isFocused || isSoloed -> OstinatiColors.Limetine
                                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            // Emplacement fixe tout à droite : Réglages (ouvert) / Mute (fermé)
                            if (isVisible) {
                                IconButton(
                                    onClick = { editingTrackIndex = index },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Tune,
                                        contentDescription = stringResource(R.string.mixer_track_settings_cd),
                                        tint = if (state.midiProgramOverride != null || abs(state.pan) >= 0.02f) {
                                            accentText
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            } else {
                                IconButton(
                                    onClick = { onTrackMuteToggled(index) },
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Icon(
                                        imageVector = if (state.muted) {
                                            Icons.AutoMirrored.Rounded.VolumeOff
                                        } else {
                                            Icons.AutoMirrored.Rounded.VolumeUp
                                        },
                                        contentDescription = stringResource(R.string.mute_label),
                                        tint = if (state.muted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        if (isVisible) {
                            // 3 boutons explicites : Mute | Solo | Focus
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilledTonalButton(
                                    onClick = { onTrackMuteToggled(index) },
                                    modifier = Modifier.weight(1f).height(36.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    colors = if (state.muted) {
                                        ButtonDefaults.filledTonalButtonColors(
                                            containerColor = MaterialTheme.colorScheme.error,
                                            contentColor = MaterialTheme.colorScheme.onError
                                        )
                                    } else {
                                        ButtonDefaults.filledTonalButtonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                ) {
                                    Icon(
                                        imageVector = if (state.muted) {
                                            Icons.AutoMirrored.Rounded.VolumeOff
                                        } else {
                                            Icons.AutoMirrored.Rounded.VolumeUp
                                        },
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.mute_label),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (state.muted) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }

                                FilledTonalButton(
                                    onClick = { onTrackSoloToggled(index) },
                                    modifier = Modifier.weight(1f).height(36.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    colors = if (isSoloed) {
                                        ButtonDefaults.filledTonalButtonColors(
                                            containerColor = accent,
                                            contentColor = onAccent
                                        )
                                    } else {
                                        ButtonDefaults.filledTonalButtonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                ) {
                                    Text(
                                        text = stringResource(R.string.solo_label),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }

                                FilledTonalButton(
                                    onClick = { onTrackFocusTapped(index) },
                                    modifier = Modifier.weight(1f).height(36.dp),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                    colors = if (isFocused) {
                                        ButtonDefaults.filledTonalButtonColors(
                                            containerColor = accent,
                                            contentColor = onAccent
                                        )
                                    } else {
                                        ButtonDefaults.filledTonalButtonColors(
                                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                                            contentColor = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                ) {
                                    Icon(Icons.Rounded.CenterFocusStrong, null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = stringResource(R.string.focus_label),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (isFocused) FontWeight.Bold else FontWeight.Medium,
                                        maxLines = 1
                                    )
                                }
                            }

                            // Slider volume unique sur la carte (Pan & Son GM déportés dans la modale)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Slider(
                                    value = state.slider01,
                                    onValueChange = { onTrackSliderChanged(index, it) },
                                    valueRange = 0f..1f,
                                    modifier = Modifier.weight(1f),
                                    colors = SliderDefaults.colors(
                                        thumbColor = if (isFocused || isSoloed) accent else MaterialTheme.colorScheme.primary,
                                        activeTrackColor = if (isFocused || isSoloed) accent else MaterialTheme.colorScheme.primary,
                                        inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
                                    )
                                )
                                Text(
                                    text = dbText,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = if (state.muted) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(44.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Section SoundFonts (.sf2)
            item(key = "sf2_divider", contentType = "divider") {
                HorizontalDivider(modifier = Modifier.padding(top = 6.dp))
            }
            item(key = "sf2_header", contentType = "header") {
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
                        Icon(Icons.Rounded.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(text = stringResource(R.string.import_sf2))
                    }
                }
            }
            items(
                items = soundFonts,
                key = { sf -> "sf2_${sf.id}" },
                contentType = { "sf2_item" }
            ) { sf2 ->
                val isActive = sf2.id == activeSoundFontId
                Surface(
                    onClick = { onSelectSoundFont(sf2.id) },
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = if (isActive) 1.5.dp else 1.dp,
                        color = if (isActive) OstinatiColors.Limetine else MaterialTheme.colorScheme.outlineVariant
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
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
                            tint = if (isActive) OstinatiColors.Limetine else MaterialTheme.colorScheme.outline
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
                            IconButton(onClick = { sf2PendingDelete = sf2 }) {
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
    }

    // Modale avancée par piste : Volume %, Panoramique + Reset, Instrument GM (avec retour à l'Original)
    sf2PendingDelete?.let { sf2 ->
        DestructiveConfirmDialog(
            title = stringResource(R.string.confirm_delete_sf2_title),
            message = stringResource(R.string.confirm_delete_sf2_msg, sf2.displayName),
            onConfirm = { onDeleteSoundFont(sf2.id) },
            onDismiss = { sf2PendingDelete = null }
        )
    }

    editingTrackIndex?.let { idx ->
        val track = tracks.getOrNull(idx) ?: return@let
        val state = mixerStates.getOrNull(idx) ?: TrackMixerState(trackIndex = idx)
        TrackSettingsDialog(
            track = track,
            state = state,
            onDismiss = { editingTrackIndex = null },
            onSliderChanged = { onTrackSliderChanged(idx, it) },
            onPanChanged = { onTrackPanChanged(idx, it) },
            onProgramChanged = { onTrackProgramChanged(idx, it) },
            onResetTrack = {
                onTrackSliderChanged(idx, 1.0f)
                onTrackPanChanged(idx, 0.0f)
                onTrackProgramChanged(idx, null)
            }
        )
    }
}

@Composable
private fun TrackSettingsDialog(
    track: ScoreTrackInfo,
    state: TrackMixerState,
    onDismiss: () -> Unit,
    onSliderChanged: (Float) -> Unit,
    onPanChanged: (Float) -> Unit,
    onProgramChanged: (Int?) -> Unit,
    onResetTrack: () -> Unit
) {
    var soundQuery by remember { mutableStateOf("") }
    var showSoundPicker by remember { mutableStateOf(false) }

    val volPct = (state.slider01 * 100).roundToInt()
    val dbValue = MixerGainCalculator.sliderToDb(state.slider01)
    val dbText = if (dbValue.isInfinite()) "-∞ dB" else "${dbValue.roundToInt()} dB"
    val panPct = (abs(state.pan) * 100).roundToInt()
    val panLabel = when {
        abs(state.pan) < 0.02f -> "Centre (0%)"
        state.pan < 0f -> "G $panPct%"
        else -> "D $panPct%"
    }
    val effectiveProgram = state.midiProgramOverride ?: track.midiProgram

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                val headerIconRes = state.midiProgramOverride?.let {
                    resolveIconResForGmProgram(it)
                } ?: track.resolveIconRes()
                Icon(
                    painter = painterResource(headerIconRes),
                    contentDescription = null,
                    tint = OstinatiTheme.accent,
                    modifier = Modifier.size(26.dp)
                )
                Text(
                    text = track.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 460.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Volume fin (% + dB + Reset)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Volume : $volPct% ($dbText)",
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
                        )
                        TextButton(
                            onClick = { onSliderChanged(1.0f) },
                            enabled = abs(state.slider01 - 1.0f) > 0.01f
                        ) {
                            Text("Reset", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Slider(
                        value = state.slider01,
                        onValueChange = onSliderChanged,
                        valueRange = 0f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = OstinatiColors.Limetine,
                            activeTrackColor = OstinatiColors.Limetine
                        )
                    )
                }

                // Panoramique (% G/Centre/D + Reset Centre)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${stringResource(R.string.pan_label)} : $panLabel",
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
                        )
                        TextButton(
                            onClick = { onPanChanged(0.0f) },
                            enabled = abs(state.pan) >= 0.02f
                        ) {
                            Text("Centre", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                    Slider(
                        value = state.pan,
                        onValueChange = onPanChanged,
                        valueRange = -1f..1f,
                        colors = SliderDefaults.colors(
                            thumbColor = OstinatiColors.Limetine,
                            activeTrackColor = OstinatiColors.Limetine
                        )
                    )
                }

                // Remplacement d'instrument GM (garde l'original intact en base !)
                if (!track.isPercussion) {
                    HorizontalDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Instrument (SoundFont GM)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${GmInstrumentCatalog.nameFor(effectiveProgram)} (#$effectiveProgram)" +
                                    if (state.midiProgramOverride != null) " • modifié" else " • original",
                                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                color = if (state.midiProgramOverride != null) OstinatiColors.Limetine else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (state.midiProgramOverride != null) {
                            TextButton(onClick = { onProgramChanged(null) }) {
                                Text("Original", style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = { showSoundPicker = !showSoundPicker },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (showSoundPicker) "Masquer la liste GM" else "Changer d'instrument…")
                    }

                    if (showSoundPicker) {
                        OutlinedTextField(
                            value = soundQuery,
                            onValueChange = { soundQuery = it },
                            placeholder = { Text(stringResource(R.string.mixer_gm_search_hint), maxLines = 1) },
                            leadingIcon = { Icon(Icons.Rounded.Search, null, modifier = Modifier.size(18.dp)) },
                            trailingIcon = {
                                if (soundQuery.isNotEmpty()) {
                                    IconButton(onClick = { soundQuery = "" }) {
                                        Icon(Icons.Rounded.Close, null, modifier = Modifier.size(18.dp))
                                    }
                                }
                            },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        val candidates = remember(soundQuery) {
                            if (soundQuery.isBlank()) {
                                GmInstrumentCatalog.quickPicks + (0..127).filterNot { it in GmInstrumentCatalog.quickPicks }
                            } else {
                                (0..127).filter { prog ->
                                    GmInstrumentCatalog.matchesQuery(prog, soundQuery)
                                }
                            }
                        }
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(220.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            items(items = candidates, key = { it }) { prog ->
                                val isSelected = prog == effectiveProgram
                                Surface(
                                    onClick = { onProgramChanged(if (prog == track.midiProgram) null else prog) },
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (isSelected) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface,
                                    border = if (isSelected) BorderStroke(1.dp, OstinatiTheme.accent) else null,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 10.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            painter = painterResource(resolveIconResForGmProgram(prog)),
                                            contentDescription = null,
                                            tint = if (isSelected) OstinatiTheme.accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = GmInstrumentCatalog.nameFor(prog),
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                            color = if (isSelected) OstinatiTheme.accent else MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Text(
                                            text = "#$prog",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onResetTrack) {
                Icon(Icons.Rounded.RestartAlt, null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Tout réinitialiser")
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.close), color = OstinatiColors.Limetine)
            }
        }
    )
}
