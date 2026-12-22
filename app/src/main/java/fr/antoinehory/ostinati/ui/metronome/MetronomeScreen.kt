package fr.antoinehory.ostinati.ui.metronome

import android.app.Activity
import android.view.WindowManager
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import fr.antoinehory.ostinati.R
import fr.antoinehory.ostinati.domain.playback.MetronomeSoundCatalog
import fr.antoinehory.ostinati.domain.playback.ScoreAudioEngine
import fr.antoinehory.ostinati.domain.playback.TapTempoCalculator
import fr.antoinehory.ostinati.ui.theme.OstinatiColors
import kotlin.math.roundToInt

private val TIME_SIGNATURES = listOf(
    2 to 4, 3 to 4, 4 to 4, 5 to 4,
    6 to 8, 7 to 8, 9 to 8, 12 to 8
)

/**
 * Écran Métronome autonome (Lot 8.7) — horloge sample-accurate C++ AAudio +
 * sons batterie GM issus de la SoundFont `.sf2` active (0 octet supplémentaire dans l'APK).
 */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun MetronomeScreen(
    audioEngine: ScoreAudioEngine,
    initialBpm: Int,
    initialVolume: Float,
    accentSoundKey: Int,
    beatSoundKey: Int,
    activeSoundFontName: String,
    onBpmChanged: (Int) -> Unit,
    onVolumeChanged: (Float) -> Unit,
    onSoundsChanged: (accentKey: Int, beatKey: Int) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    audioSyncOffsetMs: Int = 0,
    onAudioSyncOffsetChanged: (Int) -> Unit = {}
) {
    var bpm by remember { mutableIntStateOf(initialBpm.coerceIn(30, 260)) }
    var volume by remember { mutableStateOf(initialVolume.coerceIn(0f, 1f)) }
    var beatsPerBar by remember { mutableIntStateOf(4) }
    var beatUnit by remember { mutableIntStateOf(4) }
    var subdivision by remember { mutableIntStateOf(1) }
    var isRunning by remember { mutableStateOf(audioEngine.isStandaloneMetronomeRunning) }
    var activeBeat by remember { mutableIntStateOf(0) }
    var pickingAccentSound by remember { mutableStateOf<Boolean?>(null) }
    var showAllGm by remember { mutableStateOf(false) }
    var showLatencyDialog by remember { mutableStateOf(false) }

    // 0 = muet, 1 = normal, 2 = accentué
    val beatModes = remember(beatsPerBar) {
        mutableStateListOf<Int>().apply {
            for (i in 0 until beatsPerBar) add(if (i == 0) 2 else 1)
        }
    }
    val tapCalculator = remember { TapTempoCalculator() }

    // Garde l'écran allumé tant que le métronome tourne (ergonomie pupitre)
    val context = LocalContext.current
    DisposableEffect(isRunning) {
        val window = (context as? Activity)?.window
        if (isRunning) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            if (isRunning) {
                window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    // Coupe proprement le flux en quittant l'écran si le métronome est actif
    DisposableEffect(Unit) {
        onDispose {
            if (audioEngine.isStandaloneMetronomeRunning) {
                audioEngine.stopStandaloneMetronome()
            }
        }
    }

    // Synchronisation des paramètres au moteur C++
    LaunchedEffect(bpm, beatsPerBar, beatUnit, subdivision, volume, isRunning) {
        if (isRunning) {
            audioEngine.updateStandaloneMetronome(bpm, beatsPerBar, beatUnit, subdivision, volume)
        }
    }

    LaunchedEffect(accentSoundKey, beatSoundKey) {
        audioEngine.setMetronomeSounds(accentSoundKey, beatSoundKey)
    }

    // Lecture sans verrou de la pastille de temps active + compensation latence Bluetooth (ex. JBL A2DP)
    LaunchedEffect(isRunning, audioSyncOffsetMs) {
        if (!isRunning) {
            activeBeat = 0
            return@LaunchedEffect
        }
        val extraDelayNs = kotlin.math.max(0L, -audioSyncOffsetMs.toLong()) * 1_000_000L
        val pendingQueue = ArrayDeque<Pair<Long, Int>>()
        var lastRawBeat = -1
        while (true) {
            withFrameNanos { frameNs ->
                val rawBeat = audioEngine.currentStandaloneBeat
                if (extraDelayNs <= 0L) {
                    if (rawBeat != activeBeat) activeBeat = rawBeat
                } else {
                    if (rawBeat != lastRawBeat) {
                        lastRawBeat = rawBeat
                        pendingQueue.addLast((frameNs + extraDelayNs) to rawBeat)
                    }
                    while (pendingQueue.isNotEmpty() && pendingQueue.first().first <= frameNs) {
                        activeBeat = pendingQueue.removeFirst().second
                    }
                }
            }
        }
    }

    val pulseScale by animateFloatAsState(
        targetValue = if (isRunning && activeBeat == 0) 1.045f else 1.0f,
        animationSpec = tween(durationMillis = 90),
        label = "bpmPulse"
    )

    Surface(
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        modifier = modifier.fillMaxSize()
    ) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // En-tête (bouton retour + titre avec contraste garanti en mode sombre)
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            IconButton(onClick = {
                audioEngine.stopStandaloneMetronome()
                onBack()
            }) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = stringResource(R.string.back),
                    tint = MaterialTheme.colorScheme.onBackground
                )
            }
            Text(
                text = stringResource(R.string.metronome_title),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground
            )
            IconButton(onClick = { showLatencyDialog = true }) {
                Icon(
                    imageVector = Icons.Rounded.Bluetooth,
                    contentDescription = stringResource(R.string.metronome_latency_title),
                    tint = if (audioSyncOffsetMs != 0) OstinatiColors.Limetine else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Pastilles de temps animées (tap = cycle Accentué / Normal / Muet)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            for (idx in 0 until beatsPerBar) {
                val mode = beatModes.getOrNull(idx) ?: 1
                val isCurrent = isRunning && activeBeat == idx
                val dotColor by animateColorAsState(
                    targetValue = when {
                        isCurrent && mode == 2 -> OstinatiColors.Limetine
                        isCurrent && mode == 1 -> OstinatiColors.Limetine.copy(alpha = 0.72f)
                        mode == 0 -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f)
                        mode == 2 -> OstinatiColors.Limetine.copy(alpha = 0.28f)
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    label = "beatDot_$idx"
                )
                val sizeDp = if (mode == 2) 44.dp else 36.dp
                Box(
                    modifier = Modifier
                        .size(sizeDp)
                        .clip(CircleShape)
                        .background(dotColor)
                        .clickable {
                            val nextMode = when (mode) {
                                2 -> 1
                                1 -> 0
                                else -> 2
                            }
                            if (idx < beatModes.size) beatModes[idx] = nextMode
                            audioEngine.setStandaloneBeatMode(idx, nextMode)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "${idx + 1}",
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        fontWeight = if (mode == 2) FontWeight.Bold else FontWeight.Medium,
                        color = when {
                            isCurrent && mode > 0 -> OstinatiColors.Obsidian
                            mode == 0 -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            else -> MaterialTheme.colorScheme.onSurface
                        }
                    )
                }
            }
        }

        // BPM géant tabulaire + halo discret pulsant
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(
                width = if (isRunning && activeBeat == 0) 2.5.dp else 1.dp,
                color = if (isRunning && activeBeat == 0) OstinatiColors.Limetine else MaterialTheme.colorScheme.outlineVariant
            ),
            modifier = Modifier
                .size(188.dp)
                .scale(pulseScale)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "$bpm",
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 62.sp,
                        fontFeatureSettings = "tnum"
                    ),
                    fontWeight = FontWeight.ExtraBold,
                    color = if (isRunning) OstinatiColors.Limetine else MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "BPM",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Boutons −5 / −1 / +1 / +5 + Tap Tempo
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf(-5, -1, 1, 5).forEach { delta ->
                AssistChip(
                    onClick = {
                        val next = (bpm + delta).coerceIn(30, 260)
                        bpm = next
                        onBpmChanged(next)
                    },
                    label = {
                        Text(
                            text = if (delta > 0) "+$delta" else "$delta",
                            style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum")
                        )
                    }
                )
            }
            OutlinedButton(
                onClick = {
                    val estimated = tapCalculator.tap(System.currentTimeMillis())
                    if (estimated != null) {
                        bpm = estimated
                        onBpmChanged(estimated)
                    }
                }
            ) {
                Icon(Icons.Rounded.TouchApp, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.size(4.dp))
                Text(stringResource(R.string.metronome_tap_tempo))
            }
        }

        // Bouton rond central Démarrer / Arrêter
        Surface(
            onClick = {
                if (isRunning) {
                    audioEngine.stopStandaloneMetronome()
                    isRunning = false
                } else {
                    audioEngine.setMetronomeSounds(accentSoundKey, beatSoundKey)
                    for (i in 0 until beatModes.size) {
                        audioEngine.setStandaloneBeatMode(i, beatModes[i])
                    }
                    audioEngine.startStandaloneMetronome(bpm, beatsPerBar, beatUnit, subdivision, volume)
                    isRunning = true
                }
            },
            shape = CircleShape,
            color = OstinatiColors.Limetine,
            contentColor = OstinatiColors.Obsidian,
            modifier = Modifier.size(72.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                    contentDescription = stringResource(
                        if (isRunning) R.string.metronome_stop else R.string.metronome_start
                    ),
                    modifier = Modifier.size(38.dp)
                )
            }
        }

        // Volume dédié au métronome
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.VolumeUp,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Slider(
                value = volume,
                onValueChange = {
                    volume = it
                    onVolumeChanged(it)
                },
                valueRange = 0f..1f,
                modifier = Modifier.weight(1f),
                colors = SliderDefaults.colors(
                    thumbColor = OstinatiColors.Limetine,
                    activeTrackColor = OstinatiColors.Limetine
                )
            )
            Text(
                text = "${(volume * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        HorizontalDivider()

        // Chiffrages
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.metronome_time_sig),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TIME_SIGNATURES.forEach { (num, den) ->
                    val selected = beatsPerBar == num && beatUnit == den
                    FilterChip(
                        selected = selected,
                        onClick = {
                            beatsPerBar = num
                            beatUnit = den
                            if (isRunning) {
                                for (i in 0 until num) {
                                    audioEngine.setStandaloneBeatMode(i, if (i == 0) 2 else 1)
                                }
                            }
                        },
                        label = {
                            Text(
                                text = "$num/$den",
                                style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum")
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = OstinatiColors.Limetine,
                            selectedLabelColor = OstinatiColors.Obsidian
                        )
                    )
                }
            }
        }

        // Subdivisions
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = stringResource(R.string.metronome_subdivision),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1 to "♩", 2 to "♪", 3 to "♪³", 4 to "♬").forEach { (div, glyph) ->
                    FilterChip(
                        selected = subdivision == div,
                        onClick = { subdivision = div },
                        label = { Text(glyph, style = MaterialTheme.typography.titleMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = OstinatiColors.Limetine,
                            selectedLabelColor = OstinatiColors.Obsidian
                        )
                    )
                }
            }
        }

        // Sélecteurs de sons (Temps 1 & Autres temps) + SoundFont active
        Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.metronome_sounds),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = activeSoundFontName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                SoundPickerCard(
                    label = stringResource(R.string.metronome_accent_sound),
                    soundKey = accentSoundKey,
                    onClick = { pickingAccentSound = true },
                    modifier = Modifier.weight(1f)
                )
                SoundPickerCard(
                    label = stringResource(R.string.metronome_beat_sound),
                    soundKey = beatSoundKey,
                    onClick = { pickingAccentSound = false },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(modifier = Modifier.height(16.dp))
    }
    }

    // Petite modale de réglage de la latence Bluetooth à 4 crans
    if (showLatencyDialog) {
        val presets = listOf(0, -120, -180, -240)
        val currentStep = presets.indices.minByOrNull {
            kotlin.math.abs(presets[it] - audioSyncOffsetMs)
        } ?: 0
        AlertDialog(
            onDismissRequest = { showLatencyDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = stringResource(R.string.metronome_latency_title),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (presets[currentStep] == 0) "0 ms" else "${presets[currentStep]} ms",
                        style = MaterialTheme.typography.headlineSmall.copy(fontFeatureSettings = "tnum"),
                        fontWeight = FontWeight.Bold,
                        color = OstinatiColors.Limetine,
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                    Slider(
                        value = currentStep.toFloat(),
                        onValueChange = { raw ->
                            val idx = raw.roundToInt().coerceIn(0, presets.lastIndex)
                            onAudioSyncOffsetChanged(presets[idx])
                        },
                        valueRange = 0f..3f,
                        steps = 2,
                        colors = SliderDefaults.colors(
                            thumbColor = OstinatiColors.Limetine,
                            activeTrackColor = OstinatiColors.Limetine,
                            inactiveTrackColor = MaterialTheme.colorScheme.outlineVariant
                        )
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        presets.forEachIndexed { idx, value ->
                            Text(
                                text = if (value == 0) "0" else "$value",
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                fontWeight = if (idx == currentStep) FontWeight.Bold else FontWeight.Normal,
                                color = if (idx == currentStep) OstinatiColors.Limetine else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLatencyDialog = false }) {
                    Text(text = stringResource(R.string.close), color = OstinatiColors.Limetine)
                }
            }
        )
    }

    // BottomSheet de choix du son batterie GM avec pré-écoute instantanée
    pickingAccentSound?.let { isAccentTarget ->
        val selectedKey = if (isAccentTarget) accentSoundKey else beatSoundKey
        val options = if (showAllGm) {
            listOf(MetronomeSoundCatalog.curated.first()) + MetronomeSoundCatalog.allGmDrums
        } else {
            MetronomeSoundCatalog.curated
        }
        ModalBottomSheet(
            onDismissRequest = { pickingAccentSound = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = stringResource(
                        if (isAccentTarget) R.string.metronome_accent_sound
                        else R.string.metronome_beat_sound
                    ),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                options.forEach { opt ->
                    val isSelected = opt.key == selectedKey
                    Surface(
                        onClick = {
                            audioEngine.previewMetronomeSound(opt.key)
                            if (isAccentTarget) {
                                onSoundsChanged(opt.key, beatSoundKey)
                            } else {
                                onSoundsChanged(accentSoundKey, opt.key)
                            }
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) OstinatiColors.Limetine.copy(alpha = 0.16f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                        border = if (isSelected) BorderStroke(1.dp, OstinatiColors.Limetine) else null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = opt.label,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                color = if (isSelected) OstinatiColors.Limetine else MaterialTheme.colorScheme.onSurface
                            )
                            if (opt.isSoundFontDrum) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = "SF2 #${opt.key}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                TextButton(
                    onClick = { showAllGm = !showAllGm },
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text(
                        text = stringResource(
                            if (showAllGm) R.string.metronome_sounds_curated
                            else R.string.metronome_sounds_all_gm
                        )
                    )
                }
                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun SoundPickerCard(
    label: String,
    soundKey: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = MetronomeSoundCatalog.labelFor(soundKey),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (soundKey in 35..81) {
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = OstinatiColors.Limetine.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "SF2",
                            style = MaterialTheme.typography.labelSmall,
                            color = OstinatiColors.Limetine,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }
            }
        }
    }
}
