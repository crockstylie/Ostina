package fr.antoinehory.ostinati.domain.mixer

import fr.antoinehory.ostinati.domain.model.ScoreTrackInfo
import fr.antoinehory.ostinati.domain.playback.AudioTrackDescriptor
import fr.antoinehory.ostinati.domain.playback.TrackAudioCommand
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * État utilisateur d'une piste du mixer (indexation strictement **0-based**).
 */
data class TrackMixerState(
    val trackIndex: Int,
    val slider01: Float = 1.0f,
    val muted: Boolean = false,
    val pan: Float = 0.0f,
    val midiProgramOverride: Int? = null
)

/**
 * État global du mode « Focus 1 Clic » (ADR-004).
 *
 * Cycle tactile sur une piste `k` :
 * - Tap 1 → [Focus] (piste `k` à 0 dB, autres pistes actives atténuées avec compensation 1/√N)
 * - Tap 2 → [Solo] (piste `k` seule audible, autres pistes à -∞ dB)
 * - Tap 3 → [None] (retour aux faders individuels)
 */
sealed interface FocusModeState {
    data object None : FocusModeState

    data class Focus(
        val trackIndex: Int,
        val duckDb: Float = MixerGainCalculator.DEFAULT_FOCUS_DUCK_DB
    ) : FocusModeState

    data class Solo(
        val trackIndex: Int
    ) : FocusModeState
}

/**
 * Calculateur acoustique pur Kotlin pour le mixer logarithmique (dB) et le Focus 1 clic (1/√N).
 * Zéro dépendance Android — 100 % testable sur JVM.
 */
object MixerGainCalculator {

    const val MIN_DB: Double = -48.0
    const val MUTE_SLIDER_THRESHOLD: Float = 0.001f
    const val DEFAULT_FOCUS_DUCK_DB: Float = -14.0f
    const val MIN_FOCUS_DUCK_DB: Float = -24.0f
    const val MAX_FOCUS_DUCK_DB: Float = -6.0f

    /**
     * Convertit un slider UI `[0.0f, 1.0f]` en décibels `[-48 dB .. 0 dB]`.
     * Retourne `Float.NEGATIVE_INFINITY` sous le seuil de silence.
     */
    fun sliderToDb(slider01: Float): Float {
        val clamped = slider01.coerceIn(0.0f, 1.0f)
        if (clamped <= MUTE_SLIDER_THRESHOLD) return Float.NEGATIVE_INFINITY
        return (MIN_DB * (1.0 - clamped.toDouble())).toFloat()
    }

    /** Convertit une atténuation en décibels en gain linéaire. */
    fun dbToLinearGain(db: Double): Float {
        if (db.isInfinite() && db < 0.0) return 0.0f
        return 10.0.pow(db / 20.0).toFloat()
    }

    /**
     * Convertit un slider UI `[0.0f, 1.0f]` en gain linéaire logarithmique.
     * - `1.0f` → `0 dB` (`1.0`)
     * - `0.75f` → `-12 dB` (`~0.251`)
     * - `0.50f` → `-24 dB` (`~0.063`)
     * - `0.0f` → silence total (`0.0`)
     */
    fun sliderToLinearGain(slider01: Float): Float {
        val clamped = slider01.coerceIn(0.0f, 1.0f)
        if (clamped <= MUTE_SLIDER_THRESHOLD) return 0.0f
        val db = MIN_DB * (1.0 - clamped.toDouble())
        return dbToLinearGain(db)
    }

    /**
     * Fait avancer le cycle tactile Focus sur la piste [tappedTrackIndex] :
     * `Focus(k)` → `Solo(k)` → `None` → `Focus(k)`.
     * Cliquer sur une autre piste `j != k` place directement le Focus sur `j`.
     */
    fun nextFocusState(
        current: FocusModeState,
        tappedTrackIndex: Int,
        duckDb: Float = DEFAULT_FOCUS_DUCK_DB
    ): FocusModeState {
        val safeDuckDb = duckDb.coerceIn(MIN_FOCUS_DUCK_DB, MAX_FOCUS_DUCK_DB)
        return when (current) {
            is FocusModeState.Focus -> {
                if (current.trackIndex == tappedTrackIndex) {
                    FocusModeState.Solo(tappedTrackIndex)
                } else {
                    FocusModeState.Focus(tappedTrackIndex, safeDuckDb)
                }
            }
            is FocusModeState.Solo -> {
                if (current.trackIndex == tappedTrackIndex) {
                    FocusModeState.None
                } else {
                    FocusModeState.Focus(tappedTrackIndex, safeDuckDb)
                }
            }
            FocusModeState.None -> FocusModeState.Focus(tappedTrackIndex, safeDuckDb)
        }
    }

    /** Bascule directement le mode Solo sur la piste [tappedTrackIndex]. */
    fun toggleSoloState(current: FocusModeState, tappedTrackIndex: Int): FocusModeState {
        return if (current is FocusModeState.Solo && current.trackIndex == tappedTrackIndex) {
            FocusModeState.None
        } else {
            FocusModeState.Solo(tappedTrackIndex)
        }
    }

    /**
     * Calcule les commandes audio effectives par piste (indexation **0-based**).
     *
     * En mode [FocusModeState.Focus] sur la piste `k` avec `N` autres pistes actives,
     * applique la compensation d'énergie acoustique :
     * `g_eff[i] = g_user[i] * (10^(duckDb / 20) / sqrt(max(1, N)))`.
     */
    fun computeEffectiveGains(
        tracks: List<TrackMixerState>,
        focusState: FocusModeState
    ): Map<Int, TrackAudioCommand> {
        if (tracks.isEmpty()) return emptyMap()

        return when (focusState) {
            FocusModeState.None -> {
                tracks.associate { track ->
                    val userGain = if (track.muted) 0.0f else sliderToLinearGain(track.slider01)
                    track.trackIndex to TrackAudioCommand(
                        linearGain = userGain,
                        muted = track.muted || userGain <= 0.0f,
                        pan = track.pan.coerceIn(-1.0f, 1.0f),
                        midiProgramOverride = track.midiProgramOverride
                    )
                }
            }

            is FocusModeState.Solo -> {
                tracks.associate { track ->
                    val isSoloTarget = track.trackIndex == focusState.trackIndex
                    track.trackIndex to TrackAudioCommand(
                        linearGain = if (isSoloTarget) 1.0f else 0.0f,
                        muted = !isSoloTarget,
                        pan = track.pan.coerceIn(-1.0f, 1.0f),
                        midiProgramOverride = track.midiProgramOverride
                    )
                }
            }

            is FocusModeState.Focus -> {
                val safeDuckDb = focusState.duckDb.coerceIn(MIN_FOCUS_DUCK_DB, MAX_FOCUS_DUCK_DB)
                val activeBackgroundCount = tracks.count { track ->
                    track.trackIndex != focusState.trackIndex &&
                        !track.muted &&
                        track.slider01 > MUTE_SLIDER_THRESHOLD
                }
                val backgroundScale = (
                    10.0.pow(safeDuckDb.toDouble() / 20.0) /
                        sqrt(max(1, activeBackgroundCount).toDouble())
                    ).toFloat()

                tracks.associate { track ->
                    val isFocusTarget = track.trackIndex == focusState.trackIndex
                    val command = if (isFocusTarget) {
                        TrackAudioCommand(
                            linearGain = 1.0f,
                            muted = false,
                            pan = track.pan.coerceIn(-1.0f, 1.0f),
                            midiProgramOverride = track.midiProgramOverride
                        )
                    } else {
                        val userGain = if (track.muted) 0.0f else sliderToLinearGain(track.slider01)
                        val effectiveGain = userGain * backgroundScale
                        TrackAudioCommand(
                            linearGain = effectiveGain,
                            muted = track.muted || effectiveGain <= 0.0f,
                            pan = track.pan.coerceIn(-1.0f, 1.0f),
                            midiProgramOverride = track.midiProgramOverride
                        )
                    }
                    track.trackIndex to command
                }
            }
        }
    }

    /**
     * Aligne les pistes de la partition (`ScoreTrackInfo`) sur les pistes musicales réellement
     * présentes dans le flux MIDI audio (`AudioTrackDescriptor`, indexation strictement **0-based**),
     * y compris pour les parties multi-portées (ex. piano 2 portées).
     */
    fun resolveMixerTracks(
        scoreTracks: List<ScoreTrackInfo>,
        audioTracks: List<AudioTrackDescriptor>
    ): List<ScoreTrackInfo> {
        val expandedScoreTracks = scoreTracks.flatMap { info ->
            val count = info.staffCount.coerceAtLeast(1)
            if (count <= 1) {
                listOf(info)
            } else {
                (1..count).map { staffNum ->
                    info.copy(
                        partId = "${info.partId}-S$staffNum",
                        name = "${info.name} ($staffNum)",
                        shortName = "${info.shortName} $staffNum",
                        staffCount = 1
                    )
                }
            }
        }

        if (audioTracks.isEmpty()) {
            return expandedScoreTracks
        }

        if (audioTracks.size == expandedScoreTracks.size) {
            return audioTracks.mapIndexed { idx, audio ->
                val score = expandedScoreTracks[idx]
                score.copy(
                    name = score.name.ifBlank { audio.midiTrackName.ifBlank { "Track ${idx + 1}" } },
                    isPercussion = score.isPercussion || audio.isDrum
                )
            }
        }

        if (audioTracks.size == scoreTracks.size) {
            return audioTracks.mapIndexed { idx, audio ->
                val score = scoreTracks[idx]
                score.copy(
                    name = score.name.ifBlank { audio.midiTrackName.ifBlank { "Track ${idx + 1}" } },
                    isPercussion = score.isPercussion || audio.isDrum,
                    staffCount = 1
                )
            }
        }

        return audioTracks.mapIndexed { idx, audio ->
            val fallbackScore = expandedScoreTracks.getOrNull(idx)
            val resolvedName = audio.midiTrackName.ifBlank {
                fallbackScore?.name.orEmpty().ifBlank { "Track ${idx + 1}" }
            }
            ScoreTrackInfo(
                partId = fallbackScore?.partId ?: "T$idx",
                name = resolvedName,
                shortName = fallbackScore?.shortName?.ifBlank { resolvedName } ?: resolvedName,
                midiProgram = fallbackScore?.midiProgram ?: 0,
                midiChannel = fallbackScore?.midiChannel ?: (idx + 1).coerceAtMost(16),
                clefSign = fallbackScore?.clefSign ?: "G",
                clefLine = fallbackScore?.clefLine ?: 2,
                isPercussion = audio.isDrum || (fallbackScore?.isPercussion == true),
                staffCount = 1
            )
        }
    }
}
