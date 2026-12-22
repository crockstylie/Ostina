package fr.antoinehory.ostina.ui.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TouchApp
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import fr.antoinehory.ostina.R
import fr.antoinehory.ostina.domain.model.RehearsalSection
import fr.antoinehory.ostina.domain.playback.LoopState
import fr.antoinehory.ostina.domain.playback.SpeedTrainerConfig
import fr.antoinehory.ostina.ui.theme.OstinaColors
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
        color = OstinaColors.Limetine.copy(alpha = 0.16f),
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = if (isLoopSelectMode) Icons.Rounded.TouchApp else Icons.Rounded.Repeat,
                contentDescription = null,
                tint = OstinaColors.Limetine
            )
            Text(
                text = bannerText,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier.weight(1f)
            )
            if (!isLoopSelectMode) {
                TextButton(onClick = onOpenLoopSheet) {
                    Text(text = stringResource(R.string.loop_button))
                }
            }
            IconButton(onClick = onCancelSelectOrClear) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = stringResource(R.string.loop_clear)
                )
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
    onConfigureSpeedTrainer: (SpeedTrainerConfig) -> Unit
) {
    var saveName by remember { mutableStateOf("") }
    val safeMaxMeasure = (totalMeasures - 1).coerceAtLeast(0)
    val startM = loopState.activeLoop?.startMeasureIndex ?: 0
    val endM = loopState.activeLoop?.endMeasureIndex ?: safeMaxMeasure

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
                        color = OstinaColors.Limetine
                    )
                }
                Slider(
                    value = tempoRatio,
                    onValueChange = onTempoRatioChanged,
                    valueRange = 0.25f..2.0f,
                    colors = SliderDefaults.colors(
                        thumbColor = OstinaColors.Limetine,
                        activeTrackColor = OstinaColors.Limetine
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
                        containerColor = OstinaColors.Limetine,
                        contentColor = OstinaColors.Obsidian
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

            // Réglage manuel des bornes A / B
            if (totalMeasures > 1) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "${stringResource(R.string.loop_measures_range)} : M.${startM + 1} – M.${endM + 1}",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Slider(
                        value = startM.toFloat(),
                        onValueChange = { onSetLoopMeasures(it.roundToInt(), maxOf(it.roundToInt(), endM)) },
                        valueRange = 0f..safeMaxMeasure.toFloat()
                    )
                    Slider(
                        value = endM.toFloat(),
                        onValueChange = { onSetLoopMeasures(minOf(startM, it.roundToInt()), it.roundToInt()) },
                        valueRange = 0f..safeMaxMeasure.toFloat()
                    )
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
                                IconButton(onClick = { onRemoveNamedLoop(named.id) }) {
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
                        tint = if (trainer.enabled) OstinaColors.Limetine else MaterialTheme.colorScheme.onSurfaceVariant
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
}
