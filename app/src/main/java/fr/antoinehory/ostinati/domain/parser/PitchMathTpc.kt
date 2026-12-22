package fr.antoinehory.ostinati.domain.parser

import fr.antoinehory.ostinati.domain.model.PitchValue
import kotlin.math.floor

/**
 * Table officielle MuseScore Tonal Pitch Class (TPC : -1..33) -> (Step, Alter)
 * permettant de préserver l'enharmonie exacte (ex. Do# vs Réb) lors de la conversion `.mscz/.mscx`.
 */
object PitchMathTpc {

    private val fifthsSteps = charArrayOf('F', 'C', 'G', 'D', 'A', 'E', 'B')

    /** Demi-tons naturels par rapport à C pour chaque note diatonique. */
    fun naturalSemitoneOf(step: Char): Int = when (step.uppercaseChar()) {
        'C' -> 0
        'D' -> 2
        'E' -> 4
        'F' -> 5
        'G' -> 7
        'A' -> 9
        'B' -> 11
        else -> 0
    }

    /** Convertit un TPC MuseScore (-1..33) en couple (step, alter). */
    fun stepAndAlterFromTpc(tpc: Int): Pair<Char, Int> {
        val clamped = tpc.coerceIn(-1, 33)
        val shifted = clamped + 1 // 0..34
        val alter = (shifted / 7) - 2 // -2..+2
        val step = fifthsSteps[shifted % 7]
        return step to alter
    }

    /** Calcule l'octave exacte MusicXML depuis (midiPitch, step, alter). */
    fun octaveFromMidi(midiPitch: Int, step: Char, alter: Int): Int {
        val adjusted = midiPitch - alter - naturalSemitoneOf(step)
        return floor(adjusted / 12.0).toInt() - 1
    }

    /** Construit un [PitchValue] exact depuis un pitch MIDI et un TPC MuseScore. */
    fun toPitchValue(midiPitch: Int, tpc: Int?): PitchValue {
        if (tpc != null && tpc in -1..33) {
            val (step, alter) = stepAndAlterFromTpc(tpc)
            val octave = octaveFromMidi(midiPitch, step, alter)
            return PitchValue(step = step, alter = alter, octave = octave)
        }
        // Fallback enharmonique simple par défaut si TPC absent
        val pitchClass = ((midiPitch % 12) + 12) % 12
        val octave = (midiPitch / 12) - 1
        val (step, alter) = when (pitchClass) {
            0 -> 'C' to 0
            1 -> 'C' to 1
            2 -> 'D' to 0
            3 -> 'E' to -1
            4 -> 'E' to 0
            5 -> 'F' to 0
            6 -> 'F' to 1
            7 -> 'G' to 0
            8 -> 'A' to -1
            9 -> 'A' to 0
            10 -> 'B' to -1
            else -> 'B' to 0
        }
        return PitchValue(step = step, alter = alter, octave = octave)
    }
}
