package fr.antoinehory.ostinati.domain.playback

import fr.antoinehory.ostinati.domain.model.LoopRange
import fr.antoinehory.ostinati.domain.model.ScoreDisplayOptions
import fr.antoinehory.ostinati.domain.model.SheetThemeMode
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.atomic.AtomicLong

/** Boîte englobante d'une mesure dans le viewport (pour curseur et sélection tactile de boucle). */
data class MeasureHitBox(
    val measureIndex: Int,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
)

/** Entrée de correspondance temporelle issue de la timemap Verovio (ms ↔ tick ↔ mesure). */
data class ScoreTimemapEntry(
    val timeMs: Double,
    val tick: Long,
    val measureIndex: Int,
    val activeElementIds: List<String> = emptyList()
)

/**
 * Requête immuable de gravure musicale consommée par le composant d'affichage.
 * Sa clé déterministe [renderKey] évite tout rechargement parasite lors des recompositions Compose.
 */
data class ScoreRenderRequest(
    val musicXml: String? = null,
    val displayMusicXml: String? = null,
    val displayOptions: ScoreDisplayOptions = ScoreDisplayOptions(),
    val highlightedLoop: LoopRange? = null,
    val revision: Long = 0L
) {
    val renderKey: Int
        get() {
            var result = musicXml?.hashCode() ?: 0
            result = 31 * result + (displayMusicXml?.hashCode() ?: 0)
            result = 31 * result + displayOptions.sheetTheme.hashCode()
            result = 31 * result + displayOptions.zoomScale.hashCode()
            result = 31 * result + displayOptions.accentArgb
            return result
        }
}

/** Étapes progressives de chargement et gravure Verovio (Lot 7.2, ADR-019). */
enum class ScoreLoadingStage {
    IDLE,
    READING_FILE,
    INITIALIZING_ENGINE,
    ENGRAVING_PAGES,
    PREPARING_AUDIO,
    READY
}

/** État du moteur audio. */
enum class PlaybackStatus {
    IDLE,
    READY,
    PLAYING,
    PAUSED,
    ENDED,
    ERROR
}

/** Descripteur 0-based d'une piste musicale réellement présente dans le flux MIDI audio. */
data class AudioTrackDescriptor(
    val trackIndex: Int,
    val midiTrackName: String = "",
    val isDrum: Boolean = false
)

/** Commande de gain / mute / pan / programme MIDI appliquée à une piste. */
data class TrackAudioCommand(
    val linearGain: Float = 1.0f,
    val muted: Boolean = false,
    val pan: Float = 0.0f,
    val midiProgramOverride: Int? = null
)

/**
 * Interface abstraite du moteur de gravure musicale (Règle d'or ADR-002).
 * Implémentation V1 : `VerovioViewportEngine` (gravure SVG SMuFL 100 % offline + génération MIDI & Timemap exactes).
 */
interface ScoreViewportEngine {
    val renderRequest: StateFlow<ScoreRenderRequest>
    val layoutReady: StateFlow<Boolean>
    val loadingStage: StateFlow<ScoreLoadingStage>
    val measureBounds: StateFlow<List<MeasureHitBox>>
    fun loadMusicXml(xml: String, displayOptions: ScoreDisplayOptions)
    fun setTheme(sheetTheme: SheetThemeMode, accentArgb: Int)
    fun setZoom(scale: Float)
    fun setHighlightedLoop(range: LoopRange?)
    fun scrollToMeasure(measureIndex: Int, smooth: Boolean = true)
    fun updateCursorTick(tick: Long)
    fun markLayoutReady(bounds: List<MeasureHitBox> = emptyList())
    /** Réinitialise l'état de rendu avant un changement de partition afin d'éviter tout flash obsolète (Lot 9.1). */
    fun resetForLoading() {}
    /** Signale le début d'un recalcul SVG (zoom / rotation / filtre) pour afficher l'overlay (Lot 9.1). */
    fun beginRelayout() {}
    /** Positionne le curseur à [timeMs] même lorsque la lecture est en pause (Lot 9.2). */
    fun syncCursorToTime(timeMs: Long, autoScroll: Boolean = false) {}
}

/**
 * Interface abstraite du moteur audio temps réel (Règle d'or ADR-002 & horloge ADR-003).
 * Implémentation V1 : `TsfNativeAudioEngine` (TinySoundFont `tsf.h` + `tml.h` en C/C++ natif NDK aligné 16 Ko + AAudio).
 */
interface ScoreAudioEngine {
    /** Horloge maître sample-accurate en ticks MIDI lue à 60 fps sans bloquer l'audio. */
    val currentTickAtomic: AtomicLong
    /** Horloge maître sample-accurate en millisecondes (synchronisation directe `timemap` Verovio). */
    val currentTimeMsAtomic: AtomicLong
    val playbackState: StateFlow<PlaybackStatus>
    val durationTicks: StateFlow<Long>
    val audioTracks: StateFlow<List<AudioTrackDescriptor>>
    fun loadSoundFont(sf2Bytes: ByteArray): Result<Unit>
    fun loadMidi(midiBytes: ByteArray): Result<Unit>
    fun play()
    fun pause()
    fun stop()
    fun seekToTick(tick: Long)
    fun seekToTimeMs(timeMs: Long)
    fun setTempoRatio(ratio: Float)
    fun setMetronomeVolume(volume01: Float)
    fun setCountInBars(bars: Int)
    fun setLoopTicks(startTick: Long?, endTick: Long?)
    /** Définit une boucle A/B en millisecondes (synchronisée directement sur la `timemap` Verovio). */
    fun setLoopTimeMs(startMs: Long?, endMs: Long?) = setLoopTicks(startMs, endMs)

    // Lot 8.3 : Offset fin audio/curseur (latence Bluetooth A2DP, -250..+250 ms)
    fun setAudioSyncOffsetMs(offsetMs: Int) {}
    val estimatedOutputLatencyMs: Int get() = 0

    // Lot 8.7 : Sons batterie GM de la SF2 active (-1 = clic PCM synthétique) & métronome autonome
    fun setMetronomeSounds(accentKey: Int, beatKey: Int) {}
    fun previewMetronomeSound(soundKey: Int) {}
    fun startStandaloneMetronome(bpm: Int, beatsPerBar: Int, beatUnit: Int, subdivision: Int, volume01: Float) {}
    fun updateStandaloneMetronome(bpm: Int, beatsPerBar: Int, beatUnit: Int, subdivision: Int, volume01: Float) {}
    fun setStandaloneBeatMode(beatIndex: Int, mode: Int) {}
    fun stopStandaloneMetronome() {}
    val currentStandaloneBeat: Int get() = 0
    val currentStandaloneSubBeat: Int get() = 0
    val isStandaloneMetronomeRunning: Boolean get() = false

    /**
     * Applique le mixage par piste musicale en **indexation strictement 0-based**
     * (`trackIndex ∈ [0, trackCount - 1]`, hors pistes méta/tempo sans notes).
     */
    fun applyTrackGains(effectiveGains: Map<Int, TrackAudioCommand>)
    fun release()
}
