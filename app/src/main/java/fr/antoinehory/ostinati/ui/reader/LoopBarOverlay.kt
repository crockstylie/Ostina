package fr.antoinehory.ostinati.ui.reader

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import fr.antoinehory.ostinati.R
import fr.antoinehory.ostinati.domain.model.RehearsalSection
import fr.antoinehory.ostinati.domain.playback.LoopState
import fr.antoinehory.ostinati.domain.playback.SpeedTrainerConfig
import fr.antoinehory.ostinati.ui.components.DestructiveConfirmDialog
import fr.antoinehory.ostinati.ui.theme.OstinatiTheme
import kotlin.math.roundToInt

/**
 * Bandeau discret affiché au-dessus du dock de transport lorsqu'une boucle A/B
 * ou la sélection tactile de mesures est active.
 */
@Composable
fun LoopBarOverlay(
    loopState: LoopState,
    isLoopSelectMode: Boolean,
    onOpenLoopSheet: () -> Unit,
    onCancelSelectOrClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    val active = loopState.activeLoop
    if (!isLoopSelectMode && active == null) return

    val bannerText = when {
        isLoopSelectMode && loopState.pendingStartMeasure == null -> {
            stringResource(R.string.loop_tap_pick_a)
        }
        isLoopSelectMode && loopState.pendingStartMeasure != null -> {
            stringResource(R.string.loop_tap_pick_b, loopState.pendingStartMeasure + 1)
        }
        active != null -> {
            val base = stringResource(
                R.string.loop_active_range,
                active.startMeasureIndex + 1,
                active.endMeasureIndex + 1
            )
            if (loopState.speedTrainer.enabled) {
                "$base • ${(loopState.currentTempoRatio * 100).roundToInt()}%"
            } else {
                base
            }
        }
        else -> ""
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 2.dp,
        border = BorderStroke(1.dp, OstinatiTheme.accent.copy(alpha = 0.55f)),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = !isLoopSelectMode, onClick = onOpenLoopSheet)
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(OstinatiTheme.accent.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isLoopSelectMode) Icons.Rounded.TouchApp else Icons.Rounded.Repeat,
                        contentDescription = null,
                        tint = OstinatiTheme.accent,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = bannerText,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFeatureSettings = "tnum",
                        fontWeight = FontWeight.SemiBold
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (!isLoopSelectMode) {
                IconButton(
                    onClick = onOpenLoopSheet,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Tune,
                        contentDescription = stringResource(R.string.loop_button),
                        tint = OstinatiTheme.accent,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Surface(
                onClick = onCancelSelectOrClear,
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.error.copy(alpha = 0.14f),
                contentColor = MaterialTheme.colorScheme.error
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DeleteOutline,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = stringResource(R.string.loop_clear),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

/**
 * Feuille modale complète de répétition :
 * - Tempo temps réel (`25 % .. 200 %` / BPM cible)
 * - Métronome & Décompte (`0 / 1 / 2` mesures)
 * - Boucles A/B (`Tap A → B`, repères `RehearsalSection`, morceau entier, boucles nommées)
 * - Boucle progressive (*Speed Trainer*)
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LoopSheet(
    totalMeasures: Int,
    sections: List<RehearsalSection>,
    loopState: LoopState,
    baseTempoBpm: Int,
    effectiveTempoBpm: Int,
    tempoRatio: Float,
    metronomeVolume: Float,
    countInBars: Int,
    onDismiss: () -> Unit,
    onTempoRatioChanged: (Float) -> Unit,
    onMetronomeVolumeChanged: (Float) -> Unit,
    onCountInBarsChanged: (Int) -> Unit,
    onToggleTapSelectMode: () -> Unit,
    onSetLoopMeasures: (Int, Int) -> Unit,
    onSelectSection: (RehearsalSection) -> Unit,
    onSelectWholeScore: () -> Unit,
    onClearLoop: () -> Unit,
    onSaveActiveLoop: (String) -> Unit,
    onActivateNamedLoop: (String) -> Unit,
    onRemoveNamedLoop: (String) -> Unit,
    onConfigureSpeedTrainer: (SpeedTrainerConfig) -> Unit,
    currentMeasureIndex: Int = 0
) {
    var saveName by remember { mutableStateOf("") }
    var loopPendingDelete by remember { mutableStateOf<fr.antoinehory.ostinati.domain.playback.NamedLoop?>(null) }
    val safeMaxMeasure = (totalMeasures - 1).coerceAtLeast(0)
    val defaultStartM = currentMeasureIndex.coerceIn(0, safeMaxMeasure)
    val startM = loopState.activeLoop?.startMeasureIndex?.coerceIn(0, safeMaxMeasure) ?: defaultStartM
    val endM = loopState.activeLoop?.endMeasureIndex?.coerceIn(startM, safeMaxMeasure) ?: safeMaxMeasure

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.statusBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .navigationBarsPadding()
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = stringResource(R.string.loop_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.SemiBold
            )

            // Tempo temps réel
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.tempo_label),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = "${(tempoRatio * 100).roundToInt()}%  •  $effectiveTempoBpm BPM (ref $baseTempoBpm)",
                        style = MaterialTheme.typography.labelLarge,
                        color = OstinatiTheme.accent
                    )
                }
                Slider(
                    value = tempoRatio,
                    onValueChange = onTempoRatioChanged,
                    valueRange = 0.25f..2.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = OstinatiTheme.accent,
                        activeTrackColor = OstinatiTheme.accent
                    )
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(0.5f, 0.75f, 1.0f, 1.25f).forEach { preset ->
                        AssistChip(
                            onClick = { onTempoRatioChanged(preset) },
                            label = { Text("${(preset * 100).roundToInt()}%") }
                        )
                    }
                }
            }

            // Métronome & Décompte
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.metronome_label),
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "${(metronomeVolume * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelLarge
                )
            }
            Slider(
                value = metronomeVolume,
                onValueChange = onMetronomeVolumeChanged,
                valueRange = 0f..1f
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = stringResource(R.string.count_in_label),
                    style = MaterialTheme.typography.titleSmall
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(0, 1, 2).forEach { bars ->
                        FilterChip(
                            selected = countInBars == bars,
                            onClick = { onCountInBarsChanged(bars) },
                            label = { Text(stringResource(R.string.count_in_bars, bars)) }
                        )
                    }
                }
            }

            HorizontalDivider()

            // Actions rapides de boucle A/B
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = {
                        onToggleTapSelectMode()
                        onDismiss()
                    },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = OstinatiTheme.accent,
                        contentColor = OstinatiTheme.onAccent
                    )
                ) {
                    Icon(imageVector = Icons.Rounded.TouchApp, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(text = stringResource(R.string.loop_tap_select))
                }
                OutlinedButton(
                    onClick = onSelectWholeScore,
                    enabled = totalMeasures > 0
                ) {
                    Text(text = stringResource(R.string.loop_whole_score))
                }
                if (loopState.isLoopEnabled) {
                    TextButton(onClick = onClearLoop) {
                        Text(text = stringResource(R.string.loop_clear))
                    }
                }
            }

            // Réglage manuel des bornes A / B — RangeSlider unique Limetine (Lot 8.4)
            if (totalMeasures > 1) {
                val haptics = LocalHapticFeedback.current
                val loopMeasureCount = (endM - startM + 1).coerceAtLeast(1)
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${stringResource(R.string.loop_measures_range)} : M.${startM + 1} – M.${endM + 1} ($loopMeasureCount)",
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            color = OstinatiTheme.accent
                        )
                        TextButton(
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSelectWholeScore()
                            }
                        ) {
                            Text(text = stringResource(R.string.loop_reset_range))
                        }
                    }
                    RangeSlider(
                        value = startM.toFloat()..endM.toFloat(),
                        onValueChange = { range ->
                            val newStart = range.start.roundToInt().coerceIn(0, safeMaxMeasure)
                            val newEnd = range.endInclusive.roundToInt().coerceIn(newStart, safeMaxMeasure)
                            if (newStart != startM || newEnd != endM) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onSetLoopMeasures(newStart, newEnd)
                            }
                        },
                        valueRange = 0f..safeMaxMeasure.toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = OstinatiTheme.accent,
                            activeTrackColor = OstinatiTheme.accent,
                            inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Micro-boutons − / + sous M.A
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "M.${startM + 1}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            TextButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSetLoopMeasures((startM - 1).coerceAtLeast(0), endM)
                                },
                                enabled = startM > 0
                            ) { Text("−") }
                            TextButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val next = (startM + 1).coerceAtMost(endM)
                                    onSetLoopMeasures(next, endM)
                                },
                                enabled = startM < endM
                            ) { Text("+") }
                        }
                        // Micro-boutons − / + sous M.B
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            TextButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    val next = (endM - 1).coerceAtLeast(startM)
                                    onSetLoopMeasures(startM, next)
                                },
                                enabled = endM > startM
                            ) { Text("−") }
                            TextButton(
                                onClick = {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    onSetLoopMeasures(startM, (endM + 1).coerceAtMost(safeMaxMeasure))
                                },
                                enabled = endM < safeMaxMeasure
                            ) { Text("+") }
                            Text(
                                text = "M.${endM + 1}",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Repères de section (1 tap)
            if (sections.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.loop_sections),
                    style = MaterialTheme.typography.titleSmall
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    sections.forEach { section ->
                        AssistChip(
                            onClick = { onSelectSection(section) },
                            label = { Text("${section.label} (M.${section.startMeasureIndex + 1}–${section.endMeasureIndex + 1})") }
                        )
                    }
                }
            }

            // Sauvegarde et rappel de boucles nommées
            if (loopState.isLoopEnabled) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = saveName,
                        onValueChange = { saveName = it },
                        label = { Text(stringResource(R.string.loop_save_hint)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    FilledTonalButton(
                        onClick = {
                            onSaveActiveLoop(saveName)
                            saveName = ""
                        }
                    ) {
                        Icon(imageVector = Icons.Rounded.BookmarkAdd, contentDescription = null)
                    }
                }
            }

            if (loopState.namedLoops.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.loop_saved),
                    style = MaterialTheme.typography.titleSmall
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    loopState.namedLoops.forEach { named ->
                        Surface(
                            onClick = { onActivateNamedLoop(named.id) },
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f),
                            shape = MaterialTheme.shapes.small
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${named.name} (M.${named.range.startMeasureIndex + 1}–${named.range.endMeasureIndex + 1})",
                                    style = MaterialTheme.typography.bodyMedium,
                                    modifier = Modifier.weight(1f)
                                )
                                IconButton(onClick = { loopPendingDelete = named }) {
                                    Icon(
                                        imageVector = Icons.Rounded.Delete,
                                        contentDescription = stringResource(R.string.loop_clear)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            HorizontalDivider()

            // Boucle progressive (Speed Trainer)
            val trainer = loopState.speedTrainer
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Speed,
                        contentDescription = null,
                        tint = if (trainer.enabled) OstinatiTheme.accent else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column {
                        Text(
                            text = stringResource(R.string.speed_trainer_title),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = stringResource(
                                R.string.speed_trainer_progress,
                                (trainer.startRatio * 100).roundToInt(),
                                (trainer.targetRatio * 100).roundToInt(),
                                (trainer.stepRatio * 100).roundToInt(),
                                trainer.passesPerStep
                            ),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Switch(
                    checked = trainer.enabled,
                    onCheckedChange = { enabled ->
                        onConfigureSpeedTrainer(trainer.copy(enabled = enabled))
                    }
                )
            }
        }
    }

    loopPendingDelete?.let { named ->
        DestructiveConfirmDialog(
            title = stringResource(R.string.confirm_delete_loop_title),
            message = stringResource(R.string.confirm_delete_loop_msg, named.name),
            onConfirm = { onRemoveNamedLoop(named.id) },
            onDismiss = { loopPendingDelete = null }
        )
    }
}
