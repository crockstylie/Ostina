package fr.antoinehory.ostinati.domain.music

/**
 * Normalisation pure Kotlin de `<attributes><transpose>` après la mesure 1 et de
 * `<sound transpose="..."/>` dans un flux MusicXML.
 *
 * Verovio 6.5.0 ignore les changements de `<transpose>` au-delà de la mesure 1 ainsi que
 * l'attribut `<sound transpose="..."/>`, ce qui peut produire jusqu'à 7 demi-tons d'écart
 * (ou des octaves erronées si `<octave-change>` est présent) sur les grands conducteurs d'harmonie.
 */
object MusicXmlTransposeNormalizer {

    private val STEP_SEMITONES = mapOf(
        'C' to 0, 'D' to 2, 'E' to 4, 'F' to 5, 'G' to 7, 'A' to 9, 'B' to 11
    )

    private val PART_REGEX = Regex("""<part\b[^>]*>[\s\S]*?</part>""")
    private val MEASURE_REGEX = Regex("""<measure\b[^>]*>[\s\S]*?</measure>""")
    private val MULTI_STAFF_TRANSPOSE_REGEX = Regex("""<transpose\b[^>]*\bnumber\s*=""")
    private val TRANSPOSE_BLOCK_REGEX = Regex(
        """<transpose\b[^>]*>[\s\S]*?<chromatic>\s*(-?\d+)\s*</chromatic>[\s\S]*?</transpose>"""
    )
    private val OCTAVE_CHANGE_REGEX = Regex("""<octave-change>\s*(-?\d+)\s*</octave-change>""")
    private val SOUND_TRANSPOSE_REGEX = Regex("""<sound\b([^>]*?)\btranspose="(-?\d+)"([^>]*?)/?>""")
    private val NOTE_PITCH_REGEX = Regex(
        """<pitch>\s*<step>([A-G])</step>(?:\s*<alter>(-?\d+(?:\.\d+)?)</alter>)?\s*<octave>(-?\d+)</octave>\s*</pitch>"""
    )

    /** Retourne le MusicXML normalisé (inchangé si aucun `<transpose>` secondaire ou `<sound transpose>`). */
    fun normalize(xml: String): String {
        if (!xml.contains("<transpose") && !xml.contains("transpose=\"")) {
            return xml
        }
        return PART_REGEX.replace(xml) { partMatch ->
            normalizePart(partMatch.value)
        }
    }

    private fun normalizePart(partXml: String): String {
        // Ignorer les parties multi-portées à transpositions indépendantes (<transpose number="...">)
        if (MULTI_STAFF_TRANSPOSE_REGEX.containsMatchIn(partXml)) {
            return partXml
        }

        var baseTotal = 0
        var currentTotal = 0
        var measureIndex = 0
        var changed = false

        val updated = MEASURE_REGEX.replace(partXml) { measureMatch ->
            var measureXml = measureMatch.value
            val trMatch = TRANSPOSE_BLOCK_REGEX.find(measureXml)
            val hasTransposeInMeasure = trMatch != null

            if (trMatch != null) {
                val chr = trMatch.groupValues[1].toIntOrNull() ?: 0
                val oct = OCTAVE_CHANGE_REGEX.find(trMatch.value)?.groupValues?.get(1)?.toIntOrNull() ?: 0
                val total = chr + oct * 12
                if (measureIndex == 0) {
                    baseTotal = total
                    currentTotal = total
                } else {
                    currentTotal = total
                    // Retire la balise <transpose> ignorée par Verovio après la mesure 1
                    measureXml = measureXml.replace(trMatch.value, "")
                    changed = true
                }
            }

            // Gère <sound transpose="..."/>
            val soundMatch = SOUND_TRANSPOSE_REGEX.find(measureXml)
            if (soundMatch != null) {
                val soundTr = soundMatch.groupValues[2].toIntOrNull() ?: 0
                val before = soundMatch.groupValues[1]
                val after = soundMatch.groupValues[3]
                val isSelfClosing = soundMatch.value.trimEnd().endsWith("/>")
                val suffix = if (isSelfClosing) "/>" else ">"
                measureXml = measureXml.replace(soundMatch.value, "<sound$before$after$suffix")
                changed = true

                if (measureIndex == 0) {
                    if (!hasTransposeInMeasure) {
                        // Mesure 1 sans <attributes><transpose> : injecter <transpose> sans modifier les notes écrites
                        baseTotal = soundTr
                        currentTotal = soundTr
                        val injected = "<transpose><chromatic>$soundTr</chromatic></transpose>"
                        measureXml = if (measureXml.contains("</attributes>")) {
                            measureXml.replaceFirst("</attributes>", "  $injected\n      </attributes>")
                        } else {
                            measureXml.replaceFirst(
                                Regex("""(<measure\b[^>]*>)"""),
                                "$1\n      <attributes>$injected</attributes>"
                            )
                        }
                    }
                    // Si <attributes><transpose> est déjà présent en mesure 1, garder baseTotal/currentTotal inchangés
                } else {
                    currentTotal = soundTr
                }
            }

            val delta = currentTotal - baseTotal
            if (measureIndex > 0 && delta != 0) {
                measureXml = transposePitchesInMeasure(measureXml, delta)
                changed = true
            }

            measureIndex++
            measureXml
        }
        return if (changed) updated else partXml
    }

    private fun transposePitchesInMeasure(measureXml: String, deltaSemitones: Int): String {
        return NOTE_PITCH_REGEX.replace(measureXml) { match ->
            val step = match.groupValues[1].firstOrNull() ?: 'C'
            val alter = match.groupValues[2].toDoubleOrNull()?.toInt() ?: 0
            val octave = match.groupValues[3].toIntOrNull() ?: 4
            val baseSemi = STEP_SEMITONES[step] ?: 0
            val midi = (octave + 1) * 12 + baseSemi + alter + deltaSemitones
            val clampedMidi = midi.coerceIn(0, 127)
            val newOctave = Math.floorDiv(clampedMidi, 12) - 1
            val pc = Math.floorMod(clampedMidi, 12)
            val (newStep, newAlter) = semitoneToStepAlter(pc)
            if (newAlter == 0) {
                "<pitch><step>$newStep</step><octave>$newOctave</octave></pitch>"
            } else {
                "<pitch><step>$newStep</step><alter>$newAlter</alter><octave>$newOctave</octave></pitch>"
            }
        }
    }

    private fun semitoneToStepAlter(pc: Int): Pair<Char, Int> = when (pc) {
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
}
