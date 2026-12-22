package fr.antoinehory.ostinati.domain.parser

import fr.antoinehory.ostinati.domain.model.DrumInstrumentSpec

/**
 * Conversion pure Kotlin des éléments de percussion MuseScore (`<Drum>` / `<line>` / `<head>`)
 * vers la notation MusicXML officielle Verovio (`<display-step>`, `<display-octave>`, `<notehead>`,
 * `<midi-unpitched>` 1-based). Inclut une table de repli General MIDI (`35..81`).
 */
object DrumKitMapping {

    private val DIATONIC_STEPS = charArrayOf('C', 'D', 'E', 'F', 'G', 'A', 'B')

    /**
     * Convertit un indice de ligne MuseScore (`line = 0` = ligne supérieure) en position visuelle
     * MusicXML `(displayStep, displayOctave)` pour une portée de 1, 3 ou 5 lignes.
     */
    fun lineToDisplayPosition(line: Int, staffLines: Int = 5): Pair<Char, Int> {
        val topLineDiatonic = when (staffLines) {
            1 -> 4 * 7 + 6   // B4
            3 -> 5 * 7 + 1   // D5
            else -> 5 * 7 + 3 // F5 (portée 5 lignes standard)
        }
        val diatonic = topLineDiatonic - line
        val octave = Math.floorDiv(diatonic, 7)
        val stepIdx = Math.floorMod(diatonic, 7)
        return DIATONIC_STEPS[stepIdx] to octave
    }

    /** Convertit un type de tête de note MuseScore en `<notehead>` MusicXML compatible Verovio. */
    fun mapNotehead(rawHead: String?): String? {
        return when (rawHead?.trim()?.lowercase()) {
            "cross", "x" -> "x"
            "xcircle", "circle-x" -> "circle-x"
            "diamond" -> "diamond"
            "triangle" -> "triangle"
            "slash" -> "slash"
            "normal", null, "" -> null
            else -> null
        }
    }

    /** Retourne une spécification GM de repli pour toute note batterie MIDI (`35..81`). */
    fun defaultGmDrum(midiPitch: Int, staffLines: Int = 5): DrumInstrumentSpec {
        if (staffLines == 1) {
            return DrumInstrumentSpec(
                midiPitch = midiPitch,
                line = 0,
                head = if (midiPitch in HI_HAT_OR_CYMBAL_KEYS) "cross" else "normal",
                stemDirection = "up",
                name = gmDrumName(midiPitch),
                displayStep = 'B',
                displayOctave = 4
            )
        }
        val entry = GM_TABLE[midiPitch]
        if (entry != null) {
            return DrumInstrumentSpec(
                midiPitch = midiPitch,
                line = entry.line,
                head = entry.head,
                stemDirection = entry.stem,
                name = entry.name,
                displayStep = entry.step,
                displayOctave = entry.octave
            )
        }
        return DrumInstrumentSpec(
            midiPitch = midiPitch,
            line = 4,
            head = "normal",
            stemDirection = "auto",
            name = "Percussion $midiPitch",
            displayStep = 'B',
            displayOctave = 4
        )
    }

    fun gmDrumName(midiPitch: Int): String = GM_TABLE[midiPitch]?.name ?: "Percussion $midiPitch"

    private data class GmEntry(
        val step: Char,
        val octave: Int,
        val line: Int,
        val head: String,
        val stem: String,
        val name: String
    )

    private val HI_HAT_OR_CYMBAL_KEYS = setOf(42, 44, 46, 49, 51, 52, 53, 55, 57, 59)

    private val GM_TABLE: Map<Int, GmEntry> = mapOf(
        35 to GmEntry('F', 4, 7, "normal", "down", "Acoustic Bass Drum"),
        36 to GmEntry('F', 4, 7, "normal", "down", "Bass Drum 1"),
        37 to GmEntry('C', 5, 3, "cross", "up", "Side Stick"),
        38 to GmEntry('C', 5, 3, "normal", "up", "Acoustic Snare"),
        39 to GmEntry('C', 5, 3, "normal", "up", "Hand Clap"),
        40 to GmEntry('C', 5, 3, "normal", "up", "Electric Snare"),
        41 to GmEntry('G', 4, 6, "normal", "down", "Low Floor Tom"),
        42 to GmEntry('G', 5, -1, "cross", "up", "Closed Hi-Hat"),
        43 to GmEntry('A', 4, 5, "normal", "down", "High Floor Tom"),
        44 to GmEntry('D', 4, 9, "cross", "down", "Pedal Hi-Hat"),
        45 to GmEntry('A', 4, 5, "normal", "down", "Low Tom"),
        46 to GmEntry('G', 5, -1, "xcircle", "up", "Open Hi-Hat"),
        47 to GmEntry('B', 4, 4, "normal", "down", "Low-Mid Tom"),
        48 to GmEntry('D', 5, 2, "normal", "up", "Hi-Mid Tom"),
        49 to GmEntry('A', 5, -2, "cross", "up", "Crash Cymbal 1"),
        50 to GmEntry('E', 5, 1, "normal", "up", "High Tom"),
        51 to GmEntry('F', 5, 0, "cross", "up", "Ride Cymbal 1"),
        52 to GmEntry('C', 6, -4, "cross", "up", "Chinese Cymbal"),
        53 to GmEntry('F', 5, 0, "diamond", "up", "Ride Bell"),
        54 to GmEntry('F', 5, 0, "cross", "up", "Tambourine"),
        55 to GmEntry('B', 5, -3, "cross", "up", "Splash Cymbal"),
        56 to GmEntry('G', 5, -1, "triangle", "up", "Cowbell"),
        57 to GmEntry('A', 5, -2, "cross", "up", "Crash Cymbal 2"),
        59 to GmEntry('F', 5, 0, "cross", "up", "Ride Cymbal 2"),
        60 to GmEntry('E', 5, 1, "normal", "up", "Hi Bongo"),
        61 to GmEntry('D', 5, 2, "normal", "up", "Low Bongo"),
        62 to GmEntry('D', 5, 2, "cross", "up", "Mute Hi Conga"),
        63 to GmEntry('C', 5, 3, "normal", "up", "Open Hi Conga"),
        64 to GmEntry('A', 4, 5, "normal", "down", "Low Conga"),
        65 to GmEntry('E', 5, 1, "normal", "up", "High Timbale"),
        66 to GmEntry('C', 5, 3, "normal", "up", "Low Timbale"),
        69 to GmEntry('F', 5, 0, "cross", "up", "Cabasa"),
        70 to GmEntry('F', 5, 0, "cross", "up", "Maracas"),
        75 to GmEntry('D', 5, 2, "normal", "up", "Claves"),
        76 to GmEntry('E', 5, 1, "normal", "up", "Hi Wood Block"),
        77 to GmEntry('D', 5, 2, "normal", "up", "Low Wood Block"),
        80 to GmEntry('G', 5, -1, "triangle", "up", "Mute Triangle"),
        81 to GmEntry('G', 5, -1, "triangle", "up", "Open Triangle")
    )
}
