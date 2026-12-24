package fr.antoinehory.ostinati.domain.mixer

import fr.antoinehory.ostinati.domain.model.ScoreTrackInfo
import fr.antoinehory.ostinati.domain.playback.AudioTrackDescriptor
import fr.antoinehory.ostinati.domain.playback.TrackAudioCommand
import java.text.Normalizer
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
 * État global du mode « Focus 1 Clic » et du Multi-Solo DAW (ADR-004, Lot 10.5).
 *
 * - [Focus] : ensemble additif de K pistes au premier plan (fader relatif conservé, `1.0f` si à 0),
 *   les N autres pistes actives reçoivent la compensation d'énergie `1/sqrt(max(1, N))`.
 * - [Solo] : ensemble additif de K pistes isolées, **orthogonal** à [TrackMixerState.muted]
 *   (n'écrase jamais les mutes manuels).
 */
sealed interface FocusModeState {
    data object None : FocusModeState

    data class Focus(
        val trackIndices: Set<Int>,
        val duckDb: Float = MixerGainCalculator.DEFAULT_FOCUS_DUCK_DB
    ) : FocusModeState {
        constructor(
            trackIndex: Int,
            duckDb: Float = MixerGainCalculator.DEFAULT_FOCUS_DUCK_DB
        ) : this(trackIndices = setOf(trackIndex), duckDb = duckDb)

        /** Compatibilité : premier index focalisé. */
        val trackIndex: Int get() = trackIndices.firstOrNull() ?: -1
    }

    data class Solo(
        val trackIndices: Set<Int>
    ) : FocusModeState {
        constructor(trackIndex: Int) : this(trackIndices = setOf(trackIndex))

        /** Compatibilité : premier index en solo. */
        val trackIndex: Int get() = trackIndices.firstOrNull() ?: -1
    }
}

/** Retourne vrai si [trackIndex] appartient au set Focus ou Solo actif. */
fun FocusModeState.containsTrack(trackIndex: Int): Boolean = when (this) {
    FocusModeState.None -> false
    is FocusModeState.Focus -> trackIndex in trackIndices
    is FocusModeState.Solo -> trackIndex in trackIndices
}

/** Retourne l'ensemble des pistes actuellement en Focus ou Solo (vide si [FocusModeState.None]). */
fun FocusModeState.activeTrackIndices(): Set<Int> = when (this) {
    FocusModeState.None -> emptySet()
    is FocusModeState.Focus -> trackIndices
    is FocusModeState.Solo -> trackIndices
}

/**
 * Calculateur acoustique pur Kotlin pour le mixer logarithmique (dB), Multi-Focus (1/√N)
 * et Multi-Solo additif non destructif.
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
     * Bascule l'appartenance additive de [tappedTrackIndex] au Multi-Focus.
     * Si l'état courant était [FocusModeState.Solo], bascule proprement en [FocusModeState.Focus]
     * sur cette piste.
     */
    fun nextFocusState(
        current: FocusModeState,
        tappedTrackIndex: Int,
        duckDb: Float = DEFAULT_FOCUS_DUCK_DB
    ): FocusModeState {
        val safeDuckDb = duckDb.coerceIn(MIN_FOCUS_DUCK_DB, MAX_FOCUS_DUCK_DB)
        return when (current) {
            FocusModeState.None -> FocusModeState.Focus(setOf(tappedTrackIndex), safeDuckDb)
            is FocusModeState.Focus -> {
                val next = if (tappedTrackIndex in current.trackIndices) {
                    current.trackIndices - tappedTrackIndex
                } else {
                    current.trackIndices + tappedTrackIndex
                }
                if (next.isEmpty()) FocusModeState.None else FocusModeState.Focus(next, safeDuckDb)
            }
            is FocusModeState.Solo -> FocusModeState.Focus(setOf(tappedTrackIndex), safeDuckDb)
        }
    }

    /**
     * Bascule de manière additive et orthogonale au mute l'appartenance de [tappedTrackIndex]
     * au Multi-Solo DAW.
     */
    fun toggleSoloState(current: FocusModeState, tappedTrackIndex: Int): FocusModeState {
        return when (current) {
            is FocusModeState.Solo -> {
                val next = if (tappedTrackIndex in current.trackIndices) {
                    current.trackIndices - tappedTrackIndex
                } else {
                    current.trackIndices + tappedTrackIndex
                }
                if (next.isEmpty()) FocusModeState.None else FocusModeState.Solo(next)
            }
            FocusModeState.None,
            is FocusModeState.Focus -> FocusModeState.Solo(setOf(tappedTrackIndex))
        }
    }

    /**
     * Calcule les commandes audio effectives par piste (indexation **0-based**).
     *
     * - En mode [FocusModeState.Focus] : chaque piste focalisée conserve son fader relatif
     *   (`1.0f` si à 0 / muet), et les `N` autres pistes actives reçoivent la compensation
     *   d'énergie acoustique : `g_eff[i] = g_user[i] * (10^(duckDb / 20) / sqrt(max(1, N)))`.
     * - En mode [FocusModeState.Solo] : seules les pistes du set Solo sont audibles (sans
     *   jamais écraser [TrackMixerState.muted]).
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
                    val isSoloTarget = track.trackIndex in focusState.trackIndices
                    val userGain = sliderToLinearGain(track.slider01).let { g ->
                        if (g <= MUTE_SLIDER_THRESHOLD) 1.0f else g
                    }
                    track.trackIndex to TrackAudioCommand(
                        linearGain = if (isSoloTarget) userGain else 0.0f,
                        muted = !isSoloTarget,
                        pan = track.pan.coerceIn(-1.0f, 1.0f),
                        midiProgramOverride = track.midiProgramOverride
                    )
                }
            }

            is FocusModeState.Focus -> {
                val safeDuckDb = focusState.duckDb.coerceIn(MIN_FOCUS_DUCK_DB, MAX_FOCUS_DUCK_DB)
                val activeBackgroundCount = tracks.count { track ->
                    track.trackIndex !in focusState.trackIndices &&
                        !track.muted &&
                        track.slider01 > MUTE_SLIDER_THRESHOLD
                }
                val backgroundScale = (
                    10.0.pow(safeDuckDb.toDouble() / 20.0) /
                        sqrt(max(1, activeBackgroundCount).toDouble())
                    ).toFloat()

                tracks.associate { track ->
                    val isFocusTarget = track.trackIndex in focusState.trackIndices
                    val command = if (isFocusTarget) {
                        val relGain = sliderToLinearGain(track.slider01).let { g ->
                            if (g <= MUTE_SLIDER_THRESHOLD) 1.0f else g
                        }
                        TrackAudioCommand(
                            linearGain = relGain,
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
     * Remappe les commandes de mixeur indexées par indice visuel (`0..tracks.size-1`) vers
     * l'indice audio explicite ([ScoreTrackInfo.audioTrackIndex]). Les pistes sans flux MIDI
     * (`audioTrackIndex == null`) sont ignorées. Si plusieurs portées visuelles partagent une
     * même piste audio, le gain maximal non muet est retenu.
     */
    fun remapCommandsToAudioTracks(
        resolvedTracks: List<ScoreTrackInfo>,
        visualCommands: Map<Int, TrackAudioCommand>
    ): Map<Int, TrackAudioCommand> {
        if (resolvedTracks.isEmpty() || visualCommands.isEmpty()) return emptyMap()
        val mapped = linkedMapOf<Int, TrackAudioCommand>()
        resolvedTracks.forEachIndexed { visualIdx, info ->
            val audioIdx = info.audioTrackIndex ?: return@forEachIndexed
            val cmd = visualCommands[visualIdx] ?: return@forEachIndexed
            val existing = mapped[audioIdx]
            if (existing == null) {
                mapped[audioIdx] = cmd
            } else {
                val combinedMuted = existing.muted && cmd.muted
                val combinedGain = max(
                    if (existing.muted) 0f else existing.linearGain,
                    if (cmd.muted) 0f else cmd.linearGain
                )
                mapped[audioIdx] = existing.copy(
                    linearGain = combinedGain,
                    muted = combinedMuted,
                    midiProgramOverride = cmd.midiProgramOverride ?: existing.midiProgramOverride
                )
            }
        }
        return mapped
    }

    /**
     * Aligne les pistes de la partition (`ScoreTrackInfo`, expansées par `staffCount`) sur les
     * pistes musicales du flux MIDI audio (`AudioTrackDescriptor`, 0-based).
     *
     * **Lot 10.1** : `ScoreDocument.tracks` (expansé) reste la source de vérité **immuable**
     * pour le nombre de pistes, les `partId` et les noms UTF-8 canoniques. Ne rétrécit jamais
     * la liste et n'écrase jamais un nom canonique non vide par `audio.midiTrackName`.
     */
    fun resolveMixerTracks(
        scoreTracks: List<ScoreTrackInfo>,
        audioTracks: List<AudioTrackDescriptor>
    ): List<ScoreTrackInfo> {
        val expandedPairs = scoreTracks.flatMapIndexed { partIdx, info ->
            val count = info.staffCount.coerceAtLeast(1)
            if (count <= 1) {
                listOf(partIdx to info)
            } else {
                (1..count).map { staffNum ->
                    partIdx to info.copy(
                        partId = "${info.partId}-S$staffNum",
                        name = "${info.name} ($staffNum)",
                        shortName = "${info.shortName} $staffNum",
                        staffCount = 1
                    )
                }
            }
        }

        if (audioTracks.isEmpty()) {
            return expandedPairs.mapIndexed { idx, (_, score) ->
                score.copy(audioTrackIndex = idx)
            }
        }

        // Cas 1 : correspondance exacte 1:1 avec les portées expansées
        if (audioTracks.size == expandedPairs.size) {
            return expandedPairs.mapIndexed { idx, (_, score) ->
                val audio = audioTracks[idx]
                score.copy(
                    name = score.name.ifBlank { audio.midiTrackName.ifBlank { "Track ${idx + 1}" } },
                    isPercussion = score.isPercussion || audio.isDrum,
                    audioTrackIndex = audio.trackIndex
                )
            }
        }

        // Cas 2 : correspondance 1:1 avec les parties avant expansion (ex. piano multi-portée 1 MTrk)
        if (audioTracks.size == scoreTracks.size) {
            return expandedPairs.map { (partIdx, score) ->
                val audio = audioTracks[partIdx]
                score.copy(
                    name = score.name.ifBlank { audio.midiTrackName.ifBlank { "Track ${partIdx + 1}" } },
                    isPercussion = score.isPercussion || audio.isDrum,
                    audioTrackIndex = audio.trackIndex
                )
            }
        }

        // Cas 3 : écart (ex. pistes muettes/tacet absentes du MIDI).
        // On conserve TOUTES les pistes visuelles et on associe au mieux par nom normalisé ou ordre.
        val usedAudio = BooleanArray(audioTracks.size)
        val assignedAudioIdx = IntArray(expandedPairs.size) { -1 }

        // Passe A : correspondance exacte sur le nom normalisé (ignorant `?` générés par Verovio)
        expandedPairs.forEachIndexed { vIdx, (_, score) ->
            val targetNorm = normalizeTrackNameForMatch(score.name)
            if (targetNorm.isEmpty()) return@forEachIndexed
            val match = audioTracks.indices.firstOrNull { aIdx ->
                if (usedAudio[aIdx]) return@firstOrNull false
                val audioNorm = normalizeTrackNameForMatch(audioTracks[aIdx].midiTrackName)
                audioNorm.isNotEmpty() && audioNorm == targetNorm
            }
            if (match != null) {
                usedAudio[match] = true
                assignedAudioIdx[vIdx] = match
            }
        }

        // Passe B : repli séquentiel sur les pistes audio restantes dans l'ordre d'index
        var cursor = 0
        for (vIdx in expandedPairs.indices) {
            if (assignedAudioIdx[vIdx] >= 0) continue
            while (cursor < audioTracks.size && usedAudio[cursor]) {
                cursor++
            }
            if (cursor < audioTracks.size) {
                usedAudio[cursor] = true
                assignedAudioIdx[vIdx] = cursor
                cursor++
            }
        }

        return expandedPairs.mapIndexed { vIdx, (_, score) ->
            val aIdx = assignedAudioIdx[vIdx]
            val audio = if (aIdx in audioTracks.indices) audioTracks[aIdx] else null
            score.copy(
                name = score.name.ifBlank { audio?.midiTrackName?.ifBlank { "Track ${vIdx + 1}" } ?: "Track ${vIdx + 1}" },
                isPercussion = score.isPercussion || (audio?.isDrum == true),
                audioTrackIndex = audio?.trackIndex
            )
        }
    }

    private fun normalizeTrackNameForMatch(raw: String): String {
        if (raw.isBlank()) return ""
        val decomposed = Normalizer.normalize(raw, Normalizer.Form.NFD)
        return decomposed
            .replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
            .replace("?", "")
            .lowercase()
            .replace(Regex("[^a-z0-9]+"), "")
    }
}
