package fr.antoinehory.ostinati.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import fr.antoinehory.ostinati.ui.components.iconRes
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.antoinehory.ostinati.R
import fr.antoinehory.ostinati.domain.model.ScoreTrackInfo
import fr.antoinehory.ostinati.domain.music.EnharmonicPreference
import fr.antoinehory.ostinati.domain.music.InstrumentCatalog
import fr.antoinehory.ostinati.domain.music.InstrumentProfile
import fr.antoinehory.ostinati.domain.music.PitchMath
import fr.antoinehory.ostinati.domain.music.TessituraReport
import fr.antoinehory.ostinati.ui.theme.OstinatiColors
import kotlin.math.roundToInt

/**
 * Feuille modale de transposition organologique et de contrôle de tessiture (Lot 3, ADR-016).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TransposeSheet(
    state: TransposeUiState,
    tracks: List<ScoreTrackInfo>,
    onDismiss: () -> Unit,
    onSelectTab: (TransposeTab) -> Unit,
    onSelectPart: (String) -> Unit,
    onSearchQueryChanged: (String) -> Unit,
    onSelectTargetInstrument: (InstrumentProfile) -> Unit,
    onToggleFavorite: (String) -> Unit,
    onOctaveShiftChanged: (Int) -> Unit,
    onGlobalSemitonesChanged: (Int) -> Unit,
    onEnharmonicPreferenceChanged: (EnharmonicPreference) -> Unit,
    onApply: () -> Unit,
    onReset: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val melodicTracks = tracks.filter { !it.isPercussion }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // En-tête
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.transpose_title),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.SemiBold
                )
                TextButton(onClick = onReset) {
                    Text(
                        text = stringResource(R.string.transpose_reset),
                        color = if (state.isActive) OstinatiColors.Limetine else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Sélecteur d'onglets
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = state.activeTab == TransposeTab.INSTRUMENT,
                    onClick = { onSelectTab(TransposeTab.INSTRUMENT) },
                    label = { Text(stringResource(R.string.transpose_tab_instrument)) },
                    modifier = Modifier.weight(1f),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = OstinatiColors.Limetine,
                        selectedLabelColor = OstinatiColors.Obsidian
                    )
                )
                FilterChip(
                    selected = state.activeTab == TransposeTab.GLOBAL,
                    onClick = { onSelectTab(TransposeTab.GLOBAL) },
                    label = { Text(stringResource(R.string.transpose_tab_global)) },
                    modifier = Modifier.weight(1f),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = OstinatiColors.Limetine,
                        selectedLabelColor = OstinatiColors.Obsidian
                    )
                )
            }

            if (state.activeTab == TransposeTab.INSTRUMENT) {
                // Sélecteur de piste cible (pré-ciblée sur Focus si actif)
                if (melodicTracks.size > 1) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        melodicTracks.forEach { track ->
                            FilterChip(
                                selected = track.partId == state.selectedPartId,
                                onClick = { onSelectPart(track.partId) },
                                label = { Text(track.shortName.ifBlank { track.name }, maxLines = 1) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OstinatiColors.Limetine.copy(alpha = 0.25f),
                                    selectedLabelColor = MaterialTheme.colorScheme.onSurface
                                )
                            )
                        }
                    }
                }

                // Instrument source pré-détecté
                Text(
                    text = stringResource(R.string.transpose_source_label, state.sourceInstrument.displayName),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Aperçu Avant -> Après
                TransposeSummaryCard(
                    sourceKeyFifths = state.previewSourceKeyFifths,
                    targetKeyFifths = state.previewTargetKeyFifths,
                    deltaSemitones = state.previewDeltaSemitones,
                    clefSummary = "${state.sourceInstrument.defaultClef.shortLabel} → ${state.targetInstrument.defaultClef.shortLabel}"
                )

                // Jauge de tessiture + recommandation ±8va
                state.previewTessitura?.let { report ->
                    TessituraGaugeCard(
                        report = report,
                        selectedOctaveShift = state.octaveShift,
                        onOctaveShiftChanged = onOctaveShiftChanged
                    )
                }

                // Sélecteur rapide -8va | 0 | +8va
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        -1 to R.string.octave_minus,
                        0 to R.string.octave_zero,
                        1 to R.string.octave_plus
                    ).forEach { (shift, labelRes) ->
                        FilterChip(
                            selected = state.octaveShift == shift,
                            onClick = { onOctaveShiftChanged(shift) },
                            label = { Text(stringResource(labelRes)) },
                            modifier = Modifier.weight(1f),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = OstinatiColors.Limetine,
                                selectedLabelColor = OstinatiColors.Obsidian
                            )
                        )
                    }
                }

                // Recherche rapide
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = onSearchQueryChanged,
                    placeholder = { Text(stringResource(R.string.transpose_search_hint)) },
                    leadingIcon = {
                        Icon(imageVector = Icons.Rounded.Search, contentDescription = null)
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Favoris rapides
                val favorites = InstrumentCatalog.all.filter { it.id in state.favoriteInstrumentIds }
                if (favorites.isNotEmpty() && state.searchQuery.isBlank()) {
                    Text(
                        text = stringResource(R.string.transpose_favorites),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        favorites.forEach { fav ->
                            FilterChip(
                                selected = fav.id == state.targetInstrument.id,
                                onClick = { onSelectTargetInstrument(fav) },
                                label = { Text(fav.shortName) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = OstinatiColors.Limetine,
                                    selectedLabelColor = OstinatiColors.Obsidian
                                )
                            )
                        }
                    }
                }

                // Liste d'instruments filtrée
                val filtered = InstrumentCatalog.search(state.searchQuery)
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(170.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    items(filtered, key = { it.id }) { inst ->
                        val isSelected = inst.id == state.targetInstrument.id
                        val isFav = inst.id in state.favoriteInstrumentIds
                        Surface(
                            color = if (isSelected) {
                                OstinatiColors.Limetine.copy(alpha = 0.22f)
                            } else {
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                            },
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectTargetInstrument(inst) }
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    painter = painterResource(inst.iconRes()),
                                    contentDescription = null,
                                    tint = if (isSelected) OstinatiColors.Limetine else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(20.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = inst.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${inst.defaultClef.shortLabel} • ${formatSigned(inst.writtenOffsetSemitones)} st",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(
                                    onClick = { onToggleFavorite(inst.id) },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = if (isFav) Icons.Rounded.Star else Icons.Rounded.StarBorder,
                                        contentDescription = null,
                                        tint = if (isFav) OstinatiColors.Limetine else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Mode Global (-12..+12 demi-tons)
                TransposeSummaryCard(
                    sourceKeyFifths = state.previewSourceKeyFifths,
                    targetKeyFifths = state.previewTargetKeyFifths,
                    deltaSemitones = state.globalSemitones,
                    clefSummary = null
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = stringResource(R.string.transpose_tab_global),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        androidx.compose.material3.FilledTonalIconButton(
                            onClick = {
                                onGlobalSemitonesChanged((state.globalSemitones - 1).coerceIn(-12, 12))
                            },
                            enabled = state.globalSemitones > -12,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Text(
                                text = "−1",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = stringResource(R.string.transpose_semitones_value, formatSigned(state.globalSemitones)),
                            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                            fontWeight = FontWeight.Bold,
                            color = OstinatiColors.Limetine
                        )
                        androidx.compose.material3.FilledTonalIconButton(
                            onClick = {
                                onGlobalSemitonesChanged((state.globalSemitones + 1).coerceIn(-12, 12))
                            },
                            enabled = state.globalSemitones < 12,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Text(
                                text = "+1",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Slider(
                    value = state.globalSemitones.toFloat(),
                    onValueChange = { onGlobalSemitonesChanged(it.roundToInt().coerceIn(-12, 12)) },
                    valueRange = -12f..12f,
                    steps = 23,
                    colors = SliderDefaults.colors(
                        thumbColor = OstinatiColors.Limetine,
                        activeTrackColor = OstinatiColors.Limetine
                    )
                )

                Text(
                    text = stringResource(R.string.transpose_global_percussion_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Préférence enharmonique Auto | ♯ | ♭
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    EnharmonicPreference.AUTO to R.string.transpose_enharmonic_auto,
                    EnharmonicPreference.SHARP to R.string.transpose_enharmonic_sharp,
                    EnharmonicPreference.FLAT to R.string.transpose_enharmonic_flat
                ).forEach { (pref, labelRes) ->
                    FilterChip(
                        selected = state.enharmonicPreference == pref,
                        onClick = { onEnharmonicPreferenceChanged(pref) },
                        label = { Text(stringResource(labelRes)) },
                        modifier = Modifier.weight(1f),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = OstinatiColors.Limetine,
                            selectedLabelColor = OstinatiColors.Obsidian
                        )
                    )
                }
            }

            // CTA Appliquer
            Button(
                onClick = onApply,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = OstinatiColors.Limetine,
                    contentColor = OstinatiColors.Obsidian
                )
            ) {
                Text(
                    text = stringResource(R.string.transpose_apply),
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun TransposeSummaryCard(
    sourceKeyFifths: Int,
    targetKeyFifths: Int,
    deltaSemitones: Int,
    clefSummary: String?
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            val srcName = PitchMath.keySignatureName(sourceKeyFifths)
            val dstName = PitchMath.keySignatureName(targetKeyFifths)
            Text(
                text = "$srcName (${formatSigned(sourceKeyFifths)}) → $dstName (${formatSigned(targetKeyFifths)}) • ${formatSigned(deltaSemitones)} st",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            if (clefSummary != null) {
                Text(
                    text = clefSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TessituraGaugeCard(
    report: TessituraReport,
    selectedOctaveShift: Int,
    onOctaveShiftChanged: (Int) -> Unit
) {
    val comfortColor = OstinatiColors.Limetine
    val tenseColor = Color(0xFFF5A623)
    val outColor = Color(0xFFE05252)

    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${stringResource(R.string.tessitura_title)} (${report.rangeLabel})",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
                if (selectedOctaveShift == 0 && report.recommendedOctaveShift != 0) {
                    val suggestRes = if (report.recommendedOctaveShift > 0) {
                        R.string.tessitura_suggest_up
                    } else {
                        R.string.tessitura_suggest_down
                    }
                    TextButton(
                        onClick = { onOctaveShiftChanged(report.recommendedOctaveShift) },
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text(
                            text = stringResource(suggestRes),
                            style = MaterialTheme.typography.labelSmall,
                            color = OstinatiColors.Limetine
                        )
                    }
                }
            }

            // Barre segmentée
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
            ) {
                if (report.comfortPercent > 0) {
                    Box(
                        modifier = Modifier
                            .weight(report.comfortPercent.toFloat())
                            .fillMaxHeight()
                            .background(comfortColor)
                    )
                }
                if (report.tensePercent > 0) {
                    Box(
                        modifier = Modifier
                            .weight(report.tensePercent.toFloat())
                            .fillMaxHeight()
                            .background(tenseColor)
                    )
                }
                if (report.outOfRangePercent > 0) {
                    Box(
                        modifier = Modifier
                            .weight(report.outOfRangePercent.toFloat())
                            .fillMaxHeight()
                            .background(outColor)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.tessitura_comfort, report.comfortPercent),
                    style = MaterialTheme.typography.labelSmall,
                    color = comfortColor
                )
                Text(
                    text = stringResource(R.string.tessitura_tense, report.tensePercent),
                    style = MaterialTheme.typography.labelSmall,
                    color = tenseColor
                )
                Text(
                    text = stringResource(R.string.tessitura_out, report.outOfRangePercent),
                    style = MaterialTheme.typography.labelSmall,
                    color = outColor
                )
            }

            if (report.criticalMeasures.isNotEmpty()) {
                Spacer(modifier = Modifier.width(2.dp))
                Text(
                    text = stringResource(
                        R.string.tessitura_critical,
                        report.criticalMeasures.joinToString(", ") { "M.$it" }
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun formatSigned(value: Int): String = if (value > 0) "+$value" else "$value"
