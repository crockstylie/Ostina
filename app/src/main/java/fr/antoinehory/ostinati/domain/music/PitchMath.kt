package fr.antoinehory.ostinati.domain.music

import fr.antoinehory.ostinati.domain.model.PitchValue
import kotlin.math.floor

/** Préférence enharmonique lors de la normalisation sur le cercle des quintes `[-6, +6]`. */
enum class EnharmonicPreference {
    AUTO,
    SHARP,
    FLAT
}

/** Définition d'une clé musicale standard MusicXML. */
data class ClefSpec(
    val sign: String,         // "G", "F", "C"
    val line: Int,            // 2, 4, 3...
    val octaveChange: Int = 0 // -1 pour G 8vb, +1 pour 8va
) {
    val shortLabel: String
        get() = when {
            sign == "G" && octaveChange == -1 -> "G8vb"
            sign == "F" -> "F"
            sign == "C" && line == 3 -> "C3"
            sign == "C" && line == 4 -> "C4"
            else -> "G"
        }
}

/**
 * Mathématiques de hauteurs musicales, enharmonie et suivi d'altérations accidentelles par mesure.
 * Kotlin pur sans aucune dépendance Android (ADR-002 / ADR-016).
 */
object PitchMath {

    private val DIATONIC_STEPS = charArrayOf('C', 'D', 'E', 'F', 'G', 'A', 'B')
    private val NATURAL_SEMITONES = intArrayOf(0, 2, 4, 5, 7, 9, 11)

    // Ordre des quintes : dièses (F, C, G, D, A, E, B) et bémols (B, E, A, D, G, C, F)
    private val SHARP_ORDER = charArrayOf('F', 'C', 'G', 'D', 'A', 'E', 'B')
    private val FLAT_ORDER = charArrayOf('B', 'E', 'A', 'D', 'G', 'C', 'F')

    // Décalage chromatique/diatonique canonique par demi-ton dans l'octave (0..11)
    private val DEFAULT_DIATONIC_BY_SEMITONE_AUTO = intArrayOf(0, 1, 1, 2, 2, 3, 3, 4, 5, 5, 6, 6)
    private val DEFAULT_DIATONIC_BY_SEMITONE_SHARP = intArrayOf(0, 0, 1, 1, 2, 3, 3, 4, 4, 5, 5, 6)
    private val DEFAULT_DIATONIC_BY_SEMITONE_FLAT = intArrayOf(0, 1, 1, 2, 2, 3, 4, 4, 5, 5, 6, 6)

    private val KEY_NAMES_MAJOR = mapOf(
        -6 to "Gb", -5 to "Db", -4 to "Ab", -3 to "Eb", -2 to "Bb", -1 to "F",
        0 to "C",
        1 to "G", 2 to "D", 3 to "A", 4 to "E", 5 to "B", 6 to "F#"
    )

    private val MIDI_NOTE_NAMES_FLAT = arrayOf("C", "Db", "D", "Eb", "E", "F", "Gb", "G", "Ab", "A", "Bb", "B")
    private val MIDI_NOTE_NAMES_SHARP = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

    fun stepToIndex(step: Char): Int = when (step.uppercaseChar()) {
        'C' -> 0
        'D' -> 1
        'E' -> 2
        'F' -> 3
        'G' -> 4
        'A' -> 5
        'B' -> 6
        else -> 0
    }

    fun indexToStep(index: Int): Char = DIATONIC_STEPS[index.mod(7)]

    fun naturalSemitone(step: Char): Int = NATURAL_SEMITONES[stepToIndex(step)]

    fun toMidi(pitch: PitchValue): Int =
        (pitch.octave + 1) * 12 + naturalSemitone(pitch.step) + pitch.alter

    fun formatMidiNote(midi: Int, preference: EnharmonicPreference = EnharmonicPreference.FLAT): String {
        val pc = midi.mod(12)
        val oct = floor(midi / 12.0).toInt() - 1
        val names = if (preference == EnharmonicPreference.SHARP) MIDI_NOTE_NAMES_SHARP else MIDI_NOTE_NAMES_FLAT
        return "${names[pc]}$oct"
    }

    fun keySignatureName(fifths: Int): String {
        val normalized = normalizeKeyFifths(fifths, EnharmonicPreference.AUTO).first
        return KEY_NAMES_MAJOR[normalized] ?: "C"
    }

    /**
     * Retourne le nombre de quintes correspondant à un intervalle chromatique et diatonique.
     * Chaque demi-ton dans le cercle des quintes vaut `(deltaSemitones * 7 - deltaDiatonic * 12)`.
     */
    fun fifthsDelta(deltaSemitones: Int, deltaDiatonic: Int): Int =
        deltaSemitones * 7 - deltaDiatonic * 12

    /**
     * Calcule `(deltaSemitones, deltaDiatonic)` pour une transposition globale en demi-tons (`-12..+12`).
     */
    fun intervalForSemitones(
        semitones: Int,
        preference: EnharmonicPreference = EnharmonicPreference.AUTO
    ): Pair<Int, Int> {
        val octaves = floor(semitones / 12.0).toInt()
        val pc = semitones - octaves * 12 // 0..11
        val table = when (preference) {
            EnharmonicPreference.SHARP -> DEFAULT_DIATONIC_BY_SEMITONE_SHARP
            EnharmonicPreference.FLAT -> DEFAULT_DIATONIC_BY_SEMITONE_FLAT
            EnharmonicPreference.AUTO -> DEFAULT_DIATONIC_BY_SEMITONE_AUTO
        }
        return semitones to (octaves * 7 + table[pc])
    }

    /**
     * Normalise un nombre de quintes d'armure dans `[-6, +6]` en renvoyant
     * `(normalizedFifths, diatonicEnharmonicShift)`.
     *
     * Exemple : Si majeur (`+5`) + `+2` demi-tons (`+2` quintes = `+7`) -> `(-5, +1)` (Réb majeur,
     * soit +1 degré diatonique supplémentaire pour orthographier Do# -> Réb).
     */
    fun normalizeKeyFifths(
        rawFifths: Int,
        preference: EnharmonicPreference = EnharmonicPreference.AUTO
    ): Pair<Int, Int> {
        var f = rawFifths
        var diatonicShift = 0
        while (f > 6) {
            f -= 12
            diatonicShift += 1 // ex. C# -> Db : step +1
        }
        while (f < -6) {
            f += 12
            diatonicShift -= 1 // ex. Cb -> B : step -1
        }
        if (f == 6 && preference == EnharmonicPreference.FLAT) {
            f = -6
            diatonicShift += 1 // F# -> Gb
        } else if (f == -6 && preference == EnharmonicPreference.SHARP) {
            f = 6
            diatonicShift -= 1 // Gb -> F#
        }
        return f to diatonicShift
    }

    /**
     * Transpose une hauteur avec un décalage chromatique ET diatonique exacts
     * afin de préserver l'orthographe musicale (ex. 2nde maj = `+2` st / `+1` degré).
     */
    fun transposePitch(
        pitch: PitchValue,
        deltaSemitones: Int,
        deltaDiatonic: Int
    ): PitchValue {
        val targetMidi = toMidi(pitch) + deltaSemitones
        val totalDiatonic = pitch.octave * 7 + stepToIndex(pitch.step) + deltaDiatonic
        val targetOctave = Math.floorDiv(totalDiatonic, 7)
        val targetStepIdx = Math.floorMod(totalDiatonic, 7)
        val naturalMidi = (targetOctave + 1) * 12 + NATURAL_SEMITONES[targetStepIdx]
        var targetAlter = targetMidi - naturalMidi

        // Simplifie les triples altérations improbables en enharmonie jouable
        var adjustedStepIdx = targetStepIdx
        var adjustedOctave = targetOctave
        while (targetAlter > 2) {
            adjustedStepIdx++
            if (adjustedStepIdx >= 7) {
                adjustedStepIdx = 0
                adjustedOctave++
            }
            val nextNat = (adjustedOctave + 1) * 12 + NATURAL_SEMITONES[adjustedStepIdx]
            targetAlter = targetMidi - nextNat
        }
        while (targetAlter < -2) {
            adjustedStepIdx--
            if (adjustedStepIdx < 0) {
                adjustedStepIdx = 6
                adjustedOctave--
            }
            val nextNat = (adjustedOctave + 1) * 12 + NATURAL_SEMITONES[adjustedStepIdx]
            targetAlter = targetMidi - nextNat
        }

        return PitchValue(
            step = indexToStep(adjustedStepIdx),
            alter = targetAlter,
            octave = adjustedOctave
        )
    }

    /** Altération par défaut imposée par l'armure pour une note naturelle donnée (`-1`, `0`, `+1`). */
    fun keyAlterForStep(step: Char, keyFifths: Int): Int {
        val s = step.uppercaseChar()
        return when {
            keyFifths > 0 -> if (SHARP_ORDER.take(keyFifths.coerceAtMost(7)).contains(s)) 1 else 0
            keyFifths < 0 -> if (FLAT_ORDER.take((-keyFifths).coerceAtMost(7)).contains(s)) -1 else 0
            else -> 0
        }
    }

    /** Convertit une altération `-2..+2` en nom de balise MusicXML `<accidental>`. */
    fun alterToMusicXmlAccidental(alter: Int): String = when (alter) {
        -2 -> "flat-flat"
        -1 -> "flat"
        0 -> "natural"
        1 -> "sharp"
        2 -> "double-sharp"
        else -> "natural"
    }

    /**
     * Suit l'état des altérations accidentelles dans une mesure donnée (par octave et par degré).
     * À réinitialiser au début de chaque `<measure>`.
     */
    class MeasureAccidentalTracker(private var keyFifths: Int) {
        private val activeByOctaveStep = mutableMapOf<Pair<Int, Char>, Int>()

        fun reset(newKeyFifths: Int = keyFifths) {
            keyFifths = newKeyFifths
            activeByOctaveStep.clear()
        }

        /**
         * Retourne la valeur `<accidental>` MusicXML nécessaire si la hauteur diffère de l'armure
         * ou de la dernière altération active sur ce `(octave, step)` dans la mesure ; sinon `null`.
         */
        fun resolveAccidental(pitch: PitchValue): String? {
            val key = pitch.octave to pitch.step.uppercaseChar()
            val expected = activeByOctaveStep[key] ?: keyAlterForStep(pitch.step, keyFifths)
            return if (pitch.alter != expected) {
                activeByOctaveStep[key] = pitch.alter
                alterToMusicXmlAccidental(pitch.alter)
            } else {
                null
            }
        }
    }
}
